package com.victorious.victordrax

import com.victorious.victordrax.data.ScopeAddressWarning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopeAddressWarningTest {
    @Test fun hostnameNoteSaysNameMatchCanLeaveTheRange() {
        val note = ScopeAddressWarning.HOSTNAME_NOTE
        assertTrue(note.contains("matched by name"))
        assertTrue(note.contains("outside the authorized range"))
    }

    @Test fun hostnameScopeDoesNotCoverAResolvedAddress() {
        val outside = ScopeAddressWarning.outsideAddresses(
            listOf("203.0.113.5"),
            listOf("example.com", "*.example.com"),
        )
        assertEquals(listOf("203.0.113.5"), outside)
    }

    @Test fun cidrAndExactIpCoverResolvedAddresses() {
        val scope = listOf("example.com", "10.0.0.0/24", "192.168.1.9")
        assertEquals(
            listOf("8.8.8.8"),
            ScopeAddressWarning.outsideAddresses(listOf("10.0.0.5", "8.8.8.8", "8.8.8.8", "not-an-ip"), scope),
        )
        assertTrue(ScopeAddressWarning.outsideAddresses(listOf("10.0.0.5", "192.168.1.9"), scope).isEmpty())
    }

    @Test fun warningNamesTheOutsideAddressAndAsksToContinue() {
        val msg = ScopeAddressWarning.warnForTarget("api.example.com", listOf("example.com", "10.0.0.0/24")) {
            listOf("8.8.8.8", "10.0.0.8")
        }
        assertTrue(msg!!.contains("8.8.8.8"))
        assertFalse(msg.contains("10.0.0.8"))
        assertTrue(msg.contains("Continue"))
        assertTrue(msg.contains("matched by name"))
    }

    @Test fun inRangeResolutionDoesNotWarn() {
        assertNull(ScopeAddressWarning.warnForTarget("db.example.com", listOf("10.0.0.0/24")) { listOf("10.0.0.5") })
        assertNull(ScopeAddressWarning.warnForTarget("host.example.com", listOf("192.168.1.9")) { listOf("192.168.1.9") })
    }

    @Test fun ipv6ResolutionUsesAFakeResolver() {
        val scope = listOf("example.com", "2001:db8::/32", "10.0.0.0/24")
        val fake = mapOf(
            "db.example.com" to listOf("2001:DB8::5", "10.0.0.5"),
            "edge.example.com" to listOf("2001:db8::8", "2001:db9::1"),
        )
        assertNull(ScopeAddressWarning.warnForTarget("db.example.com", scope) { fake[it].orEmpty() })
        val msg = ScopeAddressWarning.warnForTarget("https://edge.example.com/a", scope) { fake[it].orEmpty() }
        assertTrue(msg!!.contains("2001:db9::1"))
        assertFalse(msg.contains("2001:db8::8"))
        val assessed = ScopeAddressWarning.assess("edge.example.com", scope) { fake[it].orEmpty() }
        assertEquals(listOf("2001:db9::1"), assessed!!.outside)
    }

    @Test fun confirmedOutsideAddressDoesNotHoldALaterRun() {
        val scope = listOf("10.0.0.0/24")
        val resolved = listOf("8.8.8.8", "10.0.0.4")
        assertNull(ScopeAddressWarning.holdReason("lab.example.com", scope, resolved, listOf("8.8.8.8")))
        val fresh = ScopeAddressWarning.holdReason("lab.example.com", scope, listOf("8.8.8.8", "2001:db8::9"), listOf("8.8.8.8"))
        assertTrue(fresh!!.contains("2001:db8::9"))
        assertFalse(fresh.contains("8.8.8.8"))
        assertNull(ScopeAddressWarning.holdReason("10.0.0.4", scope, listOf("9.9.9.9"), emptyList()))
    }

    @Test fun ipTargetsAreNotResolvedAndFailuresDoNotBlock() {
        var called = false
        assertNull(ScopeAddressWarning.warnForTarget("10.0.0.5", listOf("10.0.0.0/24")) {
            called = true
            listOf("9.9.9.9")
        })
        assertFalse(called)
        assertNull(ScopeAddressWarning.warnForTarget("10.0.0.0/24", emptyList()) { error("should not resolve a CIDR") })
        assertNull(ScopeAddressWarning.warnForTarget("https://ok.example.com/a", listOf("10.0.0.0/24")) { emptyList() })
        assertNull(ScopeAddressWarning.warnForTarget("https://ok.example.com/a", listOf("10.0.0.0/24")) { error("dns down") })
    }
}
