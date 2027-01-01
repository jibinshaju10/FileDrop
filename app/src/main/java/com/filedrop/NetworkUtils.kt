package com.filedrop

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

/**
 * Local IP lookup that works for both a regular Wi-Fi connection and an Android personal
 * hotspot. We deliberately scan [NetworkInterface] rather than relying solely on
 * WifiManager.getConnectionInfo(), because when *this* phone is the hotspot, WifiManager
 * reports no "connection" at all — the IP only shows up on the ap/wlan interface.
 *
 * SECURITY: this must only ever return a Wi-Fi / hotspot / local-tether address. NanoHTTPD
 * binds to all interfaces, and with the hotspot on, the mobile-data interface is up at the
 * same time. An address is therefore only used if its interface is not one Android reports as
 * mobile data or VPN, has a known Wi-Fi/hotspot/tether name, and the address is private.
 */
object NetworkUtils {

    data class Candidate(val interfaceName: String, val address: InetAddress)

    // Matched against the start of the name: a looser "contains" check lets others through.
    private val HOTSPOT_NAME = Regex("^(swlan|softap|ap(\\d|_|$)|wlan[1-9]|wifi_br|br(\\d|-)).*")
    private val WIFI_NAME = Regex("^(wlan|wifi).*")
    private val TETHER_NAME = Regex("^(rndis|ncm|bt-pan).*")

    fun getLocalIpAddress(context: Context): String? = try {
        val candidates = Collections.list(NetworkInterface.getNetworkInterfaces())
            .filter { it.isUp && !it.isLoopback }
            .flatMap { intf -> Collections.list(intf.inetAddresses).map { Candidate(intf.name, it) } }
        selectAddress(candidates, mobileAndVpnInterfaces(context))
    } catch (_: Exception) {
        null
    }

    /** Picks the address nearby devices can reach, preferring the phone's own hotspot. */
    internal fun selectAddress(candidates: List<Candidate>, excludedInterfaces: Set<String>): String? =
        candidates
            .filter { it.interfaceName !in excludedInterfaces }
            // Site-local means 10.x, 172.16-31.x or 192.168.x, so never a public address.
            .filter { it.address is Inet4Address && it.address.isSiteLocalAddress }
            .mapNotNull { candidate -> rank(candidate.interfaceName)?.let { it to candidate } }
            .minByOrNull { (rank, _) -> rank }
            ?.second?.address?.hostAddress

    private fun rank(interfaceName: String): Int? {
        val name = interfaceName.lowercase()
        return when {
            HOTSPOT_NAME.matches(name) -> 0
            WIFI_NAME.matches(name) -> 1
            TETHER_NAME.matches(name) -> 2
            else -> null
        }
    }

    @Suppress("DEPRECATION") // allNetworks: the callback replacement is overkill for a one-off read
    private fun mobileAndVpnInterfaces(context: Context): Set<String> {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return emptySet()
        return manager.allNetworks.mapNotNull { network ->
            val capabilities = manager.getNetworkCapabilities(network) ?: return@mapNotNull null
            val isMobileOrVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (isMobileOrVpn) manager.getLinkProperties(network)?.interfaceName else null
        }.toSet()
    }
}
