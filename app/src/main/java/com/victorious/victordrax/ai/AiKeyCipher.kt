package com.victorious.victordrax.ai

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM for the optional AI API key at rest. Same pattern as the BeEF password cipher:
 * a stored value is empty or `enc:v1:` plus base64(iv || ciphertext). The key never sits beside
 * the ciphertext.
 */
object AiKeyCipher {
    const val PREFIX = "enc:v1:"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val KEY_BITS = 256

    fun isSealed(stored: String): Boolean = stored.startsWith(PREFIX)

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
        if (!isSealed(stored)) throw GeneralSecurityException("Stored AI API key is not encrypted.")
        val blob = try {
            Base64.getDecoder().decode(stored.removePrefix(PREFIX))
        } catch (e: IllegalArgumentException) {
            throw GeneralSecurityException("Stored AI API key is not encrypted.")
        }
        if (blob.size <= IV_LEN) throw GeneralSecurityException("Stored AI API key is not encrypted.")
        val iv = blob.copyOfRange(0, IV_LEN)
        val ct = blob.copyOfRange(IV_LEN, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return try {
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw GeneralSecurityException("Stored AI API key could not be decrypted.")
        }
    }

    fun forStorage(key: SecretKey, apiKey: String): String = if (apiKey.isEmpty()) "" else seal(key, apiKey)
}
