package com.example.bridge.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.bridge.security.BridgeSecurityPolicy
import com.example.data.ActionCategory
import com.example.data.ActionStatus
import com.example.data.AuthorizedFolderEntity
import com.example.data.BridgeRepository
import org.json.JSONArray
import org.json.JSONObject

sealed class SafOperationResult<out T> {
    data class Success<T>(val value: T) : SafOperationResult<T>()
    data class Error(val httpCode: Int, val message: String) : SafOperationResult<Nothing>()
}

class SafFileManager(
    private val context: Context,
    private val repository: BridgeRepository
) {
    private val resolver = context.contentResolver

    suspend fun authorizeTreeUri(treeUri: Uri): SafOperationResult<AuthorizedFolderEntity> {
        val treeDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return SafOperationResult.Error(400, "URI de pasta inválida.")
        }

        val displayName = resolveDocumentDisplayName(treeUri, treeDocId)
            ?: treeDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "pasta" }

        if (BridgeSecurityPolicy.isBlockedFolderName(displayName) ||
            BridgeSecurityPolicy.isBlockedFolderName(treeDocId)
        ) {
            repository.recordAction(
                method = "SAF",
                endpoint = "/files/folders",
                category = ActionCategory.SECURITY,
                summary = "Pasta de credenciais recusada: $displayName",
                status = ActionStatus.BLOCKED,
                details = "Política de segurança proíbe autorizar pastas de credenciais, chaves ou senhas."
            )
            return SafOperationResult.Error(
                403,
                "Recusado: \"$displayName\" corresponde a uma pasta de credenciais protegida."
            )
        }

        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, flags)
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Keep best-effort grant when provider limits persistable flags.
            }
        }

        val existing = repository.getFolders()
        val baseAlias = BridgeSecurityPolicy.sanitizeAlias(displayName)
        var alias = baseAlias
        var suffix = 2
        while (existing.any { it.alias == alias && it.treeUri != treeUri.toString() }) {
            alias = "${baseAlias}_$suffix"
            suffix++
        }

        val entity = AuthorizedFolderEntity(
            alias = alias,
            treeUri = treeUri.toString(),
            displayName = displayName
        )
        repository.upsertFolder(entity)
        repository.recordAction(
            method = "SAF",
            endpoint = "/files/folders",
            category = ActionCategory.FILES,
            summary = "Pasta autorizada: $alias ($displayName)",
            status = ActionStatus.EXECUTED
        )
        return SafOperationResult.Success(entity)
    }

    suspend fun revokeFolder(folder: AuthorizedFolderEntity) {
        try {
            val uri = Uri.parse(folder.treeUri)
            resolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Ignore if already revoked by OS.
        }
        repository.removeFolder(folder.alias)
        repository.recordAction(
            method = "SAF",
            endpoint = "/files/folders",
            category = ActionCategory.FILES,
            summary = "Acesso revogado: ${folder.alias}",
            status = ActionStatus.EXECUTED
        )
    }

    suspend fun listDirectory(folderAlias: String, rawPath: String?): SafOperationResult<JSONObject> {
        val folder = repository.getFolderByAlias(folderAlias)
            ?: return SafOperationResult.Error(404, "Pasta autorizada \"$folderAlias\" não encontrada.")

        val segments = BridgeSecurityPolicy.normalizeRelativePath(rawPath)
            ?: return SafOperationResult.Error(
                403,
                "Acesso recusado: caminho inválido ou pasta de credenciais bloqueada."
            )

        val treeUri = Uri.parse(folder.treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val targetDocId = resolveDocId(treeUri, rootDocId, segments)
            ?: return SafOperationResult.Error(404, "Diretório não encontrado em \"$folderAlias\".")

        val entries = JSONArray()
        var hiddenBlockedCount = 0
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L

                if (BridgeSecurityPolicy.isBlockedFolderName(name)) {
                    hiddenBlockedCount++
                    continue
                }

                entries.put(
                    JSONObject().apply {
                        put("name", name)
                        put("isDirectory", mime == DocumentsContract.Document.MIME_TYPE_DIR)
                        put("mimeType", mime)
                        put("sizeBytes", size)
                        put("lastModified", mod)
                    }
                )
            }
        } ?: return SafOperationResult.Error(500, "Falha ao listar pasta SAF.")

        return SafOperationResult.Success(
            JSONObject().apply {
                put("folder", folder.alias)
                put("path", segments.joinToString("/"))
                put("entries", entries)
                put("blockedSensitiveEntriesOmitted", hiddenBlockedCount)
            }
        )
    }

    suspend fun readTextFile(
        folderAlias: String,
        rawPath: String,
        activeToken: String?
    ): SafOperationResult<JSONObject> {
        val folder = repository.getFolderByAlias(folderAlias)
            ?: return SafOperationResult.Error(404, "Pasta autorizada \"$folderAlias\" não encontrada.")

        val segments = BridgeSecurityPolicy.normalizeRelativePath(rawPath)
        if (segments.isNullOrEmpty()) {
            return SafOperationResult.Error(
                403,
                "Acesso recusado: arquivo inválido ou protegido por política de credenciais."
            )
        }

        val treeUri = Uri.parse(folder.treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val docId = resolveDocId(treeUri, rootDocId, segments)
            ?: return SafOperationResult.Error(404, "Arquivo não encontrado: ${segments.joinToString("/")}")

        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val maxReadBytes = 1024 * 1024 // 1 MB
        val bytes = try {
            resolver.openInputStream(docUri)?.use { input ->
                val chunk = input.readNBytes(maxReadBytes + 1)
                if (chunk.size > maxReadBytes) {
                    return SafOperationResult.Error(413, "Arquivo excede o limite de leitura de 1 MB.")
                }
                chunk
            } ?: return SafOperationResult.Error(500, "Não foi possível abrir o arquivo para leitura.")
        } catch (e: Exception) {
            return SafOperationResult.Error(500, "Erro ao ler arquivo SAF: ${e.message}")
        }

        val content = bytes.toString(Charsets.UTF_8)
        if (BridgeSecurityPolicy.containsBridgeToken(content, activeToken)) {
            return SafOperationResult.Error(
                403,
                "Leitura recusada: arquivo contém o token ativo da ponte."
            )
        }

        return SafOperationResult.Success(
            JSONObject().apply {
                put("folder", folder.alias)
                put("path", segments.joinToString("/"))
                put("sizeBytes", bytes.size)
                put("content", content)
            }
        )
    }

    suspend fun writeTextFile(
        folderAlias: String,
        rawPath: String,
        content: String,
        mimeType: String
    ): SafOperationResult<JSONObject> {
        val folder = repository.getFolderByAlias(folderAlias)
            ?: return SafOperationResult.Error(404, "Pasta autorizada \"$folderAlias\" não encontrada.")

        val segments = BridgeSecurityPolicy.normalizeRelativePath(rawPath)
        if (segments.isNullOrEmpty()) {
            return SafOperationResult.Error(
                403,
                "Escrita recusada: caminho inválido ou protegido por política de credenciais."
            )
        }

        val treeUri = Uri.parse(folder.treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentSegments = segments.dropLast(1)
        val fileName = segments.last()

        val parentDocId = resolveOrCreateDir(treeUri, rootDocId, parentSegments)
            ?: return SafOperationResult.Error(500, "Não foi possível criar/localizar diretório pai.")

        val existingFileDocId = findChildDocId(treeUri, parentDocId, fileName)
        val targetUri: Uri = if (existingFileDocId != null) {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, existingFileDocId)
        } else {
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            DocumentsContract.createDocument(
                resolver,
                parentUri,
                mimeType.ifBlank { "text/plain" },
                fileName
            ) ?: return SafOperationResult.Error(500, "Falha ao criar arquivo \"$fileName\".")
        }

        try {
            val bytes = content.toByteArray(Charsets.UTF_8)
            resolver.openOutputStream(targetUri, "wt")?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return SafOperationResult.Error(500, "Falha ao abrir fluxo de escrita SAF.")

            return SafOperationResult.Success(
                JSONObject().apply {
                    put("written", true)
                    put("folder", folder.alias)
                    put("path", segments.joinToString("/"))
                    put("sizeBytes", bytes.size)
                }
            )
        } catch (e: Exception) {
            return SafOperationResult.Error(500, "Erro ao gravar arquivo: ${e.message}")
        }
    }

    suspend fun deleteDocument(folderAlias: String, rawPath: String): SafOperationResult<JSONObject> {
        val folder = repository.getFolderByAlias(folderAlias)
            ?: return SafOperationResult.Error(404, "Pasta autorizada \"$folderAlias\" não encontrada.")

        val segments = BridgeSecurityPolicy.normalizeRelativePath(rawPath)
        if (segments.isNullOrEmpty()) {
            return SafOperationResult.Error(
                403,
                "Exclusão recusada: caminho inválido ou protegido por política de credenciais."
            )
        }

        val treeUri = Uri.parse(folder.treeUri)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val docId = resolveDocId(treeUri, rootDocId, segments)
            ?: return SafOperationResult.Error(404, "Arquivo não encontrado para exclusão.")

        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val deleted = try {
            DocumentsContract.deleteDocument(resolver, docUri)
        } catch (e: Exception) {
            return SafOperationResult.Error(500, "Erro ao apagar arquivo: ${e.message}")
        }

        return if (deleted) {
            SafOperationResult.Success(
                JSONObject().apply {
                    put("deleted", true)
                    put("folder", folder.alias)
                    put("path", segments.joinToString("/"))
                }
            )
        } else {
            SafOperationResult.Error(500, "O provedor SAF não permitiu apagar este arquivo.")
        }
    }

    private fun resolveDocumentDisplayName(treeUri: Uri, docId: String): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return try {
            resolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveDocId(treeUri: Uri, startDocId: String, segments: List<String>): String? {
        var current = startDocId
        for (segment in segments) {
            current = findChildDocId(treeUri, current, segment) ?: return null
        }
        return current
    }

    private fun resolveOrCreateDir(treeUri: Uri, startDocId: String, segments: List<String>): String? {
        var current = startDocId
        for (segment in segments) {
            val existing = findChildDocId(treeUri, current, segment)
            current = if (existing != null) {
                existing
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, current)
                val created = DocumentsContract.createDocument(
                    resolver,
                    parentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    segment
                ) ?: return null
                DocumentsContract.getDocumentId(created)
            }
        }
        return current
    }

    private fun findChildDocId(treeUri: Uri, parentDocId: String, targetName: String): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        return resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                if (name == targetName && idIdx >= 0) {
                    return@use cursor.getString(idIdx)
                }
            }
            null
        }
    }
}
