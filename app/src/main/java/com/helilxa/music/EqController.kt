package com.helilxa.music

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.log10

data class EqBand(val index: Int, val centerHz: Int, val levelMb: Int)

data class EqState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val bands: List<EqBand> = emptyList(),
    val minMb: Int = -1500,
    val maxMb: Int = 1500,
    val bassSupported: Boolean = false,
    val bassStrength: Int = 0,
    val loudSupported: Boolean = false,
    val loudGainMb: Int = 0
)

enum class EqPreset(val label: String, val anchors: List<Pair<Int, Int>>) {
    FLAT("FLAT", listOf(60 to 0, 14000 to 0)),
    BASS("BASS+", listOf(60 to 700, 250 to 350, 1000 to 0, 14000 to 100)),
    VOCAL("VOCAL", listOf(60 to -200, 250 to 100, 1000 to 450, 3600 to 500, 8000 to 200, 14000 to 0)),
    TREBLE("TREBLE", listOf(60 to -100, 1000 to 0, 3600 to 350, 8000 to 550, 14000 to 650))
}

/**
 * Android system audio effects (Equalizer, BassBoost, LoudnessEnhancer) attached once to the
 * service's audio session, so they stay active across every track and gapless transition.
 */
class EqController(private val prefs: Prefs) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null

    private var levels = IntArray(0)
    private var centers = IntArray(0)
    private var minMb = -1500
    private var maxMb = 1500
    private var eqOn = prefs.eqEnabled
    private var bassStrength = prefs.bassStrength
    private var loudGainMb = prefs.loudnessGainMb
    private var bassSupported = false

    private val _state = MutableStateFlow(EqState(enabled = prefs.eqEnabled))
    val state: StateFlow<EqState> = _state.asStateFlow()

    fun attach(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        release()

        try {
            val eq = Equalizer(0, audioSessionId)
            val range = eq.getBandLevelRange()
            minMb = range[0].toInt()
            maxMb = range[1].toInt()
            val count = eq.getNumberOfBands().toInt()
            val saved = prefs.loadEqBands()
            levels = IntArray(count) { i -> (saved.getOrNull(i) ?: 0).coerceIn(minMb, maxMb) }
            centers = IntArray(count) { i -> (eq.getCenterFreq(i.toShort()) / 1000).coerceAtLeast(20) }
            equalizer = eq
        } catch (ignored: Exception) {
            equalizer = null
        }

        try {
            val bass = BassBoost(0, audioSessionId)
            bassSupported = bass.getStrengthSupported()
            bassBoost = bass
        } catch (ignored: Exception) {
            bassBoost = null
            bassSupported = false
        }

        try {
            loudness = LoudnessEnhancer(audioSessionId)
        } catch (ignored: Exception) {
            loudness = null
        }

        applyAll()
        publish()
    }

    fun setEnabled(enabled: Boolean) {
        eqOn = enabled
        prefs.eqEnabled = enabled
        try {
            equalizer?.setEnabled(enabled)
        } catch (ignored: Exception) {
        }
        publish()
    }

    fun setBandLevel(index: Int, levelMb: Int) {
        if (index !in levels.indices) return
        val clamped = levelMb.coerceIn(minMb, maxMb)
        levels[index] = clamped
        try {
            equalizer?.setBandLevel(index.toShort(), clamped.toShort())
        } catch (ignored: Exception) {
        }
        publish()
    }

    /** Call when a slider drag ends. */
    fun persistBands() {
        prefs.saveEqBands(levels.toList())
    }

    fun applyPreset(preset: EqPreset) {
        for (i in levels.indices) {
            val target = curveAt(preset.anchors, centers[i]).coerceIn(minMb, maxMb)
            levels[i] = target
            try {
                equalizer?.setBandLevel(i.toShort(), target.toShort())
            } catch (ignored: Exception) {
            }
        }
        persistBands()
        publish()
    }

    fun setBass(strength: Int) {
        bassStrength = strength.coerceIn(0, 1000)
        prefs.bassStrength = bassStrength
        applyBass()
        publish()
    }

    fun setLoudness(gainMb: Int) {
        loudGainMb = gainMb.coerceIn(0, 1500)
        prefs.loudnessGainMb = loudGainMb
        applyLoud()
        publish()
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (ignored: Exception) {
        }
        try {
            bassBoost?.release()
        } catch (ignored: Exception) {
        }
        try {
            loudness?.release()
        } catch (ignored: Exception) {
        }
        equalizer = null
        bassBoost = null
        loudness = null
    }

    private fun applyAll() {
        try {
            equalizer?.let { eq ->
                for (i in levels.indices) eq.setBandLevel(i.toShort(), levels[i].toShort())
                eq.setEnabled(eqOn)
            }
        } catch (ignored: Exception) {
        }
        applyBass()
        applyLoud()
    }

    private fun applyBass() {
        try {
            bassBoost?.let { bass ->
                if (bassSupported) {
                    bass.setStrength(bassStrength.toShort())
                    bass.setEnabled(bassStrength > 0)
                }
            }
        } catch (ignored: Exception) {
        }
    }

    private fun applyLoud() {
        try {
            loudness?.let { loud ->
                loud.setTargetGain(loudGainMb)
                loud.setEnabled(loudGainMb > 0)
            }
        } catch (ignored: Exception) {
        }
    }

    private fun publish() {
        _state.value = EqState(
            available = equalizer != null,
            enabled = eqOn,
            bands = centers.indices.map { EqBand(it, centers[it], levels[it]) },
            minMb = minMb,
            maxMb = maxMb,
            bassSupported = bassBoost != null && bassSupported,
            bassStrength = bassStrength,
            loudSupported = loudness != null,
            loudGainMb = loudGainMb
        )
    }

    private fun curveAt(anchors: List<Pair<Int, Int>>, hz: Int): Int {
        if (hz <= anchors.first().first) return anchors.first().second
        if (hz >= anchors.last().first) return anchors.last().second
        for (i in 0 until anchors.size - 1) {
            val (h0, g0) = anchors[i]
            val (h1, g1) = anchors[i + 1]
            if (hz in h0..h1) {
                val span = log10(h1.toDouble()) - log10(h0.toDouble())
                val t = (log10(hz.toDouble()) - log10(h0.toDouble())) / span
                return (g0 + (g1 - g0) * t).toInt()
            }
        }
        return 0
    }
}
