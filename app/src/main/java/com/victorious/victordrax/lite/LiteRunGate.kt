package com.victorious.victordrax.lite

import com.victorious.victordrax.data.Scope
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement

/**
 * Same engagement gate as existing tools: active engagement, full authorization
 * (who, date, signed document, non-expired end date), and an in-scope target.
 * CIDR ranges are refused as a live target; Lite tools take a single host, IP, or URL.
 */
object LiteRunGate {
    fun denial(
        engagement: Engagement?,
        target: String,
        now: Long = System.currentTimeMillis(),
        requireHttpUrl: Boolean = false,
    ): String? {
        if (engagement == null) return "No active engagement is selected."
        Authorization.denial(
            engagement,
            "Active engagement \"${engagement.name}\" has no complete authorization record (who, date, document).",
            now,
        )?.let { return it }
        val raw = target.trim()
        if (raw.isEmpty()) return "Enter a target."
        if (requireHttpUrl) {
            val lower = raw.lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                return "Enter an http:// or https:// URL."
            }
        }
        val host = Scope.hostOf(raw)
        if (host.isBlank()) return "Enter a valid host, IP, or URL."
        if (Scope.isCidr(host) || Scope.isCidr(raw)) {
            return "Enter a single host or IP. A CIDR range is not a Lite-tool target."
        }
        if (!Scope.isIpLiteral(host) && !Scope.isHostname(host)) {
            return "Enter a valid IPv4, IPv6, or hostname target."
        }
        val scope = engagement.scopeList()
        if (!Scope.inScope(raw, scope) && !Scope.targetInScope(host, scope)) {
            return "Target \"$host\" is outside this engagement's scope."
        }
        return null
    }
}
