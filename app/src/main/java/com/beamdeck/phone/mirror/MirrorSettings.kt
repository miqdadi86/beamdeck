package com.beamdeck.phone.mirror

/** Quality knobs for screen mirroring. Lower values mean smoother casting. */
data class MirrorSettings(
    val maxWidth: Int = 960,
    val quality: Int = 55,
    val fps: Int = 12,
) {
    companion object {
        val PRESETS = listOf(
            MirrorSettings(maxWidth = 640, quality = 45, fps = 8),
            MirrorSettings(maxWidth = 960, quality = 55, fps = 12),
            MirrorSettings(maxWidth = 1280, quality = 65, fps = 15),
        )
    }
}
