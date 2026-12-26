package com.victorious.victordrax.ai

import com.victorious.victordrax.audit.AuditRedact
import org.junit.Assert.*
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.spec.SecretKeySpec

class AiEndpointConfigTest {
    @Test fun disabledEndpointNeedsNoUrl() {
        assertNull(AiEndpointConfig.validate(false, "", ""))
        assertNull(AiEndpointConfig(enabled = false).validationError())
    }

    @Test fun rejectsBadUrlsAndAllowsLocalHttp() {
        assertNotNull(AiEndpointConfig.validate(true, "", "lab-model"))
        assertNotNull(AiEndpointConfig.validate(true, "ftp://127.0.0.1/v1", "lab-model"))
        assertNotNull(AiEndpointConfig.validate(true, "http://user:pass@127.0.0.1:11434/v1/chat/completions", "lab-model"))
        assertNotNull(AiEndpointConfig.validate(true, "http://example.com/v1/chat/completions", "lab-model"))
        assertNotNull(AiEndpointConfig.validate(true, "https://127.0.0.1:11434/v1/chat/completions", ""))
        assertNull(AiEndpointConfig.validate(true, "http://127.0.0.1:11434/v1/chat/completions", "lab-model"))
        assertNull(AiEndpointConfig.validate(true, "http://192.168.1.20:11434/v1/chat/completions", "lab-model"))
        assertNull(AiEndpointConfig.validate(true, "https://ai.example.test/v1/chat/completions", "lab-model"))
    }

    @Test fun apiKeyRoundTripIsEncryptedAndRedacted() {
        val key = AiKeyCipher.newKey()
        val sealed = AiKeyCipher.seal(key, "lab-secret-key")
        assertTrue(sealed.startsWith(AiKeyCipher.PREFIX))
        assertFalse(sealed.contains("lab-secret-key"))
        assertEquals("lab-secret-key", AiKeyCipher.open(key, sealed))
        val cfg = AiEndpointConfig(true, "http://127.0.0.1:11434/v1/chat/completions", "lab-model", "lab-secret-key")
        assertFalse(cfg.toString().contains("lab-secret-key"))
        assertTrue(cfg.toString().contains("redacted"))
        val other = SecretKeySpec(ByteArray(32) { 3 }, "AES")
        val wrong = runCatching { AiKeyCipher.open(other, sealed) }
        assertTrue(wrong.exceptionOrNull() is GeneralSecurityException)
        assertFalse(wrong.exceptionOrNull()!!.message!!.contains("lab-secret-key"))
    }

    @Test fun auditRedactStripsApiKeys() {
        val redacted = AuditRedact.summary("saved api_key=lab-secret-key for local endpoint")
        assertFalse(redacted.contains("lab-secret-key"))
        assertTrue(redacted.contains("[redacted]"))
    }

    @Test fun unreachableRemoteFallsBackWithoutCallingWhenDisabled() {
        val client = RemoteAiClient { _, _, _ -> error("network should not be used") }
        val result = client.complete(AiEndpointConfig(enabled = false), "explain")
        assertFalse(result.ok)
    }
}
