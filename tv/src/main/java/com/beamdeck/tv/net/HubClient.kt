package com.beamdeck.tv.net

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.beamdeck.core.MsgType
import com.beamdeck.core.PlaybackState
import com.beamdeck.core.Protocol
import com.beamdeck.core.Role
import com.beamdeck.core.Secrets
import com.beamdeck.core.bool
import com.beamdeck.core.double
import com.beamdeck.core.int
import com.beamdeck.core.jsonObject
import com.beamdeck.core.long
import com.beamdeck.core.parseJsonOrNull
import com.beamdeck.core.string
import com.beamdeck.tv.install.ApkInstaller
import com.beamdeck.tv.input.RemoteAccessibilityService
import com.beamdeck.tv.mirror.MirrorSink
import com.beamdeck.tv.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Persistent link to the phone hub. Reconnects are handled by the UI; this class
 * owns the socket, the handshake and the command routing.
 */
class HubClient(
    private val context: Context,
    private val player: PlayerController,
) {

    sealed interface Status {
        data object Idle : Status
        data object Connecting : Status
        data class Connected(val hubName: String, val host: String) : Status
        data class Failed(val message: String) : Status
    }

    val status = MutableStateFlow<Status>(Status.Idle)
    val mirroring = MutableStateFlow(false)
    val nowPlaying = MutableStateFlow("")
    val lastMessage = MutableStateFlow<String?>(null)

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val prefs = context.getSharedPreferences("beamdeck_tv", Context.MODE_PRIVATE)
    private val deviceId: String = prefs.getString("deviceId", null)
        ?: Secrets.newId().also { prefs.edit().putString("deviceId", it).apply() }

    private var token: String? = prefs.getString("token", null)
    private var socket: WebSocket? = null
    private var stateJob: Job? = null
    private var host: String = ""
    private var port: Int = Protocol.DEFAULT_CONTROL_PORT
    private var pendingPin: String? = null

    val lastHost: String? get() = prefs.getString("lastHost", null)
    val lastPort: Int get() = prefs.getInt("lastPort", Protocol.DEFAULT_CONTROL_PORT)

    // ------------------------------------------------------------------ link

    fun connect(host: String, port: Int, pin: String? = null) {
        closeSocket()
        this.host = host
        this.port = port
        this.pendingPin = pin
        status.value = Status.Connecting
        prefs.edit().putString("lastHost", host).putInt("lastPort", port).apply()

        val request = Request.Builder()
            .url("ws://$host:$port${Protocol.WS_PATH}")
            .build()
        socket = http.newWebSocket(request, listener)
    }

    fun disconnect() {
        closeSocket()
        status.value = Status.Idle
        mirroring.value = false
        nowPlaying.value = ""
        MirrorSink.clear()
    }

    private fun closeSocket() {
        stateJob?.cancel()
        stateJob = null
        socket?.close(1000, "bye")
        socket = null
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            webSocket.send(hello())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            parseJsonOrNull(text)?.let(::handle)
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            if (!mirroring.value) {
                mirroring.value = true
                player.stop()
                nowPlaying.value = ""
            }
            MirrorSink.submit(bytes.toByteArray())
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (socket !== webSocket) return
            Log.w(TAG, "socket failure", t)
            status.value = Status.Failed(t.message ?: "تعذّر الاتصال بالهاتف")
            stateJob?.cancel()
            mirroring.value = false
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (socket !== webSocket) return
            status.value = Status.Idle
            stateJob?.cancel()
            mirroring.value = false
        }
    }

    private fun hello(): String = jsonObject(
        "type" to MsgType.HELLO,
        "role" to Role.TV,
        "deviceId" to deviceId,
        "name" to (Build.MODEL ?: "Android TV"),
        "model" to "${Build.MANUFACTURER} ${Build.MODEL}",
        "token" to (token ?: ""),
        "pin" to (pendingPin ?: ""),
        "protocol" to Protocol.PROTOCOL_VERSION,
    ).toString()

    // -------------------------------------------------------------- commands

    private fun handle(message: JSONObject) {
        when (message.string("type")) {
            MsgType.WELCOME -> {
                token = message.string("token").takeIf { it.isNotBlank() }
                token?.let { prefs.edit().putString("token", it).apply() }
                val name = message.string("hubName", "BeamDeck")
                status.value = Status.Connected(name, host)
                startStateLoop()
            }

            MsgType.REJECTED -> {
                status.value = Status.Failed(message.string("message", "رمز الاقتران غير صحيح"))
                closeSocket()
            }

            MsgType.PLAY, MsgType.OPEN_FILE -> {
                val url = message.string("url")
                if (url.isBlank()) return
                val title = message.string("title", "بث")
                mirroring.value = false
                MirrorSink.clear()
                player.play(url, title, message.long("startPositionMs"))
                nowPlaying.value = title
            }

            MsgType.PAUSE -> player.pause()
            MsgType.RESUME -> player.resume()
            MsgType.STOP -> {
                player.stop()
                nowPlaying.value = ""
            }

            MsgType.SEEK -> player.seekTo(message.long("positionMs"))
            MsgType.VOLUME -> player.setVolume(message.int("level", 50))
            MsgType.MUTE -> player.setMuted(message.bool("muted"))
            MsgType.SPEED -> player.setSpeed(message.double("value", 1.0).toFloat())

            MsgType.MOUSE -> RemoteAccessibilityService.instance?.onMouse(
                message.string("action"),
                message.double("dx").toFloat(),
                message.double("dy").toFloat(),
            )

            MsgType.KEY -> RemoteAccessibilityService.instance?.pressKey(message.string("key"))
            MsgType.TEXT -> RemoteAccessibilityService.instance?.inputText(message.string("text"))
            MsgType.GLOBAL -> RemoteAccessibilityService.instance?.global(message.string("action"))
            MsgType.LAUNCH_APP -> launchApp(message.string("package"))
            MsgType.TOAST -> toast(message.string("text"))

            MsgType.INSTALL_APK -> ApkInstaller.install(
                context = context,
                url = message.string("url"),
                fileName = message.string("name", "update.apk"),
            )

            MsgType.MIRROR_START -> {
                player.stop()
                nowPlaying.value = ""
                mirroring.value = true
            }

            MsgType.MIRROR_STOP -> {
                mirroring.value = false
                MirrorSink.clear()
            }
        }
    }

    private fun launchApp(packageName: String) {
        if (packageName.isBlank()) return
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun toast(text: String) {
        if (text.isBlank()) return
        main.post { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }

    // ---------------------------------------------------------------- states

    private fun startStateLoop() {
        stateJob?.cancel()
        stateJob = scope.launch {
            while (isActive) {
                val snapshot = player.state.value.copy(mirroring = mirroring.value)
                send(snapshot)
                delay(1000)
            }
        }
    }

    private fun send(state: PlaybackState) {
        val payload = state.toJson().apply { put("type", MsgType.STATE) }
        try {
            socket?.send(payload.toString())
        } catch (e: Exception) {
            Log.w(TAG, "state send failed", e)
        }
    }

    companion object {
        private const val TAG = "HubClient"
    }
}
