package com.helilxa.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import java.util.concurrent.ConcurrentHashMap

/** RAM-bounded album-art loader without Coil/Glide. One shared instance for UI and service. */
class ArtLoader private constructor(private val context: Context) {

    private val cacheBytes: Int = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(16_384)
        (maxKb / 12).coerceIn(4_096, 16_384) * 1024
    }

    private val cache = object : LruCache<String, Bitmap>(cacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    // Tracks that have no artwork: remembered so scrolling never repeats the slow fallback path.
    private val noArt = ConcurrentHashMap<String, Boolean>()

    fun loadArtwork(uri: Uri, targetPx: Int = 160): Bitmap? {
        val size = targetPx.coerceIn(64, 512)
        val key = "$uri#$size"
        cache.get(key)?.let { return it }
        if (noArt.containsKey(uri.toString())) return null

        val decoded = decode(uri, size)
        if (decoded == null) {
            noArt[uri.toString()] = true
            return null
        }
        cache.put(key, decoded)
        return decoded
    }

    fun clearCache() {
        cache.evictAll()
        noArt.clear()
    }

    private fun decode(uri: Uri, targetPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val bmp = context.contentResolver.loadThumbnail(uri, Size(targetPx, targetPx), null)
                if (bmp != null) return bmp
            } catch (ignored: Exception) {
                // fall through to embedded picture
            }
        }

        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val raw = retriever.embeddedPicture ?: return null
            decodeSampled(raw, targetPx)
        } catch (ignored: Exception) {
            null
        } finally {
            try {
                retriever?.release()
            } catch (ignored: Exception) {
            }
        }
    }

    private fun decodeSampled(data: ByteArray, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while ((bounds.outWidth / (sample * 2)) >= target && (bounds.outHeight / (sample * 2)) >= target) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(data, 0, data.size, opts)
    }

    companion object {
        @Volatile
        private var instance: ArtLoader? = null

        fun get(context: Context): ArtLoader {
            return instance ?: synchronized(this) {
                instance ?: ArtLoader(context.applicationContext).also { instance = it }
            }
        }
    }
}
