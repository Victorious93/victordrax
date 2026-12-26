package com.victorious.victordrax

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.victorious.victordrax.dash.DashboardScreen
import com.victorious.victordrax.data.AppTheme
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.data.SettingsRepo
import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.desktop.DesktopScreen
import com.victorious.victordrax.diag.SelfCheckScreen
import com.victorious.victordrax.engage.EngagementDetailScreen
import com.victorious.victordrax.engage.EngagementListScreen
import com.victorious.victordrax.install.InstallScreen
import com.victorious.victordrax.install.ToolboxProbe
import com.victorious.victordrax.install.ToolboxStatus
import com.victorious.victordrax.lite.LiteCapabilities
import com.victorious.victordrax.lite.LiteMode
import com.victorious.victordrax.lite.OperatingMode
import com.victorious.victordrax.terminal.TerminalScreen
import com.victorious.victordrax.tools.ToolDetailScreen
import com.victorious.victordrax.tools.ToolFormScreen
import com.victorious.victordrax.tools.MetasploitScreen
import com.victorious.victordrax.tools.LaunchOnlyScreen
import com.victorious.victordrax.tools.ToolLibraryScreen
import com.victorious.victordrax.ui.*
import com.victorious.victordrax.afos.AfosScreen
import com.victorious.victordrax.backup.BackupScreen
import com.victorious.victordrax.beef.BeefScreen
import com.victorious.victordrax.manual.ManualScreen
import com.victorious.victordrax.mitm.MitmScreen
import com.victorious.victordrax.network.NetworkScreen
import com.victorious.victordrax.report.ReportBuilderScreen
import com.victorious.victordrax.findings.FindingsScreen
import com.victorious.victordrax.scan.ScanDetailScreen
import com.victorious.victordrax.scan.ScanListScreen
import com.victorious.victordrax.workflow.PlaybookListScreen
import com.victorious.victordrax.workflow.PlaybookScreen
import com.victorious.victordrax.privilege.Privilege
import com.victorious.victordrax.privilege.PrivilegeMode
import com.victorious.victordrax.shizuku.ShizukuGate
import com.victorious.victordrax.shizuku.ShizukuStatus
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object { const val EXTRA_ROUTE = "route" }
    private val pendingRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val repo = SettingsRepo(applicationContext)
        pendingRoute.value = intent.getStringExtra(EXTRA_ROUTE)
        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle(initialValue = Settings())
            FleetTheme(settings.theme) {
                var accepted by remember { mutableStateOf(prefs.legalAccepted) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AnimatedContent(accepted, label = "gate", transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(300)) }) { ok ->
                        if (!ok) FirstRunScreen { prefs.legalAccepted = true; accepted = true }
                        else AppShell(settings, repo, prefs, pendingRoute)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingRoute.value = intent.getStringExtra(EXTRA_ROUTE)
    }
}

@Composable
fun FirstRunScreen(onAccept: () -> Unit) {
    var checked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(NeonGradient))
        Spacer(Modifier.height(16.dp))
        com.victorious.victordrax.ui.AppLogo(96.dp)
        Spacer(Modifier.height(8.dp))
        GradientTitle("VictorDrax")
        Spacer(Modifier.height(16.dp))
        Section("Legal notice") { Text(LEGAL_NOTICE) }
        Row(Modifier.padding(vertical = 8.dp)) {
            Checkbox(checked = checked, onCheckedChange = { checked = it })
            Text("I will only test systems I own or have written permission to test.", Modifier.padding(top = 12.dp))
        }
        Button(onClick = onAccept, enabled = checked, modifier = Modifier.fillMaxWidth()) { Text("Accept and continue") }
    }
}

private data class Dest(val route: String, val label: String, val icon: ImageVector)
private data class MoreItem(val label: String, val icon: ImageVector, val route: String, val liteReady: Boolean)
private val primaryDests = listOf(
    Dest("dashboard", "Home", Icons.Default.Dashboard), Dest("tools", "Tools", Icons.Default.Build),
    Dest("terminal", "Terminal", Icons.Default.Terminal), Dest("engagements", "Engage", Icons.Default.Assignment),
    Dest("more", "More", Icons.Default.Menu),
)

