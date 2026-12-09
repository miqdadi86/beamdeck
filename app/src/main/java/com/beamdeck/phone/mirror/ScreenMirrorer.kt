package com.beamdeck.phone.mirror

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.beamdeck.core.Protocol
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures the phone screen with MediaProjection and emits JPEG frames
 * (`0xB1` + JPEG bytes). Frames are throttled to [MirrorSettings.fps] and the
 * capture surface is scaled down so a Wi-Fi link can carry them comfortably.
 */
class ScreenMirrorer(
    private val context: Context,
    private val settings: MirrorSettings,
    private val onReady: (width: Int, height: Int, fps: Int) -> Unit,
    private val onFrame: (ByteArray) -> Unit,
    private val onStopped: () -> Unit,
) {

    private val thread = HandlerThread("beamdeck-mirror").apply { start() }
    private val handler = Handler(thread.looper)
    private val finished = AtomicBoolean(false)

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    @Volatile
    private var running = false

    @Volatile
    private var lastFrameAt = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            finish()
        }
    }

    fun start(resultCode: Int, data: Intent) {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mediaProjection = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("لم يمنح النظام إذن التقاط الشاشة")
        projection = mediaProjection

        val metrics = context.resources.displayMetrics
        val scale = (settings.maxWidth.toFloat() / metrics.widthPixels.coerceAtLeast(1))
            .coerceIn(0.1f, 1f)
        val width = (((metrics.widthPixels * scale).toInt()) / 2 * 2).coerceAtLeast(16)
        val height = (((metrics.heightPixels * scale).toInt()) / 2 * 2).coerceAtLeast(16)
        val dpi = (metrics.densityDpi * scale).toInt().coerceAtLeast(72)

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        imageReader = reader

        mediaProjection.registerCallback(projectionCallback, handler)
        virtualDisplay = mediaProjection.createVirtualDisplay(
            "beamdeck-mirror",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler,
        )
        reader.setOnImageAvailableListener({ r -> drain(r) }, handler)

        running = true
        onReady(width, height, settings.fps)
    }

    fun stop() {
        running = false
        finish()
    }

    private fun drain(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastFrameAt < 1000L / settings.fps) return
            lastFrameAt = now

            val plane = image.planes[0]
            val width = image.width
            val height = image.height
            val rowPadding = plane.rowStride - plane.pixelStride * width
            val paddedWidth = width + rowPadding / plane.pixelStride

            val padded = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            padded.copyPixelsFromBuffer(plane.buffer)
            val cropped = if (paddedWidth != width) {
                Bitmap.createBitmap(padded, 0, 0, width, height)
            } else {
                padded
            }

            val out = ByteArrayOutputStream(256 * 1024)
            cropped.compress(Bitmap.CompressFormat.JPEG, settings.quality, out)
            val jpeg = out.toByteArray()

            val frame = ByteArray(jpeg.size + 1)
            frame[0] = Protocol.FRAME_MAGIC
            System.arraycopy(jpeg, 0, frame, 1, jpeg.size)

            if (running) onFrame(frame)

            if (cropped !== padded) cropped.recycle()
            padded.recycle()
        } catch (e: Exception) {
            Log.w(TAG, "frame dropped", e)
        } finally {
            image.close()
        }
    }

    private fun finish() {
        if (!finished.compareAndSet(false, true)) return
        running = false
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            virtualDisplay?.release()
            imageReader?.close()
            projection?.unregisterCallback(projectionCallback)
            projection?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "cleanup failed", e)
        }
        virtualDisplay = null
        imageReader = null
        projection = null
        thread.quitSafely()
        onStopped()
    }

    companion object {
        private const val TAG = "ScreenMirrorer"
    }
}
