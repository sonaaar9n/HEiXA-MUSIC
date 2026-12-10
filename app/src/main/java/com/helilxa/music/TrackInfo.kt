package com.helilxa.music

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns

/** Technical details shown in the track info dialog. Values that cannot be read stay at 0 / blank. */
data class TrackDetails(
    val mime: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channels: Int = 0,
    val sizeBytes: Long = 0L
)

object TrackInfo {

    /** Builds a playable Track for a file opened from another app (Open with). */
    fun externalTrack(context: Context, uri: android.net.Uri): Track {
        var name = ""
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0).orEmpty()
            }
        } catch (ignored: Exception) {
        }
        if (name.isBlank()) name = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        if (name.isBlank()) name = "Audio"
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").uppercase(java.util.Locale.ROOT)
        var title = base
        var artist = Library.UNKNOWN_ARTIST
        val cut = base.indexOf(" - ")
        if (cut in 1..60) {
            artist = base.substring(0, cut).trim()
            title = base.substring(cut + 3).trim().ifEmpty { base }
        }
        val id = -(Math.abs(uri.toString().hashCode()).toLong()) - 2L
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = "",
            durationMs = 0L,
            uri = uri,
            folderPath = "",
            folderName = "",
            dateAdded = System.currentTimeMillis() / 1000L,
            format = if (ext.isNotEmpty() && ext.length <= 5) ext else "AUDIO",
            searchKey = ""
        )
    }


    fun load(context: Context, track: Track): TrackDetails {
        var mime = ""
        var bitrate = 0
        var sampleRate = 0
        var channels = 0
        var size = 0L

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, track.uri, null)
            if (extractor.trackCount > 0) {
                val f = extractor.getTrackFormat(0)
                if (f.containsKey(MediaFormat.KEY_MIME)) mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                if (f.containsKey(MediaFormat.KEY_BIT_RATE)) bitrate = f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000
            }
        } catch (ignored: Exception) {
        } finally {
            try {
                extractor.release()
            } catch (ignored: Exception) {
            }
        }

        try {
            context.contentResolver.query(track.uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) size = c.getLong(0)
            }
        } catch (ignored: Exception) {
        }

        if (bitrate <= 0) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, track.uri)
                val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                bitrate = (raw?.toLongOrNull() ?: 0L).toInt() / 1000
            } catch (ignored: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (ignored: Exception) {
                }
            }
        }
        if (bitrate <= 0 && size > 0L && track.durationMs > 0L) {
            bitrate = (size * 8L / track.durationMs).toInt()
        }
        return TrackDetails(mime, bitrate, sampleRate, channels, size)
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "-"
        val mb = bytes / 1_048_576.0
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
        else String.format(java.util.Locale.US, "%d KB", bytes / 1024L)
    }
}
