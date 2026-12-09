package com.beamdeck.core

import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.util.Locale

/**
 * Metadata of a file stored on the hub (phone). The actual bytes stay on the
 * phone; receivers download them over HTTP when they need them.
 */
data class RemoteFileMeta(
    val id: String,
    val name: String,
    val size: Long,
    val mime: String,
    val kind: String,
    val addedAt: Long,
) {
    fun toJson(): JSONObject = jsonObject(
        "id" to id,
        "name" to name,
        "size" to size,
        "mime" to mime,
        "kind" to kind,
        "addedAt" to addedAt,
    )

    companion object {
        fun fromJson(obj: JSONObject): RemoteFileMeta = RemoteFileMeta(
            id = obj.string("id"),
            name = obj.string("name"),
            size = obj.long("size"),
            mime = obj.string("mime", "application/octet-stream"),
            kind = obj.string("kind", FileKind.OTHER),
            addedAt = obj.long("addedAt"),
        )
    }
}

/** A receiver that finished the handshake and is currently connected. */
data class ConnectedReceiver(
    val id: String,
    val name: String,
    val role: String,
    val model: String = "",
    val connectedAt: Long = System.currentTimeMillis(),
    val state: PlaybackState = PlaybackState(),
)

/** Last playback snapshot reported by a receiver. */
data class PlaybackState(
    val title: String = "",
    val url: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val buffering: Boolean = false,
    val volume: Int = -1,
    val muted: Boolean = false,
    val mirroring: Boolean = false,
) {
    fun toJson(): JSONObject = jsonObject(
        "title" to title,
        "url" to url,
        "playing" to playing,
        "positionMs" to positionMs,
        "durationMs" to durationMs,
        "buffering" to buffering,
        "volume" to volume,
        "muted" to muted,
        "mirroring" to mirroring,
    )

    companion object {
        fun fromJson(obj: JSONObject): PlaybackState = PlaybackState(
            title = obj.string("title"),
            url = obj.string("url"),
            playing = obj.bool("playing"),
            positionMs = obj.long("positionMs"),
            durationMs = obj.long("durationMs"),
            buffering = obj.bool("buffering"),
            volume = obj.int("volume", -1),
            muted = obj.bool("muted"),
            mirroring = obj.bool("mirroring"),
        )
    }
}

object FileKinds {

    fun of(name: String, mime: String?): String {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.endsWith(".apk") || lower.endsWith(".apks") || lower.endsWith(".xapk")) return FileKind.APK
        val resolved = (mime ?: "").ifBlank { guessMime(name) }
        return when {
            resolved.startsWith("video/") -> FileKind.VIDEO
            resolved.startsWith("audio/") -> FileKind.AUDIO
            resolved.startsWith("image/") -> FileKind.IMAGE
            else -> FileKind.OTHER
        }
    }

    fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun isPlayable(kind: String): Boolean =
        kind == FileKind.VIDEO || kind == FileKind.AUDIO || kind == FileKind.IMAGE
}
