package com.victorious.victordrax.install

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.data.SettingsRepo
import com.victorious.victordrax.privilege.Privilege
import com.victorious.victordrax.terminal.InstallVictorSuiteDialog
import com.victorious.victordrax.terminal.LaunchResult
import com.victorious.victordrax.terminal.VictorSuiteLauncher
import com.victorious.victordrax.terminal.rememberTerminalLaunchState
import com.victorious.victordrax.ui.LinkButton
import com.victorious.victordrax.ui.Section
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PortableInstallSection(settings: Settings, repo: SettingsRepo) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val launchState = rememberTerminalLaunchState()
    var tick by remember { mutableStateOf(0) }
    var found by remember { mutableStateOf<List<String>>(emptyList()) }
    var corePath by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageError by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    val snap = remember(settings.privilegeMode, tick) { Privilege.snapshot(ctx, settings.privilegeMode) }
    var toolbox by remember { mutableStateOf(ToolboxProbe.report()) }
    var victorSuite by remember { mutableStateOf(ToolboxProbe.victorSuiteInstalled(ctx)) }

    fun applyFound(paths: List<String>) {
        val picked = corePath?.takeIf { PortableCore.isSafeCorePath(it) && File(it).isFile }
        val merged = (paths + listOfNotNull(picked)).distinct().sorted()
        found = merged
        if (corePath != null && corePath in merged) return
        when (val choice = PortableCore.choose(merged)) {
            is PortableCore.CoreChoice.One -> {
                corePath = choice.path
                message = null
                messageError = false
            }
            is PortableCore.CoreChoice.Several -> {
                corePath = null
                messageError = false
                message = "Several *.tar.xz.cpt files found. Pick one."
            }
            PortableCore.CoreChoice.Missing -> {
                corePath = null
                messageError = true
                message = PortableCore.MISSING
            }
        }
    }

    fun rescan() {
        tick += 1
        toolbox = ToolboxProbe.report()
        victorSuite = ToolboxProbe.victorSuiteInstalled(ctx)
        applyFound(PortableScan.scan())
    }

    val askRead = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { rescan() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = PortableScan.displayName(ctx, uri)
        val path = PortableScan.resolve(uri, name)
        if (path == null || !File(path).isFile) {
            corePath = null
            messageError = true
            running = false
            message = if (path == null) PortableCore.UNRESOLVED_PICK else "Core file not found: $path"
        } else {
            corePath = path
            if (path !in found) found = (found + path).distinct().sorted()
            messageError = false
            message = null
        }
    }

    LaunchedEffect(Unit) { applyFound(PortableScan.scan()) }

    Section("Portable core") {
        Text(
            "ANDRAX-NG Portable is a zip from SNAKE Security (named like ANDRAX-Portablev*.zip). " +
                "Unzip it and copy the *.tar.xz.cpt core into the phone Download folder. " +
                "The zip also contains upstream andrax-ng.apk, which this app does not redistribute. " +
                "VictorSuite unpacks the core with its tar and xz into ${settings.installPath}. " +
                "That can take up to about an hour. Stay in the VictorSuite session until it finishes.",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            "Tool runs after install still need an authorized, in-scope engagement.",
            style = MaterialTheme.typography.bodySmall,
        )
        LinkButton("Official install and update docs", PortableCore.INSTALL_DOCS)
        LinkButton("SNAKE Security", PortableCore.OFFICIAL_SITE)
        LinkButton("andrax-base-files (AFOS config only, not the core)", PortableCore.BASE_FILES)
    }
    Section("This device") {
        Text(
            "Privilege: ${snap.backend.name}" + if (snap.canChroot) " · chroot OK" else " · chroot needs uid 0",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text("Install path: ${settings.installPath}", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(6.dp))
        ToolboxStatus(toolbox, victorSuite)
        TextButton(onClick = { rescan() }) { Text("Refresh status") }
    }
    Section("Core file") {
        if (found.isEmpty()) {
            Text("No *.tar.xz.cpt selected.", style = MaterialTheme.typography.bodySmall)
        } else {
            found.forEach { path ->
                Row {
                    RadioButton(selected = corePath == path, onClick = {
                        corePath = path
                        message = null
                        messageError = false
                    })
                    Text(path, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT <= 32 &&
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) !=
                    PackageManager.PERMISSION_GRANTED
                ) {
                    askRead.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                } else rescan()
            }) { Text("Scan Download") }
            OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }) { Text("Choose core file") }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val path = corePath
                if (path == null || !File(path).isFile) {
                    messageError = true
                    running = false
                    message = if (path == null) PortableCore.MISSING else "Core file not found: $path"
                    return@Button
                }
                when (val prepared = PortableCore.prepare(path, settings.installPath, snap.backend, snap.canChroot)) {
                    is PortableCore.Prepare.Blocked -> {
                        messageError = true
                        running = false
                        message = prepared.reason
                    }
                    is PortableCore.Prepare.Ready -> {
                        when (val result = VictorSuiteLauncher.launch(ctx, prepared.request)) {
                            LaunchResult.Sent -> {
                                messageError = false
                                running = true
                                message = "Unpack handed to VictorSuite. The session lists each file as it extracts. " +
                                    "Stay there until it finishes (up to about an hour). Then come back and tap Check install."
                            }
                            LaunchResult.NotInstalled -> launchState.showInstall = true
                            is LaunchResult.FellBack -> {
                                messageError = false
                                running = true
                                message = "${result.reason} VictorSuite opened and the unpack script is on the clipboard. " +
                                    "Paste it into a session and leave it running."
                            }
                            is LaunchResult.Rejected -> {
                                messageError = true
                                running = false
                                message = result.reason
                            }
                        }
                    }
                }
            },
            enabled = corePath != null,
        ) { Text("Unpack core in VictorSuite") }
        if (running) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "Progress is the VictorSuite session. This bar only means the unpack was handed off.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = {
            scope.launch {
                val cmd = runCatching { PortableCore.markerCommand(settings.installPath) }.getOrElse {
                    messageError = true
                    running = false
                    message = it.message ?: "Install path rejected."
                    return@launch
                }
                val result = Privilege.exec(settings.privilegeMode, cmd)
                if (result.code == 0 && result.out.contains("installed")) {
                    repo.setInstalled(true)
                    running = false
                    messageError = false
                    message = "Installed at ${settings.installPath}"
                } else if (result.code == 0 || result.code == 1) {
                    messageError = true
                    message = "Core marker not found at ${settings.installPath}. " +
                        "If VictorSuite is still extracting, leave that session open."
                } else {
                    messageError = true
                    message = "Could not check the install path (exit ${result.code}): ${result.out.take(300)}"
                }
            }
        }) { Text("Check install") }
        message?.let {
            Text(
                it,
                color = if (messageError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    InstallVictorSuiteDialog(launchState)
}
