package com.victorious.victordrax.tools

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.data.SettingsRepo
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.terminal.*
import com.victorious.victordrax.findings.FindingsRepo
import com.victorious.victordrax.capture.RunOutputStore
import com.victorious.victordrax.lite.LiteCapabilities
import com.victorious.victordrax.lite.LiteCatalog
import com.victorious.victordrax.lite.LiteMode
import com.victorious.victordrax.tools.spec.ToolSpecs
import com.victorious.victordrax.ui.*
import kotlinx.coroutines.launch

@Composable
fun rememberCatalog(): Catalog? {
    val ctx = LocalContext.current
    return remember { runCatching { ToolCatalog.parse(ctx.assets.open("tools.json").bufferedReader().readText()) }.getOrNull() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ToolLibraryScreen(settings: Settings, repo: SettingsRepo, open: (String) -> Unit, openRoute: (String) -> Unit = {}) {
    val catalog = rememberCatalog() ?: run { Text("Tool catalog failed to load."); return }
    val ctx = LocalContext.current
    var q by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    val caps = remember(settings.operatingMode, settings.envInstalled, settings.installPath) {
        LiteCapabilities.read(ctx, settings)
    }
    val lite = LiteMode.isLite(settings.operatingMode, caps)
    var liteOnly by rememberSaveable(lite) { mutableStateOf(lite) }
    val scope = rememberCoroutineScope()
    val list = remember(q, cat, favOnly, liteOnly, settings.favorites) {
        ToolCatalog.filter(catalog.tools, q, cat, settings.favorites, favOnly, liteOnly)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Spacer(Modifier.height(12.dp)); GradientTitle("Tool library")
        LiteMode.bannerText(settings.operatingMode, caps)?.let { LiteModeBanner(it) }
        Text(
            "Lite-ready workflows: Nmap XML import, Findings, Offline CVE lookup, Explain-only AI helper, Audit log, Markdown/PDF reports.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LiteCatalog.workflows.forEach { w ->
                AssistChip(onClick = { openRoute(w.route) }, label = { Text(w.title) })
            }
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search tools") },
            leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(favOnly, { favOnly = !favOnly }, { Text("★ Favorites") })
            FilterChip(liteOnly, { liteOnly = !liteOnly }, { Text("Lite-ready only") })
            FilterChip(cat == null, { cat = null }, { Text("All") })
            catalog.categories.forEach { c -> FilterChip(cat == c.id, { cat = if (cat == c.id) null else c.id }, { Text(c.name) }) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { t ->
                val fav = t.id in settings.favorites
                ListItem(
                    headlineContent = { Text(t.name) },
                    supportingContent = {
                        Column {
                            Text(t.description)
                            RequirementBadge(t.liteReady)
                        }
                    },
                    overlineContent = { Text(catalog.categories.first { it.id == t.category }.name) },
                    trailingContent = { IconButton({ scope.launch { repo.toggleFavorite(t.id) } }) {
                        Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, "Favorite", tint = MaterialTheme.colorScheme.secondary) } },
                    modifier = Modifier.animateItemPlacement().fillMaxWidth(),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
                )
                TextButton({
                    val route = t.liteRoute.ifBlank { LiteCatalog.routeForTool(t.id).orEmpty() }
                    if (t.liteReady && route.isNotBlank()) openRoute(route) else open(t.id)
                }, Modifier.offset(y = (-8).dp)) { Text(if (t.liteReady) "Open Lite tool →" else "Docs & launch →") }
            }
            if (list.isEmpty()) item { Text("No tools match.", Modifier.padding(16.dp)) }
        }
    }
}

@Composable
fun ToolDetailScreen(id: String, settings: Settings, repo: SettingsRepo, openScreen: (String) -> Unit = {}, onLaunched: () -> Unit = {}) {
    val ctx = LocalContext.current
    val tool = rememberCatalog()?.tools?.find { it.id == id } ?: run { Text("Unknown tool"); return }
    val scope = rememberCoroutineScope()
    var blocked by remember { mutableStateOf<String?>(null) }
    val term = rememberTerminalLaunchState()
    fun openInVictorSuite() {
        scope.launch {
            val e = settings.activeEngagementId.takeIf { it > 0 }?.let { AppDb.get(ctx).engagements().get(it) }
            val denial = ToolLaunchGate.denial(e)
            blocked = denial
            if (denial != null || e == null) {
                e?.let { com.victorious.victordrax.audit.AuditLog.runDecision(AppDb.get(ctx), it.id, "tool:${tool.name}", "", allowed = false, detail = denial ?: "no engagement") }
                return@launch
            }
            val capture = RunOutputStore.fileFor(settings.runOutputDir, System.currentTimeMillis())
            val res = VictorSuiteLauncher.launch(ctx, requestFor(ctx, settings, tool.command, tool.name, captureFile = capture))
            term.handle(res)
            if (res is LaunchResult.Sent || res is LaunchResult.FellBack)
                FindingsRepo(AppDb.get(ctx)).recordRun(e.id, tool.name, tool.command, "tool", outputPath = capture)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        GradientTitle(tool.name)
        AuthorizedBanner()
        RequirementBadge(tool.liteReady)
        val dedicated: Pair<String, String>? = when {
            tool.liteReady && tool.liteRoute.isNotBlank() -> tool.liteRoute to "Open ${tool.name}"
            tool.id == "metasploit" -> "metasploit" to "Open console & resource builder"
            ToolSpecs.byId(tool.id) != null -> "toolform/${tool.id}" to "Open ${tool.name} form"
            tool.launchOnly -> "launch/${tool.id}" to "Open launcher (desktop)"
            else -> null
        }
        dedicated?.let { (route, label) ->
            Button({ openScreen(route) }, Modifier.padding(vertical = 8.dp)) {
                Icon(Icons.Default.OpenInNew, null); Spacer(Modifier.width(6.dp)); Text(label)
            }
        }
        Section("Description") { Text(tool.description) }
        Section("Usage") { Text(tool.usage, fontFamily = FontFamily.Monospace) }
        Section("Upstream") { LinkButton(tool.upstream, tool.upstream) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tool.liteReady) {
                Button({ openScreen(tool.liteRoute.ifBlank { "tools" }) }) {
                    Icon(Icons.Default.PhoneAndroid, null); Spacer(Modifier.width(6.dp)); Text("Open Lite tool")
                }
            } else {
                Button({ openInVictorSuite() }) { Icon(Icons.Default.Terminal, null); Spacer(Modifier.width(6.dp)); Text("Open in VictorSuite") }
            }
            OutlinedButton({ scope.launch { repo.toggleFavorite(tool.id) } }) {
                Text(if (tool.id in settings.favorites) "★ Unfavorite" else "☆ Favorite") }
        }
        Text("Runs: ${tool.command}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        term.message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
    }
    InstallVictorSuiteDialog(term)
    blocked?.let { msg ->
        AlertDialog(onDismissRequest = { blocked = null },
            icon = { Icon(Icons.Default.Warning, null) },
            title = { Text(if (msg.contains("expired", ignoreCase = true)) "Expired" else "Authorization required") },
            text = { Text(msg) },
            confirmButton = { TextButton({ blocked = null }) { Text("OK") } },
            containerColor = MaterialTheme.colorScheme.surface)
    }
}
