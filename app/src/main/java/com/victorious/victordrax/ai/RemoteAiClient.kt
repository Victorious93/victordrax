package com.victorious.victordrax.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Optional OpenAI-compatible chat client. Called only when the operator enables a local endpoint
 * and asks for a draft. Failures fall back to the offline assistant. The API key is sent only as
 * an Authorization header and is never logged.
 */
class RemoteAiClient(
    private val engine: ChatEngine = OkHttpChatEngine(),
) {
    fun interface ChatEngine {
        fun complete(url: String, apiKey: String, body: String): ChatResult
    }

    data class ChatResult(val ok: Boolean, val text: String)

    fun complete(config: AiEndpointConfig, userPrompt: String): ChatResult {
        val err = config.validationError()
        if (!config.enabled || err != null) return ChatResult(false, err ?: "Local AI endpoint is off.")
        val body = json.encodeToString(
            ChatRequest.serializer(),
            ChatRequest(
                model = config.model.trim(),
                messages = listOf(
                    ChatMessage("system", AiSafety.SYSTEM_PROMPT),
                    ChatMessage("user", userPrompt.take(6_000)),
                ),
            ),
        )
        val result = runCatching { engine.complete(config.endpointUrl.trim(), config.apiKey, body) }
            .getOrElse { ChatResult(false, "Local AI endpoint is unreachable.") }
        if (!result.ok) return ChatResult(false, result.text.ifBlank { "Local AI endpoint is unreachable." })
        val content = parseContent(result.text) ?: return ChatResult(false, "Local AI endpoint returned an unexpected reply.")
        return ChatResult(true, AiSafety.sanitize(content))
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        fun parseContent(raw: String): String? = runCatching {
            json.decodeFromString(ChatResponse.serializer(), raw).choices.firstOrNull()?.message?.content
        }.getOrNull()
    }
}

@Serializable
private data class ChatRequest(val model: String, val messages: List<ChatMessage>)

@Serializable
private data class ChatMessage(val role: String, val content: String)

@Serializable
private data class ChatResponse(val choices: List<ChatChoice> = emptyList())

@Serializable
private data class ChatChoice(val message: ChatMessage? = null)

class OkHttpChatEngine : RemoteAiClient.ChatEngine {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    private val media = "application/json; charset=utf-8".toMediaType()

    override fun complete(url: String, apiKey: String, body: String): RemoteAiClient.ChatResult {
        val builder = Request.Builder().url(url).post(body.toRequestBody(media))
        if (apiKey.isNotBlank()) builder.header("Authorization", "Bearer $apiKey")
        client.newCall(builder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            return if (resp.isSuccessful) RemoteAiClient.ChatResult(true, text)
            else RemoteAiClient.ChatResult(false, "Local AI endpoint returned HTTP ${resp.code}.")
        }
    }
}
