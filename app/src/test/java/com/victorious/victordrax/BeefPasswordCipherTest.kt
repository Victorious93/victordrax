package com.victorious.victordrax

import com.victorious.victordrax.beef.BeefPasswordCipher
import org.junit.Assert.*
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.spec.SecretKeySpec

class BeefPasswordCipherTest {
    private val key = BeefPasswordCipher.newKey()

    @Test fun roundTripHidesThePassword() {
        val sealed = BeefPasswordCipher.seal(key, "s3cret-beef")
        assertTrue(sealed.startsWith(BeefPasswordCipher.PREFIX))
        assertFalse(sealed.contains("s3cret-beef"))
        assertEquals("s3cret-beef", BeefPasswordCipher.open(key, sealed))
        assertNotEquals(sealed, BeefPasswordCipher.seal(key, "s3cret-beef"))
    }

    @Test fun emptyPasswordIsStoredAsEmpty() {
        assertEquals("", BeefPasswordCipher.forStorage(key, ""))
    }

    @Test fun wrongKeyAndTamperFailWithoutEchoingTheSecret() {
        val sealed = BeefPasswordCipher.seal(key, "s3cret-beef")
        val other = SecretKeySpec(ByteArray(32) { 7 }, "AES")
        val wrong = runCatching { BeefPasswordCipher.open(other, sealed) }
        assertTrue(wrong.exceptionOrNull() is GeneralSecurityException)
        assertFalse(wrong.exceptionOrNull()!!.message!!.contains("s3cret-beef"))
        val tampered = sealed.dropLast(2) + "aa"
        val bad = runCatching { BeefPasswordCipher.open(key, tampered) }
        assertTrue(bad.exceptionOrNull() is GeneralSecurityException)
        assertFalse(bad.exceptionOrNull()!!.message!!.contains("s3cret-beef"))
    }

    @Test fun legacyPlaintextIsRewrittenToCiphertext() {
        val stored = BeefPasswordCipher.migration("s3cret-beef", key)
        assertNotNull(stored)
        assertTrue(stored!!.startsWith(BeefPasswordCipher.PREFIX))
        assertFalse(stored.contains("s3cret-beef"))
        assertEquals("s3cret-beef", BeefPasswordCipher.open(key, stored))
        assertNull(BeefPasswordCipher.migration(stored, key))
        assertNull(BeefPasswordCipher.migration("", key))
    }
}
