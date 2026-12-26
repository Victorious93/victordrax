package com.victorious.victordrax.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.cve.CveStore
import com.victorious.victordrax.cve.ExplainOnlyBadge
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.ui.AuthorizedBanner
import com.victorious.victordrax.ui.GradientTitle
import com.victorious.victordrax.ui.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AiHelperScreen(engagementId: Long, findingId: Long = 0L) {
    val ctx = LocalContext.current
    val db = AppDb.get(ctx)
    val repo = remember { AiConfigRepo(ctx) }
    val saved by repo.config.collectAsState(initial = AiEndpointConfig())
    val engagement by db.engagements().observe(engagementId).collectAsState(initial = null)
    val findings by db.findings().forEngagement(engagementId).collectAsState(initial = emptyList())
    val catalog = remember { runCatching { CveStore.merged(ctx) }.getOrNull() }
    val scope = rememberCoroutineScope()
    var task by remember { mutableStateOf(if (findingId != 0L) AiTriage.Task.EXPLAIN else AiTriage.Task.PRIORITIZE) }
    var selectedId by remember { mutableStateOf(findingId) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var enabled by remember(saved.enabled) { mutableStateOf(saved.enabled) }
    var url by remember(saved.endpointUrl) { mutableStateOf(saved.endpointUrl) }
    var model by remember(saved.model) { mutableStateOf(saved.model) }
    var apiKey by remember(saved.apiKey) { mutableStateOf(saved.apiKey) }
    val cur = engagement ?: return
    val selected: Finding? = findings.firstOrNull { it.id == selectedId } ?: findings.firstOrNull()

    LaunchedEffect(findings, findingId) {
        if (selectedId == 0L) selectedId = findingId.takeIf { it != 0L } ?: findings.firstOrNull()?.id ?: 0L
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GradientTitle("AI triage & writing helper")
        AuthorizedBanner()
        ExplainOnlyBadge()
        Text(
            "This helper explains findings, suggests a remediation order, and drafts report text. " +
                "It never runs tools, never launches VictorSuite, and never changes scope or authorization.",
            style = MaterialTheme.typography.bodySmall,
        )
        Section("Task") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(task == AiTriage.Task.EXPLAIN, { task = AiTriage.Task.EXPLAIN }, { Text("Explain") })
                FilterChip(task == AiTriage.Task.PRIORITIZE, { task = AiTriage.Task.PRIORITIZE }, { Text("Prioritize") })
                FilterChip(task == AiTriage.Task.EXECUTIVE_SUMMARY, { task = AiTriage.Task.EXECUTIVE_SUMMARY }, { Text("Summary") })
            }
            if (task == AiTriage.Task.EXPLAIN || task == AiTriage.Task.REMEDIATION) {
                findings.forEach { f ->
                    FilterChip(selectedId == f.id, { selectedId = f.id }, { Text(f.title.ifBlank { "Finding ${f.id}" }) })
                }
            }
            Button({
                val cat = catalog ?: return@Button
                val cfg = AiEndpointConfig(enabled, url, model, apiKey)
                scope.launch {
                    status = "Working…"
                    val outcome = withContext(Dispatchers.IO) {
                        AiTriage.run(task, cur, findings, cat, cfg, finding = selected)
                    }
                    draft = outcome.text
                    status = when {
                        outcome.usedRemote -> "Draft from the local AI endpoint."
                        outcome.fallbackReason != null -> "Local endpoint unavailable. Showing the offline assistant. ${outcome.fallbackReason}"
                        else -> "Draft from the offline assistant."
                    }
                }
            }, enabled = catalog != null) { Text("Generate draft") }
        }
        Section("Local / private AI endpoint (optional)") {
            Text("Off by default. The offline assistant needs no network. Nothing is sent unless you enable this and tap Generate.",
                style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(enabled, { enabled = it })
                Text(if (enabled) "Local endpoint on" else "Offline assistant only", Modifier.padding(start = 8.dp))
            }
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("OpenAI-compatible URL") },
                isError = enabled && AiEndpointConfig.validate(true, url, model.ifBlank { "x" })?.contains("URL") == true)
            OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Model name") })
            OutlinedTextField(apiKey, { apiKey = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("API key (optional)") })
            Button({
                scope.launch {
                    val cfg = AiEndpointConfig(enabled, url, model, apiKey)
                    val err = cfg.validationError()
                    status = when {
                        err != null -> err
                        repo.save(cfg) -> "Endpoint settings saved. The API key is encrypted on this device."
                        else -> "Could not encrypt the API key. It was not saved."
                    }
                }
            }) { Text("Save endpoint settings") }
        }
        if (draft.isNotBlank()) Section("Draft") {
            Text(draft, fontFamily = FontFamily.SansSerif, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ copy(ctx, draft) }) { Text("Copy") }
                if (task == AiTriage.Task.EXECUTIVE_SUMMARY) {
                    Button({
                        scope.launch {
                            db.engagements().update(cur.copy(execSummary = draft.substringBefore("\n\nThis draft").trim()))
                            status = "Executive summary inserted into the engagement report."
                        }
                    }) { Text("Insert into report") }
                }
                if ((task == AiTriage.Task.EXPLAIN || task == AiTriage.Task.REMEDIATION) && selected != null) {
                    Button({
                        scope.launch {
                            val next = selected.copy(
                                description = if (selected.description.isBlank()) draft else selected.description,
                                remediation = if (task == AiTriage.Task.REMEDIATION) draft else selected.remediation,
                            )
                            com.victorious.victordrax.findings.FindingsRepo(db).save(next)
                            status = "Draft inserted into the finding."
                        }
                    }) { Text("Insert into finding notes") }
                }
            }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(24.dp))
    }
}

private fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("VictorDrax draft", text))
}
