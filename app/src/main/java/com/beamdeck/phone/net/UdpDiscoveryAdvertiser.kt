package com.beamdeck.phone.net

import android.util.Log
import com.beamdeck.core.Protocol
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Broadcast fallback for TVs whose Android 5 NSD implementation is unreliable. */
class UdpDiscoveryAdvertiser(
    private val name: String,
    private val port: Int,
) {
    @Volatile private var running = false
    private var worker: Thread? = null

    fun start() {
        if (running) return
        running = true
        worker = Thread({ loop() }, "beamdeck-udp-discovery").also { it.isDaemon = true; it.start() }
    }

    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    private fun loop() {
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val address = InetAddress.getByName("255.255.255.255")
                val bytes = JSONObject()
                    .put("service", "beamdeck")
                    .put("name", name)
                    .put("port", port)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
                while (running) {
                    socket.send(DatagramPacket(bytes, bytes.size, address, Protocol.DISCOVERY_UDP_PORT))
                    Thread.sleep(2000L)
                }
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            Log.w(TAG, "UDP discovery stopped", e)
        }
    }

    companion object { private const val TAG = "UdpDiscovery" }
}
