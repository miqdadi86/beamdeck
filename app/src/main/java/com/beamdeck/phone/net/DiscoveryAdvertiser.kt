package com.beamdeck.phone.net

import android.content.Context
import android.net.wifi.WifiManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.beamdeck.core.Discovery
import com.beamdeck.core.Protocol

/** Advertises the hub as `_beamdeck._tcp` so TVs can find it automatically. */
class DiscoveryAdvertiser(
    context: Context,
    private var hubName: String,
    private val port: Int,
) {

    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val multicastLock = (context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as? WifiManager)
        ?.createMulticastLock("beamdeck-mdns-advertiser")
    private var listener: NsdManager.RegistrationListener? = null
    private var udp: UdpDiscoveryAdvertiser? = null

    fun register() {
        val manager = nsdManager ?: return
        unregister()
        try {
            multicastLock?.setReferenceCounted(false)
            multicastLock?.acquire()
        } catch (e: Exception) {
            Log.w(TAG, "multicast lock unavailable", e)
        }
        val info = NsdServiceInfo().apply {
            serviceName = Discovery.serviceName(hubName)
            serviceType = Protocol.MDNS_SERVICE_TYPE
            setPort(port)
            setAttribute("version", "1")
        }
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "advertising as ${info.serviceName}")
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "registration failed: $errorCode")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        listener = registration
        try {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
        } catch (e: Exception) {
            Log.w(TAG, "registerService failed", e)
        }
        udp = UdpDiscoveryAdvertiser(hubName, port).also { it.start() }
    }

    fun updateName(newName: String) {
        if (newName == hubName) return
        hubName = newName
        register()
    }

    fun unregister() {
        val current = listener ?: return
        listener = null
        try {
            nsdManager?.unregisterService(current)
        } catch (e: Exception) {
            Log.w(TAG, "unregister failed", e)
        }
        try {
            if (multicastLock?.isHeld == true) multicastLock.release()
        } catch (_: Exception) {
        }
        udp?.stop()
        udp = null
    }

    companion object {
        private const val TAG = "DiscoveryAdvertiser"
    }
}
