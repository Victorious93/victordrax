package com.victorious.victordrax.audit

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.ui.GradientTitle
import com.victorious.victordrax.ui.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AuditLogScreen(engagementId: Long) {
    val ctx = LocalContext.current
    val db = AppDb.get(ctx)
    val engagement by db.engagements().observe(engagementId).collectAsState(initial = null)
    val entries by db.audit().forEngagement(engagementId).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    val e = engagement ?: return
    val result = remember(entries, engagementId) { AuditLogVerifier.verify(engagementId, entries) }
    val exportBody = remember(entries, result, e.name) { AuditLog.exportText(e.name, entries, result) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(exportBody.toByteArray()) }
            }
            msg = "Audit log exported"
        }
    }

    val badgeColor = if (result.isVerified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            GradientTitle("Audit log")
            Text(e.name, style = MaterialTheme.typography.bodyMedium)
            Section("Integrity") {
                Text(result.label, color = badgeColor, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                when (result) {
                    is AuditVerifyResult.Verified -> {
                        Text("${result.entryCount} entries", style = MaterialTheme.typography.bodySmall)
                        Text("Head SHA-256", style = MaterialTheme.typography.bodySmall)
                        Text(result.headHash, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                    is AuditVerifyResult.Tampered -> {
                        Text("Sequence ${result.seq}: ${result.reason}", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text(
                    "Entries are append-only and hash-chained. Secrets and passwords are not recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({
                    val clip = ctx.getSystemService(ClipboardManager::class.java)
                    clip.setPrimaryClip(ClipData.newPlainText("victordrax-audit", exportBody))
                    msg = "Audit log copied"
                }) { Text("Copy") }
                OutlinedButton({ save.launch("VictorDrax-${e.name}-audit.txt") }) { Text("Export") }
            }
            msg?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (entries.isEmpty()) Text("No audit events yet.", modifier = Modifier.padding(vertical = 12.dp))
        }
        items(entries, key = { it.id }) { row ->
            ListItem(
                headlineContent = { Text("#${row.seq}  ${row.eventType}") },
                supportingContent = {
                    Column {
                        Text(fmt.format(Date(row.timestamp)), style = MaterialTheme.typography.bodySmall)
                        Text(row.summary)
                        Text("hash ${row.entryHash.take(16)}…", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
