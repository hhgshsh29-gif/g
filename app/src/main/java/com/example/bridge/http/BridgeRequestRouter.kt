package com.example.bridge.http

import android.content.Context
import com.example.bridge.accessibility.BridgeAccessibilityService
import com.example.bridge.accessibility.BridgeScreenshotResult
import com.example.bridge.device.DeviceHardwareController
import com.example.bridge.device.DeviceResult
import com.example.bridge.files.SafFileManager
import com.example.bridge.files.SafOperationResult
import com.example.bridge.security.BridgeSecurityPolicy
import com.example.bridge.service.BridgeNotifications
import com.example.bridge.service.FileConfirmationOutcome
import com.example.bridge.service.PendingPromptManager
import com.example.data.ActionCategory
import com.example.data.ActionStatus
import com.example.data.BridgeRepository
import org.json.JSONArray
import org.json.JSONObject

class BridgeRequestRouter(
    private val context: Context,
    private val repository: BridgeRepository,
    private val safFileManager: SafFileManager,
    private val hardware: DeviceHardwareController,
    private val promptManager: PendingPromptManager,
    private val activeTokenProvider: () -> String?,
    private val isTokenRevealedProvider: () -> Boolean,
    private val onMutatingActionRecorded: () -> Unit
) {

    suspend fun handle(request: HttpRequest): HttpResponse {
        val expectedToken = activeTokenProvider()
        val providedToken = request.bearerOrHeaderToken()

        if (!BridgeSecurityPolicy.verifyToken(providedToken, expectedToken)) {
            repository.recordAction(
                method = request.method,
                endpoint = request.path,
                category = ActionCategory.SECURITY,
                summary = "Chamada sem token válido recusada",
                status = ActionStatus.BLOCKED,
                details = "Cabeçalho Authorization: Bearer <token> ausente ou incorreto."
            )
            onMutatingActionRecorded()
            return HttpResponse.error(
                401,
                "Acesso não autorizado: envie o token aleatório em Authorization: Bearer <token>."
            )
        }

        val cleanPath = request.path.trimEnd('/').ifEmpty { "/" }
        return when {
            request.method == "GET" && cleanPath == "/app/help" -> handleHelp()
            request.method == "GET" && cleanPath == "/app/status" -> handleStatus()

            // AccessibilityService endpoints
            request.method == "GET" && cleanPath == "/screen/tree" -> handleScreenTree()
            request.method == "POST" && cleanPath == "/screen/tap" -> handleScreenTap(request)
            request.method == "POST" && cleanPath == "/screen/type" -> handleScreenType(request)
            request.method == "POST" && cleanPath == "/screen/swipe" -> handleScreenSwipe(request)
            request.method == "POST" && cleanPath == "/screen/back" -> handleScreenBack()
            request.method == "POST" && cleanPath == "/screen/home" -> handleScreenHome()
            request.method == "GET" && cleanPath == "/screen/screenshot" -> handleScreenScreenshot()

            // Device interaction endpoints
            request.method == "POST" && cleanPath == "/device/notify" -> handleNotify(request)
            request.method == "POST" && cleanPath == "/device/toast" -> handleToast(request)
            request.method == "POST" && cleanPath == "/device/vibrate" -> handleVibrate(request)
            request.method == "POST" && cleanPath == "/device/dialog" -> handleThreeOptionDialog(request)
            request.method == "POST" && cleanPath == "/device/share" -> handleShare(request)
            request.method == "POST" && cleanPath == "/device/open-link" -> handleOpenLink(request)
            request.method == "GET" && cleanPath == "/device/clipboard" -> handleClipboardRead()
            request.method == "POST" && cleanPath == "/device/clipboard" -> handleClipboardWrite(request)

            // SAF files endpoints
            request.method == "GET" && cleanPath == "/files/folders" -> handleFilesFolders()
            request.method == "GET" && cleanPath == "/files/list" -> handleFilesList(request)
            request.method == "GET" && cleanPath == "/files/read" -> handleFilesRead(request)
            request.method == "POST" && cleanPath == "/files/write" -> handleFilesWrite(request)
            (request.method == "DELETE" || request.method == "POST") && cleanPath == "/files/delete" ->
                handleFilesDelete(request)

            // Hardware endpoints (each with its own permission)
            request.method == "GET" && cleanPath == "/hardware/sensors" -> handleSensors()
            request.method == "GET" && cleanPath == "/hardware/location" -> handleLocation()
            request.method == "POST" && cleanPath == "/hardware/torch" -> handleTorch(request)

            else -> HttpResponse.error(
                404,
                "Endpoint não encontrado: ${request.method} $cleanPath. Consulte GET /app/help."
            )
        }
    }

    private suspend fun handleHelp(): HttpResponse {
        val hw = repository.getCurrentHardwarePermissions()
        val folders = repository.getFolders()
        val endpoints = JSONArray()

        fun addEndpoint(method: String, path: String, description: String, bodyOrQuery: String, requiresConfirmation: Boolean = false) {
            endpoints.put(
                JSONObject().apply {
                    put("method", method)
                    put("path", path)
                    put("description", description)
                    put("params", bodyOrQuery)
                    put("requiresUserConfirmation", requiresConfirmation)
                }
            )
        }

        addEndpoint("GET", "/app/help", "Lista todos os endpoints, parâmetros e regras de segurança.", "nenhum")
        addEndpoint("GET", "/app/status", "Retorna o status dos módulos, permissões e pastas SAF.", "nenhum")

        addEndpoint("GET", "/screen/tree", "Lê a árvore estruturada da tela com coordenadas (oculta senhas e token).", "nenhum")
        addEndpoint("POST", "/screen/tap", "Toca por texto visível ou por coordenadas.", "{\"text\":\"Enviar\",\"exact\":false,\"index\":0} ou {\"x\":540,\"y\":1200}")
        addEndpoint("POST", "/screen/type", "Digita texto no campo em foco ou localizado por targetText.", "{\"text\":\"olá\",\"targetText\":\"Pesquisar\"}")
        addEndpoint("POST", "/screen/swipe", "Desliza entre duas coordenadas.", "{\"x1\":540,\"y1\":1600,\"x2\":540,\"y2\":400,\"durationMs\":300}")
        addEndpoint("POST", "/screen/back", "Aciona a tecla Voltar do sistema.", "nenhum")
        addEndpoint("POST", "/screen/home", "Aciona a tecla Início do sistema.", "nenhum")
        addEndpoint("GET", "/screen/screenshot", "Captura a tela atual em PNG binário (Android 11+).", "nenhum")

        addEndpoint("POST", "/device/notify", "Publica uma notificação local.", "{\"title\":\"Aviso\",\"message\":\"Texto\"}")
        addEndpoint("POST", "/device/toast", "Exibe um toast na tela.", "{\"message\":\"Texto\",\"long\":false}")
        addEndpoint("POST", "/device/vibrate", "Aciona vibração (máx. 2000ms).", "{\"durationMs\":250,\"amplitude\":180}")
        addEndpoint("POST", "/device/dialog", "Abre diálogo de 3 opções e aguarda escolha do usuário.", "{\"title\":\"Escolher\",\"message\":\"...\",\"options\":[\"A\",\"B\",\"C\"]}", true)
        addEndpoint("POST", "/device/share", "Abre a folha de compartilhamento do Android.", "{\"subject\":\"Título\",\"text\":\"Conteúdo\"}")
        addEndpoint("POST", "/device/open-link", "Abre link externo http:// ou https://.", "{\"url\":\"https://example.com\"}")
        addEndpoint("GET", "/device/clipboard", "Lê texto da área de transferência (recusa senhas e token).", "nenhum")
        addEndpoint("POST", "/device/clipboard", "Grava texto na área de transferência.", "{\"label\":\"OpenCode\",\"text\":\"valor\"}")

        addEndpoint("GET", "/files/folders", "Lista pastas autorizadas via Storage Access Framework.", "nenhum")
        addEndpoint("GET", "/files/list", "Lista arquivos e subpastas dentro de uma pasta autorizada.", "?folder=<alias>&path=<subpasta>")
        addEndpoint("GET", "/files/read", "Lê arquivo texto UTF-8 (máx. 1 MB; bloqueia pastas de credenciais).", "?folder=<alias>&path=<arquivo>")
        addEndpoint("POST", "/files/write", "Escreve arquivo em pasta autorizada após confirmação explícita.", "{\"folder\":\"<alias>\",\"path\":\"nota.txt\",\"content\":\"...\",\"mimeType\":\"text/plain\"}", true)
        addEndpoint("DELETE", "/files/delete", "Apaga arquivo em pasta autorizada após confirmação explícita.", "{\"folder\":\"<alias>\",\"path\":\"nota.txt\"}", true)

        addEndpoint("GET", "/hardware/sensors", "Lê snapshot dos sensores do aparelho (permissão própria).", "nenhum")
        addEndpoint("GET", "/hardware/location", "Lê localização atual/última conhecida (permissão própria + Android).", "nenhum")
        addEndpoint("POST", "/hardware/torch", "Liga/desliga a lanterna (permissão própria + Câmera).", "{\"enabled\":true}")

        return HttpResponse.json(
            200,
            JSONObject().apply {
                put("ok", true)
                put("bridge", "Ponte Local")
                put("bind", "${LocalHttpServer.HOST}:${LocalHttpServer.DEFAULT_PORT}")
                put("auth", "Obrigatória em toda chamada via Authorization: Bearer <token> ou X-Bridge-Token")
                put("securityPolicies", JSONArray().apply {
                    put("Recusa leitura de campos de senha, conteúdo sensível e token da ponte.")
                    put("Recusa pastas e arquivos de credenciais (.ssh, .aws, .gnupg, .env, senhas, keystore, etc.).")
                    put("Escrever e apagar arquivos exigem confirmação interativa do usuário.")
                    put("Toda ação que altera o aparelho é registrada no histórico local.")
                })
                put("modules", JSONObject().apply {
                    put("accessibilityConnected", BridgeAccessibilityService.instance.value != null)
                    put("authorizedFolderCount", folders.size)
                    put("sensorsAuthorized", hw.allowSensors)
                    put("locationAuthorized", hw.allowLocation && hardware.hasLocationRuntimePermission())
                    put("torchAuthorized", hw.allowTorch && hardware.hasCameraRuntimePermission())
                })
                put("endpoints", endpoints)
            }
        )
    }

    private suspend fun handleStatus(): HttpResponse {
        val hw = repository.getCurrentHardwarePermissions()
        val folders = repository.getFolders()
        val folderArray = JSONArray()
        folders.forEach { folderArray.put(it.alias) }
        return HttpResponse.json(
            200,
            JSONObject().apply {
                put("ok", true)
                put("host", LocalHttpServer.HOST)
                put("port", LocalHttpServer.DEFAULT_PORT)
                put("accessibilityConnected", BridgeAccessibilityService.instance.value != null)
                put("notificationsPermission", hardware.hasNotificationRuntimePermission())
                put("sensorsAuthorized", hw.allowSensors)
                put("locationModuleEnabled", hw.allowLocation)
                put("locationOsPermission", hardware.hasLocationRuntimePermission())
                put("torchModuleEnabled", hw.allowTorch)
                put("torchOsPermission", hardware.hasCameraRuntimePermission())
                put("torchOn", hardware.isTorchOn.value)
                put("authorizedFolders", folderArray)
            }
        )
    }

    private fun handleScreenTree(): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade do Ponte Local não está ativo.")
        val tree = service.readScreenTree(
            activeToken = activeTokenProvider(),
            isTokenRevealedInApp = isTokenRevealedProvider()
        )
        tree.put("ok", true)
        return HttpResponse.json(200, tree)
    }

    private suspend fun handleScreenTap(request: HttpRequest): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        val json = parseJsonBody(request.body)
            ?: return HttpResponse.error(400, "JSON inválido.")

        val textQuery = json.optString("text", "")
        val result = if (textQuery.isNotBlank()) {
            val exact = json.optBoolean("exact", false)
            val index = json.optInt("index", 0)
            service.tapByText(textQuery, exact, index, activeTokenProvider())
        } else if (json.has("x") && json.has("y")) {
            val x = json.optDouble("x", -1.0).toFloat()
            val y = json.optDouble("y", -1.0).toFloat()
            service.tapCoordinate(x, y)
        } else {
            return HttpResponse.error(400, "Informe 'text' ou coordenadas 'x' e 'y'.")
        }

        recordMutating(
            method = "POST",
            endpoint = "/screen/tap",
            category = ActionCategory.SCREEN,
            summary = if (textQuery.isNotBlank()) "Toque por texto: \"$textQuery\"" else "Toque em (${result.x}, ${result.y})",
            status = if (result.success) ActionStatus.EXECUTED else ActionStatus.ERROR,
            details = result.message
        )

        return if (result.success) {
            HttpResponse.json(
                200,
                JSONObject().apply {
                    put("ok", true)
                    put("message", result.message)
                    result.x?.let { put("x", it) }
                    result.y?.let { put("y", it) }
                    result.matchedText?.let { put("matchedText", it) }
                }
            )
        } else {
            HttpResponse.error(400, result.message)
        }
    }

    private suspend fun handleScreenType(request: HttpRequest): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        val json = parseJsonBody(request.body)
            ?: return HttpResponse.error(400, "JSON inválido.")
        if (!json.has("text")) {
            return HttpResponse.error(400, "Campo 'text' é obrigatório.")
        }
        val text = json.optString("text", "")
        val targetText = json.optString("targetText", "").ifBlank { null }

        val result = service.typeText(text, targetText, activeTokenProvider())
        val loggedValue = if (result.targetIsPassword || BridgeSecurityPolicy.looksLikeSecretContent(text, activeTokenProvider())) {
            "[conteúdo oculto]"
        } else {
            "\"${text.take(40)}\""
        }

        recordMutating(
            method = "POST",
            endpoint = "/screen/type",
            category = ActionCategory.SCREEN,
            summary = "Digitação na tela: $loggedValue",
            status = if (result.success) ActionStatus.EXECUTED else ActionStatus.ERROR,
            details = result.message
        )

        return if (result.success) {
            HttpResponse.json(200, JSONObject().apply {
                put("ok", true)
                put("message", result.message)
            })
        } else {
            HttpResponse.error(400, result.message)
        }
    }

    private suspend fun handleScreenSwipe(request: HttpRequest): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        val json = parseJsonBody(request.body)
            ?: return HttpResponse.error(400, "JSON inválido.")
        if (!json.has("x1") || !json.has("y1") || !json.has("x2") || !json.has("y2")) {
            return HttpResponse.error(400, "Campos 'x1', 'y1', 'x2' e 'y2' são obrigatórios.")
        }
        val x1 = json.optDouble("x1").toFloat()
        val y1 = json.optDouble("y1").toFloat()
        val x2 = json.optDouble("x2").toFloat()
        val y2 = json.optDouble("y2").toFloat()
        val durationMs = json.optLong("durationMs", 300L)

        val ok = service.swipe(x1, y1, x2, y2, durationMs)
        recordMutating(
            method = "POST",
            endpoint = "/screen/swipe",
            category = ActionCategory.SCREEN,
            summary = "Deslizar (${x1.toInt()},${y1.toInt()}) -> (${x2.toInt()},${y2.toInt()})",
            status = if (ok) ActionStatus.EXECUTED else ActionStatus.ERROR,
            details = "Duração: ${durationMs.coerceIn(50L, 3000L)} ms"
        )
        return if (ok) {
            HttpResponse.json(200, JSONObject().apply { put("ok", true) })
        } else {
            HttpResponse.error(500, "Falha ao executar gesto de deslizar.")
        }
    }

    private suspend fun handleScreenBack(): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        val ok = service.pressBack()
        recordMutating(
            method = "POST",
            endpoint = "/screen/back",
            category = ActionCategory.SCREEN,
            summary = "Tecla Voltar acionada",
            status = if (ok) ActionStatus.EXECUTED else ActionStatus.ERROR
        )
        return if (ok) HttpResponse.json(200, JSONObject().apply { put("ok", true) })
        else HttpResponse.error(500, "Não foi possível acionar Voltar.")
    }

    private suspend fun handleScreenHome(): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        val ok = service.pressHome()
        recordMutating(
            method = "POST",
            endpoint = "/screen/home",
            category = ActionCategory.SCREEN,
            summary = "Tecla Início acionada",
            status = if (ok) ActionStatus.EXECUTED else ActionStatus.ERROR
        )
        return if (ok) HttpResponse.json(200, JSONObject().apply { put("ok", true) })
        else HttpResponse.error(500, "Não foi possível acionar Início.")
    }

    private suspend fun handleScreenScreenshot(): HttpResponse {
        val service = BridgeAccessibilityService.instance.value
            ?: return HttpResponse.error(503, "Serviço de Acessibilidade não está ativo.")
        return when (val result = service.captureScreenshotPng(isTokenRevealedProvider())) {
            is BridgeScreenshotResult.Success -> HttpResponse.png(result.pngBytes)
            is BridgeScreenshotResult.Forbidden -> {
                recordMutating(
                    method = "GET",
                    endpoint = "/screen/screenshot",
                    category = ActionCategory.SECURITY,
                    summary = "Captura de tela recusada por proteção",
                    status = ActionStatus.BLOCKED,
                    details = result.reason
                )
                HttpResponse.error(403, result.reason)
            }
            is BridgeScreenshotResult.Error -> HttpResponse.error(result.code, result.reason)
        }
    }

    private suspend fun handleNotify(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val title = json.optString("title", "Ponte Local").ifBlank { "Ponte Local" }
        val message = json.optString("message", "")
        if (message.isBlank()) return HttpResponse.error(400, "Campo 'message' é obrigatório.")

        return when (val res = hardware.postNotification(title, message)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/notify", ActionCategory.DEVICE, "Notificação: $title", ActionStatus.EXECUTED, message.take(120))
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                recordMutating("POST", "/device/notify", ActionCategory.DEVICE, "Notificação falhou", ActionStatus.ERROR, res.message)
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleToast(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val message = json.optString("message", "")
        if (message.isBlank()) return HttpResponse.error(400, "Campo 'message' é obrigatório.")
        val long = json.optBoolean("long", false)

        return when (val res = hardware.showToast(message, long)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/toast", ActionCategory.DEVICE, "Toast exibido", ActionStatus.EXECUTED, message.take(120))
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> HttpResponse.error(res.httpCode, res.message)
        }
    }

    private suspend fun handleVibrate(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: JSONObject()
        val durationMs = json.optLong("durationMs", 200L)
        val amplitude = json.optInt("amplitude", 180)
        return when (val res = hardware.vibrate(durationMs, amplitude)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/vibrate", ActionCategory.DEVICE, "Vibração (${durationMs.coerceIn(10L, 2000L)} ms)", ActionStatus.EXECUTED)
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> HttpResponse.error(res.httpCode, res.message)
        }
    }

    private suspend fun handleThreeOptionDialog(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val title = json.optString("title", "Escolha uma opção").ifBlank { "Escolha uma opção" }
        val message = json.optString("message", "")
        val optionsJson = json.optJSONArray("options")
        val options = mutableListOf<String>()
        if (optionsJson != null) {
            for (i in 0 until optionsJson.length()) {
                val item = optionsJson.optString(i, "").trim()
                if (item.isNotEmpty()) options.add(item)
            }
        }
        if (options.size != 3) {
            return HttpResponse.error(400, "O diálogo exige exatamente 3 opções em 'options': [\"A\", \"B\", \"C\"].")
        }

        val result = promptManager.requestThreeOptionDialog(
            title = title,
            message = message,
            options = options,
            onShowNotification = { BridgeNotifications.showThreeOptionNotification(context, it) },
            onClearNotification = { BridgeNotifications.clearPromptNotification(context) }
        )

        recordMutating(
            method = "POST",
            endpoint = "/device/dialog",
            category = ActionCategory.DEVICE,
            summary = "Diálogo 3 opções: $title",
            status = if (result.cancelled) ActionStatus.DENIED else ActionStatus.CONFIRMED,
            details = result.selectedOption?.let { "Escolhido: $it" }
                ?: if (result.timedOut) "Tempo esgotado" else "Cancelado pelo usuário"
        )

        return HttpResponse.json(
            if (result.timedOut) 408 else 200,
            JSONObject().apply {
                put("ok", !result.timedOut)
                put("cancelled", result.cancelled)
                put("timedOut", result.timedOut)
                result.selectedIndex?.let { put("selectedIndex", it) }
                result.selectedOption?.let { put("selectedOption", it) }
            }
        )
    }

    private suspend fun handleShare(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val text = json.optString("text", "")
        val subject = json.optString("subject", "").ifBlank { null }
        return when (val res = hardware.shareText(text, subject)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/share", ActionCategory.DEVICE, "Compartilhamento aberto", ActionStatus.EXECUTED, text.take(100))
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> HttpResponse.error(res.httpCode, res.message)
        }
    }

    private suspend fun handleOpenLink(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val url = json.optString("url", "")
        return when (val res = hardware.openExternalLink(url)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/open-link", ActionCategory.DEVICE, "Link aberto: ${url.take(64)}", ActionStatus.EXECUTED)
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                val status = if (res.httpCode == 403) ActionStatus.BLOCKED else ActionStatus.ERROR
                recordMutating("POST", "/device/open-link", ActionCategory.SECURITY, "Abertura de link recusada", status, res.message)
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleClipboardRead(): HttpResponse {
        return when (val res = hardware.readClipboard(activeTokenProvider())) {
            is DeviceResult.Success -> {
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                if (res.httpCode == 403) {
                    recordMutating("GET", "/device/clipboard", ActionCategory.SECURITY, "Leitura sensível da área de transferência recusada", ActionStatus.BLOCKED, res.message)
                }
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleClipboardWrite(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        if (!json.has("text")) return HttpResponse.error(400, "Campo 'text' é obrigatório.")
        val text = json.optString("text", "")
        val label = json.optString("label", "Ponte Local")
        return when (val res = hardware.writeClipboard(text, label)) {
            is DeviceResult.Success -> {
                recordMutating("POST", "/device/clipboard", ActionCategory.DEVICE, "Área de transferência atualizada (${text.length} chars)", ActionStatus.EXECUTED)
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> HttpResponse.error(res.httpCode, res.message)
        }
    }

    private suspend fun handleFilesFolders(): HttpResponse {
        val folders = repository.getFolders()
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("alias", f.alias)
                    put("displayName", f.displayName)
                    put("addedAt", f.addedAt)
                }
            )
        }
        return HttpResponse.json(
            200,
            JSONObject().apply {
                put("ok", true)
                put("folders", arr)
            }
        )
    }

    private suspend fun handleFilesList(request: HttpRequest): HttpResponse {
        val folder = request.queryParams["folder"].orEmpty()
        val path = request.queryParams["path"]
        if (folder.isBlank()) return HttpResponse.error(400, "Parâmetro 'folder' é obrigatório.")
        return when (val res = safFileManager.listDirectory(folder, path)) {
            is SafOperationResult.Success -> {
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is SafOperationResult.Error -> {
                if (res.httpCode == 403) {
                    recordMutating("GET", "/files/list", ActionCategory.SECURITY, "Acesso recusado a caminho protegido", ActionStatus.BLOCKED, "$folder/${path.orEmpty()}")
                }
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleFilesRead(request: HttpRequest): HttpResponse {
        val folder = request.queryParams["folder"].orEmpty()
        val path = request.queryParams["path"].orEmpty()
        if (folder.isBlank() || path.isBlank()) {
            return HttpResponse.error(400, "Parâmetros 'folder' e 'path' são obrigatórios.")
        }
        return when (val res = safFileManager.readTextFile(folder, path, activeTokenProvider())) {
            is SafOperationResult.Success -> {
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is SafOperationResult.Error -> {
                if (res.httpCode == 403) {
                    recordMutating("GET", "/files/read", ActionCategory.SECURITY, "Leitura bloqueada: $folder/$path", ActionStatus.BLOCKED, res.message)
                }
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleFilesWrite(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        val folder = json.optString("folder", "")
        val path = json.optString("path", "")
        val content = json.optString("content", "")
        val mimeType = json.optString("mimeType", "text/plain")

        if (folder.isBlank() || path.isBlank()) {
            return HttpResponse.error(400, "Campos 'folder' e 'path' são obrigatórios.")
        }
        if (BridgeSecurityPolicy.normalizeRelativePath(path).isNullOrEmpty()) {
            recordMutating("POST", "/files/write", ActionCategory.SECURITY, "Escrita bloqueada em caminho protegido", ActionStatus.BLOCKED, "$folder/$path")
            return HttpResponse.error(403, "Acesso recusado: caminho inválido ou protegido por política de credenciais.")
        }
        if (repository.getFolderByAlias(folder) == null) {
            return HttpResponse.error(404, "Pasta autorizada \"$folder\" não encontrada.")
        }

        val outcome = promptManager.requestFileConfirmation(
            actionType = "WRITE",
            folderAlias = folder,
            path = path,
            preview = "Tamanho: ${content.toByteArray(Charsets.UTF_8).size} bytes\n${content.take(180)}",
            onShowNotification = { BridgeNotifications.showFileConfirmationNotification(context, it) },
            onClearNotification = { BridgeNotifications.clearPromptNotification(context) }
        )

        when (outcome) {
            FileConfirmationOutcome.DENIED -> {
                recordMutating("POST", "/files/write", ActionCategory.FILES, "Escrita recusada pelo usuário: $folder/$path", ActionStatus.DENIED)
                return HttpResponse.error(403, "Escrita recusada pelo usuário.")
            }
            FileConfirmationOutcome.TIMED_OUT -> {
                recordMutating("POST", "/files/write", ActionCategory.FILES, "Confirmação expirada: $folder/$path", ActionStatus.DENIED, "Sem resposta em 60s")
                return HttpResponse.error(408, "Tempo esgotado aguardando confirmação do usuário.")
            }
            FileConfirmationOutcome.APPROVED -> {
                return when (val res = safFileManager.writeTextFile(folder, path, content, mimeType)) {
                    is SafOperationResult.Success -> {
                        recordMutating("POST", "/files/write", ActionCategory.FILES, "Arquivo gravado: $folder/$path", ActionStatus.CONFIRMED, "${content.length} chars")
                        res.value.put("ok", true)
                        HttpResponse.json(200, res.value)
                    }
                    is SafOperationResult.Error -> {
                        recordMutating("POST", "/files/write", ActionCategory.FILES, "Erro ao gravar: $folder/$path", ActionStatus.ERROR, res.message)
                        HttpResponse.error(res.httpCode, res.message)
                    }
                }
            }
        }
    }

    private suspend fun handleFilesDelete(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body)
        val folder = json?.optString("folder", "").orEmpty().ifBlank { request.queryParams["folder"].orEmpty() }
        val path = json?.optString("path", "").orEmpty().ifBlank { request.queryParams["path"].orEmpty() }

        if (folder.isBlank() || path.isBlank()) {
            return HttpResponse.error(400, "Informe 'folder' e 'path' para apagar o arquivo.")
        }
        if (BridgeSecurityPolicy.normalizeRelativePath(path).isNullOrEmpty()) {
            recordMutating("DELETE", "/files/delete", ActionCategory.SECURITY, "Exclusão bloqueada em caminho protegido", ActionStatus.BLOCKED, "$folder/$path")
            return HttpResponse.error(403, "Acesso recusado: caminho inválido ou protegido por política de credenciais.")
        }
        if (repository.getFolderByAlias(folder) == null) {
            return HttpResponse.error(404, "Pasta autorizada \"$folder\" não encontrada.")
        }

        val outcome = promptManager.requestFileConfirmation(
            actionType = "DELETE",
            folderAlias = folder,
            path = path,
            preview = "Esta ação remove permanentemente o arquivo da pasta autorizada.",
            onShowNotification = { BridgeNotifications.showFileConfirmationNotification(context, it) },
            onClearNotification = { BridgeNotifications.clearPromptNotification(context) }
        )

        when (outcome) {
            FileConfirmationOutcome.DENIED -> {
                recordMutating("DELETE", "/files/delete", ActionCategory.FILES, "Exclusão recusada pelo usuário: $folder/$path", ActionStatus.DENIED)
                return HttpResponse.error(403, "Exclusão recusada pelo usuário.")
            }
            FileConfirmationOutcome.TIMED_OUT -> {
                recordMutating("DELETE", "/files/delete", ActionCategory.FILES, "Confirmação expirada: $folder/$path", ActionStatus.DENIED, "Sem resposta em 60s")
                return HttpResponse.error(408, "Tempo esgotado aguardando confirmação do usuário.")
            }
            FileConfirmationOutcome.APPROVED -> {
                return when (val res = safFileManager.deleteDocument(folder, path)) {
                    is SafOperationResult.Success -> {
                        recordMutating("DELETE", "/files/delete", ActionCategory.FILES, "Arquivo apagado: $folder/$path", ActionStatus.CONFIRMED)
                        res.value.put("ok", true)
                        HttpResponse.json(200, res.value)
                    }
                    is SafOperationResult.Error -> {
                        recordMutating("DELETE", "/files/delete", ActionCategory.FILES, "Erro ao apagar: $folder/$path", ActionStatus.ERROR, res.message)
                        HttpResponse.error(res.httpCode, res.message)
                    }
                }
            }
        }
    }

    private suspend fun handleSensors(): HttpResponse {
        val perms = repository.getCurrentHardwarePermissions()
        return when (val res = hardware.readSensorsSnapshot(perms.allowSensors)) {
            is DeviceResult.Success -> {
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                if (res.httpCode == 403) {
                    recordMutating("GET", "/hardware/sensors", ActionCategory.HARDWARE, "Leitura de sensores recusada", ActionStatus.BLOCKED, res.message)
                }
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleLocation(): HttpResponse {
        val perms = repository.getCurrentHardwarePermissions()
        return when (val res = hardware.readLocationSnapshot(perms.allowLocation)) {
            is DeviceResult.Success -> {
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                if (res.httpCode == 403) {
                    recordMutating("GET", "/hardware/location", ActionCategory.HARDWARE, "Leitura de localização recusada", ActionStatus.BLOCKED, res.message)
                }
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private suspend fun handleTorch(request: HttpRequest): HttpResponse {
        val json = parseJsonBody(request.body) ?: return HttpResponse.error(400, "JSON inválido.")
        if (!json.has("enabled")) return HttpResponse.error(400, "Campo booleano 'enabled' é obrigatório.")
        val enabled = json.optBoolean("enabled", false)
        val perms = repository.getCurrentHardwarePermissions()

        return when (val res = hardware.setTorch(enabled, perms.allowTorch)) {
            is DeviceResult.Success -> {
                recordMutating(
                    method = "POST",
                    endpoint = "/hardware/torch",
                    category = ActionCategory.HARDWARE,
                    summary = if (enabled) "Lanterna ligada" else "Lanterna desligada",
                    status = ActionStatus.EXECUTED
                )
                res.value.put("ok", true)
                HttpResponse.json(200, res.value)
            }
            is DeviceResult.Error -> {
                recordMutating(
                    method = "POST",
                    endpoint = "/hardware/torch",
                    category = ActionCategory.HARDWARE,
                    summary = "Alteração da lanterna recusada",
                    status = if (res.httpCode == 403) ActionStatus.BLOCKED else ActionStatus.ERROR,
                    details = res.message
                )
                HttpResponse.error(res.httpCode, res.message)
            }
        }
    }

    private fun parseJsonBody(body: String): JSONObject? {
        if (body.isBlank()) return null
        return try {
            JSONObject(body)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun recordMutating(
        method: String,
        endpoint: String,
        category: String,
        summary: String,
        status: String,
        details: String = ""
    ) {
        repository.recordAction(method, endpoint, category, summary, status, details)
        onMutatingActionRecorded()
    }
}
