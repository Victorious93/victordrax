package com.victorious.victordrax.diag

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.ui.AuthorizedBanner
import com.victorious.victordrax.ui.GradientTitle

/** Read-only device checks. Re-run when the operator taps Run again. */
@Composable
fun SelfCheckScreen(settings: Settings) {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf<SelfCheckReport?>(null) }
    var running by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }

    LaunchedEffect(generation, settings.installPath, settings.privilegeMode, settings.runOutputDir, settings.operatingMode, settings.envInstalled) {
        running = true
        note = null
        report = runCatching { DeviceSelfCheck.collect(ctx, settings) }
            .getOrElse { SelfCheck.errorReport(it.javaClass.simpleName) }
        running = false
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GradientTitle("Self-check")
        AuthorizedBanner()
        Text(
            "Local checks only. which, version flags, and file existence. No network scan, and nothing on the device is changed.",
            style = MaterialTheme.typography.bodySmall,
        )
        Button(onClick = { generation++ }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Refresh, null)
            Spacer(Modifier.width(6.dp))
            Text("Run again")
        }
        OutlinedButton(
            onClick = {
                val text = report?.markdown ?: return@OutlinedButton
                ctx.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("VictorDrax self-check", text))
                note = "Report copied."
            },
            enabled = report != null && !running,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.ContentCopy, null)
            Spacer(Modifier.width(6.dp))
            Text("Copy report")
        }
        OutlinedButton(
            onClick = {
                val text = report?.markdown ?: return@OutlinedButton
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "VictorDrax self-check")
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                runCatching {
                    ctx.startActivity(Intent.createChooser(send, "Share self-check").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { note = "Share did not open." }
            },
            enabled = report != null && !running,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Share, null)
            Spacer(Modifier.width(6.dp))
            Text("Share")
        }
        if (running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Row {
                CircularProgressIndicator(Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Running checks…", style = MaterialTheme.typography.bodySmall)
            }
        }
        note?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        val current = report
        if (current != null) {
            if (current.liteReady) {
                Text("Lite mode ready", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "${current.passCount} pass, ${current.warnCount} warn, ${current.failCount} fail, ${current.optionalCount} optional",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            current.checks.forEach { CheckRow(it) }
        }
        Text(
            "ANDRAX by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG by SNAKE Security. " +
                "VictorDrax is Apache-2.0 and is not affiliated with SNAKE Security.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun CheckRow(item: CheckItem) {
    val color = statusColor(item.status)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row {
                Text(item.status.label, color = color, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(item.title, fontWeight = FontWeight.SemiBold)
            }
            Text(item.detail, style = MaterialTheme.typography.bodySmall)
            if (item.hint.isNotBlank()) {
                Text(item.hint, style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
    }
}

@Composable
private fun statusColor(status: CheckStatus): Color = when (status) {
    CheckStatus.PASS -> MaterialTheme.colorScheme.primary
    CheckStatus.WARN -> MaterialTheme.colorScheme.secondary
    CheckStatus.FAIL -> MaterialTheme.colorScheme.error
    CheckStatus.OPTIONAL -> MaterialTheme.colorScheme.primary
}
