package com.victorious.victordrax.cve

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.report.Severity
import com.victorious.victordrax.report.severityColor
import com.victorious.victordrax.ui.NeonCard

@Composable
fun CveMatchCard(
    match: CveMatch,
    onInsertRemediation: (() -> Unit)? = null,
) {
    val e = match.entry
    val sev = Severity.fromLabel(e.severity)
    NeonCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(e.id, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Text(e.title, fontWeight = FontWeight.SemiBold)
        Text("${e.severity} · ${e.product}" + (e.cvss?.let { " · CVSS $it" } ?: ""),
            color = severityColor(sev), style = MaterialTheme.typography.labelMedium)
        Text(e.summary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Text("Affected: ${e.affected}", style = MaterialTheme.typography.bodySmall)
        Text("Remediation", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 6.dp))
        e.remediation.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        Text("Matched by ${match.reason.name.lowercase().replace('_', ' ')}: ${match.evidence}",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        if (onInsertRemediation != null) {
            OutlinedButton(onInsertRemediation, Modifier.padding(top = 6.dp)) { Text("Insert remediation into finding") }
        }
    }
}

@Composable
fun ExplainOnlyBadge(modifier: Modifier = Modifier) {
    Text(
        com.victorious.victordrax.ai.AiSafety.BADGE,
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
fun CveMatchList(
    matches: List<CveMatch>,
    onInsert: ((CveEntry) -> Unit)? = null,
) {
    if (matches.isEmpty()) {
        Text("No offline CVE or advisory matched this text.", style = MaterialTheme.typography.bodySmall)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        matches.take(8).forEach { m ->
            CveMatchCard(m, onInsertRemediation = onInsert?.let { cb -> { cb(m.entry) } })
        }
    }
}

@Composable
fun CatalogEntryCard(entry: CveEntry, onOpen: (() -> Unit)? = null) {
    NeonCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = onOpen) {
        Row {
            Column(Modifier.weight(1f)) {
                Text(entry.id, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(entry.title, fontWeight = FontWeight.SemiBold)
                Text("${entry.severity} · ${entry.product}", style = MaterialTheme.typography.labelMedium,
                    color = severityColor(Severity.fromLabel(entry.severity)))
            }
            if (onOpen != null) TextButton(onOpen) { Text("Open") }
        }
    }
}
