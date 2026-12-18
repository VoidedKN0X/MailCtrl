package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateHostsTest {
    @Test
    fun privateAddressesAndNames() {
        for (h in listOf(
            "127.0.0.1", "localhost", "10.0.0.5", "172.16.4.1", "172.31.255.255", listOf(192, 168, 1, 20).joinToString("."), "169.254.3.3",
            "100.64.0.1", "100.127.255.254", "[::1]", "::1", "[fd7a:115c:a1e0::1]", "fe80::1", "nas", "NAS",
            "memos.lan", "box.local", "server.home.arpa", "pi.internal", "phone.tailnet-1234.ts.net", "fritz.box".let { "nas.$it" },
        )) assertTrue(h, PrivateHosts.isPrivateHost(h))
    }

    @Test
    fun publicAddressesAndNames() {
        for (h in listOf(
            "8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.1.1", "100.63.0.1", "100.128.0.1", "1.2.3", "999.1.1.1",
            "example.org", "memos.example.com", "lan.example.org", "local.example", "[2001:db8::1]", "2a00:1450::1", "",
        )) assertFalse(h, PrivateHosts.isPrivateHost(h))
    }
}
