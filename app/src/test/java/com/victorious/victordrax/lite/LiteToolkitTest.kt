package com.victorious.victordrax.lite

import com.victorious.victordrax.db.Engagement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class LiteToolkitTest {
    private val now = 5_000L
    private fun eng(
        who: String = "Jane",
        date: Long = 1L,
        doc: String = "content://doc",
        ends: Long? = 10_000L,
        scope: String = "10.0.0.0/24\nlab.example",
    ) = Engagement(
        id = 1, name = "Lab", client = "ACME", scope = scope,
        authorizedBy = who, authorizedDate = date, authDocUri = doc, authorizationEndsAt = ends,
    )

    @Test fun gateRequiresEngagementAuthorizationExpiryAndScope() {
        assertTrue(LiteRunGate.denial(null, "10.0.0.5", now)!!.contains("No active engagement"))
        assertTrue(LiteRunGate.denial(eng(who = ""), "10.0.0.5", now)!!.contains("authorization"))
        assertTrue(LiteRunGate.denial(eng(ends = null), "10.0.0.5", now)!!.contains("end date"))
        assertTrue(LiteRunGate.denial(eng(ends = 1_000L), "10.0.0.5", now)!!.contains("expired"))
        assertTrue(LiteRunGate.denial(eng(), "8.8.8.8", now)!!.contains("outside"))
        assertTrue(LiteRunGate.denial(eng(), "10.0.0.0/24", now)!!.contains("CIDR"))
        assertNull(LiteRunGate.denial(eng(), "10.0.0.5", now))
        assertNull(LiteRunGate.denial(eng(), "lab.example", now))
        assertNull(LiteRunGate.denial(eng(), "https://lab.example/login", now, requireHttpUrl = true))
        assertTrue(LiteRunGate.denial(eng(), "lab.example", now, requireHttpUrl = true)!!.contains("http"))
        assertTrue(LiteRunGate.denial(eng(), "https://evil.example/", now, requireHttpUrl = true)!!.contains("outside"))
    }

    @Test fun tcpScannerUsesFakeConnectorAndCapsPorts() {
        val ports = TcpConnectScanner.parsePorts("80,443,8000-8002").getOrThrow()
        assertEquals(listOf(80, 443, 8000, 8001, 8002), ports)
        assertTrue(TcpConnectScanner.parsePorts("1-2000").isFailure)
        assertTrue(TcpConnectScanner.parsePorts("0").isFailure)
        val fake = TcpConnector { _, port, _ ->
            when (port) {
                80 -> PortState.OPEN
                443 -> PortState.CLOSED
                else -> PortState.FILTERED
            }
        }
        val report = TcpConnectScanner.scan("10.0.0.5", listOf(80, 443, 8080), 50, fake)
        assertEquals(TcpConnectScanner.MIN_TIMEOUT_MS, report.timeoutMs)
        assertEquals(PortState.OPEN, report.results[0].state)
        assertEquals("http", report.results[0].service)
        assertEquals(PortState.CLOSED, report.results[1].state)
        assertEquals(PortState.FILTERED, report.results[2].state)
        assertEquals(1, report.open.size)
        assertTrue(report.summary().contains("80/tcp open http"))
        assertEquals(TcpConnectScanner.WEB_PORTS, listOf(80, 443, 8080, 8443, 8000, 8888))
        assertEquals(20, TcpConnectScanner.TOP20_PORTS.size)
    }

    @Test fun httpAnalyzerFlagsMissingHeadersAndCertProblems() {
        val nowMs = 1_700_000_000_000L
        val tls = HttpTlsInspector.tlsFromFields(
            subject = "CN=lab.example",
            issuer = "CN=lab.example",
            notBefore = Date(nowMs - 86_400_000L),
            notAfter = Date(nowMs + 10L * 86_400_000L),
            protocol = "TLSv1.2",
            now = nowMs,
        )
        val fetch = HttpFetch(
            status = 200,
            headers = mapOf("Server" to "nginx", "X-Frame-Options" to "DENY"),
            tls = tls,
        )
        val result = HttpTlsInspector.analyze("https://lab.example/", fetch, nowMs)
        assertEquals(200, result.status)
        assertTrue(result.missingSecurityHeaders.contains("Strict-Transport-Security"))
        assertTrue(result.missingSecurityHeaders.contains("Content-Security-Policy"))
        assertFalse(result.missingSecurityHeaders.contains("X-Frame-Options"))
        assertTrue(result.tls!!.selfSigned)
        assertTrue(result.tls!!.expiringSoon)
        assertFalse(result.tls!!.expired)
        assertTrue(result.notes.any { it.contains("self-signed") })
        val fake = HttpFetcher { _, _ -> fetch }
        assertEquals(200, HttpTlsInspector.inspect("https://lab.example/", 1000, fake, nowMs).status)
    }

    @Test fun dnsInspectorMarksAddressesAgainstCidrScope() {
        val resolver = object : DnsResolver {
            override fun addresses(host: String) = when (host) {
                "lab.example" -> listOf("10.0.0.5", "8.8.8.8", "2001:db8::5")
                else -> emptyList()
            }
            override fun reverse(ip: String) = if (ip == "10.0.0.5") listOf("lab.example") else emptyList()
        }
        val scope = listOf("10.0.0.0/24", "2001:db8::/32", "lab.example")
        val result = DnsInspector.inspect("lab.example", scope, resolver)
        assertEquals(listOf("10.0.0.5", "8.8.8.8"), result.a.map { it.ip })
        assertTrue(result.a.first { it.ip == "10.0.0.5" }.inAddressScope)
        assertFalse(result.a.first { it.ip == "8.8.8.8" }.inAddressScope)
        assertEquals("2001:db8::5", result.aaaa.single().ip)
        assertTrue(result.aaaa.single().inAddressScope)
        assertEquals(listOf("lab.example"), result.ptr)
        assertTrue(result.notes.any { it.contains("8.8.8.8") })
        val reverse = DnsInspector.inspect("10.0.0.5", scope, resolver)
        assertTrue(reverse.a.single().inAddressScope)
        assertNotNull(reverse.summary())
    }
}
