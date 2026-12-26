package com.victorious.victordrax.lite

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.cve.CveMatcher
import com.victorious.victordrax.cve.CveStore
import com.victorious.victordrax.data.Scope
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.findings.SaveResult
import com.victorious.victordrax.ui.AuthorizedBanner
import com.victorious.victordrax.ui.GradientTitle
import com.victorious.victordrax.ui.HostScopeConfirmDialog
import com.victorious.victordrax.ui.LiteModeBanner
import com.victorious.victordrax.ui.RequirementBadge
import com.victorious.victordrax.ui.Section
import com.victorious.victordrax.ui.rememberHostScopeConfirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun LiteHeader(title: String, settings: Settings) {
    val ctx = LocalContext.current
    val caps = remember(settings.operatingMode, settings.envInstalled, settings.installPath) {
        LiteCapabilities.read(ctx, settings)
    }
    val banner = LiteMode.bannerText(settings.operatingMode, caps)
    GradientTitle(title)
    AuthorizedBanner()
    RequirementBadge(true)
    banner?.let { LiteModeBanner(it) }
}

@Composable
fun TcpConnectScreen(settings: Settings, openCve: (String) -> Unit) {
    val ctx = LocalContext.current
    val db = AppDb.get(ctx)
    val scopeUi = rememberCoroutineScope()
    val hostWarn = rememberHostScopeConfirm()
    var target by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf("web") }
    var custom by remember { mutableStateOf("80,443") }
    var timeout by remember { mutableStateOf(TcpConnectScanner.DEFAULT_TIMEOUT_MS.toString()) }
    var report by remember { mutableStateOf<TcpScanReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf<String?>(null) }

    fun ports(): Result<List<Int>> = when (preset) {
        "web" -> Result.success(TcpConnectScanner.WEB_PORTS)
        "top20" -> Result.success(TcpConnectScanner.TOP20_PORTS)
        else -> TcpConnectScanner.parsePorts(custom)
    }

    fun runScan() {
        scopeUi.launch {
            error = null
            note = null
            val engagement = LiteSession.load(db, settings.activeEngagementId)
            val denial = LiteRunGate.denial(engagement, target)
            if (denial != null) {
                LiteSession.refuse(db, engagement, "lite:tcp-connect", target, denial)
                blocked = denial
                return@launch
            }
            val parsed = ports()
            if (parsed.isFailure) {
                error = parsed.exceptionOrNull()?.message
                return@launch
            }
            val timeoutMs = TcpConnectScanner.clampTimeout(timeout.toIntOrNull() ?: TcpConnectScanner.DEFAULT_TIMEOUT_MS)
            val host = Scope.hostOf(target)
            busy = true
            val result = withContext(Dispatchers.IO) {
                TcpConnectScanner.scan(host, parsed.getOrThrow(), timeoutMs, SocketTcpConnector)
            }
            LiteSession.launch(db, engagement!!, "TCP Connect Port Scanner", host, "tcp-connect $host ${result.results.size} ports")
            report = result
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LiteHeader("TCP Connect Port Scanner", settings)
        Text("Pure socket connect scan. No raw sockets and no root. The target must be in the active engagement scope.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("In-scope host or IP") })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(preset == "web", { preset = "web" }, { Text("Web") })
            FilterChip(preset == "top20", { preset = "top20" }, { Text("Top 20") })
            FilterChip(preset == "custom", { preset = "custom" }, { Text("Custom") })
        }
        if (preset == "custom") {
            OutlinedTextField(custom, { custom = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Ports (list or range, max ${TcpConnectScanner.MAX_PORTS})") })
        }
        OutlinedTextField(timeout, { timeout = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Timeout ms (${TcpConnectScanner.MIN_TIMEOUT_MS}–${TcpConnectScanner.MAX_TIMEOUT_MS})") })
        Button(
            onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId)
                    val denial = LiteRunGate.denial(engagement, target)
                    if (denial != null) {
                        LiteSession.refuse(db, engagement, "lite:tcp-connect", target, denial)
                        blocked = denial
                    } else {
                        hostWarn.gate(target, engagement!!.scopeList()) { runScan() }
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Scanning…" else "Scan") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        note?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        report?.let { r ->
            Section("Results") {
                Text(r.summary(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId) ?: return@launch
                    val finding = Finding(
                        engagementId = engagement.id,
                        title = "TCP connect scan: ${r.host}",
                        severity = "Info",
                        target = r.host,
                        tags = "lite,tcp",
                        evidence = r.summary(),
                        description = "Open ports: ${r.open.joinToString { "${it.port}/${it.service}" }.ifBlank { "none" }}",
                    )
                    note = when (val saved = LiteSession.saveFinding(db, finding)) {
                        is SaveResult.Saved -> "Saved finding #${saved.id}."
                        is SaveResult.Rejected -> saved.reason
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save to engagement") }
            OutlinedButton(onClick = {
                val query = r.open.joinToString(" ") { it.service }.ifBlank { r.host }
                openCve(query)
            }, modifier = Modifier.fillMaxWidth()) { Text("Check offline CVEs") }
            val catalog = remember { runCatching { CveStore.merged(ctx) }.getOrNull() }
            val matches = remember(r, catalog) {
                catalog?.let { cat -> r.open.flatMap { CveMatcher.matchService(cat, it.service, it.service, "") }.distinctBy { it.entry.id } }.orEmpty()
            }
            if (matches.isNotEmpty()) {
                Section("Offline CVE matches") {
                    matches.take(8).forEach { Text("${it.entry.id} · ${it.entry.title}", style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    HostScopeConfirmDialog(hostWarn)
    blocked?.let { msg ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text("Run refused") },
            text = { Text(msg) },
            confirmButton = { TextButton({ blocked = null }) { Text("OK") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
fun HttpTlsScreen(settings: Settings) {
    val ctx = LocalContext.current
    val db = AppDb.get(ctx)
    val scopeUi = rememberCoroutineScope()
    val hostWarn = rememberHostScopeConfirm()
    var url by remember { mutableStateOf("https://") }
    var result by remember { mutableStateOf<HttpInspectResult?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf<String?>(null) }

    fun inspect() {
        scopeUi.launch {
            val engagement = LiteSession.load(db, settings.activeEngagementId)
            val denial = LiteRunGate.denial(engagement, url, requireHttpUrl = true)
            if (denial != null) {
                LiteSession.refuse(db, engagement, "lite:http-tls", url, denial)
                blocked = denial
                return@launch
            }
            busy = true
            val inspected = withContext(Dispatchers.IO) { HttpTlsInspector.inspect(url.trim(), 8_000, OkHttpInspector) }
            LiteSession.launch(db, engagement!!, "HTTP/TLS Inspector", Scope.hostOf(url), "http-inspect ${url.trim()}")
            result = inspected
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LiteHeader("HTTP/HTTPS Header & TLS Inspector", settings)
        Text("Fetches one in-scope URL and reports status, security headers, and TLS certificate details.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("http:// or https:// URL") })
        Button(
            onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId)
                    val denial = LiteRunGate.denial(engagement, url, requireHttpUrl = true)
                    if (denial != null) {
                        LiteSession.refuse(db, engagement, "lite:http-tls", url, denial)
                        blocked = denial
                    } else hostWarn.gate(url, engagement!!.scopeList()) { inspect() }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Inspecting…" else "Inspect") }
        note?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        result?.let { r ->
            Section("Response") { Text(r.summary(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            if (r.missingSecurityHeaders.isNotEmpty()) {
                Text("Missing: ${r.missingSecurityHeaders.joinToString()}", color = MaterialTheme.colorScheme.secondary)
            }
            r.tls?.let { tls ->
                if (tls.selfSigned || tls.expired || tls.expiringSoon) {
                    Text(
                        listOfNotNull(
                            "self-signed".takeIf { tls.selfSigned },
                            "expired".takeIf { tls.expired },
                            "expires in ${tls.daysUntilExpiry} days".takeIf { tls.expiringSoon },
                        ).joinToString(" · "),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Button(onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId) ?: return@launch
                    val severity = when {
                        r.tls?.expired == true -> "High"
                        r.tls?.selfSigned == true || r.tls?.expiringSoon == true -> "Medium"
                        r.missingSecurityHeaders.isNotEmpty() -> "Low"
                        else -> "Info"
                    }
                    val finding = Finding(
                        engagementId = engagement.id,
                        title = "HTTP/TLS inspect: ${Scope.hostOf(r.url)}",
                        severity = severity,
                        target = Scope.hostOf(r.url),
                        tags = "lite,http,tls",
                        evidence = r.summary(),
                        description = r.notes.joinToString(" "),
                    )
                    note = when (val saved = LiteSession.saveFinding(db, finding)) {
                        is SaveResult.Saved -> "Finding #${saved.id} added."
                        is SaveResult.Rejected -> saved.reason
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Add finding") }
        }
        Spacer(Modifier.height(16.dp))
    }
    HostScopeConfirmDialog(hostWarn)
    blocked?.let { msg ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text("Run refused") },
            text = { Text(msg) },
            confirmButton = { TextButton({ blocked = null }) { Text("OK") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}

@Composable
fun DnsLookupScreen(settings: Settings) {
    val ctx = LocalContext.current
    val db = AppDb.get(ctx)
    val scopeUi = rememberCoroutineScope()
    val hostWarn = rememberHostScopeConfirm()
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<DnsInspectResult?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf<String?>(null) }

    fun lookup() {
        scopeUi.launch {
            val engagement = LiteSession.load(db, settings.activeEngagementId)
            val denial = LiteRunGate.denial(engagement, query)
            if (denial != null) {
                LiteSession.refuse(db, engagement, "lite:dns-lookup", query, denial)
                blocked = denial
                return@launch
            }
            busy = true
            val inspected = withContext(Dispatchers.IO) { DnsInspector.inspect(query, engagement!!.scopeList(), SystemDnsResolver) }
            LiteSession.launch(db, engagement!!, "DNS Lookup Inspector", Scope.hostOf(query), "dns-inspect ${Scope.hostOf(query)}")
            result = inspected
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LiteHeader("DNS Lookup Inspector", settings)
        Text("Resolves A, AAAA, and PTR records for an in-scope hostname or IP and marks each address against IP/CIDR scope.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("In-scope hostname or IP") })
        Button(
            onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId)
                    val denial = LiteRunGate.denial(engagement, query)
                    if (denial != null) {
                        LiteSession.refuse(db, engagement, "lite:dns-lookup", query, denial)
                        blocked = denial
                    } else hostWarn.gate(query, engagement!!.scopeList()) { lookup() }
                }
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Looking up…" else "Lookup") }
        note?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        result?.let { r ->
            Section("Records") { Text(r.summary(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            r.allIps.forEach { addr ->
                Text(
                    "${addr.family} ${addr.ip} — ${if (addr.inAddressScope) "in IP/CIDR scope" else "outside IP/CIDR scope"}",
                    color = if (addr.inAddressScope) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                )
            }
            OutlinedButton(onClick = {
                scopeUi.launch {
                    val engagement = LiteSession.load(db, settings.activeEngagementId) ?: return@launch
                    val finding = Finding(
                        engagementId = engagement.id,
                        title = "DNS lookup: ${r.query}",
                        severity = if (r.allIps.any { !it.inAddressScope }) "Low" else "Info",
                        target = r.query,
                        tags = "lite,dns",
                        evidence = r.summary(),
                    )
                    note = when (val saved = LiteSession.saveFinding(db, finding)) {
                        is SaveResult.Saved -> "Saved finding #${saved.id}."
                        is SaveResult.Rejected -> saved.reason
                    }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save to engagement") }
        }
        Spacer(Modifier.height(16.dp))
    }
    HostScopeConfirmDialog(hostWarn)
    blocked?.let { msg ->
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text("Run refused") },
            text = { Text(msg) },
            confirmButton = { TextButton({ blocked = null }) { Text("OK") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
}