@Composable
fun AppShell(settings: Settings, repo: SettingsRepo, prefs: Prefs, pendingRoute: MutableState<String?>) {
    val nav = rememberNavController()
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    fun go(route: String) = nav.navigate(route) { launchSingleTop = true; popUpTo("dashboard") { saveState = true }; restoreState = true }
    LaunchedEffect(pendingRoute.value) { pendingRoute.value?.let { go(it); pendingRoute.value = null } }
    val selected = primaryDests.firstOrNull { current?.startsWith(it.route) == true }?.route
?: if (current in listOf("install", "desktop", "settings", "about", "workflows", "packages", "backup", "beef", "payload", "manual", "mitm", "network", "schedules", "wireless", "selfcheck") || current?.startsWith("playbook/") == true || current?.startsWith("lite/") == true) "more" else if (current?.startsWith("tool/") == true) "tools"
        else if (current?.startsWith("engagement/") == true || current?.startsWith("scan/") == true) "engagements"
        else if (current == "cve" || current?.startsWith("cve/") == true) "more" else null

    BoxWithConstraints {
        val wide = maxWidth >= 600.dp
        if (wide) Row(Modifier.fillMaxSize()) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                Spacer(Modifier.height(12.dp))
                primaryDests.forEach { d -> NavigationRailItem(selected == d.route, { go(d.route) }, { Icon(d.icon, null) }, label = { Text(d.label) }) }
            }
            Box(Modifier.weight(1f)) { Host(nav, settings, repo, prefs, ::go) }
        } else Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                primaryDests.forEach { d -> NavigationBarItem(selected == d.route, { go(d.route) }, { Icon(d.icon, null) }, label = { Text(d.label) }) }
            }
        }) { pad -> Box(Modifier.padding(pad)) { Host(nav, settings, repo, prefs, ::go) } }
    }
}

