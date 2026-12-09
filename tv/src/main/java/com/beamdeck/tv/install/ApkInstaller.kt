package com.beamdeck.tv.install

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Downloads an APK from the phone and hands it to the system installer.
 * Device-owner builds can upgrade this to a silent install; the default path
 * asks the user to confirm, which is what a retail Android TV box allows.
 */
object ApkInstaller {

    private val client = OkHttpClient()
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun install(context: Context, url: String, fileName: String) {
        if (url.isBlank()) return
        toast(context, "جارٍ تحميل ${fileName.ifBlank { "التطبيق" }}…")

        executor.execute {
            try {
                val directory = File(context.cacheDir, "apk").apply { mkdirs() }
                val safeName = sanitize(fileName)
                val target = File(directory, safeName)

                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                    val body = response.body ?: throw IOException("empty response")
                    body.byteStream().use { input ->
                        target.outputStream().use { output -> input.copyTo(output, 128 * 1024) }
                    }
                }
                main.post { launch(context, target) }
            } catch (e: Exception) {
                Log.w(TAG, "apk download failed", e)
                main.post { toast(context, "فشل تحميل APK: ${e.message}") }
            }
        }
    }

    private fun launch(context: Context, apk: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                toast(context, "اسمح بتثبيت التطبيقات من BeamDeck ثم أعد المحاولة")
                val settings = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(settings)
                return
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "installer launch failed", e)
            toast(context, "تعذّر فتح مثبّت التطبيقات")
        }
    }

    private fun sanitize(name: String): String {
        val base = name.substringAfterLast('/').replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
        val safe = base.ifBlank { "beamdeck-${System.currentTimeMillis()}.apk" }
        return if (safe.endsWith(".apk", ignoreCase = true)) safe else "$safe.apk"
    }

    private fun toast(context: Context, text: String) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    private const val TAG = "ApkInstaller"
}
