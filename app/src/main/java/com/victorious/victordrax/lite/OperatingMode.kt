package com.victorious.victordrax.lite

/** How the operator wants VictorDrax to present Full vs Lite (No-Root) mode. */
enum class OperatingMode(val label: String, val description: String) {
    AUTO(
        "Auto",
        "Enter Lite mode when root, Shizuku, and the ANDRAX-NG core are not all available.",
    ),
    FULL(
        "Full (Root / Shizuku + ANDRAX-NG)",
        "Always present Full mode. Tools that need the core still fail if it is missing.",
    ),
    LITE(
        "Lite (No-Root)",
        "Always present Lite mode. Built-in no-root tools stay available.",
    ),
}

/** Live facts used to decide Auto Lite vs Full. */
data class DeviceCapabilities(
    val suPresent: Boolean = false,
    val shizukuGranted: Boolean = false,
    val coreAvailable: Boolean = false,
)

/**
 * Pure Lite / Full decision. Auto enters Lite unless an elevated backend (su or Shizuku)
 * and the ANDRAX-NG core are both present. Explicit Full or Lite overrides Auto.
 */
object LiteMode {
    const val LITE_LABEL = "Lite (No-Root)"
    const val FULL_LABEL = "Needs Root / Core"

    fun fullReady(caps: DeviceCapabilities): Boolean =
        (caps.suPresent || caps.shizukuGranted) && caps.coreAvailable

    fun isLite(mode: OperatingMode, caps: DeviceCapabilities): Boolean = when (mode) {
        OperatingMode.LITE -> true
        OperatingMode.FULL -> false
        OperatingMode.AUTO -> !fullReady(caps)
    }

    fun bannerText(mode: OperatingMode, caps: DeviceCapabilities): String? {
        if (!isLite(mode, caps)) return null
        val why = when (mode) {
            OperatingMode.LITE -> "Lite mode is selected in Settings."
            OperatingMode.AUTO -> "Root, Shizuku, or the ANDRAX-NG core is not available."
            OperatingMode.FULL -> return null
        }
        return "Lite Mode (No-Root). $why Built-in tools run on this phone with no su, Shizuku, or ANDRAX-NG core. Authorized testing only."
    }

    fun requirementLabel(liteReady: Boolean): String = if (liteReady) LITE_LABEL else FULL_LABEL
}