@Composable
private fun Host(nav: NavHostController, settings: Settings, repo: SettingsRepo, prefs: Prefs, go: (String) -> Unit) {
    NavHost(nav, "dashboard",
        enterTransition = { fadeIn(tween(250)) + slideInHorizontally(tween(300)) { it / 8 } },
        exitTransition = { fadeOut(tween(200)) },
        popEnterTransition = { fadeIn(tween(250)) + slideInHorizontally(tween(300)) { -it / 8 } },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(300)) { it / 8 } }) {
        composable("dashboard") { DashboardScreen(settings, go) }
        composable("tools") { ToolLibraryScreen(settings, repo, open = { nav.navigate("tool/$it") }, openRoute = { nav.navigate(it) }) }
        composable("tool/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
            ToolDetailScreen(it.arguments?.getString("id") ?: "", settings, repo, openScreen = { r -> nav.navigate(r) })
        }
        composable("toolform/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
            ToolFormScreen(it.arguments?.getString("id") ?: "", settings, repo)
        }
        composable("metasploit") { MetasploitScreen(settings, repo) }
        composable("launch/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
            LaunchOnlyScreen(it.arguments?.getString("id") ?: "", settings)
        }
        composable("terminal") { TerminalScreen(settings) }
        composable("engagements") { EngagementListScreen(settings) { id -> nav.navigate("engagement/$id") } }
        composable("engagement/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            EngagementDetailScreen(it.arguments?.getLong("id") ?: 0, settings, repo, { r -> nav.navigate(r) }) { nav.popBackStack() }
        }
        composable("engagement/{id}/report", listOf(navArgument("id") { type = NavType.LongType })) {
            ReportBuilderScreen(it.arguments?.getLong("id") ?: 0)
        }
        composable("engagement/{id}/findings", listOf(navArgument("id") { type = NavType.LongType })) {
            val eid = it.arguments?.getLong("id") ?: 0
            FindingsScreen(eid, openReport = { nav.navigate("engagement/$eid/report") },
                openHelper = { fid -> nav.navigate("engagement/$eid/triage" + if (fid != 0L) "/$fid" else "") })
        }
        composable("engagement/{id}/triage", listOf(navArgument("id") { type = NavType.LongType })) {
            com.victorious.victordrax.ai.AiHelperScreen(it.arguments?.getLong("id") ?: 0)
        }
        composable("engagement/{id}/triage/{fid}", listOf(
            navArgument("id") { type = NavType.LongType },
            navArgument("fid") { type = NavType.LongType },
        )) {
            com.victorious.victordrax.ai.AiHelperScreen(it.arguments?.getLong("id") ?: 0, it.arguments?.getLong("fid") ?: 0)
        }
        composable("cve") { com.victorious.victordrax.cve.CveLookupScreen() }
        composable("cve/{q}", listOf(navArgument("q") { type = NavType.StringType })) {
            com.victorious.victordrax.cve.CveLookupScreen(initialQuery = it.arguments?.getString("q").orEmpty())
        }
        composable("lite/tcp") { com.victorious.victordrax.lite.TcpConnectScreen(settings) { q -> nav.navigate("cve/${Uri.encode(q)}") } }
        composable("lite/http") { com.victorious.victordrax.lite.HttpTlsScreen(settings) }
        composable("lite/dns") { com.victorious.victordrax.lite.DnsLookupScreen(settings) }
        composable("engagement/{id}/export", listOf(navArgument("id") { type = NavType.LongType })) {
            com.victorious.victordrax.report.ReportExportScreen(it.arguments?.getLong("id") ?: 0)
        }
        composable("engagement/{id}/audit", listOf(navArgument("id") { type = NavType.LongType })) {
            com.victorious.victordrax.audit.AuditLogScreen(it.arguments?.getLong("id") ?: 0)
        }
        composable("engagement/{id}/scans", listOf(navArgument("id") { type = NavType.LongType })) {
            ScanListScreen(it.arguments?.getLong("id") ?: 0) { sid -> nav.navigate("scan/$sid") }
        }
        composable("scan/{id}", listOf(navArgument("id") { type = NavType.LongType })) { ScanDetailScreen(it.arguments?.getLong("id") ?: 0) }
        composable("workflows") { PlaybookListScreen { pid -> nav.navigate("playbook/$pid") } }
        composable("playbook/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            PlaybookScreen(it.arguments?.getLong("id") ?: 0, settings) { nav.popBackStack() }
        }
        composable("packages") { AfosScreen(settings) }
        composable("backup") { BackupScreen() }
        composable("beef") { BeefScreen(settings) }
        composable("manual") { ManualScreen(settings, go) }
        composable("mitm") { MitmScreen(settings) }
        composable("network") { NetworkScreen(settings) }
        composable("more") { MoreScreen(go) }
        composable("install") { InstallScreen(settings, repo) }
        composable("desktop") { DesktopScreen(settings) }
        composable("settings") {
            SettingsScreen(settings, repo, prefs, openSelfCheck = { nav.navigate("selfcheck") }) { nav.navigate("wireless") }
        }
        composable("selfcheck") { SelfCheckScreen(settings) }
        composable("about") { AboutScreen() }
        composable("schedules") { com.victorious.victordrax.schedule.ScheduleScreen(settings) }
        composable("wireless") { com.victorious.victordrax.pairing.WirelessPairingScreen() }
        composable("payload") { com.victorious.victordrax.tools.PayloadBuilderScreen(settings) }
    }
}

