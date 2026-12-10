package com.helilxa.music

import android.content.Context
import android.content.SharedPreferences

/** Tiny SharedPreferences wrapper: no database, no extra dependencies. */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("helilxa_music_prefs", Context.MODE_PRIVATE)

    var lastTrackId: Long
        get() = sp.getLong(KEY_LAST_TRACK_ID, -1L)
        set(value) = sp.edit().putLong(KEY_LAST_TRACK_ID, value).apply()

    var lastPositionMs: Long
        get() = sp.getLong(KEY_LAST_POSITION_MS, 0L)
        set(value) = sp.edit().putLong(KEY_LAST_POSITION_MS, value.coerceAtLeast(0L)).apply()

    var shuffleEnabled: Boolean
        get() = sp.getBoolean(KEY_SHUFFLE, false)
        set(value) = sp.edit().putBoolean(KEY_SHUFFLE, value).apply()

    var repeatMode: RepeatMode
        get() = enumOf(sp.getString(KEY_REPEAT_MODE, null), RepeatMode.OFF)
        set(value) = sp.edit().putString(KEY_REPEAT_MODE, value.name).apply()

    var themeStyle: AppThemeStyle
        get() = enumOf(sp.getString(KEY_THEME_STYLE, null), AppThemeStyle.NOTHING_OS)
        set(value) = sp.edit().putString(KEY_THEME_STYLE, value.name).apply()

    var sortMode: SortMode
        get() = enumOf(sp.getString(KEY_SORT_MODE, null), SortMode.RECENT)
        set(value) = sp.edit().putString(KEY_SORT_MODE, value.name).apply()

    var eqEnabled: Boolean
        get() = sp.getBoolean(KEY_EQ_ENABLED, false)
        set(value) = sp.edit().putBoolean(KEY_EQ_ENABLED, value).apply()

    var bassStrength: Int
        get() = sp.getInt(KEY_BASS, 0)
        set(value) = sp.edit().putInt(KEY_BASS, value).apply()

    var loudnessGainMb: Int
        get() = sp.getInt(KEY_LOUDNESS, 0)
        set(value) = sp.edit().putInt(KEY_LOUDNESS, value).apply()

    var playbackSpeed: Float
        get() = sp.getFloat(KEY_SPEED, 1f)
        set(value) = sp.edit().putFloat(KEY_SPEED, value).apply()

    var libraryTab: Int
        get() = sp.getInt(KEY_LIB_TAB, 0)
        set(value) = sp.edit().putInt(KEY_LIB_TAB, value).apply()

    var libraryScroll: Int
        get() = sp.getInt(KEY_LIB_SCROLL, 0)
        set(value) = sp.edit().putInt(KEY_LIB_SCROLL, value.coerceAtLeast(0)).apply()

    fun loadEqBands(): List<Int> {
        val raw = sp.getString(KEY_EQ_BANDS, null)
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }
    }

    fun saveEqBands(levelsMb: List<Int>) {
        sp.edit().putString(KEY_EQ_BANDS, levelsMb.joinToString(",")).apply()
    }

    fun loadQueueIds(): List<Long> {
        val raw = sp.getString(KEY_QUEUE_IDS, null)
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }
    }

    fun saveQueueIds(ids: List<Long>) {
        sp.edit().putString(KEY_QUEUE_IDS, ids.joinToString(",")).apply()
    }

    private inline fun <reified E : Enum<E>> enumOf(raw: String?, fallback: E): E {
        if (raw == null) return fallback
        return try {
            enumValueOf<E>(raw)
        } catch (ignored: IllegalArgumentException) {
            fallback
        }
    }

    companion object {
        private const val KEY_LAST_TRACK_ID = "last_track_id"
        private const val KEY_LAST_POSITION_MS = "last_position_ms"
        private const val KEY_SHUFFLE = "shuffle_enabled"
        private const val KEY_REPEAT_MODE = "repeat_mode"
        private const val KEY_THEME_STYLE = "theme_style"
        private const val KEY_SORT_MODE = "sort_mode"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_BANDS = "eq_bands_mb_v2"
        private const val KEY_BASS = "bass_strength"
        private const val KEY_LOUDNESS = "loudness_gain_mb"
        private const val KEY_QUEUE_IDS = "queue_ids"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_LIB_TAB = "library_tab"
        private const val KEY_LIB_SCROLL = "library_scroll"
    }
}
