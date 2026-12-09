package com.beamdeck.core

/**
 * Every constant that both sides of the link must agree on lives here:
 * ports, paths, message type names and command keys.
 */
object Protocol {

    /** Default TCP port of the hub (the phone) HTTP + WebSocket server. */
    const val DEFAULT_PORT = 8765
    const val CONTROL_PORT_OFFSET = 1
    const val DEFAULT_CONTROL_PORT = DEFAULT_PORT + CONTROL_PORT_OFFSET

    /** UDP broadcast port used as a fallback when legacy TV NSD is unreliable. */
    const val DISCOVERY_UDP_PORT = 8767

    /** WebSocket endpoint used by every receiver (Android TV app or browser). */
    const val WS_PATH = "/ws"

    /** mDNS / NSD service type advertised by the phone. */
    const val MDNS_SERVICE_TYPE = "_beamdeck._tcp."

    /** Version of the JSON protocol; bumped when a breaking change happens. */
    const val PROTOCOL_VERSION = 1

    /** Largest screen-mirror frame accepted by a receiver (bytes). */
    const val MAX_FRAME_BYTES = 4 * 1024 * 1024

    /** Magic byte prefixing every binary mirror frame. */
    const val FRAME_MAGIC: Byte = 0xB1.toByte()

    /** HTTP routes. */
    object Path {
        const val INFO = "/api/info"
        const val PAIR = "/api/pair"
        const val FILES = "/api/files"
        const val FILE_PREFIX = "/api/file/"
        const val TV_PAGE = "/tv"
        const val HEALTH = "/health"
    }

    /** Timeouts (milliseconds). */
    const val PAIRING_CODE_TTL_MS = 10 * 60 * 1000L
    const val WS_PING_INTERVAL_MS = 20_000L
    const val WS_RECONNECT_DELAY_MS = 3_000L
}

/** Message `type` values exchanged over the WebSocket. */
object MsgType {
    // handshake ------------------------------------------------------------
    const val HELLO = "hello"
    const val WELCOME = "welcome"
    const val REJECTED = "rejected"
    const val BYE = "bye"
    const val PING = "ping"
    const val PONG = "pong"
    const val DEVICE_INFO = "device_info"

    // phone -> receiver: playback ------------------------------------------
    const val PLAY = "play"
    const val PAUSE = "pause"
    const val RESUME = "resume"
    const val STOP = "stop"
    const val SEEK = "seek"
    const val VOLUME = "volume"
    const val MUTE = "mute"
    const val SPEED = "speed"

    // phone -> receiver: files ---------------------------------------------
    const val OPEN_FILE = "open_file"
    const val INSTALL_APK = "install_apk"
    const val CANCEL_DOWNLOAD = "cancel_download"

    // phone -> receiver: remote control ------------------------------------
    const val MOUSE = "mouse"
    const val KEY = "key"
    const val TEXT = "text"
    const val GLOBAL = "global"
    const val LAUNCH_APP = "launch_app"
    const val TOAST = "toast"

    // phone -> receiver: screen mirroring ----------------------------------
    const val MIRROR_START = "mirror_start"
    const val MIRROR_STOP = "mirror_stop"

    // receiver -> phone -----------------------------------------------------
    const val STATE = "state"
    const val PROGRESS = "progress"
    const val EVENT = "event"
    const val FILES_REQUEST = "files_request"
    const val ERROR = "error"
}

/** Pointer commands sent inside a [MsgType.MOUSE] message. */
object MouseAction {
    const val MOVE = "move"
    const val TAP = "tap"
    const val LONG_PRESS = "long_press"
    const val SWIPE = "swipe"
    const val SCROLL = "scroll"
    const val SHOW = "show"
    const val HIDE = "hide"
}

/** Virtual key names understood by the Android TV receiver. */
object Keys {
    const val UP = "UP"
    const val DOWN = "DOWN"
    const val LEFT = "LEFT"
    const val RIGHT = "RIGHT"
    const val ENTER = "ENTER"
    const val BACK = "BACK"
    const val HOME = "HOME"
    const val MENU = "MENU"
    const val PLAY_PAUSE = "PLAY_PAUSE"
    const val VOLUME_UP = "VOLUME_UP"
    const val VOLUME_DOWN = "VOLUME_DOWN"
    const val MUTE = "MUTE"
    const val BACKSPACE = "BACKSPACE"
    const val TAB = "TAB"
}

/** Global accessibility actions understood by the Android TV receiver. */
object GlobalAction {
    const val BACK = "back"
    const val HOME = "home"
    const val RECENTS = "recents"
    const val NOTIFICATIONS = "notifications"
    const val QUICK_SETTINGS = "quick_settings"
    const val SCREEN_ON = "screen_on"
    const val SCREEN_OFF = "screen_off"
}

/** Roles reported in the handshake. */
object Role {
    const val TV = "tv"
    const val WEB = "web"
    const val PHONE = "phone"
}

/** File kinds used by both the hub and the receivers. */
object FileKind {
    const val VIDEO = "video"
    const val AUDIO = "audio"
    const val IMAGE = "image"
    const val APK = "apk"
    const val OTHER = "other"
}
