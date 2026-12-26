package com.victorious.victordrax.lite

import com.victorious.victordrax.tools.Tool

/** Built-in Lite (No-Root) screens that are not ANDRAX-NG catalog tools. */
object LiteCatalog {
    data class LiteScreen(
        val id: String,
        val title: String,
        val route: String,
        val summary: String,
    )

    val tools = listOf(
        LiteScreen("tcp-connect", "TCP Connect Port Scanner", "lite/tcp", "Socket connect scan of in-scope hosts. No root."),
        LiteScreen("http-tls", "HTTP/HTTPS Header & TLS Inspector", "lite/http", "Response status, security headers, and certificate details."),
        LiteScreen("dns-lookup", "DNS Lookup Inspector", "lite/dns", "A, AAAA, and PTR records, with IP/CIDR scope marks."),
    )

    val workflows = listOf(
        LiteScreen("nmap-import", "Nmap XML import", "engagements", "Import a scan file. No root required."),
        LiteScreen("findings", "Findings", "engagements", "Record and edit findings on an authorized engagement."),
        LiteScreen("cve", "Offline CVE lookup", "cve", "Bundled catalog. No network call."),
        LiteScreen("ai-helper", "Explain-only AI helper", "engagements", "Drafts explanations. Never runs tools."),
        LiteScreen("audit", "Audit log", "engagements", "Hash-chained engagement trail."),
        LiteScreen("reports", "Markdown / PDF reports", "engagements", "Export an engagement report."),
    )

    fun routeForTool(id: String): String? = tools.firstOrNull { it.id == id }?.route

    fun isLiteTool(tool: Tool): Boolean = tool.liteReady || tools.any { it.id == tool.id }
}