@Composable
fun MoreScreen(go: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GradientTitle("More")
        Text("Lite (No-Root) screens work without su, Shizuku, or the ANDRAX-NG core. Other tiles need Root / Core.",
            style = MaterialTheme.typography.bodySmall)
        listOf(
            MoreItem("TCP Connect Port Scanner", Icons.Default.Lan, "lite/tcp", true),
            MoreItem("HTTP/TLS Inspector", Icons.Default.Http, "lite/http", true),
            MoreItem("DNS Lookup Inspector", Icons.Default.Dns, "lite/dns", true),
            MoreItem("Offline CVE lookup", Icons.Default.Search, "cve", true),
            MoreItem("Self-check", Icons.Default.HealthAndSafety, "selfcheck", true),
            MoreItem("Manual / Help", Icons.Default.MenuBook, "manual", true),
            MoreItem("Backup & restore", Icons.Default.Lock, "backup", true),
            MoreItem("Settings", Icons.Default.Settings, "settings", true),
            MoreItem("About & legal", Icons.Default.Info, "about", true),
            MoreItem("Workflows", Icons.Default.PlaylistPlay, "workflows", false),
            MoreItem("Scan scheduler", Icons.Default.Schedule, "schedules", false),
            MoreItem("Packages (afos-ng)", Icons.Default.Inventory, "packages", false),
            MoreItem("Install environment", Icons.Default.Download, "install", false),
            MoreItem("Desktop (VNC)", Icons.Default.DesktopWindows, "desktop", false),
            MoreItem("BeEF-XSS control panel", Icons.Default.BugReport, "beef", false),
            MoreItem("Payload & listener builder", Icons.Default.Memory, "payload", false),
            MoreItem("MITM proxy console", Icons.Default.SwapHoriz, "mitm", false),
            MoreItem("Network discovery", Icons.Default.TravelExplore, "network", false),
        ).forEach { item ->
            Column {
                QuickTile(item.label, item.icon, Modifier.fillMaxWidth()) { go(item.route) }
                RequirementBadge(item.liteReady)
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: Settings,
    repo: SettingsRepo,
    prefs: Prefs,
    openSelfCheck: () -> Unit = {},
    openWireless: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember(settings.installPath) { mutableStateOf(settings.installPath) }
    var display by remember(settings.vncDisplay) { mutableStateOf(settings.vncDisplay) }
    var runDir by remember(settings.runOutputDir) { mutableStateOf(settings.runOutputDir) }
    var shizukuStatus by remember { mutableStateOf(ShizukuGate.status(ctx)) }
    DisposableEffect(Unit) {
        ShizukuGate.ensureHooked()
        val listener: (ShizukuStatus) -> Unit = { shizukuStatus = it }
        ShizukuGate.addStatusListener(listener)
        onDispose { ShizukuGate.removeStatusListener(listener) }
    }
    val snap = remember(settings.privilegeMode, shizukuStatus) { Privilege.snapshot(ctx, settings.privilegeMode) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        GradientTitle("Settings")
        Section("Operating mode") {
            val caps = remember(settings.operatingMode, settings.envInstalled, settings.installPath, shizukuStatus) {
                LiteCapabilities.read(ctx, settings)
            }
            val lite = LiteMode.isLite(settings.operatingMode, caps)
            Text(
                "Lite mode runs the built-in no-root toolkit with no su, Shizuku, or ANDRAX-NG core. " +
                    "Full mode is for a rooted or Shizuku phone with the core installed. Auto is the default.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(6.dp))
            OperatingMode.entries.forEach { m ->
                Row {
                    RadioButton(settings.operatingMode == m, { scope.launch { repo.setOperatingMode(m) } })
                    Column(Modifier.padding(top = 8.dp, end = 8.dp)) {
                        Text(m.label)
                        Text(m.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text(
                if (lite) "Active: Lite Mode (No-Root)" else "Active: Full mode (Root / Shizuku + ANDRAX-NG)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Section("Self-check") {
            Text(
                "Read-only checks for this phone: Android, root or Shizuku, VictorSuite, the ANDRAX-NG core, " +
                    "BusyBox, the root module, storage, schedules and nmap. Nothing is scanned and nothing is changed.",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(openSelfCheck, Modifier.padding(top = 8.dp)) { Text("Open self-check") }
        }
        Section("Theme") {
            AppTheme.entries.forEach { t ->
                Row { RadioButton(settings.theme == t, { scope.launch { repo.setTheme(t) } }); Text(t.label, Modifier.padding(top = 12.dp)) }
            }
        }
        Section("Privilege mode") {
            Text(
                "In-app elevated shell (installer, VNC, diagnostics). " +
                    "Chroot still needs uid 0 (su, or Shizuku via Sui).",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(6.dp))
            PrivilegeMode.entries.forEach { m ->
                Row {
                    RadioButton(settings.privilegeMode == m, { scope.launch { repo.setPrivilegeMode(m) } })
                    Column(Modifier.padding(top = 8.dp, end = 8.dp)) {
                        Text(m.label)
                        Text(m.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text(
                "Active backend: ${snap.backend.name}" +
                    (if (snap.canChroot) " · chroot OK" else " · chroot needs uid 0"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Section("Shizuku") {
            Text("Status: ${ShizukuGate.label(shizukuStatus)}")
            if (shizukuStatus == ShizukuStatus.GRANTED) {
                val uid = snap.shizukuUid
                Text(
                    "Server uid=$uid" + if (uid == 0) " (root / Sui)" else " (ADB shell — not full root)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (shizukuStatus) {
                    ShizukuStatus.NOT_INSTALLED ->
                        Button({ ShizukuGate.openDownload(ctx) }) { Text("Get Shizuku") }
                    ShizukuStatus.NOT_RUNNING, ShizukuStatus.PRE_V11 ->
                        Button({ ShizukuGate.openManager(ctx) }) { Text("Open Shizuku") }
                    ShizukuStatus.DENIED ->
                        Button({ ShizukuGate.requestPermission() }) { Text("Request permission") }
                    ShizukuStatus.GRANTED ->
                        OutlinedButton({ ShizukuGate.openManager(ctx) }) { Text("Open Shizuku") }
                }
                if (shizukuStatus == ShizukuStatus.DENIED || shizukuStatus == ShizukuStatus.NOT_RUNNING) {
                    TextButton({ shizukuStatus = ShizukuGate.status(ctx) }) { Text("Refresh") }
                }
            }
            TextButton(openWireless) { Text("Wireless debugging pairing helper →") }
            Text(
                "Shizuku is for AUTHORIZED testing on devices you own. " +
                    "Start it via Wireless debugging (helper above) or the Shizuku app.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Section("Install path") {
            OutlinedTextField(path, { path = it }, Modifier.fillMaxWidth(), singleLine = true, isError = !Validation.isSafePath(path))
            Button({ scope.launch { repo.setInstallPath(path) } }, enabled = Validation.isSafePath(path) && !settings.envInstalled) { Text("Save path") }
            if (settings.envInstalled) Text("Uninstall before changing the path.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Toolbox") {
            var toolbox by remember { mutableStateOf(ToolboxProbe.report()) }
            var victorSuite by remember { mutableStateOf(ToolboxProbe.victorSuiteInstalled(ctx)) }
            Text(
                "BusyBox and toybox already on this device. VictorDrax does not bundle BusyBox.",
                style = MaterialTheme.typography.bodySmall,
            )
            ToolboxStatus(toolbox, victorSuite)
            TextButton({
                toolbox = ToolboxProbe.report()
                victorSuite = ToolboxProbe.victorSuiteInstalled(ctx)
            }) { Text("Refresh") }
        }
        Section("VNC display") {
            OutlinedTextField(display, { display = it }, Modifier.fillMaxWidth(), singleLine = true, isError = !Validation.isVncDisplay(display))
            Button({ scope.launch { repo.setVncDisplay(display) } }, enabled = Validation.isVncDisplay(display)) { Text("Save display") }
        }
        Section("Run output capture") {
            Text("Shared folder where tool/workflow runs write their captured output. VictorSuite tees " +
                "stdout+stderr here and the app imports it into the run record. Must be reachable by both apps.",
                style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(runDir, { runDir = it }, Modifier.fillMaxWidth(), singleLine = true, isError = !Validation.isSafePath(runDir))
            Button({ scope.launch { repo.setRunOutputDir(runDir) } }, enabled = Validation.isSafePath(runDir)) { Text("Save folder") }
            Text("On a real device the app may need storage access to read it directly; otherwise use " +
                "“Import .log” on a run in Findings.", style = MaterialTheme.typography.bodySmall)
        }
        Section("Legal") {
            Text("Re-show the legal notice on next launch.")
            TextButton({ prefs.legalAccepted = false }) { Text("Reset acceptance") }
        }
    }
}

@Composable
fun AboutScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        GradientTitle("About")
        com.victorious.victordrax.ui.AppLogo(80.dp, Modifier.padding(vertical = 8.dp))
        Section("Legal notice") { Text(LEGAL_NOTICE) }
        Section("Credits") {
            Text("• ANDRAX — original by Weidsom Nascimento / The Cracker Technology\n" +
                "• ANDRAX-NG — SNAKE Security\n" +
                "• afos-ng — SNAKE Security, Apache License 2.0\n" +
                "• Terminal: VictorSuite (separate app, launched via intents)\n" +
                "• Shizuku / Sui — RikkaApps (optional elevated shell without full root)")
            LinkButton("github.com/snakesec", "https://github.com/snakesec")
            LinkButton("VictorSuite", "https://github.com/Victorious93/VictorSuite")
            LinkButton("Shizuku", "https://shizuku.rikka.app/")
        }
        Section("License") {
            Text("VictorDrax is licensed under the Apache License 2.0. " +
                "It is an independent launcher and is not affiliated with or endorsed by SNAKE Security.")
        }
        Section("Version") { Text(BuildConfig.VERSION_NAME) }
    }
}
