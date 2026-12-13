package com.victorious.victordrax.install

import android.content.Context
import com.victorious.victordrax.terminal.VictorSuiteLauncher
import java.io.File

/** Stat known toolbox paths. Another app's private files often come back missing; the unpack script checks again. */
object ToolboxProbe {
    fun victorSuiteInstalled(ctx: Context): Boolean = VictorSuiteLauncher.isAvailable(ctx)

    fun report(): PortableCore.Report = PortableCore.classify(existing())

    private fun existing(): Set<String> {
        val candidates = PortableCore.BUSYBOX_CANDIDATES + listOf(
            "/system/bin/toybox",
            "/system/bin/tar",
            PortableCore.VICTOR_SUITE_TAR,
            PortableCore.VICTOR_SUITE_XZ,
        )
        return candidates.filter { path -> runCatching { File(path).exists() }.getOrDefault(false) }.toSet()
    }
}
