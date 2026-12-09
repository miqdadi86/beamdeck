package com.beamdeck.phone.net

import android.util.Log
import com.beamdeck.core.ConnectedReceiver
import com.beamdeck.core.MsgType
import com.beamdeck.core.PlaybackState
import com.beamdeck.core.Protocol
import com.beamdeck.core.Role
import com.beamdeck.core.Secrets
import com.beamdeck.core.jsonObject
import com.beamdeck.core.parseJsonOrNull
import com.beamdeck.core.string
import com.beamdeck.phone.Hub
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/**
 * WebSocket hub: receivers (Android TV app or Smart TV browser) connect here,
 * pair with the 6-digit PIN and then receive control commands.
 */
class ControlServer(private val hub: Hub) {

    private var server: WebSocketServer? = null
    private val sockets = ConcurrentHashMap<String, WebSocket>()
    private val deviceTokens = ConcurrentHashMap<String, String>()

    fun start(port: Int) {
        if (server != null) return
        val ws = object : WebSocketServer(InetSocketAddress(port)) {
            override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
                conn.setAttachment("")
            }

            override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
                val deviceId = conn.getAttachment<String>() ?: return
                if (deviceId.isEmpty()) return
                if (sockets[deviceId] === conn) {
                    sockets.remove(deviceId)
                    deviceTokens.remove(deviceId)
                    hub.onReceiverDisconnected(deviceId)
                }
            }

            override fun onMessage(conn: WebSocket, message: String) {
                handle(conn, message)
            }

            override fun onMessage(conn: WebSocket, message: ByteBuffer) {
                // Receivers never send binary data to the phone.
            }

            override fun onError(conn: WebSocket?, ex: Exception) {
                Log.w(TAG, "ws error: ${ex.message}")
            }

            override fun onStart() {
                connectionLostTimeout = 30
            }
        }
        ws.isReuseAddr = true
        ws.start()
        server = ws
    }

    fun stop() {
        try {
            server?.stop(1000)
        } catch (e: Exception) {
            Log.w(TAG, "ws stop: ${e.message}")
        }
        server = null
        sockets.clear()
        deviceTokens.clear()
    }

    fun tokenFor(deviceId: String?): String? = deviceId?.let { deviceTokens[it] }

    fun send(deviceId: String, message: String): Boolean {
        val socket = sockets[deviceId] ?: return false
        return try {
            socket.send(message)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun broadcast(message: String) {
        sockets.values.forEach { socket ->
            try {
                socket.send(message)
            } catch (_: Exception) {
            }
        }
    }

    fun broadcastBinary(frame: ByteArray) {
        sockets.values.forEach { socket ->
            try {
                if (socket.isOpen) socket.send(ByteBuffer.wrap(frame))
            } catch (_: Exception) {
            }
        }
    }

    // -------------------------------------------------------------- handling

    private fun handle(conn: WebSocket, raw: String) {
        val message = parseJsonOrNull(raw) ?: return
        val deviceId = conn.getAttachment<String>().orEmpty()
        when (message.string("type")) {
            MsgType.HELLO -> handleHello(conn, message)

            MsgType.STATE -> {
                if (deviceId.isNotEmpty()) hub.onReceiverState(deviceId, PlaybackState.fromJson(message))
            }

            MsgType.PING -> conn.send(jsonObject("type" to MsgType.PONG).toString())

            MsgType.FILES_REQUEST -> {
                if (deviceId.isNotEmpty()) conn.send(filesMessage())
            }

            MsgType.ERROR -> Log.w(TAG, "receiver error: ${message.string("message")}")
        }
    }

    private fun handleHello(conn: WebSocket, message: JSONObject) {
        val providedToken = message.string("token")
        val providedPin = message.string("pin")
        val deviceId = message.string("deviceId").ifBlank { Secrets.newId() }
        val name = message.string("name").ifBlank { "شاشة" }.take(40)
        val role = message.string("role", Role.TV)
        val model = message.string("model")

        val token = when {
            hub.isValidToken(providedToken) -> providedToken
            Secrets.matches(hub.pin.value, providedPin) -> hub.issueToken()
            else -> {
                conn.send(
                    jsonObject(
                        "type" to MsgType.REJECTED,
                        "reason" to "pin",
                        "message" to "رمز الاقتران غير صحيح",
                    ).toString(),
                )
                conn.close(4001, "pairing failed")
                return
            }
        }

        sockets[deviceId]?.let { previous ->
            if (previous !== conn) runCatching { previous.close() }
        }
        sockets[deviceId] = conn
        deviceTokens[deviceId] = token
        conn.setAttachment(deviceId)

        conn.send(
            jsonObject(
                "type" to MsgType.WELCOME,
                "protocol" to Protocol.PROTOCOL_VERSION,
                "token" to token,
                "deviceId" to deviceId,
                "hubName" to hub.hubName.value,
                "hubId" to hub.hubId,
                "port" to hub.port.value,
                "files" to JSONArray().apply { hub.files.value.forEach { put(it.toJson()) } },
            ).toString(),
        )

        hub.onReceiverConnected(
            ConnectedReceiver(id = deviceId, name = name, role = role, model = model),
        )
    }

    private fun filesMessage(): String = jsonObject(
        "type" to MsgType.DEVICE_INFO,
        "files" to JSONArray().apply { hub.files.value.forEach { put(it.toJson()) } },
    ).toString()

    companion object {
        private const val TAG = "ControlServer"
    }
}
