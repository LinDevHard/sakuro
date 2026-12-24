package com.rinwave.sakuro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalHostsTest {

    @Test
    fun recognizesTheLocalNetwork() {
        listOf(
            "192.168.1.10", "10.0.2.2", "172.16.0.1", "172.31.0.1", "100.64.0.1", "169.254.1.1",
            "nas", "NAS.local", "router.lan", "nas.home.arpa.", "[fe80::1]", "fd00::5",
        ).forEach { assertEquals(true, LocalHosts.matches(it), it) }
        listOf(
            "8.8.8.8", "172.32.0.1", "192.169.1.1", "100.128.0.1", "cloud.example.com", "[2001:db8::1]",
            "localhost", "127.0.0.1", "",
        ).forEach { assertEquals(false, LocalHosts.matches(it), it) }
    }

    @Test
    fun findsTheHostOfALink() {
        assertEquals("192.168.1.10", StreamUrl.hostOf("http://me:secret@192.168.1.10:8080/a.mkv?x=1"))
        assertEquals("[fe80::1]", StreamUrl.hostOf("https://[fe80::1]:8443/a.mkv"))
        assertEquals(null, StreamUrl.hostOf("content://media/1"))
    }
}
