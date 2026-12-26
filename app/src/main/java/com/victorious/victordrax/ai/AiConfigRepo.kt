package com.victorious.victordrax.ai

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.crypto.SecretKey

internal val Context.aiDataStore by preferencesDataStore(name = "ai_settings")

/**
 * Persists the optional local AI endpoint. The API key is sealed before it is written.
 * The key is never logged and never copied into audit logs or reports.
 */
class AiConfigRepo(
    private val ctx: Context,
    private val key: () -> SecretKey = { AiKeyStore.key() },
) {
    private object K {
        val enabled = booleanPreferencesKey("enabled")
        val url = stringPreferencesKey("endpoint_url")
        val model = stringPreferencesKey("model")
        val apiKey = stringPreferencesKey("api_key")
    }

    val config: Flow<AiEndpointConfig> = ctx.aiDataStore.data.map { p ->
        AiEndpointConfig(
            enabled = p[K.enabled] ?: false,
            endpointUrl = p[K.url] ?: "",
            model = p[K.model] ?: "",
            apiKey = readKey(p[K.apiKey] ?: ""),
        )
    }

    suspend fun current(): AiEndpointConfig = config.first()

    suspend fun save(c: AiEndpointConfig): Boolean {
        val err = c.validationError()
        if (err != null) return false
        val sealed = if (c.apiKey.isEmpty()) "" else runCatching { AiKeyCipher.forStorage(key(), c.apiKey) }.getOrNull()
        val keyStored = c.apiKey.isEmpty() || sealed != null
        ctx.aiDataStore.edit {
            it[K.enabled] = c.enabled
            it[K.url] = c.endpointUrl.trim()
            it[K.model] = c.model.trim()
            it[K.apiKey] = if (keyStored) sealed ?: "" else ""
        }
        return keyStored
    }

    private fun readKey(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!AiKeyCipher.isSealed(stored)) return ""
        return runCatching { AiKeyCipher.open(key(), stored) }.getOrDefault("")
    }
}
