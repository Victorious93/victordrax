package com.victorious.victordrax

import com.victorious.victordrax.data.Scope
import org.junit.Assert.*
import org.junit.Test

class ScopeTest {
    private val scope = listOf("10.0.0.0/24", "example.com", "*.lab.test", "192.168.1.5")

    @Test fun hostExtraction() {
        assertEquals("example.com", Scope.hostOf("https://example.com:8443/a?b=1"))
        assertEquals("10.0.0.7", Scope.hostOf("10.0.0.7:22"))
        assertEquals("host.lab.test", Scope.hostOf("HOST.lab.test"))
    }
    @Test fun inScopeCases() {
        assertTrue(Scope.inScope("10.0.0.200", scope))
        assertTrue(Scope.inScope("https://example.com/login", scope))
        assertTrue(Scope.inScope("api.example.com", scope))
        assertTrue(Scope.inScope("a.lab.test", scope))
        assertTrue(Scope.inScope("192.168.1.5", scope))
    }
    @Test fun outOfScopeRefused() {
        assertFalse(Scope.inScope("10.0.1.1", scope))
        assertFalse(Scope.inScope("evil-example.com", scope))
        assertFalse(Scope.inScope("example.com.evil.net", scope))
        assertFalse(Scope.inScope("lab.test.evil.net", scope))
        assertFalse(Scope.inScope("192.168.1.6", scope))
        assertFalse(Scope.inScope("10.0.0.5", emptyList()))
    }

    // --- batch-2 scope validation API ---
    @Test fun syntax() {
        assertTrue(Scope.isIpv4("10.0.0.1")); assertFalse(Scope.isIpv4("10.0.0.256")); assertFalse(Scope.isIpv4("01.2.3.4"))
        assertTrue(Scope.isCidr("10.0.0.0/24")); assertFalse(Scope.isCidr("10.0.0.0/33"))
        assertTrue(Scope.isHostname("app.example.com")); assertFalse(Scope.isHostname("bad_host!"))
        assertFalse(Scope.isValidTarget("10.0.0.1; rm -rf /"))
    }

    @Test fun ipv6SyntaxAndNormalize() {
        assertTrue(Scope.isIpv6("2001:db8::1"))
        assertTrue(Scope.isIpv6("::1"))
        assertTrue(Scope.isIpv6("[2001:db8::1]"))
        assertFalse(Scope.isIpv6("2001:db8::1%eth0"))
        assertFalse(Scope.isIpv6("2001:db8::1/64"))
        assertFalse(Scope.isHostname("::1"))
        assertTrue(Scope.isIpv6Cidr("2001:db8::/32"))
        assertTrue(Scope.isCidr("2001:DB8::/32"))
        assertFalse(Scope.isCidr("2001:db8::/129"))
        assertFalse(Scope.isValidScopeEntry(":::1"))
        assertEquals("2001:db8::1", Scope.canonicalIp("2001:0DB8:0000:0000:0000:0000:0000:0001"))
        assertEquals("::1", Scope.canonicalIp("::1"))
        assertEquals("::", Scope.canonicalIp("::"))
        assertEquals("::ffff:c000:201", Scope.canonicalIp("::ffff:192.0.2.1"))
        assertEquals("1::2:0:0:0", Scope.canonicalIp("1:0:0:0:2:0:0:0"))
        assertEquals("2001:db8:0:1::1", Scope.canonicalIp("2001:db8:0:1:0:0:0:1"))
        assertEquals("2001:db8::1", Scope.normalizeScopeEntry("[2001:DB8::1]"))
        assertEquals("2001:db8::/64", Scope.normalizeScopeEntry("2001:DB8::1/64"))
        assertEquals("example.com", Scope.normalizeScopeEntry("Example.COM"))
        assertEquals("*.lab.test", Scope.normalizeScopeEntry("*.Lab.TEST"))
        assertEquals("10.0.0.1", Scope.normalizeScopeEntry("10.0.0.1"))
        val normalized = Scope.normalizeScopeText("2001:DB8::1\n\nbad host!\n10.0.0.0/24")
        assertEquals(listOf("bad host!"), normalized.invalid)
        val ok = Scope.normalizeScopeText("2001:DB8::1\nExample.COM\n")
        assertTrue(ok.invalid.isEmpty())
        assertEquals("2001:db8::1\nexample.com", ok.text)
    }

    @Test fun ipv6InScope() {
        val s = listOf("2001:db8::/32", "fe80::1", "10.0.0.0/24")
        assertTrue(Scope.targetInScope("2001:db8::1", s))
        assertTrue(Scope.targetInScope("2001:DB8:1::5", s))
        assertTrue(Scope.targetInScope("FE80:0:0:0:0:0:0:1", s))
        assertTrue(Scope.targetInScope("2001:db8:1::/48", s))
        assertTrue(Scope.inScope("https://[2001:db8::5]:443/a", s))
        assertTrue(Scope.inScope("[fe80::1]:22", s))
        assertFalse(Scope.targetInScope("2001:db9::1", s))
        assertFalse(Scope.targetInScope("2001:db8::/16", s))
        assertFalse(Scope.targetInScope("::ffff:10.0.0.5", s))
        assertFalse(Scope.targetInScope("10.0.0.5", listOf("2001:db8::/32")))
        assertTrue(Scope.targetInScope("::ffff:192.0.2.1", listOf("::ffff:0:0/96")))
        assertTrue(Scope.isValidScopeEntry("2001:db8::1"))
        assertTrue(Scope.isValidTarget("2001:db8::/64"))
    }
    @Test fun inScope() {
        val s = listOf("10.0.0.0/24", "192.168.1.10", "example.com")
        assertTrue(Scope.targetInScope("10.0.0.77", s))
        assertFalse(Scope.targetInScope("10.0.1.1", s))
        assertTrue(Scope.targetInScope("192.168.1.10", s)); assertFalse(Scope.targetInScope("192.168.1.11", s))
        assertTrue(Scope.targetInScope("WWW.Example.com", s)); assertFalse(Scope.targetInScope("example.com.evil.net", s))
        assertFalse(Scope.targetInScope("notexample.com", s))
        assertTrue(Scope.targetInScope("10.0.0.128/25", s)); assertFalse(Scope.targetInScope("10.0.0.0/16", s))
        assertFalse(Scope.targetInScope("10.0.0.1", emptyList()))
    }
}
