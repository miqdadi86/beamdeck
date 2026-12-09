package com.beamdeck.tv.input

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.beamdeck.core.GlobalAction
import com.beamdeck.core.Keys
import com.beamdeck.core.MouseAction
import kotlin.concurrent.thread

/**
 * Executes everything the phone sends: pointer movement, taps, long presses,
 * scrolls, D-pad focus navigation, text entry and global actions.
 *
 * No root is required. On rooted boxes [RootBridge] takes over key injection
 * for a more "physical remote" feel.
 */
class RemoteAccessibilityService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var overlay: CursorOverlay? = null

    private var cursorX = 0f
    private var cursorY = 0f
    private var screenWidth = 0
    private var screenHeight = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this

        val metrics = resources.displayMetrics
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        cursorX = screenWidth / 2f
        cursorY = screenHeight / 2f

        overlay = CursorOverlay(this)
        main.post { overlay?.show(cursorX, cursorY) }
        thread(name = "root-check") { RootBridge.check() }
        Log.i(TAG, "accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        val current = overlay
        overlay = null
        main.post { current?.hide() }
        super.onDestroy()
    }

    // --------------------------------------------------------------- pointer

    fun onMouse(action: String, dx: Float, dy: Float) {
        when (action) {
            MouseAction.MOVE -> {
                cursorX = (cursorX + dx).coerceIn(0f, screenWidth.toFloat())
                cursorY = (cursorY + dy).coerceIn(0f, screenHeight.toFloat())
                main.post { overlay?.move(cursorX, cursorY) }
            }

            MouseAction.TAP -> tap(90L)
            MouseAction.LONG_PRESS -> tap(800L)
            MouseAction.SCROLL -> scroll(if (dy >= 0) 1 else -1)
            MouseAction.SHOW -> main.post { overlay?.show(cursorX, cursorY) }
            MouseAction.HIDE -> main.post { overlay?.hide() }
        }
    }

    private fun tap(durationMs: Long) {
        val path = Path().apply { moveTo(cursorX, cursorY) }
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                .build(),
        )
    }

    private fun scroll(direction: Int) {
        val offset = (screenHeight * 0.22f).coerceIn(160f, 460f)
        val from = (cursorY + direction * offset).coerceIn(0f, screenHeight.toFloat())
        val to = (cursorY - direction * offset).coerceIn(0f, screenHeight.toFloat())
        val path = Path().apply {
            moveTo(cursorX, from)
            lineTo(cursorX, to)
        }
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 320L))
                .build(),
        )
    }

    private fun dispatch(gesture: GestureDescription) {
        // dispatchGesture was added in Android 7.0. Older TVs still support
        // keyboard/D-pad and accessibility-node actions, but not a mouse pad.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            main.post { dispatchGesture(gesture, null, null) }
        }
    }

    // ------------------------------------------------------------------ keys

    fun pressKey(key: String) {
        if (RootBridge.isAvailable && RootBridge.press(key)) return
        when (key) {
            Keys.UP -> moveFocus(android.view.View.FOCUS_UP)
            Keys.DOWN -> moveFocus(android.view.View.FOCUS_DOWN)
            Keys.LEFT -> moveFocus(android.view.View.FOCUS_LEFT)
            Keys.RIGHT -> moveFocus(android.view.View.FOCUS_RIGHT)
            Keys.TAB -> moveFocus(android.view.View.FOCUS_FORWARD)
            Keys.ENTER -> activateFocused()
            Keys.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            Keys.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            Keys.MENU -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            Keys.PLAY_PAUSE -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            Keys.VOLUME_UP -> adjustVolume(AudioManager.ADJUST_RAISE)
            Keys.VOLUME_DOWN -> adjustVolume(AudioManager.ADJUST_LOWER)
            Keys.MUTE -> toggleMute()
            Keys.BACKSPACE -> {
                if (!ImeBridge.backspace()) deleteText()
            }
        }
    }

    private fun moveFocus(direction: Int) {
        val root = rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        val target = (focused ?: root).focusSearch(direction) ?: return
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    }

    private fun activateFocused() {
        val root = rootInActiveWindow
        val node = root?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (node != null && node.isClickable) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            tap(90L)
        }
    }

    private fun mediaKey(code: Int) {
        @Suppress("DEPRECATION")
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun adjustVolume(direction: Int) {
        @Suppress("DEPRECATION")
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    private fun toggleMute() {
        @Suppress("DEPRECATION")
        val manager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        manager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_TOGGLE_MUTE,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    // ------------------------------------------------------------------ text

    fun inputText(text: String) {
        if (ImeBridge.commit(text)) return
        val node = focusedEditable()
        if (node == null) {
            tap(90L)
            return
        }
        val current = node.text?.toString().orEmpty()
        setText(node, current + text)
    }

    private fun deleteText() {
        val node = focusedEditable() ?: return
        val current = node.text?.toString().orEmpty()
        if (current.isEmpty()) return
        setText(node, current.dropLast(1))
    }

    private fun setText(node: AccessibilityNodeInfo, value: String) {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    private fun focusedEditable(): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
    }

    // --------------------------------------------------------------- actions

    fun global(action: String) {
        when (action) {
            GlobalAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            GlobalAction.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            GlobalAction.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            GlobalAction.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            GlobalAction.QUICK_SETTINGS -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            GlobalAction.SCREEN_OFF -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
        }
    }

    companion object {
        private const val TAG = "RemoteAccessibility"

        @Volatile
        var instance: RemoteAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, RemoteAccessibilityService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
