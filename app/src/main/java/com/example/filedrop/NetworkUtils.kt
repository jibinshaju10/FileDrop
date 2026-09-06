package com.example.filedrop

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * Local IP lookup that works for both a regular Wi-Fi connection and an Android personal
 * hotspot. We deliberately scan [NetworkInterface] rather than relying solely on
 * WifiManager.getConnectionInfo(), because when *this* phone is the hotspot, WifiManager
 * reports no "connection" at all — the IP only shows up on the ap/wlan interface.
 */
object NetworkUtils {

    private val PREFERRED_INTERFACE_HINTS = listOf("wlan", "ap", "swlan", "softap", "rndis")

    fun getLocalIpAddress(): String? {
        val candidates = mutableListOf<Pair<String, String>>() // interfaceName to address
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addresses = Collections.list(intf.inetAddresses)
                for (addr in addresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        candidates.add(intf.name.lowercase() to addr.hostAddress.orEmpty())
                    }
                }
            }
        } catch (_: Exception) {
            return null
        }

        // Prefer Wi-Fi / hotspot-shaped interface names; fall back to anything non-loopback.
        val preferred = candidates.firstOrNull { (name, _) ->
            PREFERRED_INTERFACE_HINTS.any { hint -> name.contains(hint) }
        }
        return (preferred ?: candidates.firstOrNull())?.second?.takeIf { it.isNotBlank() }
    }

    fun isNetworkAvailable(): Boolean = getLocalIpAddress() != null
}
