package com.beamdeck.phone.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.beamdeck.core.FileKinds
import com.beamdeck.core.RemoteFileMeta
import com.beamdeck.core.Secrets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * Files that the phone shares with the TVs. Bytes live in `filesDir/shared`,
 * the metadata index in `filesDir/files.json`.
 */
class FileStore(private val resolver: ContentResolver, filesDir: File) {

    private val dir = File(filesDir, "shared").apply { mkdirs() }
    private val indexFile = File(filesDir, "files.json")

    private val _files = MutableStateFlow<List<RemoteFileMeta>>(emptyList())
    val files: StateFlow<List<RemoteFileMeta>> = _files.asStateFlow()

    init {
        _files.value = readIndex()
    }

    fun byId(id: String): RemoteFileMeta? = _files.value.firstOrNull { it.id == id }

    fun fileOf(meta: RemoteFileMeta): File = File(dir, meta.id + extensionOf(meta.name))

    /** Copies a picked document into the shared folder. Returns null on failure. */
    fun import(uri: Uri): RemoteFileMeta? {
        val name = queryName(uri) ?: "file-${System.currentTimeMillis()}"
        val mime = resolver.getType(uri) ?: FileKinds.guessMime(name)
        return try {
            resolver.openInputStream(uri)?.use { input ->
                addStream(name, mime, input)
            }
        } catch (e: Exception) {
            Log.w(TAG, "import failed for $uri", e)
            null
        }
    }

    /** Stores bytes coming from a stream (used by the HTTP upload endpoint). */
    @Throws(IOException::class)
    fun addStream(name: String, mime: String, input: InputStream): RemoteFileMeta {
        val id = Secrets.newId()
        val cleanName = sanitize(name)
        val target = File(dir, id + extensionOf(cleanName))
        var written = 0L
        target.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                written += read
            }
        }
        val meta = RemoteFileMeta(
            id = id,
            name = cleanName,
            size = written,
            mime = mime.ifBlank { FileKinds.guessMime(cleanName) },
            kind = FileKinds.of(cleanName, mime),
            addedAt = System.currentTimeMillis(),
        )
        _files.value = _files.value + meta
        writeIndex()
        return meta
    }

    fun delete(id: String) {
        val meta = byId(id) ?: return
        fileOf(meta).delete()
        _files.value = _files.value.filterNot { it.id == id }
        writeIndex()
    }

    private fun readIndex(): List<RemoteFileMeta> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val array = JSONArray(indexFile.readText())
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                RemoteFileMeta.fromJson(obj)
            }.filter { fileOf(it).exists() }
        } catch (e: Exception) {
            Log.w(TAG, "index unreadable", e)
            emptyList()
        }
    }

    private fun writeIndex() {
        try {
            val array = JSONArray()
            _files.value.forEach { array.put(it.toJson()) }
            indexFile.writeText(array.toString())
        } catch (e: Exception) {
            Log.w(TAG, "index write failed", e)
        }
    }

    private fun queryName(uri: Uri): String? = try {
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun sanitize(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        return base.replace(Regex("[\\p{Cntrl}]"), "").take(120).ifBlank { "file" }
    }

    private fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return ""
        val ext = name.substring(dot + 1)
        return if (ext.length in 1..8 && ext.all { it.isLetterOrDigit() }) ".$ext" else ""
    }

    companion object {
        private const val TAG = "FileStore"
    }
}
