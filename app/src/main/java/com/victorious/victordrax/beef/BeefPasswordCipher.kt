package com.victorious.victordrax.beef

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM for the BeEF password at rest. Pure (javax.crypto only) so the round trip is unit
 * tested. The key comes from the Android Keystore ([BeefKeyStore]); it is never written beside the
 * ciphertext. A stored value is either empty or `enc:v1:` plus base64(iv || ciphertext).
 */
object BeefPasswordCipher {
    const val PREFIX = "enc:v1:"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256

    fun isSealed(stored: String): Boolean = stored.startsWith(PREFIX)

    /** A software key for tests. Production uses [BeefKeyStore]. */
    fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(KEY_BITS) }.generateKey()

    fun seal(key: SecretKey, plain: String): String {
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val blob = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, blob, 0, iv.size)
        System.arraycopy(ct, 0, blob, iv.size, ct.size)
        return PREFIX + Base64.getEncoder().encodeToString(blob)
    }

    fun open(key: SecretKey, stored: String): String {
        if (!isSealed(stored)) throw GeneralSecurityException("Stored BeEF password is not encrypted.")
        val blob = try {
            Base64.getDecoder().decode(stored.removePrefix(PREFIX))
        } catch (e: IllegalArgumentException) {
            throw GeneralSecurityException("Stored BeEF password is not encrypted.")
        }
        if (blob.size <= IV_LEN) throw GeneralSecurityException("Stored BeEF password is not encrypted.")
        val iv = blob.copyOfRange(0, IV_LEN)
        val ct = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return try {
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw GeneralSecurityException("Stored BeEF password could not be decrypted.")
        }
    }

    /** Empty stays empty. Anything else is sealed. Callers must not persist [password] itself. */
    fun forStorage(key: SecretKey, password: String): String = if (password.isEmpty()) "" else seal(key, password)

    /**
     * Legacy plaintext (saved before encryption) becomes a sealed value. Already sealed and empty
     * values are left alone (`null`). If sealing fails, the plaintext is dropped (`""`).
     */
    fun migration(stored: String, key: SecretKey): String? = when {
        stored.isEmpty() || isSealed(stored) -> null
        else -> runCatching { seal(key, stored) }.getOrDefault("")
    }
}
