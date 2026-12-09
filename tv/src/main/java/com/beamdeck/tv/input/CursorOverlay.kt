package com.beamdeck.tv.input

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Small on-screen pointer shown while the phone is in touchpad mode.
 * Uses TYPE_ACCESSIBILITY_OVERLAY, which needs no extra runtime permission
 * once the accessibility service is enabled.
 */
class CursorOverlay(private val service: AccessibilityService) {

    @Suppress("DEPRECATION")
    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = service.resources.displayMetrics.density
    private val sizePx = (20 * density).toInt().coerceAtLeast(20)

    private val view = View(service).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x9938BDF8.toInt())
            setStroke((2 * density).toInt().coerceAtLeast(2), Color.WHITE)
        }
    }

    private var params: WindowManager.LayoutParams? = null

    fun show(x: Float, y: Float) {
        if (params != null) {
            move(x, y)
            return
        }
        val layout = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = (x - sizePx / 2f).toInt()
            this.y = (y - sizePx / 2f).toInt()
        }
        params = layout
        try {
            windowManager.addView(view, layout)
        } catch (e: Exception) {
            Log.w(TAG, "cursor overlay rejected", e)
            params = null
        }
    }

    fun move(x: Float, y: Float) {
        val layout = params ?: return
        layout.x = (x - sizePx / 2f).toInt()
        layout.y = (y - sizePx / 2f).toInt()
        try {
            windowManager.updateViewLayout(view, layout)
        } catch (_: Exception) {
        }
    }

    fun hide() {
        val layout = params ?: return
        params = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "CursorOverlay"
    }
}
