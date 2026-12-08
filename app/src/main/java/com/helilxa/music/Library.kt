package com.helilxa.music

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.util.Locale

/** MediaStore scanner. Scans once; search, sort and folders are derived in memory. */
class Library(private val context: Context) {

    data class Snapshot(val tracks: List<Track>)

    fun scan(): Snapshot {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DISPLAY_NAME
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val parsed = ArrayList<Track>()

        context.contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val durationMs = cursor.getLong(durationCol)
                val sizeBytes = cursor.getLong(sizeCol)

                val rawPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val relativePath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val fileName = displayName.ifBlank {
                    rawPath.substringAfterLast('/').ifBlank { cursor.getString(titleCol).orEmpty() }
                }
                val pathForChecks = rawPath.ifBlank { relativePath + fileName }
                if (pathForChecks.isBlank() || isHiddenPath(pathForChecks)) continue

                val mime = cursor.getString(mimeCol).orEmpty().lowercase(Locale.ROOT)
                val isMp3 = mime == "audio/mpeg" || mime == "audio/mp3" ||
                    fileName.endsWith(".mp3", ignoreCase = true)

                // Clutter filter (voice notes, tiny clips). MP3 files are always kept.
                if (!isMp3 && (durationMs < MIN_DURATION_MS || sizeBytes < MIN_SIZE_BYTES)) continue

                val relativeFolder = relativePath.trimEnd('/')
                val folderPath = relativeFolder.ifBlank {
                    File(pathForChecks).parentFile?.path ?: "UNKNOWN"
                }
                val folderName = File(folderPath).name
                    .takeIf { it.isNotBlank() }
                    ?.uppercase(Locale.ROOT) ?: "ROOT"

                val rawTitle = cursor.getString(titleCol)?.trim()
                val title = if (!rawTitle.isNullOrBlank()) {
                    rawTitle
                } else {
                    fileName.substringBeforeLast('.', fileName)
                }

                val rawArtist = cursor.getString(artistCol)?.trim()
                val artist = if (!rawArtist.isNullOrBlank() && !rawArtist.equals("<unknown>", true)) {
                    rawArtist
                } else {
                    UNKNOWN_ARTIST
                }

                val rawAlbum = cursor.getString(albumCol)?.trim()
                val album = if (!rawAlbum.isNullOrBlank() && !rawAlbum.equals("<unknown>", true)) {
                    rawAlbum
                } else {
                    folderName
                }

                parsed.add(
                    Track(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        uri = ContentUris.withAppendedId(collection, id),
                        folderPath = folderPath,
                        folderName = folderName,
                        dateAdded = cursor.getLong(dateCol),
                        searchKey = "$title $artist $album $folderName".lowercase(Locale.ROOT)
                    )
                )
            }
        }
        return Snapshot(parsed)
    }

    private fun isHiddenPath(path: String): Boolean {
        return path.split('/', '\\').any { it.startsWith(".") && it != "." && it != ".." }
    }

    companion object {
        const val MIN_DURATION_MS: Long = 30_000L
        const val MIN_SIZE_BYTES: Long = 1_048_576L
        const val UNKNOWN_ARTIST = "Unknown artist"

        fun sorted(tracks: List<Track>, mode: SortMode): List<Track> = when (mode) {
            SortMode.RECENT -> tracks.sortedWith(
                compareByDescending<Track> { it.dateAdded }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            SortMode.TITLE -> tracks.sortedWith(
                compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            SortMode.ARTIST -> tracks.sortedWith(
                compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.artist }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
        }

        fun foldersOf(tracks: List<Track>): List<AudioFolder> {
            return tracks
                .groupBy { it.folderPath }
                .map { (path, items) -> AudioFolder(path, items.first().folderName, items.size) }
                .sortedWith(compareBy<AudioFolder, String>(String.CASE_INSENSITIVE_ORDER) { it.name })
        }

        fun filtered(tracks: List<Track>, query: String): List<Track> {
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return tracks
            return tracks.filter { it.searchKey.contains(q) }
        }
    }
}
