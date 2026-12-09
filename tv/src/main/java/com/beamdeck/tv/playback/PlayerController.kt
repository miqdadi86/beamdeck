package com.beamdeck.tv.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.beamdeck.core.PlaybackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps ExoPlayer (HLS / DASH / progressive) and publishes a [PlaybackState]
 * snapshot that the phone reads to render its controls.
 */
class PlayerController private constructor(private val context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private var exo: ExoPlayer? = null
    private var title: String = ""
    private var sourceUrl: String = ""

    private val _state = MutableStateFlow(PlaybackState())
    val state = _state.asStateFlow()

    private val _videoSize = MutableStateFlow(0 to 0)
    val videoSize = _videoSize.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError = _lastError.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = publish()

        override fun onIsPlayingChanged(isPlaying: Boolean) = publish()

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _videoSize.value = videoSize.width to videoSize.height
        }

        override fun onPlayerError(error: PlaybackException) {
            _lastError.value = error.localizedMessage ?: "خطأ في التشغيل"
        }
    }

    fun player(): ExoPlayer = exo ?: ExoPlayer.Builder(context).build().also { created ->
        created.addListener(listener)
        exo = created
    }

    fun play(url: String, title: String, startPositionMs: Long = 0L) {
        main.post {
            val p = player()
            this.title = title
            this.sourceUrl = url
            _lastError.value = null
            p.setMediaItem(MediaItem.fromUri(url))
            p.prepare()
            if (startPositionMs > 0) p.seekTo(startPositionMs)
            p.playWhenReady = true
            publish()
        }
    }

    fun pause() = main.post { exo?.pause() }

    fun resume() = main.post { exo?.play() }

    fun stop() = main.post {
        exo?.stop()
        exo?.clearMediaItems()
        title = ""
        sourceUrl = ""
        publish()
    }

    fun seekTo(positionMs: Long) = main.post { exo?.seekTo(positionMs.coerceAtLeast(0)) }

    fun setVolume(level: Int) = main.post { exo?.volume = (level.coerceIn(0, 100)) / 100f }

    fun setMuted(muted: Boolean) = main.post {
        val p = exo ?: return@post
        p.volume = if (muted) 0f else 0.6f
    }

    fun setSpeed(speed: Float) = main.post { exo?.setPlaybackSpeed(speed.coerceIn(0.25f, 3f)) }

    fun attachSurface(surfaceView: SurfaceView) {
        main.post { exo?.setVideoSurfaceView(surfaceView) }
    }

    fun release() {
        main.post {
            exo?.release()
            exo = null
        }
    }

    private fun publish() {
        val p = exo ?: return
        val duration = p.duration.takeIf { it > 0 } ?: 0L
        _state.value = PlaybackState(
            title = title,
            url = sourceUrl,
            playing = p.isPlaying,
            positionMs = p.currentPosition.coerceAtLeast(0),
            durationMs = duration,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            volume = (p.volume * 100).toInt(),
            muted = p.volume == 0f,
        )
    }

    companion object {
        @Volatile
        private var instance: PlayerController? = null

        fun get(context: Context): PlayerController = instance ?: synchronized(this) {
            instance ?: PlayerController(context.applicationContext).also { instance = it }
        }
    }
}
