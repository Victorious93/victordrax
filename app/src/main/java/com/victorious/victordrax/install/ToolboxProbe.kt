package com.victorious.victordrax.install

import android.content.Context
import com.victorious.victordrax.terminal.VictorSuiteLauncher
import java.io.File

/** Stat known toolbox paths. Another app's private files often come back missing; the unpack script checks again. */
object ToolboxProbe {
    fun victorSuiteInstalled(ctx: Context): Boolean = VictorSuiteLauncher.isAvailable(ctx)

    fun report(): PortableCore.Report = PortableCore.classify(existing())

    fun existing(): Set<String> =
        PortableCore.TOOLBOX_PATHS.filter { path -> runCatching { File(path).exists() }.getOrDefault(false) }.toSet()
}
