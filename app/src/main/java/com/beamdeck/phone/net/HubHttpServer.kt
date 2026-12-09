package com.beamdeck.phone.net

import android.content.Context
import android.util.Log
import com.beamdeck.core.MsgType
import com.beamdeck.core.Protocol
import com.beamdeck.core.RemoteFileMeta
import com.beamdeck.core.Secrets
import com.beamdeck.core.jsonObject
import com.beamdeck.core.parseJsonOrNull
import com.beamdeck.core.string
import com.beamdeck.phone.Hub
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URLEncoder

/**
 * HTTP surface of the hub:
 *  - `/` and `/tv` serve the browser receiver (works on any Smart TV browser)
 *  - `/api/pair` exchanges the PIN for a bearer token
 *  - `/api/upload` accepts files and APKs from a receiver
 *  - `/api/file/{id}` streams a shared file with HTTP range support
 */
class HubHttpServer(
    private val hub: Hub,
    private val context: Context,
    port: Int,
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri
        return try {
            when {
                session.method == Method.OPTIONS -> corsEmpty()
                path == "/" || path == "/index.html" -> asset("web/index.html", "text/html; charset=utf-8")
                path == Protocol.Path.TV_PAGE || path == "/tv.html" -> asset("web/tv.html", "text/html; charset=utf-8")
                path == Protocol.Path.HEALTH -> text("ok")
                path == Protocol.Path.INFO -> info()
                path == Protocol.Path.PAIR && session.method == Method.POST -> pair(session)
                path == Protocol.Path.FILES && session.method == Method.GET -> files(session)
                path == Protocol.Path.FILES && session.method == Method.POST -> upload(session)
                path.startsWith(Protocol.Path.FILE_PREFIX) -> file(session, path.removePrefix(Protocol.Path.FILE_PREFIX))
                path.startsWith("/api/file") -> file(session, "")
                path == "/favicon.ico" -> corsEmpty()
                else -> text("Not found", Response.Status.NOT_FOUND)
            }
        } catch (e: Exception) {
            Log.e(TAG, "request failed: $path", e)
            json(Response.Status.INTERNAL_ERROR, jsonObject("error" to (e.message ?: "internal error")))
        }
    }

    // ------------------------------------------------------------- endpoints

    private fun info(): Response {
        val body = jsonObject(
            "name" to hub.hubName.value,
            "hubId" to hub.hubId,
            "protocol" to Protocol.PROTOCOL_VERSION,
            "port" to hub.port.value,
            "ws" to Protocol.WS_PATH,
            "paired" to (hub.receivers.value.isNotEmpty()),
        )
        return json(Response.Status.OK, body)
    }

    private fun pair(session: IHTTPSession): Response {
        val body = parseJsonOrNull(readBody(session, 8 * 1024))
            ?: return json(Response.Status.BAD_REQUEST, jsonObject("error" to "invalid json"))
        val code = body.string("pin")
        if (!Secrets.matches(hub.pin.value, code)) {
            return json(Response.Status.FORBIDDEN, jsonObject("error" to "رمز الاقتران غير صحيح"))
        }
        val token = hub.issueToken()
        return json(
            Response.Status.OK,
            jsonObject(
                "token" to token,
                "name" to hub.hubName.value,
                "hubId" to hub.hubId,
                "protocol" to Protocol.PROTOCOL_VERSION,
            ),
        )
    }

    private fun files(session: IHTTPSession): Response {
        if (!authorized(session)) return unauthorized()
        val array = JSONArray()
        hub.files.value.forEach { array.put(it.toJson()) }
        return json(Response.Status.OK, jsonObject("files" to array))
    }

    /** Raw body upload: the sender must set Content-Length. */
    private fun upload(session: IHTTPSession): Response {
        if (!authorized(session)) return unauthorized()
        val length = session.headers["content-length"]?.toLongOrNull() ?: -1L
        if (length <= 0L) {
            return json(Response.Status.LENGTH_REQUIRED, jsonObject("error" to "Content-Length required"))
        }
        val name = session.parameters["name"]?.firstOrNull()
            ?: session.headers["x-file-name"]
            ?: "upload-${System.currentTimeMillis()}.bin"
        val mime = session.parameters["mime"]?.firstOrNull() ?: ""
        val limited = LimitedInputStream(session.inputStream, length)
        val meta = hub.fileStore.addStream(name, mime, limited)
        hub.emit("تم استلام ${meta.name} من الشاشة")
        return json(Response.Status.OK, meta.toJson())
    }

    private fun file(session: IHTTPSession, id: String): Response {
        if (!authorized(session)) return unauthorized()
        val meta: RemoteFileMeta = hub.fileStore.byId(id)
            ?: return json(Response.Status.NOT_FOUND, jsonObject("error" to "file not found"))
        val file = hub.fileStore.fileOf(meta)
        if (!file.exists()) return json(Response.Status.NOT_FOUND, jsonObject("error" to "file missing"))

        val size = file.length()
        var start = 0L
        var end = size - 1
        var partial = false

        val rangeHeader = session.headers["range"]
        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").split(',').first().trim()
            val from = spec.substringBefore('-').toLongOrNull()
            val to = spec.substringAfter('-', "").toLongOrNull()
            when {
                from != null -> {
                    start = from
                    end = to ?: (size - 1)
                }

                to != null -> {
                    start = (size - to).coerceAtLeast(0)
                    end = size - 1
                }
            }
            if (start > end || start >= size) {
                return NanoHTTPD.newFixedLengthResponse(
                    Response.Status.RANGE_NOT_SATISFIABLE,
                    meta.mime,
                    "",
                ).apply { addHeader("Content-Range", "bytes */$size") }
            }
            partial = true
        }

        end = end.coerceAtMost(size - 1)
        val length = end - start + 1
        val stream = RangeInputStream(file, start, length)
        val response = NanoHTTPD.newFixedLengthResponse(
            if (partial) Response.Status.PARTIAL_CONTENT else Response.Status.OK,
            meta.mime,
            stream,
            length,
        )
        response.addHeader("Accept-Ranges", "bytes")
        if (partial) response.addHeader("Content-Range", "bytes $start-$end/$size")
        response.addHeader(
            "Content-Disposition",
            "inline; filename*=UTF-8''${URLEncoder.encode(meta.name, "UTF-8")}",
        )
        return response
    }

    // ---------------------------------------------------------------- helpers

    private fun authorized(session: IHTTPSession): Boolean {
        val header = session.headers["authorization"].orEmpty()
        val bearer = header.removePrefix("Bearer ").removePrefix("bearer ").trim()
        val query = session.parameters["token"]?.firstOrNull()
        return hub.isValidToken(bearer.ifBlank { query })
    }

    private fun readBody(session: IHTTPSession, max: Long): String {
        val length = session.headers["content-length"]?.toLongOrNull() ?: 0L
        if (length <= 0L || length > max) return ""
        val bytes = ByteArray(length.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val read = session.inputStream.read(bytes, offset, bytes.size - offset)
            if (read < 0) break
            offset += read
        }
        return String(bytes, 0, offset, Charsets.UTF_8)
    }

    private fun asset(path: String, mime: String): Response = try {
        val bytes = context.assets.open(path).use { it.readBytes() }
        NanoHTTPD.newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
            .apply { addHeader("Cache-Control", "no-store") }
    } catch (e: Exception) {
        text("Asset $path missing", Response.Status.NOT_FOUND)
    }

    private fun text(value: String, status: Response.Status = Response.Status.OK): Response =
        NanoHTTPD.newFixedLengthResponse(status, "text/plain; charset=utf-8", value)

    private fun json(status: Response.Status, body: org.json.JSONObject): Response =
        NanoHTTPD.newFixedLengthResponse(status, "application/json; charset=utf-8", body.toString())

    private fun unauthorized(): Response =
        json(Response.Status.UNAUTHORIZED, jsonObject("error" to "pairing required"))

    private fun corsEmpty(): Response =
        NanoHTTPD.newFixedLengthResponse(Response.Status.OK, "text/plain", "").apply {
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Access-Control-Allow-Headers", "Authorization, Content-Type")
            addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        }

    /** Streams `length` bytes of a file starting at `start`. */
    private class RangeInputStream(file: File, start: Long, private var remaining: Long) : InputStream() {
        private val raf = RandomAccessFile(file, "r").apply { seek(start) }

        override fun read(): Int {
            if (remaining <= 0L) return -1
            remaining--
            return raf.read()
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val allowed = minOf(len.toLong(), remaining).toInt()
            val read = raf.read(b, off, allowed)
            if (read > 0) remaining -= read
            return read
        }

        override fun close() {
            raf.close()
        }
    }

    /** Exposes at most `limit` bytes of the request body. */
    private class LimitedInputStream(private val source: InputStream, private var remaining: Long) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val value = source.read()
            if (value >= 0) remaining--
            return value
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val allowed = minOf(len.toLong(), remaining).toInt()
            val read = source.read(b, off, allowed)
            if (read > 0) remaining -= read
            return read
        }
    }

    companion object {
        private const val TAG = "HubHttpServer"
    }
}
