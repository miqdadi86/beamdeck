package com.beamdeck.tv.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import com.beamdeck.core.Protocol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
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
    private var udpSocket: DatagramSocket? = null
    private var udpThread: Thread? = null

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
        startUdpFallback()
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
        udpThread?.interrupt()
        udpThread = null
        try { udpSocket?.close() } catch (_: Exception) { }
        udpSocket = null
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

    private fun startUdpFallback() {
        if (udpThread != null) return
        udpThread = Thread({
            try {
                DatagramSocket(null).also {
                    it.reuseAddress = true
                    it.bind(InetSocketAddress(Protocol.DISCOVERY_UDP_PORT))
                    udpSocket = it
                }.use { socket ->
                    val buffer = ByteArray(1024)
                    while (!Thread.currentThread().isInterrupted) {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val json = runCatching {
                            JSONObject(String(packet.data, packet.offset, packet.length, Charsets.UTF_8))
                        }.getOrNull() ?: continue
                        if (json.optString("service") != "beamdeck") continue
                        val host = packet.address?.hostAddress ?: continue
                        val port = json.optInt("port", Protocol.DEFAULT_CONTROL_PORT)
                        val hub = Hub(json.optString("name", "BeamDeck"), host, port)
                        _hubs.value = _hubs.value.filterNot { it.host == host && it.port == port } + hub
                    }
                }
            } catch (_: InterruptedException) {
            } catch (e: Exception) {
                if (listener != null) Log.w(TAG, "UDP discovery failed", e)
            }
        }, "beamdeck-udp-listener").also { it.isDaemon = true; it.start() }
    }

    companion object {
        private const val TAG = "HubDiscovery"
    }
}
