package com.beamdeck.phone

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.beamdeck.core.ConnectedReceiver
import com.beamdeck.core.Discovery
import com.beamdeck.core.FileKind
import com.beamdeck.core.MouseAction
import com.beamdeck.core.MsgType
import com.beamdeck.core.PlaybackState
import com.beamdeck.core.Protocol
import com.beamdeck.core.RemoteFileMeta
import com.beamdeck.core.Secrets
import com.beamdeck.core.jsonObject
import com.beamdeck.phone.data.FileStore
import com.beamdeck.phone.mirror.MirrorSettings
import com.beamdeck.phone.mirror.ScreenMirrorer
import com.beamdeck.phone.net.ControlServer
import com.beamdeck.phone.net.DiscoveryAdvertiser
import com.beamdeck.phone.net.HubHttpServer
import com.beamdeck.phone.net.NetInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.URLEncoder

data class HubEvent(val message: String, val error: Boolean = false)

/**
 * Single source of truth for the phone side: owns the HTTP + WebSocket servers,
 * the file store, the connected receivers and the screen mirroring session.
 */
class Hub private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences("beamdeck", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val fileStore = FileStore(context.contentResolver, context.filesDir)
    private val control = ControlServer(this)
    private var http: HubHttpServer? = null
    private var advertiser: DiscoveryAdvertiser? = null
    private var mirrorer: ScreenMirrorer? = null

    val hubId: String = prefs.getString(KEY_HUB_ID, null)
        ?: Secrets.newId().also { prefs.edit().putString(KEY_HUB_ID, it).apply() }

    val hubName = MutableStateFlow(
        prefs.getString(KEY_HUB_NAME, null) ?: (Build.MODEL ?: "BeamDeck").take(28),
    )
    val pin = MutableStateFlow(prefs.getString(KEY_PIN, null) ?: Secrets.newPin())
    val port = MutableStateFlow(prefs.getInt(KEY_PORT, Protocol.DEFAULT_PORT))
    val running = MutableStateFlow(false)
    val localIp = MutableStateFlow<String?>(null)
    val receivers = MutableStateFlow<List<ConnectedReceiver>>(emptyList())
    val selectedId = MutableStateFlow<String?>(null)
    val mirroring = MutableStateFlow(false)
    val mirrorPreset = MutableStateFlow(1)
    val mirrorStats = MutableStateFlow(MirrorSettings())

    val files = fileStore.files
    val events = MutableSharedFlow<HubEvent>(extraBufferCapacity = 16)
    private val _events = events

    val selected: ConnectedReceiver?
        get() = receivers.value.firstOrNull { it.id == selectedId.value } ?: receivers.value.firstOrNull()

    // ---------------------------------------------------------------- server

    @Synchronized
    fun start(): Boolean {
        if (running.value) return true
        val currentPort = port.value
        localIp.value = NetInfo.localIpv4(context)
        return try {
            val controlPort = currentPort + Protocol.CONTROL_PORT_OFFSET
            http = HubHttpServer(this, context, currentPort).also { it.start(SOCKET_READ_TIMEOUT, false) }
            control.start(controlPort)
            advertiser = DiscoveryAdvertiser(context, hubName.value, controlPort).also { it.register() }
            running.value = true
            emit("تم تشغيل الخادم على المنفذ $currentPort")
            true
        } catch (e: Exception) {
            Log.e(TAG, "server start failed", e)
            stopInternal()
            emit("تعذّر تشغيل الخادم: ${e.message}", error = true)
            false
        }
    }

    @Synchronized
    fun stop() {
        stopInternal()
        emit("تم إيقاف الخادم")
    }

    private fun stopInternal() {
        stopMirror()
        try {
            advertiser?.unregister()
        } catch (_: Exception) {
        }
        advertiser = null
        try {
            http?.stop()
        } catch (_: Exception) {
        }
        http = null
        control.stop()
        running.value = false
        receivers.value = emptyList()
        selectedId.value = null
    }

    fun refreshNetwork() {
        localIp.value = NetInfo.localIpv4(context)
    }

    fun setHubName(value: String) {
        val clean = value.trim().take(40).ifBlank { "BeamDeck" }
        hubName.value = clean
        prefs.edit().putString(KEY_HUB_NAME, clean).apply()
        advertiser?.updateName(clean)
    }

    fun regeneratePin() {
        val next = Secrets.newPin()
        pin.value = next
        prefs.edit().putString(KEY_PIN, next).apply()
        revokeAllTokens()
        emit("تم إنشاء رمز اقتران جديد")
    }

    fun setPort(value: Int): Boolean {
        if (value !in 1024..65535) return false
        prefs.edit().putInt(KEY_PORT, value).apply()
        port.value = value
        if (running.value) {
            stop()
            start()
        }
        return true
    }

    // ----------------------------------------------------------------- auth

    fun isValidToken(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        return prefs.getStringSet(KEY_TOKENS, emptySet()).orEmpty().contains(token)
    }

    fun issueToken(): String {
        val token = Secrets.newToken()
        val tokens = prefs.getStringSet(KEY_TOKENS, emptySet()).orEmpty().toMutableSet()
        tokens.add(token)
        while (tokens.size > MAX_TOKENS) tokens.remove(tokens.first())
        prefs.edit().putStringSet(KEY_TOKENS, tokens).apply()
        return token
    }

    fun revokeAllTokens() {
        prefs.edit().putStringSet(KEY_TOKENS, emptySet()).apply()
    }

    // ------------------------------------------------------------ receivers

    fun onReceiverConnected(receiver: ConnectedReceiver) {
        receivers.value = receivers.value.filterNot { it.id == receiver.id } + receiver
        if (selectedId.value == null) selectedId.value = receiver.id
        emit("تم اتصال ${receiver.name}")
    }

    fun onReceiverState(id: String, state: PlaybackState) {
        receivers.value = receivers.value.map { if (it.id == id) it.copy(state = state) else it }
    }

    fun onReceiverDisconnected(id: String) {
        val name = receivers.value.firstOrNull { it.id == id }?.name ?: return
        receivers.value = receivers.value.filterNot { it.id == id }
        if (selectedId.value == id) selectedId.value = receivers.value.firstOrNull()?.id
        if (receivers.value.isEmpty()) stopMirror()
        emit("انقطع اتصال $name")
    }

    fun selectReceiver(id: String?) {
        selectedId.value = id
    }

    fun tokenFor(receiverId: String?): String? = control.tokenFor(receiverId)

    // -------------------------------------------------------------- commands

    private fun send(command: JSONObject, targetId: String? = null): Boolean {
        val id = targetId ?: selected?.id ?: run {
            emit("لا يوجد تلفاز متصل — افتح تطبيق الشاشة أولاً", error = true)
            return false
        }
        val sent = control.send(id, command.toString())
        if (!sent) emit("تعذّر إرسال الأمر إلى الشاشة", error = true)
        return sent
    }

    fun castUrl(url: String, title: String = "بث مباشر") {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            emit("أدخل رابطاً يبدأ بـ http أو https", error = true)
            return
        }
        send(
            jsonObject(
                "type" to MsgType.PLAY,
                "url" to trimmed,
                "title" to title,
                "mime" to "",
                "kind" to FileKind.VIDEO,
                "startPositionMs" to 0,
            ),
        )
    }

    fun playFile(meta: RemoteFileMeta) {
        val target = selected ?: run {
            emit("لا يوجد تلفاز متصل", error = true)
            return
        }
        val token = control.tokenFor(target.id).orEmpty()
        send(
            jsonObject(
                "type" to MsgType.PLAY,
                "url" to fileUrl(meta, token),
                "title" to meta.name,
                "mime" to meta.mime,
                "kind" to meta.kind,
                "size" to meta.size,
                "fileId" to meta.id,
            ),
            target.id,
        )
    }

    fun installApk(meta: RemoteFileMeta) {
        val target = selected ?: run {
            emit("لا يوجد تلفاز متصل", error = true)
            return
        }
        val token = control.tokenFor(target.id).orEmpty()
        send(
            jsonObject(
                "type" to MsgType.INSTALL_APK,
                "url" to fileUrl(meta, token),
                "name" to meta.name,
                "size" to meta.size,
                "fileId" to meta.id,
            ),
            target.id,
        )
    }

    fun fileUrl(meta: RemoteFileMeta, token: String): String {
        val host = localIp.value ?: "127.0.0.1"
        val encoded = URLEncoder.encode(meta.name, "UTF-8")
        return "http://$host:${port.value}${Protocol.Path.FILE_PREFIX}${meta.id}?token=$token&name=$encoded"
    }

    fun pause() = send(jsonObject("type" to MsgType.PAUSE))

    fun resume() = send(jsonObject("type" to MsgType.RESUME))

    fun stopPlayback() = send(jsonObject("type" to MsgType.STOP))

    fun seek(positionMs: Long) = send(jsonObject("type" to MsgType.SEEK, "positionMs" to positionMs))

    fun setVolume(level: Int) = send(jsonObject("type" to MsgType.VOLUME, "level" to level.coerceIn(0, 100)))

    fun setMuted(muted: Boolean) = send(jsonObject("type" to MsgType.MUTE, "muted" to muted))

    fun mouse(action: String, dx: Float = 0f, dy: Float = 0f, durationMs: Long = 0L) {
        send(
            jsonObject(
                "type" to MsgType.MOUSE,
                "action" to action,
                "dx" to dx,
                "dy" to dy,
                "durationMs" to durationMs,
            ),
        )
    }

    fun key(name: String) = send(jsonObject("type" to MsgType.KEY, "key" to name))

    fun text(value: String) = send(jsonObject("type" to MsgType.TEXT, "text" to value))

    fun global(action: String) = send(jsonObject("type" to MsgType.GLOBAL, "action" to action))

    fun launchApp(packageName: String) = send(jsonObject("type" to MsgType.LAUNCH_APP, "package" to packageName))

    fun toast(message: String) = send(jsonObject("type" to MsgType.TOAST, "text" to message))

    // --------------------------------------------------------------- mirror

    fun startMirror(resultCode: Int, data: Intent, settings: MirrorSettings) {
        stopMirror()
        val mirror = ScreenMirrorer(
            context = context,
            settings = settings,
            onReady = { width, height, fps ->
                mirroring.value = true
                mirrorStats.value = settings
                control.broadcast(
                    jsonObject(
                        "type" to MsgType.MIRROR_START,
                        "width" to width,
                        "height" to height,
                        "fps" to fps,
                    ).toString(),
                )
                emit("بدأ بث الشاشة ($width×$height)")
            },
            onFrame = { frame -> control.broadcastBinary(frame) },
            onStopped = {
                mirroring.value = false
                control.broadcast(jsonObject("type" to MsgType.MIRROR_STOP).toString())
            },
        )
        mirrorer = mirror
        try {
            mirror.start(resultCode, data)
        } catch (e: Exception) {
            Log.e(TAG, "mirror start failed", e)
            mirroring.value = false
            emit("تعذّر بدء بث الشاشة: ${e.message}", error = true)
        }
    }

    fun stopMirror() {
        val current = mirrorer ?: return
        mirrorer = null
        try {
            current.stop()
        } catch (_: Exception) {
        }
        mirroring.value = false
        control.broadcast(jsonObject("type" to MsgType.MIRROR_STOP).toString())
    }

    // --------------------------------------------------------------- events

    fun emit(message: String, error: Boolean = false) {
        _events.tryEmit(HubEvent(message, error))
    }

    fun tvPageUrl(): String? {
        val host = localIp.value ?: return null
        return Discovery.tvPageUrl(host, port.value)
    }

    fun wsUrl(): String? {
        val host = localIp.value ?: return null
        return Discovery.wsUrl(host, port.value)
    }

    companion object {
        private const val TAG = "BeamDeckHub"
        private const val KEY_HUB_ID = "hub_id"
        private const val KEY_HUB_NAME = "hub_name"
        private const val KEY_PIN = "pin"
        private const val KEY_PORT = "port"
        private const val KEY_TOKENS = "tokens"
        private const val MAX_TOKENS = 32
        private const val SOCKET_READ_TIMEOUT = 30_000

        @Volatile
        private var instance: Hub? = null

        fun get(context: Context): Hub = instance ?: synchronized(this) {
            instance ?: Hub(context.applicationContext).also { instance = it }
        }
    }
}
