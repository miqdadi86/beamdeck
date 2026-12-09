package com.beamdeck.tv.input

import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.TextView

/**
 * Invisible-on-TV keyboard. Text typed on the phone is committed straight into
 * the focused field of whatever app is open.
 */
class RemoteImeService : InputMethodService() {

    override fun onCreate() {
        super.onCreate()
        ImeBridge.attach(this)
    }

    override fun onDestroy() {
        ImeBridge.detach(this)
        super.onDestroy()
    }

    override fun onCreateInputView(): View = TextView(this).apply {
        text = "لوحة مفاتيح BeamDeck — اكتب من هاتفك"
        gravity = Gravity.CENTER
        textSize = 16f
        setPadding(24, 24, 24, 24)
    }

    fun commit(text: String): Boolean {
        val connection = currentInputConnection ?: return false
        connection.commitText(text, 1)
        return true
    }

    fun backspace(): Boolean {
        val connection = currentInputConnection ?: return false
        connection.deleteSurroundingText(1, 0)
        return true
    }

    fun enter(): Boolean {
        val connection = currentInputConnection ?: return false
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        connection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        return true
    }
}
