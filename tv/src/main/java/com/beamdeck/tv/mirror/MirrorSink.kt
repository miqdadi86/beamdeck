package com.beamdeck.tv.mirror

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Decodes JPEG frames coming from the phone. Decoding happens on one background
 * thread so slow TVs drop frames instead of blocking the WebSocket.
 */
object MirrorSink {

    private val decoder = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    private val _frame = MutableStateFlow<Bitmap?>(null)
    val frame = _frame.asStateFlow()

    fun submit(bytes: ByteArray) {
        if (!busy.compareAndSet(false, true)) return
        decoder.execute {
            try {
                // Frame layout: one magic byte (0xB1) followed by JPEG data.
                val bitmap = BitmapFactory.decodeByteArray(bytes, 1, bytes.size - 1)
                if (bitmap != null) _frame.value = bitmap
            } finally {
                busy.set(false)
            }
        }
    }

    fun clear() {
        _frame.value = null
    }
}
