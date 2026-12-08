package com.helilxa.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.support.v4.media.session.MediaSessionCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle

/** MediaStyle playback notification: prev, -10s, play/pause, +10s, next (compact: prev/play/next). */
class PlayerNotifier(private val context: Context) {

    private val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun contentIntent(): PendingIntent {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, REQ_OPEN, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun build(
        track: Track,
        isPlaying: Boolean,
        token: MediaSessionCompat.Token,
        art: Bitmap?
    ): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(track.title)
            .setContentText(track.artist)
            .setSubText(track.album)
            .setLargeIcon(art)
            .setContentIntent(contentIntent())
            .setDeleteIntent(action(PlayerService.ACTION_DISMISS, REQ_DISMISS))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlaying)
            .setSilent(true)
            .addAction(R.drawable.ic_prev, "Previous", action(PlayerService.ACTION_PREV, REQ_PREV))
            .addAction(R.drawable.ic_rewind, "-10s", action(PlayerService.ACTION_REWIND, REQ_REWIND))
            .addAction(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) "Pause" else "Play",
                action(PlayerService.ACTION_TOGGLE, REQ_TOGGLE)
            )
            .addAction(R.drawable.ic_forward, "+10s", action(PlayerService.ACTION_FORWARD, REQ_FORWARD))
            .addAction(R.drawable.ic_next, "Next", action(PlayerService.ACTION_NEXT, REQ_NEXT))
            .setStyle(
                MediaStyle()
                    .setMediaSession(token)
                    .setShowActionsInCompactView(0, 2, 4)
            )
            .build()
    }

    fun update(notification: Notification) {
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (ignored: SecurityException) {
            // notification permission revoked: playback keeps working
        }
    }

    fun cancel() {
        manager.cancel(NOTIFICATION_ID)
    }

    private fun action(name: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, PlayerService::class.java).setAction(name)
        return PendingIntent.getService(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_ID = "helilxa_playback_channel"
        const val NOTIFICATION_ID = 909

        private const val REQ_OPEN = 100
        private const val REQ_PREV = 101
        private const val REQ_REWIND = 102
        private const val REQ_TOGGLE = 103
        private const val REQ_FORWARD = 104
        private const val REQ_NEXT = 105
        private const val REQ_DISMISS = 106
    }
}
