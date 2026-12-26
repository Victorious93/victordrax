package com.victorious.victordrax.lite

import android.content.Context
import com.victorious.victordrax.data.Root
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.install.PortableCore
import com.victorious.victordrax.shizuku.ShizukuGate
import com.victorious.victordrax.shizuku.ShizukuStatus
import java.io.File

/** Reads live su / Shizuku / core facts for [LiteMode]. */
object LiteCapabilities {
    fun read(ctx: Context, settings: Settings): DeviceCapabilities {
        ShizukuGate.ensureHooked()
        val marker = settings.installPath.trimEnd('/') + "/" + PortableCore.MARKER
        val coreFile = runCatching { File(marker).isFile }.getOrDefault(false)
        return DeviceCapabilities(
            suPresent = Root.suBinaryPresent(),
            shizukuGranted = ShizukuGate.status(ctx) == ShizukuStatus.GRANTED,
            coreAvailable = settings.envInstalled || coreFile,
        )
    }
}
