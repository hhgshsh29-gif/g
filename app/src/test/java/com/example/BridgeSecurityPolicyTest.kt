package com.example

import com.example.bridge.docs.AgentsDocGenerator
import com.example.bridge.security.BridgeSecurityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeSecurityPolicyTest {

    @Test
    fun tokenGenerationAndVerification() {
        val t1 = BridgeSecurityPolicy.generateToken()
        val t2 = BridgeSecurityPolicy.generateToken()
        assertEquals(64, t1.length)
        assertNotEquals(t1, t2)
        assertTrue(BridgeSecurityPolicy.verifyToken(t1, t1))
        assertFalse(BridgeSecurityPolicy.verifyToken(t2, t1))
        assertFalse(BridgeSecurityPolicy.verifyToken(null, t1))
        assertFalse(BridgeSecurityPolicy.verifyToken("", t1))
    }

    @Test
    fun blocksCredentialFoldersAndTraversal() {
        val blockedPaths = listOf(
            ".ssh/id_rsa",
            ".aws/credentials",
            "projeto/.env",
            "projeto/.env.production",
            "credenciais/chaves.txt",
            "senhas/banco.txt",
            "secrets/api.json",
            "backup/app.jks",
            "certs/server.pem",
            "../fora.txt",
            "sub/../../etc/passwd"
        )
        for (path in blockedPaths) {
            assertTrue("Expected blocked path: $path", BridgeSecurityPolicy.isBlockedCredentialPath(path))
            assertNull("Expected null normalized path: $path", BridgeSecurityPolicy.normalizeRelativePath(path))
        }

        val allowed = BridgeSecurityPolicy.normalizeRelativePath("docs/notas/resumo.md")
        assertNotNull(allowed)
        assertEquals(listOf("docs", "notas", "resumo.md"), allowed)
    }

    @Test
    fun detectsPasswordsAndScrubsBridgeToken() {
        val token = BridgeSecurityPolicy.generateToken()
        assertTrue(
            BridgeSecurityPolicy.isSensitiveUiNode(
                isPassword = true,
                viewIdResourceName = null,
                hintText = null,
                contentDescription = null,
                className = "android.widget.EditText"
            )
        )
        assertTrue(
            BridgeSecurityPolicy.isSensitiveUiNode(
                isPassword = false,
                viewIdResourceName = "com.app:id/input_senha",
                hintText = null,
                contentDescription = null,
                className = "android.widget.EditText"
            )
        )
        assertFalse(
            BridgeSecurityPolicy.isSensitiveUiNode(
                isPassword = false,
                viewIdResourceName = "com.app:id/search_box",
                hintText = "Pesquisar",
                contentDescription = "Busca",
                className = "android.widget.EditText"
            )
        )
        assertEquals(
            BridgeSecurityPolicy.REDACTED_TOKEN,
            BridgeSecurityPolicy.scrubBridgeToken("Authorization: Bearer $token", token)
        )
        assertTrue(BridgeSecurityPolicy.looksLikeSecretContent("token=$token", token))
    }

    @Test
    fun validatesExternalUrlsStrictly() {
        assertTrue(BridgeSecurityPolicy.isAllowedExternalUrl("https://developer.android.com/docs"))
        assertTrue(BridgeSecurityPolicy.isAllowedExternalUrl("http://example.com"))
        assertFalse(BridgeSecurityPolicy.isAllowedExternalUrl("file:///etc/passwd"))
        assertFalse(BridgeSecurityPolicy.isAllowedExternalUrl("javascript:alert(1)"))
        assertFalse(BridgeSecurityPolicy.isAllowedExternalUrl("content://com.android.providers/1"))
        assertFalse(BridgeSecurityPolicy.isAllowedExternalUrl("intent://scan/#Intent;end"))
    }

    @Test
    fun agentsDocIncludesCurlAndEndpointsWithoutHardcodedToken() {
        val doc = AgentsDocGenerator.generate(emptyList())
        assertTrue(doc.contains("127.0.0.1:3090"))
        assertTrue(doc.contains("/app/help"))
        assertTrue(doc.contains("/screen/tree"))
        assertTrue(doc.contains("/screen/screenshot"))
        assertTrue(doc.contains("/device/dialog"))
        assertTrue(doc.contains("/files/write"))
        assertTrue(doc.contains("/hardware/torch"))
        assertTrue(doc.contains("curl"))
        assertTrue(doc.contains("\$BRIDGE_TOKEN"))
    }
}
