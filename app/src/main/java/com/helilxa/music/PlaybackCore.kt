package com.helilxa.music

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Thin, careful wrapper around the Android platform [MediaPlayer].
 *
 * What it adds on top of a bare MediaPlayer (this is the "elite" part, no external engine):
 *  - gapless playback: the next track is prepared in advance and chained with setNextMediaPlayer
 *  - a skipped-to track is prepared while the old one keeps playing, then swapped with a tiny
 *    cross-fade, so skipping never leaves a silent gap or a click
 *  - no fade on play, 12 ms anti-click ramp on pause/skip (track starts and ends stay untouched)
 *  - one fixed audio session so system effects (EQ, bass, loudness) survive every track change
 *  - audio-focus ducking volume
 *
 * Everything runs on the main thread.
 */
class PlaybackCore(
    private val context: Context,
    private val sessionId: Int,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        /** A track requested with [load] is ready (and playing if autoPlay was true). */
        fun onCorePrepared(trackId: Long, durationMs: Int)

        /** The preloaded next track took over without a gap. */
        fun onCoreGaplessAdvance(trackId: Long, durationMs: Int)

        /** The current track ended and no next track was chained. */
        fun onCoreCompleted(trackId: Long)

        /** The requested/current track could not be played. */
        fun onCoreError(trackId: Long)
    }

    private class Slot(val track: Track, val player: MediaPlayer) {
        var prepared = false
    }

    private val handler = Handler(Looper.getMainLooper())

    private var current: Slot? = null
    private var incoming: Slot? = null
    private var next: Slot? = null
    private var nextLinked = false
    private val retired = ArrayList<MediaPlayer>()

    private var incomingStartMs = 0L
    private var incomingAutoPlay = true

    private var duckVolume = 1f
    private var speed = 1f
    private var fadeVolume = 1f
    private var fadeToken = 0

    val hasPlayer: Boolean get() = current != null

    /** True while a requested track is still being prepared. */
    val isSwitching: Boolean get() = incoming != null

    val isPlaying: Boolean
        get() = try {
            current?.player?.isPlaying == true
        } catch (ignored: Exception) {
            false
        }

    fun positionMs(): Long = try {
        (current?.player?.currentPosition ?: 0).toLong().coerceAtLeast(0L)
    } catch (ignored: Exception) {
        0L
    }

    fun durationMs(): Long = try {
        (current?.player?.duration ?: 0).toLong().coerceAtLeast(0L)
    } catch (ignored: Exception) {
        0L
    }

    // ---------------------------------------------------------------- loading

    fun load(track: Track, startMs: Long, autoPlay: Boolean) {
        discardIncoming()
        discardNext()

        val slot = createSlot(track)
        if (slot == null) {
            callbacks.onCoreError(track.id)
            return
        }
        incoming = slot
        incomingStartMs = startMs.coerceAtLeast(0L)
        incomingAutoPlay = autoPlay
        try {
            slot.player.prepareAsync()
        } catch (ignored: Exception) {
            incoming = null
            releaseQuietly(slot.player)
            callbacks.onCoreError(track.id)
        }
    }

    private fun handleIncomingPrepared(slot: Slot) {
        if (slot !== incoming) {
            releaseQuietly(slot.player)
            return
        }
        incoming = null
        slot.prepared = true

        val old = current
        current = slot
        fadeToken++
        if (old != null) {
            val oldVolume = duckVolume * fadeVolume
            fadeVolume = 1f
            retire(old.player, oldVolume)
        }
        fadeVolume = 1f

        val duration = safeDuration(slot.player)
        try {
            if (incomingStartMs > 0L) {
                slot.player.seekTo(incomingStartMs.coerceAtMost(duration.toLong()).toInt())
            }
            if (incomingAutoPlay) {
                fadeVolume = 0f
                applyVolume()
                slot.player.start()
                applySpeed(force = false)
                fadeTo(1f, FADE_IN_MS, null)
            } else {
                applyVolume()
            }
        } catch (ignored: Exception) {
            current = null
            releaseQuietly(slot.player)
            callbacks.onCoreError(slot.track.id)
            return
        }
        callbacks.onCorePrepared(slot.track.id, duration)
    }

    // ---------------------------------------------------------------- gapless preload

    /** Chain [track] (or nothing) as the track that plays right after the current one. */
    fun setNext(track: Track?) {
        if (current == null || incoming != null) return
        if (track == null) {
            discardNext()
            return
        }
        if (next?.track?.id == track.id) return
        discardNext()

        val slot = createSlot(track) ?: return
        next = slot
        try {
            slot.player.prepareAsync()
        } catch (ignored: Exception) {
            discardNext()
        }
    }

    private fun handleNextPrepared(slot: Slot) {
        val cur = current
        if (slot !== next || cur == null || incoming != null) {
            if (slot !== next) releaseQuietly(slot.player)
            return
        }
        slot.prepared = true
        try {
            cur.player.setNextMediaPlayer(slot.player)
            nextLinked = true
            val v = duckVolume * fadeVolume
            slot.player.setVolume(v, v)
        } catch (ignored: Exception) {
            discardNext()
        }
    }

    private fun discardNext() {
        val slot = next ?: return
        next = null
        if (nextLinked) {
            try {
                current?.player?.setNextMediaPlayer(null)
            } catch (ignored: Exception) {
            }
        }
        nextLinked = false
        releaseQuietly(slot.player)
    }

    private fun discardIncoming() {
        val slot = incoming ?: return
        incoming = null
        releaseQuietly(slot.player)
    }

    // ---------------------------------------------------------------- transport

    fun play() {
        val player = current?.player ?: return
        try {
            if (!player.isPlaying) {
                fadeToken++
                fadeVolume = 0f
                applyVolume()
                player.start()
                applySpeed(force = false)
            }
            fadeTo(1f, FADE_IN_MS, null)
        } catch (ignored: Exception) {
        }
    }

    /** Pauses with a short fade-out (0 = immediate, used for focus loss and headset unplug). */
    fun pause(fadeOutMs: Int) {
        val player = current?.player ?: return
        if (fadeOutMs <= 0) {
            fadeToken++
            try {
                if (player.isPlaying) player.pause()
            } catch (ignored: Exception) {
            }
            fadeVolume = 1f
            applyVolume()
            return
        }
        fadeTo(0f, fadeOutMs) {
            try {
                if (player.isPlaying) player.pause()
            } catch (ignored: Exception) {
            }
            fadeVolume = 1f
            applyVolume()
        }
    }

    fun seekTo(ms: Long) {
        val player = current?.player ?: return
        try {
            player.seekTo(ms.coerceAtLeast(0L), MediaPlayer.SEEK_CLOSEST)
        } catch (ignored: Exception) {
        }
    }

    /** The track being prepared must stay paused when it is ready (user paused during a switch). */
    fun holdIncoming() {
        incomingAutoPlay = false
    }

    /** Playback speed (pitch is preserved by the platform). Applied only while playing: setting it on a paused MediaPlayer can start it. */
    fun setSpeed(value: Float) {
        speed = value.coerceIn(0.5f, 2f)
        applySpeed(force = true)
    }

    private fun applySpeed(force: Boolean) {
        if (!force && speed == 1f) return
        val player = current?.player ?: return
        try {
            if (player.isPlaying) {
                player.playbackParams = player.playbackParams.setSpeed(speed)
            }
        } catch (ignored: Exception) {
        }
    }

    fun setDuck(volume: Float) {
        duckVolume = volume.coerceIn(0f, 1f)
        applyVolume()
    }

    fun release() {
        fadeToken++
        handler.removeCallbacksAndMessages(null)
        discardIncoming()
        discardNext()
        current?.let { releaseQuietly(it.player) }
        current = null
        for (player in retired) releaseQuietly(player)
        retired.clear()
    }

    // ---------------------------------------------------------------- internals

    private fun createSlot(track: Track): Slot? {
        val player = MediaPlayer()
        val slot = Slot(track, player)
        try {
            if (sessionId > 0) player.setAudioSessionId(sessionId)
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            player.setDataSource(context, track.uri)
        } catch (ignored: Exception) {
            releaseQuietly(player)
            return null
        }

        player.setOnPreparedListener {
            if (slot === incoming) {
                handleIncomingPrepared(slot)
            } else if (slot === next) {
                handleNextPrepared(slot)
            } else {
                releaseQuietly(player)
            }
        }
        player.setOnCompletionListener { handleCompletion(slot) }
        player.setOnErrorListener { _, _, _ ->
            handleError(slot)
            true
        }
        return slot
    }

    private fun handleCompletion(slot: Slot) {
        val cur = current
        if (cur == null || cur !== slot || incoming != null) return

        val following = next
        if (following != null && nextLinked && following.prepared) {
            current = following
            next = null
            nextLinked = false
            releaseQuietly(cur.player)
            applyVolume()
            applySpeed(force = false)
            callbacks.onCoreGaplessAdvance(following.track.id, safeDuration(following.player))
        } else {
            callbacks.onCoreCompleted(cur.track.id)
        }
    }

    private fun handleError(slot: Slot) {
        when {
            slot === incoming -> {
                incoming = null
                releaseQuietly(slot.player)
                callbacks.onCoreError(slot.track.id)
            }
            slot === current -> {
                discardNext()
                current = null
                releaseQuietly(slot.player)
                callbacks.onCoreError(slot.track.id)
            }
            slot === next -> discardNext()
            else -> releaseQuietly(slot.player)
        }
    }

    private fun safeDuration(player: MediaPlayer): Int = try {
        player.duration.coerceAtLeast(0)
    } catch (ignored: Exception) {
        0
    }

    private fun applyVolume() {
        val v = duckVolume * fadeVolume
        try {
            current?.player?.setVolume(v, v)
        } catch (ignored: Exception) {
        }
        try {
            next?.player?.setVolume(v, v)
        } catch (ignored: Exception) {
        }
    }

    private fun fadeTo(target: Float, durationMs: Int, onDone: (() -> Unit)?) {
        val token = ++fadeToken
        val from = fadeVolume
        if (durationMs <= 0 || from == target) {
            fadeVolume = target
            applyVolume()
            onDone?.invoke()
            return
        }
        val startedAt = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                if (token != fadeToken) return
                val f = ((SystemClock.uptimeMillis() - startedAt).toFloat() / durationMs).coerceIn(0f, 1f)
                fadeVolume = from + (target - from) * f
                applyVolume()
                if (f < 1f) handler.postDelayed(this, FADE_STEP_MS) else onDone?.invoke()
            }
        }
        handler.post(step)
    }

    /** Fade the replaced player out quickly, then release it. */
    private fun retire(player: MediaPlayer, startVolume: Float) {
        retired.add(player)
        val startedAt = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val f = ((SystemClock.uptimeMillis() - startedAt).toFloat() / SWAP_FADE_MS).coerceIn(0f, 1f)
                try {
                    val v = startVolume * (1f - f)
                    player.setVolume(v, v)
                } catch (ignored: Exception) {
                }
                if (f < 1f) {
                    handler.postDelayed(this, FADE_STEP_MS)
                } else {
                    retired.remove(player)
                    releaseQuietly(player)
                }
            }
        }
        handler.post(step)
    }

    private fun releaseQuietly(player: MediaPlayer) {
        try {
            player.setOnPreparedListener(null)
            player.setOnCompletionListener(null)
            player.setOnErrorListener(null)
            player.reset()
        } catch (ignored: Exception) {
        }
        try {
            player.release()
        } catch (ignored: Exception) {
        }
    }

    companion object {
        private const val FADE_IN_MS = 0
        private const val SWAP_FADE_MS = 12
        private const val FADE_STEP_MS = 16L
    }
}
