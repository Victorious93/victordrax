package com.victorious.victordrax.lite

import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class PortState(val label: String) { OPEN("open"), CLOSED("closed"), FILTERED("filtered") }

data class PortResult(val port: Int, val state: PortState, val service: String)

data class TcpScanReport(
    val host: String,
    val timeoutMs: Int,
    val results: List<PortResult>,
) {
    val open: List<PortResult> get() = results.filter { it.state == PortState.OPEN }
    fun summary(): String = buildString {
        appendLine("TCP connect scan of $host (timeout ${timeoutMs} ms)")
        results.forEach { appendLine("${it.port}/tcp ${it.state.label} ${it.service}") }
        append("Open: ${open.size} / ${results.size}")
    }
}

fun interface TcpConnector {
    fun probe(host: String, port: Int, timeoutMs: Int): PortState
}

/**
 * Pure-Kotlin TCP connect scanner. Uses ordinary sockets (no raw sockets, no root).
 * Tests inject a fake [TcpConnector]; the app uses [SocketTcpConnector].
 */
object TcpConnectScanner {
    const val MIN_TIMEOUT_MS = 100
    const val MAX_TIMEOUT_MS = 10_000
    const val DEFAULT_TIMEOUT_MS = 800
    const val MAX_PORTS = 1024

    val WEB_PORTS = listOf(80, 443, 8080, 8443, 8000, 8888)
    val TOP20_PORTS = listOf(
        21, 22, 23, 25, 53, 80, 110, 111, 135, 139, 143, 443, 445, 993, 995, 1723, 3306, 3389, 5900, 8080,
    )

    fun clampTimeout(ms: Int): Int = ms.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)

    fun parsePorts(spec: String): Result<List<Int>> {
        val text = spec.trim()
        if (text.isEmpty()) return Result.failure(IllegalArgumentException("Enter a port list or range."))
        val ports = linkedSetOf<Int>()
        for (part in text.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }) {
            if ('-' in part) {
                val a = part.substringBefore('-').toIntOrNull()
                val b = part.substringAfter('-').toIntOrNull()
                if (a == null || b == null) return Result.failure(IllegalArgumentException("Bad port range: $part"))
                val from = minOf(a, b)
                val to = maxOf(a, b)
                if (from !in 1..65535 || to !in 1..65535) {
                    return Result.failure(IllegalArgumentException("Ports must be 1–65535."))
                }
                if (to - from + 1 > MAX_PORTS) {
                    return Result.failure(IllegalArgumentException("A range may cover at most $MAX_PORTS ports."))
                }
                for (p in from..to) ports.add(p)
            } else {
                val p = part.toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Bad port: $part"))
                if (p !in 1..65535) return Result.failure(IllegalArgumentException("Ports must be 1–65535."))
                ports.add(p)
            }
            if (ports.size > MAX_PORTS) {
                return Result.failure(IllegalArgumentException("At most $MAX_PORTS ports per scan."))
            }
        }
        if (ports.isEmpty()) return Result.failure(IllegalArgumentException("Enter a port list or range."))
        return Result.success(ports.sorted())
    }

    fun scan(host: String, ports: List<Int>, timeoutMs: Int, connector: TcpConnector): TcpScanReport {
        val timeout = clampTimeout(timeoutMs)
        val unique = ports.distinct().filter { it in 1..65535 }.sorted().take(MAX_PORTS)
        val results = unique.map { port ->
            PortResult(port, connector.probe(host, port, timeout), serviceName(port))
        }
        return TcpScanReport(host, timeout, results)
    }

    fun serviceName(port: Int): String = SERVICES[port] ?: "unknown"

    private val SERVICES = mapOf(
        21 to "ftp", 22 to "ssh", 23 to "telnet", 25 to "smtp", 53 to "dns",
        80 to "http", 110 to "pop3", 111 to "rpcbind", 135 to "msrpc", 139 to "netbios-ssn",
        143 to "imap", 443 to "https", 445 to "microsoft-ds", 993 to "imaps", 995 to "pop3s",
        1433 to "mssql", 1521 to "oracle", 1723 to "pptp", 3306 to "mysql", 3389 to "rdp",
        5432 to "postgresql", 5900 to "vnc", 6379 to "redis", 8000 to "http-alt",
        8080 to "http-proxy", 8443 to "https-alt", 8888 to "http-alt", 9200 to "elasticsearch",
    )
}

/** Real TCP connect probe. Connection refused is closed; timeout or unreachable is filtered. */
object SocketTcpConnector : TcpConnector {
    override fun probe(host: String, port: Int, timeoutMs: Int): PortState {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            PortState.OPEN
        } catch (_: SocketTimeoutException) {
            PortState.FILTERED
        } catch (_: ConnectException) {
            PortState.CLOSED
        } catch (_: NoRouteToHostException) {
            PortState.FILTERED
        } catch (_: UnknownHostException) {
            PortState.FILTERED
        } catch (_: Exception) {
            PortState.FILTERED
        }
    }
}
