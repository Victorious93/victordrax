package com.victorious.victordrax.tools

import com.victorious.victordrax.db.Engagement
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ToolLaunchGateTest {
    private val now = 5_000L
    private fun eng(
        who: String = "Ann",
        date: Long = 1L,
        doc: String = "content://doc",
        ends: Long? = 9_000_000_000_000L,
    ) = Engagement(
        name = "Lab", client = "C", scope = "10.0.0.0/24",
        authorizedBy = who, authorizedDate = date, authDocUri = doc, authorizationEndsAt = ends,
    )

    @Test fun requiresACompleteAuthorizationRecord() {
        assertTrue(ToolLaunchGate.denial(null, now)!!.contains("No active engagement"))
        assertTrue(ToolLaunchGate.denial(eng(who = ""), now)!!.contains("no complete authorization"))
        assertTrue(ToolLaunchGate.denial(eng(date = 0L), now)!!.contains("no complete authorization"))
        assertTrue(ToolLaunchGate.denial(eng(doc = ""), now)!!.contains("no complete authorization"))
        assertTrue(ToolLaunchGate.denial(eng(ends = null), now)!!.contains("end date"))
        assertTrue(ToolLaunchGate.denial(eng(ends = 1_000L), now)!!.contains("expired"))
        assertNull(ToolLaunchGate.denial(eng(), now))
    }

    @Test fun toolDetailHasNoAuthorizationOverride() {
        val src = File("src/main/java/com/victorious/victordrax/tools/ToolScreens.kt").readText()
        assertFalse(src.contains("I am authorized"))
        assertTrue(src.contains("ToolLaunchGate.denial"))
    }
}
