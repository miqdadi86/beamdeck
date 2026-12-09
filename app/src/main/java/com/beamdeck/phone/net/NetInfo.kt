package com.beamdeck.phone.net

import android.content.Context
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.net.NetworkInterface

object NetInfo {

    /** Best-effort LAN IPv4 of the phone (Wi-Fi first, then any site-local NIC). */
    fun localIpv4(context: Context): String? {
        wifiAddress(context)?.let { return it }
        return try {
            NetworkInterface.getNetworkInterfaces()
                ?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.toList() }
                ?.filterIsInstance<Inet4Address>()
                ?.firstOrNull { it.isSiteLocalAddress }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun wifiAddress(context: Context): String? = try {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val ip = wifi?.connectionInfo?.ipAddress ?: 0
        if (ip == 0) {
            null
        } else {
            "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
        }
    } catch (_: Exception) {
        null
    }
}
