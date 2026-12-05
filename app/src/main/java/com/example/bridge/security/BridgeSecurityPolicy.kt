package com.example.bridge.security

import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

object BridgeSecurityPolicy {
    private val secureRandom = SecureRandom()

    private val blockedSegmentExact = setOf(
        ".ssh",
        ".gnupg",
        ".gpg",
        ".aws",
        ".kube",
        ".docker",
        ".azure",
        ".gcp",
        ".gcloud",
        ".config",
        ".npmrc",
        ".pypirc",
        ".netrc",
        ".git-credentials",
        ".env",
        ".env.local",
        ".env.production",
        ".env.development",
        "credentials",
        "credenciais",
        "credential",
        "credencial",
        "secrets",
        "secret",
        "segredos",
        "segredo",
        "passwords",
        "password",
        "senhas",
        "senha",
        "keystore",
        "keystores",
        "keychain",
        "keychains",
        "tokens",
        "token",
        "wallet",
        "wallets",
        "carteira",
        "carteiras",
        "keepass",
        "bitwarden",
        "1password",
        "lastpass",
        "auth",
        "oauth",
        "certs",
        "certificates",
        "certificados",
        "private",
        "privado",
        "privkeys",
        "id_rsa",
        "id_dsa",
        "id_ecdsa",
        "id_ed25519",
        "known_hosts",
        "authorized_keys",
        "google-services.json",
        "service-account.json",
        "shadow",
        "passwd"
    )

    private val blockedExtensions = setOf(
        ".pem",
        ".key",
        ".p12",
        ".pfx",
        ".jks",
        ".keystore",
        ".bks",
        ".kdbx",
        ".kdb",
        ".gpg",
        ".asc",
        ".ppk",
        ".ovpn",
        ".crt",
        ".cer",
        ".der"
    )

    private val blockedSubstrings = listOf(
        "credential",
        "credencia",
        "password",
        "senha",
        "secret",
        "segredo",
        "keystore",
        "keychain",
        "service-account",
        "service_account",
        "private_key",
        "private-key",
        "id_rsa",
        "id_ed25519",
        ".env."
    )

    private val sensitiveNodeKeywords = listOf(
        "password",
        "passwd",
        "senha",
        "passcode",
        "pin_code",
        "pincode",
        "otp",
        "totp",
        "2fa",
        "cvv",
        "cvc",
        "secret",
        "segredo",
        "bridge_token",
        "session_token",
        "api_key",
        "apikey",
        "private_key",
        "seed_phrase",
        "mnemonic",
        "recovery_phrase"
    )

    private val secretContentPatterns = listOf(
        Regex("-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----"),
        Regex("\\bgh[pousr]_[A-Za-z0-9]{20,}\\b"),
        Regex("\\bsk-[A-Za-z0-9_-]{20,}\\b"),
        Regex("\\bAIza[0-9A-Za-z\\-_]{30,}\\b"),
        Regex("\\bAKIA[0-9A-Z]{16}\\b"),
        Regex("(?i)(password|senha|secret|api_key|private_key|access_token)\\s*[:=]\\s*\\S{4,}"),
        Regex("(?i)bearer\\s+[A-Za-z0-9._~+/=-]{20,}")
    )

    const val REDACTED_PASSWORD = "[RECUSADO: CAMPO DE SENHA]"
    const val REDACTED_TOKEN = "[RECUSADO: TOKEN DA PONTE]"

    fun generateToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyToken(providedToken: String?, expectedToken: String?): Boolean {
        if (providedToken.isNullOrBlank() || expectedToken.isNullOrBlank()) return false
        val providedBytes = providedToken.trim().toByteArray(Charsets.UTF_8)
        val expectedBytes = expectedToken.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(providedBytes, expectedBytes)
    }

    fun sanitizeAlias(rawName: String): String {
        val normalized = rawName.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
        return if (normalized.isBlank()) "pasta" else normalized.take(32)
    }

    fun isBlockedCredentialPath(rawPath: String?): Boolean {
        if (rawPath.isNullOrBlank()) return false
        if (rawPath.contains('\u0000')) return true

        val normalized = rawPath.replace('\\', '/')
        val segments = normalized.split('/').filter { it.isNotEmpty() }
        for (segment in segments) {
            if (segment == "." || segment == "..") return true
            if (isBlockedSegment(segment)) return true
        }
        return false
    }

    fun isBlockedFolderName(name: String?): Boolean {
        if (name.isNullOrBlank()) return false
        val segments = name.replace('\\', '/').split('/', ':').filter { it.isNotEmpty() }
        return segments.any { isBlockedSegment(it) }
    }

    private fun isBlockedSegment(segment: String): Boolean {
        val lower = segment.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        if (lower in blockedSegmentExact) return true
        if (blockedExtensions.any { lower.endsWith(it) }) return true
        if (blockedSubstrings.any { lower.contains(it) }) return true
        if (lower.startsWith(".env")) return true
        return false
    }

    fun isSensitiveUiNode(
        isPassword: Boolean,
        viewIdResourceName: String?,
        hintText: String?,
        contentDescription: String?,
        className: String?
    ): Boolean {
        if (isPassword) return true
        val combined = listOfNotNull(
            viewIdResourceName,
            hintText,
            contentDescription,
            className
        ).joinToString(" ").lowercase(Locale.ROOT)
        return sensitiveNodeKeywords.any { combined.contains(it) }
    }

    fun containsBridgeToken(text: String?, activeToken: String?): Boolean {
        if (text.isNullOrEmpty() || activeToken.isNullOrBlank()) return false
        return text.contains(activeToken, ignoreCase = true)
    }

    fun looksLikeSecretContent(text: String?, activeToken: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        if (containsBridgeToken(text, activeToken)) return true
        return secretContentPatterns.any { it.containsMatchIn(text) }
    }

    fun scrubBridgeToken(text: String?, activeToken: String?): String? {
        if (text == null) return null
        if (activeToken.isNullOrBlank()) return text
        return if (text.contains(activeToken, ignoreCase = true)) {
            REDACTED_TOKEN
        } else {
            text
        }
    }

    fun isAllowedExternalUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeRelativePath(rawPath: String?): List<String>? {
        if (rawPath.isNullOrBlank()) return emptyList()
        if (rawPath.contains('\u0000')) return null
        val cleaned = rawPath.replace('\\', '/').trim('/')
        if (cleaned.isEmpty()) return emptyList()
        val parts = cleaned.split('/').filter { it.isNotEmpty() }
        if (parts.any { it == "." || it == ".." }) return null
        if (parts.any { isBlockedSegment(it) }) return null
        return parts
    }
}
