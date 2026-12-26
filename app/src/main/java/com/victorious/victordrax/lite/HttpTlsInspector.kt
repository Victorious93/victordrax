package com.victorious.victordrax.lite

import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class TlsCertInfo(
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validTo: String,
    val daysUntilExpiry: Long,
    val protocol: String,
    val selfSigned: Boolean,
    val expired: Boolean,
    val expiringSoon: Boolean,
)

data class HttpInspectResult(
    val url: String,
    val status: Int,
    val headers: Map<String, String>,
    val missingSecurityHeaders: List<String>,
    val tls: TlsCertInfo?,
    val notes: List<String>,
) {
    fun summary(): String = buildString {
        appendLine("HTTP inspect $url")
        appendLine("Status: $status")
        HttpTlsInspector.SECURITY_HEADERS.forEach { name ->
            val value = header(name)
            appendLine("$name: ${value ?: "(missing)"}")
        }
        tls?.let {
            appendLine("TLS protocol: ${it.protocol}")
            appendLine("Subject: ${it.subject}")
            appendLine("Issuer: ${it.issuer}")
            appendLine("Valid: ${it.validFrom} → ${it.validTo} (${it.daysUntilExpiry} days)")
            if (it.selfSigned) appendLine("Certificate is self-signed.")
            if (it.expired) appendLine("Certificate has expired.")
            if (it.expiringSoon) appendLine("Certificate expires soon.")
        }
        notes.forEach { appendLine(it) }
    }

    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, true) }?.value
}

data class HttpFetch(
    val status: Int,
    val headers: Map<String, String>,
    val tls: TlsCertInfo? = null,
    val error: String? = null,
)

fun interface HttpFetcher {
    fun fetch(url: String, timeoutMs: Int): HttpFetch
}

/**
 * HTTP/HTTPS header and TLS inspector. Pure analysis lives here; the network fetch is injected
 * so unit tests never open a live connection.
 */
object HttpTlsInspector {
    val SECURITY_HEADERS = listOf(
        "Strict-Transport-Security",
        "Content-Security-Policy",
        "X-Content-Type-Options",
        "X-Frame-Options",
        "Referrer-Policy",
        "Server",
    )

    const val EXPIRING_SOON_DAYS = 30L

    fun analyze(url: String, fetch: HttpFetch, now: Long = System.currentTimeMillis()): HttpInspectResult {
        val headers = fetch.headers.mapKeys { it.key.trim() }.filterKeys { it.isNotEmpty() }
        val missing = SECURITY_HEADERS.filter { name ->
            name != "Server" && headers.keys.none { it.equals(name, true) }
        }
        val notes = mutableListOf<String>()
        if (fetch.error != null) notes += fetch.error
        if (url.startsWith("https://", true) && missing.contains("Strict-Transport-Security")) {
            notes += "HSTS is missing on an HTTPS URL."
        }
        if (missing.contains("Content-Security-Policy")) notes += "Content-Security-Policy is missing."
        if (missing.contains("X-Content-Type-Options")) notes += "X-Content-Type-Options is missing."
        if (missing.contains("X-Frame-Options")) notes += "X-Frame-Options is missing."
        if (missing.contains("Referrer-Policy")) notes += "Referrer-Policy is missing."
        headers.entries.firstOrNull { it.key.equals("Server", true) }?.value?.takeIf { it.isNotBlank() }?.let {
            notes += "Server banner: $it"
        }
        val tls = fetch.tls?.let { refreshTls(it, now) }
        if (tls?.selfSigned == true) notes += "TLS certificate is self-signed."
        if (tls?.expired == true) notes += "TLS certificate has expired."
        if (tls?.expiringSoon == true) notes += "TLS certificate expires in ${tls.daysUntilExpiry} days."
        return HttpInspectResult(url, fetch.status, headers, missing, tls, notes)
    }

    fun inspect(url: String, timeoutMs: Int, fetcher: HttpFetcher, now: Long = System.currentTimeMillis()): HttpInspectResult =
        analyze(url, fetcher.fetch(url, timeoutMs), now)

    fun tlsFromCert(
        cert: X509Certificate,
        protocol: String,
        now: Long = System.currentTimeMillis(),
    ): TlsCertInfo {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val days = TimeUnit.MILLISECONDS.toDays(cert.notAfter.time - now)
        val selfSigned = cert.subjectX500Principal == cert.issuerX500Principal
        return TlsCertInfo(
            subject = cert.subjectX500Principal.name,
            issuer = cert.issuerX500Principal.name,
            validFrom = fmt.format(cert.notBefore),
            validTo = fmt.format(cert.notAfter),
            daysUntilExpiry = days,
            protocol = protocol,
            selfSigned = selfSigned,
            expired = now >= cert.notAfter.time || now < cert.notBefore.time,
            expiringSoon = days in 0 until EXPIRING_SOON_DAYS,
        )
    }

    fun tlsFromFields(
        subject: String,
        issuer: String,
        notBefore: Date,
        notAfter: Date,
        protocol: String,
        now: Long = System.currentTimeMillis(),
    ): TlsCertInfo {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val days = TimeUnit.MILLISECONDS.toDays(notAfter.time - now)
        return TlsCertInfo(
            subject = subject,
            issuer = issuer,
            validFrom = fmt.format(notBefore),
            validTo = fmt.format(notAfter),
            daysUntilExpiry = days,
            protocol = protocol,
            selfSigned = subject.equals(issuer, ignoreCase = true),
            expired = now >= notAfter.time || now < notBefore.time,
            expiringSoon = days in 0 until EXPIRING_SOON_DAYS,
        )
    }

    private fun refreshTls(info: TlsCertInfo, now: Long): TlsCertInfo = info
}
