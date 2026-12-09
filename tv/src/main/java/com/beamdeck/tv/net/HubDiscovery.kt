package com.beamdeck.tv.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.beamdeck.core.Protocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections

/** Finds BeamDeck hubs advertised as `_beamdeck._tcp` on the local network. */
class HubDiscovery(context: Context) {

    data class Hub(val name: String, val host: String, val port: Int)

    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val multicastLock = (context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as? WifiManager)
        ?.createMulticastLock("beamdeck-mdns-discovery")
    private val resolving: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val _hubs = MutableStateFlow<List<Hub>>(emptyList())
    val hubs = _hubs.asStateFlow()

    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        val manager = nsdManager ?: return
        if (listener != null) return
        try {
            multicastLock?.setReferenceCounted(false)
            multicastLock?.acquire()
        } catch (e: Exception) {
            Log.w(TAG, "multicast lock unavailable", e)
        }
        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "start discovery failed: $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                if (!info.serviceType.contains("beamdeck", ignoreCase = true)) return
                resolve(info)
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                _hubs.value = _hubs.value.filterNot { it.name == cleanName(info.serviceName) }
            }
        }
        listener = discovery
        try {
            manager.discoverServices(Protocol.MDNS_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
        } catch (e: Exception) {
            Log.w(TAG, "discovery failed", e)
            listener = null
        }
    }

    fun stop() {
        val current = listener ?: return
        listener = null
        try {
            nsdManager?.stopServiceDiscovery(current)
        } catch (_: Exception) {
        }
        try {
            if (multicastLock?.isHeld == true) multicastLock.release()
        } catch (_: Exception) {
        }
    }

    private fun resolve(info: NsdServiceInfo) {
        val manager = nsdManager ?: return
        val key = info.serviceName + info.serviceType
        if (!resolving.add(key)) return
        try {
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    resolving.remove(key)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    resolving.remove(key)
                    val host = serviceInfo.host?.hostAddress ?: return
                    val hub = Hub(cleanName(serviceInfo.serviceName), host, serviceInfo.port)
                    _hubs.value = _hubs.value.filterNot { it.host == hub.host && it.port == hub.port } + hub
                }
            })
        } catch (e: Exception) {
            resolving.remove(key)
            Log.w(TAG, "resolve failed", e)
        }
    }

    private fun cleanName(raw: String): String = raw.removePrefix("BeamDeck - ").ifBlank { "BeamDeck" }

    companion object {
        private const val TAG = "HubDiscovery"
    }
}
