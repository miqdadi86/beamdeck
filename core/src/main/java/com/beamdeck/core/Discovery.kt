package com.beamdeck.core

/** Helpers for the mDNS (NSD) advertisement of the hub. */
object Discovery {

    /** DNS-SD instance label shown to receivers, e.g. `BeamDeck - loai`. */
    fun serviceName(hubName: String): String {
        val safe = hubName.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").take(40).ifBlank { "BeamDeck" }
        return "BeamDeck - $safe"
    }

    /** Extracts the TXT `port` / `version` record values used during discovery. */
    fun txtRecord(port: Int, version: String): Map<String, String> = mapOf(
        "port" to port.toString(),
        "version" to version,
        "proto" to Protocol.PROTOCOL_VERSION.toString(),
    )

    fun baseUrl(host: String, port: Int): String = "http://$host:$port"

    fun wsUrl(host: String, port: Int): String = "ws://$host:$port${Protocol.WS_PATH}"

    fun tvPageUrl(host: String, port: Int): String = "http://$host:$port${Protocol.Path.TV_PAGE}"
}
