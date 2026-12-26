package com.victorious.victordrax.ai

import com.victorious.victordrax.data.Scope
import java.net.URI

/**
 * Optional OpenAI-compatible endpoint. Off by default. No URL or key is hardcoded.
 * HTTP is allowed only for loopback, private, or link-local hosts.
 */
data class AiEndpointConfig(
    val enabled: Boolean = false,
    val endpointUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
) {
    override fun toString(): String =
        "AiEndpointConfig(enabled=$enabled, endpointUrl=$endpointUrl, model=$model, apiKey=(redacted))"

    fun validationError(): String? = AiEndpointConfig.validate(enabled, endpointUrl, model)

    companion object {
        fun validate(enabled: Boolean, endpointUrl: String, model: String): String? {
            if (!enabled) return null
            val url = endpointUrl.trim()
            if (url.isEmpty()) return "Enter the local AI endpoint URL."
            if (url.length > 300) return "Endpoint URL is too long."
            val uri = try {
                URI(url)
            } catch (e: Exception) {
                return "Endpoint URL is not valid."
            }
            val scheme = uri.scheme?.lowercase() ?: return "Endpoint URL needs an http or https scheme."
            if (scheme != "https" && scheme != "http") return "Endpoint URL must use http or https."
            if (!uri.userInfo.isNullOrBlank()) return "Do not put credentials in the endpoint URL."
            val host = uri.host?.trim().orEmpty()
            if (host.isEmpty()) return "Endpoint URL needs a host."
            if (scheme == "http" && !isLocalHttpHost(host)) {
                return "HTTP is allowed only for localhost or a private LAN address. Use HTTPS for other hosts."
            }
            if (model.trim().isEmpty()) return "Enter the model name."
            if (model.trim().length > 80) return "Model name is too long."
            return null
        }

        fun isLocalHttpHost(host: String): Boolean {
            val h = host.trim().lowercase().removePrefix("[").removeSuffix("]")
            if (h == "localhost" || h == "127.0.0.1" || h == "::1") return true
            if (h.endsWith(".local") || h.endsWith(".lan")) return true
            if (Scope.isIpv4(h)) return isPrivateIpv4(h)
            if (Scope.isIpv6(h)) return isPrivateIpv6(h)
            return false
        }

        private fun isPrivateIpv4(ip: String): Boolean {
            val p = ip.split('.').map { it.toInt() }
            return p[0] == 10 ||
                p[0] == 127 ||
                (p[0] == 192 && p[1] == 168) ||
                (p[0] == 172 && p[1] in 16..31) ||
                (p[0] == 169 && p[1] == 254)
        }

        private fun isPrivateIpv6(ip: String): Boolean {
            val c = Scope.canonicalIp(ip) ?: return false
            return c == "::1" || c.startsWith("fc") || c.startsWith("fd") || c.startsWith("fe80:")
        }
    }
}
