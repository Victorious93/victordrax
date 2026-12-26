package com.victorious.victordrax.tools

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.audit.AuditLog
import com.victorious.victordrax.capture.RunOutputStore
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.findings.FindingsRepo
import com.victorious.victordrax.terminal.*
import com.victorious.victordrax.tools.spec.PayloadBuilder
import com.victorious.victordrax.ui.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Dropdown(label: String, value: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(value.ifBlank { "(none)" }, {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { opt ->
                DropdownMenuItem(text = { Text(opt.ifBlank { "(none)" }) }, onClick = { onPick(opt); open = false })
            }
        }
    }
}

@Composable
fun PayloadBuilderScreen(settings: Settings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = AppDb.get(ctx)
    val engagements by db.engagements().all().collectAsState(initial = emptyList())
    val engagement = engagements.firstOrNull { it.id == settings.activeEngagementId }
    var payload by remember { mutableStateOf(PayloadBuilder.PAYLOADS.first()) }
    var target by remember { mutableStateOf("") }
    var lhost by remember { mutableStateOf("") }
    var lport by remember { mutableStateOf("4444") }
    var format by remember { mutableStateOf("raw") }
    var encoder by remember { mutableStateOf("") }
    var iterations by remember { mutableStateOf("") }
    var outDir by remember { mutableStateOf(PayloadBuilder.DEFAULT_OUT_DIR) }
    var fileName by remember { mutableStateOf("payload.bin") }
    val term = rememberTerminalLaunchState()
    var error by remember { mutableStateOf<String?>(null) }

    val opts = PayloadBuilder.Options(payload, lhost, lport, format, encoder, iterations, outDir, fileName, target)
    val scopeList = engagement?.scopeList() ?: emptyList()
    val built = PayloadBuilder.buildPayload(opts, scopeList)
    val handler = PayloadBuilder.buildHandler(opts, scopeList)

    /** Reloads the engagement from Room, checks scope, then authorization, immediately before launch. */
    fun runInVictorSuite(title: String, captureOutput: Boolean, build: (PayloadBuilder.Options, List<String>) -> PayloadBuilder.Result) {
        val submitted = opts
        val declaredTarget = target.trim()
        scope.launch {
            error = null
            val current = settings.activeEngagementId.takeIf { it > 0 }?.let { db.engagements().get(it) }
            if (current == null) {
                error = "Select an active engagement first (Engage tab)."
                return@launch
            }
            val builtNow = build(submitted, current.scopeList())
            if (builtNow is PayloadBuilder.Result.Err) {
                error = builtNow.message
                AuditLog.runDecision(db, current.id, "payload:$title", declaredTarget, allowed = false, detail = builtNow.message)
                return@launch
            }
            val ok = builtNow as PayloadBuilder.Result.Ok
            val capture = if (captureOutput) RunOutputStore.fileFor(settings.runOutputDir, System.currentTimeMillis()) else null
            val denial = Authorization.denial(current, "The active engagement has no authorization on record (who, date, document).")
            if (denial != null) {
                error = denial
                AuditLog.runDecision(db, current.id, "payload:$title", declaredTarget, allowed = false, detail = denial)
                return@launch
            }
            val res = VictorSuiteLauncher.launch(ctx, requestFor(ctx, settings, null, title, ok.argv, captureFile = capture))
            term.handle(res)
            if (res is LaunchResult.Sent || res is LaunchResult.FellBack)
                FindingsRepo(db).recordRun(current.id, title, ok.preview, "payload", target = declaredTarget, outputPath = capture.orEmpty())
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        GradientTitle("Payload & listener builder")
        AuthorizedBanner()
        val active = engagement
        val denial = active?.let { Authorization.denial(it, "Active engagement \"${it.name}\" has no authorization on record.") }
        val (eText, eColor) = when {
            active == null -> "No active engagement selected." to MaterialTheme.colorScheme.error
            denial != null -> denial to MaterialTheme.colorScheme.secondary
            else -> "Active engagement: ${active.name} · through ${Authorization.endDateLabel(active.authorizationEndsAt)}" to MaterialTheme.colorScheme.primary
        }
        Text(eText, color = eColor, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp))
        Section("Scope & use") {
            Text("Generates a payload with msfvenom and a matching Metasploit handler, then hands both to " +
                "VictorSuite for your own authorized test. It does not deploy, spread or persist anything — that " +
                "is the operator's responsibility, on systems they own or have written permission to test. " +
                "The target below must be inside this engagement's scope. LHOST is your listener address.",
                style = MaterialTheme.typography.bodySmall)
        }
        Section("After the window ends") {
            Text("A payload file already written, and a handler already started, stay in place after the authorization " +
                "window ends. The handler keeps accepting callbacks until you quit msfconsole. Delete the payload file " +
                "in VictorSuite and quit msfconsole yourself.",
                color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
        }
        Section("msfvenom documentation") { LinkButton("docs.metasploit.com/msfvenom", "https://docs.metasploit.com/docs/using-metasploit/basics/how-to-use-msfvenom.html") }

        Section("Payload") {
            Dropdown("Payload type", payload, PayloadBuilder.PAYLOADS) { payload = it }
            OutlinedTextField(payload, { payload = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Payload (editable)") })
            OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Target * (in-scope system this test is for)") })
            if (PayloadBuilder.needsLhost(payload))
                OutlinedTextField(lhost, { lhost = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("LHOST * (your listener IP/host)") })
            else Text("Bind payload — no LHOST needed.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(lport, { lport = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("LPORT *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Dropdown("Output format", format, PayloadBuilder.FORMATS) { format = it }
            Dropdown("Encoder (optional, bad-char avoidance)", encoder, PayloadBuilder.ENCODERS) { encoder = it }
            if (encoder.isNotBlank()) OutlinedTextField(iterations, { iterations = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Encoder iterations (0-50)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(outDir, { outDir = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Output folder (in VictorSuite)") })
            OutlinedTextField(fileName, { fileName = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Output filename") })
        }

        Section("Payload command preview") {
            when (built) {
                is PayloadBuilder.Result.Ok -> Text(built.preview, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                is PayloadBuilder.Result.Err -> Text(built.message, color = MaterialTheme.colorScheme.error)
            }
        }
        Button(onClick = { runInVictorSuite("msfvenom payload", captureOutput = true, PayloadBuilder::buildPayload) },
            enabled = built is PayloadBuilder.Result.Ok) {
            Icon(Icons.Default.Terminal, null); Spacer(Modifier.width(6.dp)); Text("Build payload in VictorSuite")
        }

        Section("Listener (exploit/multi/handler) preview") {
            when (handler) {
                is PayloadBuilder.Result.Ok -> Text(handler.preview, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                is PayloadBuilder.Result.Err -> Text(handler.message, color = MaterialTheme.colorScheme.error)
            }
        }
        Button(onClick = { runInVictorSuite("Metasploit handler", captureOutput = false, PayloadBuilder::buildHandler) },
            enabled = handler is PayloadBuilder.Result.Ok) {
            Icon(Icons.Default.Hearing, null); Spacer(Modifier.width(6.dp)); Text("Start listener in VictorSuite")
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
        term.message?.let { Text(it, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(top = 6.dp)) }
        Text("The handler session stays interactive. The generated payload is written inside VictorSuite at the " +
            "output path above; move or share it from there. The declared target is stored on the tool run.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
    }
    InstallVictorSuiteDialog(term)
}
