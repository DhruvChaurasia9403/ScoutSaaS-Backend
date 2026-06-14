package com.veloraa.intelligence.internal;

import org.junit.jupiter.api.Test;

import java.net.InetAddress;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure, context-free coverage of the SSRF address classifier (the security-critical
 * ranges added in the hardening pass): RFC1918, loopback, link-local/metadata,
 * any-local, CGNAT (100.64.0.0/10), IPv6 ULA (fc00::/7), and IPv4-mapped IPv6 forms
 * must be blocked; genuine public unicast must be allowed.
 */
class SiteFetcherSsrfTest {

    private static boolean blocked(String literalIp) throws Exception {
        return SiteFetcher.isBlocked(InetAddress.getByName(literalIp));
    }

    @Test
    void blocksPrivateLocalAndInternalRanges() throws Exception {
        assertTrue(blocked("127.0.0.1"), "IPv4 loopback");
        assertTrue(blocked("10.0.0.5"), "RFC1918 10/8");
        assertTrue(blocked("192.168.1.1"), "RFC1918 192.168/16");
        assertTrue(blocked("172.16.0.1"), "RFC1918 172.16/12");
        assertTrue(blocked("169.254.169.254"), "link-local / cloud metadata IP");
        assertTrue(blocked("0.0.0.0"), "any-local");
        assertTrue(blocked("100.64.0.1"), "CGNAT 100.64/10 lower bound");
        assertTrue(blocked("100.127.255.255"), "CGNAT 100.64/10 upper bound");
        assertTrue(blocked("::1"), "IPv6 loopback");
        assertTrue(blocked("fc00::1"), "IPv6 ULA fc00::/8");
        assertTrue(blocked("fd00::1"), "IPv6 ULA fd00::/8");
        assertTrue(blocked("fe80::1"), "IPv6 link-local");
        assertTrue(blocked("::ffff:127.0.0.1"), "IPv4-mapped loopback");
        assertTrue(blocked("::ffff:10.0.0.1"), "IPv4-mapped RFC1918");
    }

    @Test
    void allowsPublicUnicastAddresses() throws Exception {
        assertFalse(blocked("8.8.8.8"), "public IPv4");
        assertFalse(blocked("1.1.1.1"), "public IPv4");
        assertFalse(blocked("99.84.0.1"), "public IPv4 just below CGNAT block");
        assertFalse(blocked("101.0.0.1"), "public IPv4 just above CGNAT block");
        assertFalse(blocked("2001:4860:4860::8888"), "public IPv6 (Google DNS)");
    }
}
