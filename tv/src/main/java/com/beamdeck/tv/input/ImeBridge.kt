package com.beamdeck.tv.input

/** Connects the WebSocket layer with the active BeamDeck input method. */
object ImeBridge {

    @Volatile
    private var service: RemoteImeService? = null

    fun attach(inputMethod: RemoteImeService) {
        service = inputMethod
    }

    fun detach(inputMethod: RemoteImeService) {
        if (service === inputMethod) service = null
    }

    fun isActive(): Boolean = service != null

    fun commit(text: String): Boolean {
        val target = service ?: return false
        return target.commit(text)
    }

    fun backspace(): Boolean {
        val target = service ?: return false
        return target.backspace()
    }

    fun enter(): Boolean {
        val target = service ?: return false
        return target.enter()
    }
}
