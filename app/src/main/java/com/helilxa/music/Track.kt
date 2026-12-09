package com.helilxa.music

import android.net.Uri
import java.util.Locale

enum class RepeatMode { OFF, ALL, ONE }

enum class EngineState { IDLE, PLAYING, PAUSED, ERROR }

enum class SortMode(val label: String) {
    RECENT("NEW"),
    TITLE("A-Z"),
    ARTIST("ARTIST"),
    FORMAT("FORMAT");

    fun next(): SortMode = when (this) {
        RECENT -> TITLE
        TITLE -> ARTIST
        ARTIST -> FORMAT
        FORMAT -> RECENT
    }
}

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val folderPath: String,
    val folderName: String,
    val dateAdded: Long,
    val format: String,
    val searchKey: String
)

data class AudioFolder(
    val path: String,
    val name: String,
    val trackCount: Int
)

/** mm:ss or h:mm:ss text for a duration in milliseconds. */
fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
