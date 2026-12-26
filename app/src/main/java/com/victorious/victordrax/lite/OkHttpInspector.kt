package com.victorious.victordrax.lite

import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * Live HTTP/TLS fetch for the inspector. Certificate checks are observational: the inspector
 * records the presented chain even when it is self-signed or expired, then reports that fact.
 * Used only after the engagement gate has accepted an in-scope URL.
 */
object OkHttpInspector : HttpFetcher {
    override fun fetch(url: String, timeoutMs: Int): HttpFetch {
        val timeout = timeoutMs.toLong().coerceIn(500, 30_000)
        val trust = RecordingTrustManager()
        val ssl = SSLContext.getInstance("TLS")
        ssl.init(null, arrayOf(trust), SecureRandom())
        val client = OkHttpClient.Builder()
            .sslSocketFactory(ssl.socketFactory, trust)
            .hostnameVerifier { _, _ -> true }
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(timeout, TimeUnit.MILLISECONDS)
            .readTimeout(timeout, TimeUnit.MILLISECONDS)
            .callTimeout(timeout + 2_000, TimeUnit.MILLISECONDS)
            .build()
        return try {
            val response = client.newCall(Request.Builder().url(url).get().build()).execute()
            response.use { resp ->
                val headers = linkedMapOf<String, String>()
                for (i in 0 until resp.headers.size) {
                    headers[resp.headers.name(i)] = resp.headers.value(i)
                }
                val handshake = resp.handshake
                val cert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                    ?: trust.lastChain?.firstOrNull()
                val tls = cert?.let { HttpTlsInspector.tlsFromCert(it, handshake?.tlsVersion?.javaName ?: "TLS") }
                HttpFetch(resp.code, headers, tls)
            }
        } catch (e: Exception) {
            val cert = trust.lastChain?.firstOrNull()
            val tls = cert?.let { HttpTlsInspector.tlsFromCert(it, "TLS") }
            HttpFetch(0, emptyMap(), tls, e.message ?: e.javaClass.simpleName)
        }
    }

    private class RecordingTrustManager : X509TrustManager {
        @Volatile var lastChain: Array<X509Certificate>? = null
        override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {
            lastChain = chain
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
