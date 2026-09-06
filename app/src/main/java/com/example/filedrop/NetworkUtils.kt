package com.example.filedrop

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * Local IP lookup that works for both a regular Wi-Fi connection and an Android personal
 * hotspot. We deliberately scan [NetworkInterface] rather than relying solely on
 * WifiManager.getConnectionInfo(), because when *this* phone is the hotspot, WifiManager
 * reports no "connection" at all — the IP only shows up on the ap/wlan interface.
 *
 * SECURITY: this must only ever return a Wi-Fi / hotspot / local-tether address. NanoHTTPD
 * binds to all interfaces, so if the phone is on mobile data (no Wi-Fi, no hotspot), the only
 * "non-loopback" interface up is the cellular one (rmnet*o turn on Wi-Fi/hotspot.
 */
object NetworkUtils {

    private val ALLOWED_INTERFACE_HINTS = listOf("wlan", "ap", "swlan", "softap", "rndis")

    fun getLocalIpAddress(): String? {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                if (ALLOWED_INTERFACE_HINTS.none { hint -> name.contains(hint) }) continue
                val addresses = Collections.list(intf.inetAddresses)
                val ipv4 = addresses.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }
                val address = ipv4?.hostAddress
                if (!address.isNullOrBlank()) return address
            }
        } catch (_: Exception) {
            return null
        }
        return null
    }

    fun isNetworkAvailable(): Boolean = getLocalIpAddress() != null
}
