package com.filedrop

import com.filedrop.NetworkUtils.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress

class NetworkUtilsTest {

    private fun select(vararg interfaces: Pair<String, String>, excluded: Set<String> = emptySet()) =
        NetworkUtils.selectAddress(
            interfaces.map { (name, ip) -> Candidate(name, InetAddress.getByName(ip)) },
            excluded
        )

    @Test
    fun `hotspot is used while mobile data is on`() {
        for (hotspot in listOf("wlan0", "wlan1", "ap0", "swlan0", "softap0", "ap_br_wlan0", "br0")) {
            assertEquals(
                hotspot, "192.168.43.1",
                select("rmnet_data0" to "49.36.10.20", hotspot to "192.168.43.1")
            )
        }
    }

    @Test
    fun `public addresses are never used`() {
        assertNull(select("wlan0" to "49.36.10.20"))
        assertNull(select("ap0" to "100.72.1.5")) // carrier-grade NAT
        assertNull(select("v4-wlan0" to "192.0.0.4")) // IPv4-over-IPv6 translation
    }

    @Test
    fun `mobile data is never used even with a private address`() {
        assertNull(select("rmnet_data0" to "10.20.30.40"))
        assertNull(select("ccmni0" to "10.20.30.40"))
        assertNull(select("rmnet_ap0" to "10.20.30.40"))
        assertNull(select("wlan5" to "10.20.30.40", excluded = setOf("wlan5")))
    }

    @Test
    fun `hotspot is preferred over a Wi-Fi connection`() {
        assertEquals("10.118.5.1", select("wlan0" to "192.168.1.7", "ap0" to "10.118.5.1"))
        assertEquals("10.118.5.1", select("wlan0" to "192.168.1.7", "wlan2" to "10.118.5.1"))
    }

    @Test
    fun `plain Wi-Fi works and no network gives null`() {
        assertEquals("192.168.1.7", select("wlan0" to "fe80::1", "wlan0" to "192.168.1.7"))
        assertNull(select())
    }
}
