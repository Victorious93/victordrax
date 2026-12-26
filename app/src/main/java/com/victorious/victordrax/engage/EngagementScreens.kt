package com.victorious.victordrax.engage

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.audit.AuditLog
import com.victorious.victordrax.data.Scope
import com.victorious.victordrax.data.ScopeAddressWarning
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.data.SettingsRepo
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Note
import com.victorious.victordrax.ui.GradientTitle
import com.victorious.victordrax.ui.Section
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

@Composable
fun EngagementListScreen(settings: Settings, open: (Long) -> Unit) {
    val daoCtx = LocalContext.current
    val dao = AppDb.get(daoCtx).engagements()
    val list by dao.all().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val now = System.currentTimeMillis()
    Scaffold(containerColor = MaterialTheme.colorScheme.background, floatingActionButton = {
        ExtendedFloatingActionButton(onClick = { scope.launch {
            val created = Engagement(name = "New engagement", client = "", scope = "")
            val id = dao.insert(created)
            AuditLog.engagementCreated(AppDb.get(daoCtx), created.copy(id = id))
            open(id)
        } },
            icon = { Icon(Icons.Default.Add, null) }, text = { Text("New") })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Spacer(Modifier.height(12.dp)); GradientTitle("Engagements") }
            if (list.isEmpty()) item { Text("No engagements yet. Create one and record the written authorization, including an end date, before testing.") }
            items(list, key = { it.id }) { e ->
                val status = Authorization.status(e, now)
                val endBit = when (status) {
                    Authorization.Status.ACTIVE -> " · through ${Authorization.endDateLabel(e.authorizationEndsAt)}"
                    Authorization.Status.EXPIRED -> " · through ${Authorization.endDateLabel(e.authorizationEndsAt)}"
                    Authorization.Status.NEEDS_END_DATE -> " · end date required"
                    Authorization.Status.INCOMPLETE -> ""
                }
                ListItem(
                    headlineContent = { Text(e.name + if (e.id == settings.activeEngagementId) "  · ACTIVE" else "") },
                    supportingContent = { Text("${e.client.ifBlank { "(no client)" }} · ${e.scopeList().size} targets$endBit") },
                    trailingContent = {
                        when (status) {
                            Authorization.Status.EXPIRED -> Text("Expired", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                            Authorization.Status.ACTIVE -> Icon(Icons.Default.VerifiedUser, "Authorized", tint = MaterialTheme.colorScheme.primary)
                            else -> Icon(Icons.Default.Warning, "Authorization incomplete", tint = MaterialTheme.colorScheme.secondary)
                        }
                    },
                    modifier = Modifier.clickable { open(e.id) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngagementDetailScreen(id: Long, settings: Settings, repo: SettingsRepo, go: (String) -> Unit = {}, back: () -> Unit) {
    val ctx = LocalContext.current
    val dao = AppDb.get(ctx).engagements()
    val e by dao.observe(id).collectAsState(initial = null)
    val notes by dao.notes(id).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val cur = e ?: return
    val now = System.currentTimeMillis()
    val authStatus = Authorization.status(cur, now)
    var name by remember(cur.id) { mutableStateOf(cur.name) }
    var client by remember(cur.id) { mutableStateOf(cur.client) }
    var scopeText by remember(cur.id) { mutableStateOf(cur.scope) }
    var who by remember(cur.id) { mutableStateOf(cur.authorizedBy) }
    var authDate by remember(cur.id, cur.authorizedDate) { mutableStateOf(cur.authorizedDate) }
    var dateTouched by remember(cur.id, cur.authorizedDate) { mutableStateOf(false) }
    var pendingEndDay by remember(cur.id, cur.authorizationEndsAt) { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf<String?>(null) }
    var promptDismissed by remember(cur.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }

    fun validatedScope(): String? {
        val parsed = Scope.normalizeScopeText(scopeText)
        if (parsed.invalid.isNotEmpty()) {
            msg = "Invalid scope: ${parsed.invalid.joinToString(", ")}. Use a hostname, *.wildcard, IPv4, IPv6, or CIDR."
            return null
        }
        scopeText = parsed.text
        return parsed.text
    }
    fun saveDetails() = scope.launch {
        val latest = dao.get(id) ?: return@launch
        val scopeValue = validatedScope() ?: return@launch
        dao.update(latest.copy(name = name, client = client, scope = scopeValue))
        AuditLog.scopeDiff(AppDb.get(ctx), id, latest.scopeList(), scopeValue.lines().map { it.trim() }.filter { it.isNotEmpty() })
        msg = "Saved"
    }
    val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            scope.launch {
                val latest = dao.get(id) ?: return@launch
                dao.update(latest.copy(name = name, client = client, scope = scopeText, authDocUri = uri.toString()))
            }
        }
    }
    fun authorize() = scope.launch {
        val latest = dao.get(id) ?: return@launch
        val clock = System.currentTimeMillis()
        val whenMillis = Authorization.recordedWhen(dateTouched, authDate, clock)
        val exclusive = pendingEndDay?.let { Authorization.exclusiveEndOfPickedDay(it) } ?: latest.authorizationEndsAt
        val err = Authorization.validateGrant(who, whenMillis, latest.authDocUri, exclusive, clock)
        if (err != null) { msg = err; return@launch }
        val scopeValue = validatedScope() ?: return@launch
        val reauth = latest.isAuthorized
        dao.update(latest.copy(
            name = name, client = client, scope = scopeValue,
            authorizedBy = who.trim(), authorizedDate = whenMillis, authorizationEndsAt = exclusive,
        ))
        AuditLog.scopeDiff(AppDb.get(ctx), id, latest.scopeList(), scopeValue.lines().map { it.trim() }.filter { it.isNotEmpty() })
        AuditLog.authorization(AppDb.get(ctx), id, reauth, who.trim(), whenMillis, latest.authDocUri, exclusive)
        msg = "Authorization recorded for ${who.trim()}."
    }
    suspend fun md() = Report.markdown(dao.get(id)!!, dao.notesOnce(id))
    val exportMd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { val t = md(); withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(t.toByteArray()) } }; msg = "Markdown exported" }
    }
    val exportPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch { val t = md(); withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { Report.writePdf(t, it) } }; msg = "PDF exported" }
    }
    val endShown = pendingEndDay?.let { Authorization.formatDay(it, TimeZone.getTimeZone("UTC")) + " (not saved)" }
        ?: Authorization.endDateLabel(cur.authorizationEndsAt)
    val whenShown = when {
        dateTouched && authDate > 0 -> DateFormat.getDateInstance().format(Date(authDate)) + " (not saved)"
        authDate > 0 -> DateFormat.getDateInstance().format(Date(authDate))
        else -> "recorded when you confirm"
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Spacer(Modifier.height(12.dp)); GradientTitle(cur.name)
            if (authStatus == Authorization.Status.EXPIRED) {
                Text("Expired", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
            }
            Section("Details") {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Engagement name") })
                OutlinedTextField(client, { client = it }, Modifier.fillMaxWidth(), label = { Text("Client") })
                OutlinedTextField(scopeText, { scopeText = it }, Modifier.fillMaxWidth(), label = { Text("Scope: hostname, IPv4, IPv6 or CIDR, one per line") }, minLines = 3)
                Text(ScopeAddressWarning.HOSTNAME_NOTE, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                Button({ saveDetails() }, Modifier.padding(top = 8.dp)) { Text("Save") }
            }
            Section("Authorization (required)") {
                val statusText = when (authStatus) {
                    Authorization.Status.INCOMPLETE -> "Incomplete — tools and workflows will not run until authorization is recorded."
                    Authorization.Status.NEEDS_END_DATE -> "End date required — set one before tools, workflows or schedules can run."
                    Authorization.Status.EXPIRED -> "Expired — runs are refused until you re-authorize with a new end date."
                    Authorization.Status.ACTIVE -> "Authorized through ${Authorization.endDateLabel(cur.authorizationEndsAt)}."
                }
                val statusColor = when (authStatus) {
                    Authorization.Status.ACTIVE -> MaterialTheme.colorScheme.primary
                    Authorization.Status.EXPIRED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.secondary
                }
                Text(statusText, color = statusColor)
                if (cur.authorizedBy.isNotBlank() && cur.authorizedDate > 0) {
                    Text("Recorded: ${cur.authorizedBy} on ${DateFormat.getDateTimeInstance().format(Date(cur.authorizedDate))}",
                        style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(who, { who = it }, Modifier.fillMaxWidth(), label = { Text("Authorized by (name, role)") })
                Text("Authorization date: $whenShown")
                Text("End date: $endShown")
                Text("Document: " + cur.authDocUri.ifBlank { "none attached" }, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ picking = "when" }) { Text("Set date") }
                    OutlinedButton({ picking = "end" }) { Text(if (cur.authorizationEndsAt == null && pendingEndDay == null) "Set end date" else "Change end date") }
                }
                OutlinedButton({ pickDoc.launch(arrayOf("application/pdf", "image/*", "*/*")) }) { Text("Attach document") }
                Button({ authorize() }) { Text(if (cur.isAuthorized) "Re-authorize" else "Authorize") }
                Text("Authorize records who authorized this engagement and when. The end date can only be set or extended here.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ scope.launch { repo.setActiveEngagement(if (settings.activeEngagementId == id) 0 else id) } }) {
                    Text(if (settings.activeEngagementId == id) "Deactivate" else "Set active") }
                Button({ go("engagement/$id/export") }) { Text("Report: preview / export / share") }
            }
            Button({ go("engagement/$id/findings") }, Modifier.fillMaxWidth()) { Text("Findings manager") }
            OutlinedButton({ go("engagement/$id/audit") }, Modifier.fillMaxWidth()) { Text("Audit log") }
            OutlinedButton({ go("engagement/$id/triage") }, Modifier.fillMaxWidth()) { Text("AI triage & writing helper") }
            OutlinedButton({ go("cve") }, Modifier.fillMaxWidth()) { Text("Offline CVE lookup") }
            OutlinedButton({ go("engagement/$id/report") }, Modifier.fillMaxWidth()) { Text("Pro report & CVSS") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ go("engagement/$id/scans") }, Modifier.weight(1f)) { Text("Scan results") }
                OutlinedButton({ go("workflows") }, Modifier.weight(1f)) { Text("Workflows") }
            }
            msg?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            Section("Notes") {
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Add note") })
                Button({ if (note.isNotBlank()) scope.launch { dao.addNote(Note(engagementId = id, text = note)); note = "" } }) { Text("Add") }
            }
        }
        items(notes, key = { it.id }) { n ->
            ListItem(headlineContent = { Text(n.text) },
                supportingContent = { Text(DateFormat.getDateTimeInstance().format(Date(n.createdAt))) },
                trailingContent = { IconButton({ scope.launch { dao.deleteNote(n) } }) { Icon(Icons.Default.Delete, "Delete note") } })
        }
        item {
            TextButton({ confirmDelete = true }, Modifier.padding(vertical = 16.dp)) { Text("Delete engagement", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (authStatus == Authorization.Status.NEEDS_END_DATE && !promptDismissed && picking == null) {
        AlertDialog(
            onDismissRequest = { promptDismissed = true },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            title = { Text("Authorization end date required") },
            text = { Text("This engagement has no end date. Tools, workflows and scheduled scans will not run until you set one. Extending it later uses Re-authorize, which records who authorized it and when.") },
            confirmButton = { TextButton({ promptDismissed = true; picking = "end" }) { Text("Set end date") } },
            dismissButton = { TextButton({ promptDismissed = true }) { Text("Later") } },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }
    if (picking != null) {
        val which = picking
        key(which) {
            val initial = when (which) {
                "end" -> pendingEndDay
                    ?: cur.authorizationEndsAt?.let { Authorization.pickedDayForExclusiveEnd(it) }
                    ?: System.currentTimeMillis()
                else -> authDate.takeIf { it > 0 } ?: System.currentTimeMillis()
            }
            val st = rememberDatePickerState(initialSelectedDateMillis = initial)
            DatePickerDialog(onDismissRequest = { picking = null },
                confirmButton = { TextButton({
                    picking = null
                    st.selectedDateMillis?.let { d ->
                        if (which == "end") pendingEndDay = d else { authDate = d; dateTouched = true }
                    }
                }) { Text("OK") } }) { DatePicker(st) }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("Delete engagement?") }, text = { Text("This removes the engagement and its notes.") },
        confirmButton = { TextButton({ scope.launch { if (settings.activeEngagementId == id) repo.setActiveEngagement(0); dao.delete(cur); back() } }) { Text("Delete") } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } })
}
