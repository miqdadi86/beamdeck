package com.beamdeck.tv.input

import android.view.KeyEvent
import com.beamdeck.core.Keys

/**
 * Optional upgrade path: rooted boxes can inject real D-pad events, which is
 * closer to a physical remote than accessibility focus navigation.
 */
object RootBridge {

    @Volatile
    private var checked = false

    @Volatile
    private var available = false

    val isAvailable: Boolean
        get() = available

    fun check() {
        if (checked) return
        checked = true
        available = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "id")).waitFor() == 0
        }.getOrDefault(false)
    }

    fun press(key: String): Boolean {
        if (!available) return false
        val code = keyCode(key) ?: return false
        return runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "input keyevent $code")).waitFor() == 0
        }.getOrDefault(false)
    }

    private fun keyCode(key: String): Int? = when (key) {
        Keys.UP -> KeyEvent.KEYCODE_DPAD_UP
        Keys.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        Keys.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        Keys.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
        Keys.ENTER -> KeyEvent.KEYCODE_DPAD_CENTER
        Keys.BACK -> KeyEvent.KEYCODE_BACK
        Keys.HOME -> KeyEvent.KEYCODE_HOME
        Keys.MENU -> KeyEvent.KEYCODE_MENU
        Keys.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        Keys.VOLUME_UP -> KeyEvent.KEYCODE_VOLUME_UP
        Keys.VOLUME_DOWN -> KeyEvent.KEYCODE_VOLUME_DOWN
        Keys.MUTE -> KeyEvent.KEYCODE_VOLUME_MUTE
        Keys.BACKSPACE -> KeyEvent.KEYCODE_DEL
        Keys.TAB -> KeyEvent.KEYCODE_TAB
        else -> null
    }
}
