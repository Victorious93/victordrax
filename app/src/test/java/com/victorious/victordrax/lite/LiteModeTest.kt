package com.victorious.victordrax.lite

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.victorious.victordrax.data.SettingsRepo
import com.victorious.victordrax.tools.ToolCatalog
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

class LiteModeTest {
    private val none = DeviceCapabilities()
    private val full = DeviceCapabilities(suPresent = true, coreAvailable = true)
    private val shizukuCore = DeviceCapabilities(shizukuGranted = true, coreAvailable = true)

    @Test fun autoEntersLiteWhenRootShizukuAndCoreAreMissing() {
        assertTrue(LiteMode.isLite(OperatingMode.AUTO, none))
        assertTrue(LiteMode.isLite(OperatingMode.AUTO, DeviceCapabilities(suPresent = true)))
        assertTrue(LiteMode.isLite(OperatingMode.AUTO, DeviceCapabilities(coreAvailable = true)))
        assertFalse(LiteMode.isLite(OperatingMode.AUTO, full))
        assertFalse(LiteMode.isLite(OperatingMode.AUTO, shizukuCore))
    }

    @Test fun settingsOverrideWinsOverAuto() {
        assertTrue(LiteMode.isLite(OperatingMode.LITE, full))
        assertFalse(LiteMode.isLite(OperatingMode.FULL, none))
        assertNotNull(LiteMode.bannerText(OperatingMode.AUTO, none))
        assertNull(LiteMode.bannerText(OperatingMode.AUTO, full))
        assertTrue(LiteMode.bannerText(OperatingMode.LITE, full)!!.contains("Lite Mode (No-Root)"))
    }

    @Test fun catalogLabelsAndLiteFilter() {
        val text = listOf("src/main/assets/tools.json", "app/src/main/assets/tools.json").map(::File).first { it.exists() }.readText()
        val tools = ToolCatalog.parse(text).tools
        val lite = tools.filter { it.liteReady }
        assertEquals(setOf("tcp-connect", "http-tls", "dns-lookup"), lite.map { it.id }.toSet())
        lite.forEach {
            assertEquals("Lite (No-Root)", ToolCatalog.requirementLabel(it))
            assertTrue(it.liteRoute.startsWith("lite/"))
        }
        val nmap = tools.first { it.id == "nmap" }
        assertFalse(nmap.liteReady)
        assertEquals("Needs Root / Core", ToolCatalog.requirementLabel(nmap))
        val onlyLite = ToolCatalog.filter(tools, "", null, emptySet(), false, liteOnly = true)
        assertTrue(onlyLite.isNotEmpty())
        assertTrue(onlyLite.all { it.liteReady })
        assertTrue(ToolCatalog.filter(tools, "dns", null, emptySet(), false, liteOnly = true).any { it.id == "dns-lookup" })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OperatingModeSettingsTest {
    @Test fun defaultIsAutoAndPersistsOverride() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepo(ctx)
        assertEquals(OperatingMode.AUTO, repo.current().operatingMode)
        repo.setOperatingMode(OperatingMode.LITE)
        assertEquals(OperatingMode.LITE, repo.current().operatingMode)
        repo.setOperatingMode(OperatingMode.FULL)
        assertEquals(OperatingMode.FULL, repo.current().operatingMode)
        repo.setOperatingMode(OperatingMode.AUTO)
        assertEquals(OperatingMode.AUTO, repo.current().operatingMode)
    }
}
