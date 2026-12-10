package com.helilxa.music

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Slow-changing player state. Position and sleep countdown have their own flows (see service). */
data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val engineState: EngineState = EngineState.IDLE,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sleepMode: SleepTimer.Mode = SleepTimer.Mode.OFF,
    val speed: Float = 1f
)

/**
 * Playback service. Audio is the Android platform MediaPlayer (through [PlaybackCore]),
 * output goes through AudioFlinger and the device's own audio HAL.
 */
class PlayerService : Service(), PlaybackCore.Callbacks {

    inner class LocalBinder : Binder() {
        fun getService(): PlayerService = this@PlayerService
    }

    private val binder = LocalBinder()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var prefs: Prefs
        private set
    lateinit var eq: EqController
        private set
    lateinit var sleepTimer: SleepTimer
        private set

    private lateinit var queue: PlayQueue
    private lateinit var core: PlaybackCore
    private lateinit var notifier: PlayerNotifier
    private lateinit var audioManager: AudioManager
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var art: ArtLoader

    private val _ui = MutableStateFlow(PlayerUiState())
    val ui: StateFlow<PlayerUiState> = _ui.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val _sleepRemaining = MutableStateFlow(0L)
    val sleepRemaining: StateFlow<Long> = _sleepRemaining.asStateFlow()

    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false
    private var resumeOnFocusGain = false
    private var isForeground = false
    private var notificationActive = false
    private var noisyRegistered = false
    private var tickerRunning = false
    private var tickCount = 0
    private var errorStreak = 0
    private var restoring = false

    private var notifArt: Bitmap? = null
    private var notifArtTrackId = -1L

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                resumeOnFocusGain = false
                pausePlayback(fadeOutMs = 0)
            }
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                core.setDuck(1f)
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    startPlayback()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = _ui.value.engineState == EngineState.PLAYING
                pausePlayback(fadeOutMs = 0, abandonFocus = false)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> core.setDuck(0.3f)
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                resumeOnFocusGain = false
                pausePlayback(fadeOutMs = 0, abandonFocus = false)
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            tickerRunning = false
            if (_ui.value.engineState != EngineState.PLAYING) return
            if (!core.isSwitching) {
                val pos = core.positionMs()
                _position.value = pos
                tickCount++
                if (tickCount % 8 == 0) {
                    prefs.lastPositionMs = pos
                    updateSessionState()
                }
            }
            startTicker()
        }
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(applicationContext)
        queue = PlayQueue()
        prefs.shuffleEnabled = false
        queue.configure(false, prefs.repeatMode)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        art = ArtLoader.get(applicationContext)
        notifier = PlayerNotifier(applicationContext)

        eq = EqController(prefs)
        val sessionId = audioManager.generateAudioSessionId()
        if (sessionId > 0) eq.attach(sessionId)
        core = PlaybackCore(applicationContext, sessionId, this)

        sleepTimer = SleepTimer(
            onChanged = { mode, remaining ->
                _sleepRemaining.value = remaining
                if (_ui.value.sleepMode != mode) {
                    _ui.update { it.copy(sleepMode = mode) }
                    preloadNext()
                }
            },
            onFinished = { pausePlayback(fadeOutMs = SLEEP_FADE_MS) }
        )

        setupMediaSession()
        registerNoisyReceiver()
        core.setSpeed(prefs.playbackSpeed)
        _ui.update { it.copy(shuffleEnabled = false, repeatMode = prefs.repeatMode, speed = prefs.playbackSpeed) }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> afterRestore { togglePlayPause() }
            ACTION_PREV -> afterRestore { skipPrevious() }
            ACTION_NEXT -> afterRestore { skipNext() }
            ACTION_REWIND -> afterRestore { seekBy(-10_000L) }
            ACTION_FORWARD -> afterRestore { seekBy(10_000L) }
            ACTION_DISMISS -> dismissNotificationAndStop()
        }
        return START_NOT_STICKY
    }

    /** Nothing is playing when the user swipes the app away: free the service. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (_ui.value.engineState != EngineState.PLAYING) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopTicker()
        mainHandler.removeCallbacksAndMessages(null)
        if (noisyRegistered) {
            try {
                unregisterReceiver(noisyReceiver)
            } catch (ignored: Exception) {
            }
            noisyRegistered = false
        }
        sleepTimer.cancel()
        core.release()
        eq.release()
        abandonFocus()
        mediaSession.isActive = false
        mediaSession.release()
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ session restore

    /** Rebuild the last queue when the service was recreated by a notification button. */
    private fun afterRestore(action: () -> Unit) {
        if (queue.currentTrack != null) {
            action()
            return
        }
        scope.launch {
            val tracks = withContext(Dispatchers.IO) {
                try {
                    Library(applicationContext).scan().tracks
                } catch (ignored: Exception) {
                    emptyList()
                }
            }
            restoreSession(tracks)
            action()
        }
    }

    fun restoreSession(library: List<Track>) {
        if (restoring || queue.currentTrack != null || library.isEmpty()) return
        val savedId = prefs.lastTrackId
        if (savedId <= 0L) return

        val byId = library.associateBy { it.id }
        val saved = prefs.loadQueueIds().mapNotNull { byId[it] }
        val tracks = if (saved.size > 1 && saved.any { it.id == savedId }) saved else library
        if (tracks.none { it.id == savedId }) return

        restoring = true
        queue.configure(prefs.shuffleEnabled, prefs.repeatMode)
        val target = queue.replaceQueue(tracks, savedId) ?: run {
            restoring = false
            return
        }
        val duration = target.durationMs
        val position = prefs.lastPositionMs.coerceIn(0L, duration)
        _position.value = position
        _ui.update {
            it.copy(
                currentTrack = target,
                queue = queue.tracks,
                currentIndex = queue.currentIndex,
                engineState = EngineState.PAUSED,
                durationMs = duration,
                shuffleEnabled = queue.shuffleEnabled,
                repeatMode = queue.repeatMode
            )
        }
        updateSessionMetadata(target, duration, null)
        updateSessionState()
        restoring = false
    }

    // ------------------------------------------------------------------ public controls

    fun playTracks(tracks: List<Track>, startTrackId: Long?) {
        val selected = queue.replaceQueue(tracks, startTrackId) ?: return
        persistQueue()
        startTrack(selected, 0L, autoPlay = true)
    }

    /** Cycles 0.5x .. 2x. Takes effect immediately while playing, otherwise on the next play. */
    fun setPlaybackSpeed(value: Float) {
        prefs.playbackSpeed = value
        core.setSpeed(value)
        _ui.update { it.copy(speed = value) }
        updateSessionState()
    }

    /** Plays a file opened from another app (Open with). */
    fun playExternal(track: Track) {
        playTracks(listOf(track), track.id)
    }

    fun playQueueIndex(index: Int) {
        val target = queue.jumpToIndex(index) ?: return
        startTrack(target, 0L, autoPlay = true)
    }

    fun playNextInQueue(track: Track) {
        val hadTrack = queue.currentTrack != null
        queue.playNext(track)
        afterQueueEdit(startIfNew = !hadTrack)
    }

    fun addToQueue(track: Track) {
        val hadTrack = queue.currentTrack != null
        queue.addToQueue(track)
        afterQueueEdit(startIfNew = !hadTrack)
    }

    fun moveQueueItem(from: Int, to: Int) {
        if (queue.moveItem(from, to)) afterQueueEdit(startIfNew = false)
    }

    fun removeQueueItem(index: Int) {
        val outcome = queue.removeAt(index)
        if (!outcome.removedCurrent) {
            afterQueueEdit(startIfNew = false)
            return
        }
        val replacement = outcome.newCurrent
        persistQueue()
        if (replacement == null) {
            clearPlayback()
        } else {
            startTrack(replacement, 0L, autoPlay = _ui.value.engineState == EngineState.PLAYING)
        }
    }

    fun togglePlayPause() {
        if (_ui.value.engineState == EngineState.PLAYING) {
            pausePlayback()
        } else {
            startPlayback()
        }
    }

    fun startPlayback() {
        val track = queue.currentTrack ?: return
        resumeOnFocusGain = false
        if (!core.hasPlayer || core.isSwitching) {
            startTrack(track, _position.value, autoPlay = true)
            return
        }
        if (!requestFocus()) return
        promoteToForeground(track)
        core.play()
        errorStreak = 0
        _ui.update { it.copy(engineState = EngineState.PLAYING) }
        updateSessionState()
        refreshNotification()
        startTicker()
    }

    fun pausePlayback(
        fadeOutMs: Int = PAUSE_FADE_MS,
        abandonFocus: Boolean = true,
        positionOverrideMs: Long = -1L
    ) {
        if (queue.currentTrack == null) return
        val pos = when {
            positionOverrideMs >= 0L -> positionOverrideMs
            core.hasPlayer && !core.isSwitching -> core.positionMs()
            else -> _position.value
        }
        if (core.isSwitching) core.holdIncoming()
        core.pause(fadeOutMs)
        prefs.lastPositionMs = pos
        _position.value = pos
        _ui.update { it.copy(engineState = EngineState.PAUSED) }
        stopTicker()
        updateSessionState()

        if (isForeground) {
            stopForeground(STOP_FOREGROUND_DETACH)
            isForeground = false
        }
        refreshNotification()
        if (abandonFocus) {
            resumeOnFocusGain = false
            this.abandonFocus()
        }
    }

    fun seekTo(targetMs: Long) {
        val duration = _ui.value.durationMs
        val clamped = if (duration > 0L) targetMs.coerceIn(0L, duration) else targetMs.coerceAtLeast(0L)
        if (!core.isSwitching) core.seekTo(clamped)
        _position.value = clamped
        prefs.lastPositionMs = clamped
        updateSessionState()
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_position.value + deltaMs)
    }

    fun skipNext() {
        val step = queue.moveNext(fromAutoCompletion = false)
        val target = step.track
        if (target == null) {
            // End of the queue with repeat off: rewind to the start and stop.
            core.seekTo(0L)
            pausePlayback(positionOverrideMs = 0L)
            return
        }
        syncQueue()
        startTrack(target, 0L, autoPlay = true)
    }

    fun skipPrevious() {
        val step = queue.movePrevious(_position.value)
        val target = step.track ?: return
        if (step.restartCurrent) {
            seekTo(0L)
        } else {
            syncQueue()
            startTrack(target, 0L, autoPlay = true)
        }
    }

    fun toggleShuffle() {
        val enabled = queue.toggleShuffle()
        prefs.shuffleEnabled = enabled
        syncQueue()
        preloadNext()
    }

    fun cycleRepeat() {
        val mode = queue.cycleRepeatMode()
        prefs.repeatMode = mode
        syncQueue()
        preloadNext()
    }

    // ------------------------------------------------------------------ core callbacks

    override fun onCorePrepared(trackId: Long, durationMs: Int) {
        val track = queue.currentTrack ?: return
        if (track.id != trackId) return
        val duration = if (durationMs > 0) durationMs.toLong() else track.durationMs
        errorStreak = 0
        _ui.update { it.copy(durationMs = duration) }
        updateSessionMetadata(track, duration, if (notifArtTrackId == track.id) notifArt else null)
        updateSessionState()
        refreshNotification()
        loadArtworkAsync(track)
        preloadNext()
    }

    override fun onCoreGaplessAdvance(trackId: Long, durationMs: Int) {
        val step = queue.moveNext(fromAutoCompletion = true)
        val track = step.track
        if (track == null || track.id != trackId) {
            // The chained track is not what the queue expected (queue changed at the last moment).
            val expected = queue.currentTrack
            if (expected != null) startTrack(expected, 0L, autoPlay = true)
            return
        }
        val duration = if (durationMs > 0) durationMs.toLong() else track.durationMs
        prefs.lastTrackId = track.id
        prefs.lastPositionMs = 0L
        _position.value = 0L
        _ui.update {
            it.copy(
                currentTrack = track,
                queue = queue.tracks,
                currentIndex = queue.currentIndex,
                engineState = EngineState.PLAYING,
                durationMs = duration
            )
        }
        updateSessionMetadata(track, duration, null)
        updateSessionState()
        refreshNotification()
        loadArtworkAsync(track)
        preloadNext()
    }

    override fun onCoreCompleted(trackId: Long) {
        if (sleepTimer.consumeEndOfTrack()) {
            core.seekTo(0L)
            pausePlayback(fadeOutMs = 0, positionOverrideMs = 0L)
            return
        }
        val step = queue.moveNext(fromAutoCompletion = true)
        val target = step.track
        when {
            target == null -> {
                core.seekTo(0L)
                pausePlayback(fadeOutMs = 0, positionOverrideMs = 0L)
            }
            step.restartCurrent -> {
                core.seekTo(0L)
                _position.value = 0L
                core.play()
                preloadNext()
            }
            else -> {
                syncQueue()
                startTrack(target, 0L, autoPlay = true)
            }
        }
    }

    override fun onCoreError(trackId: Long) {
        // Skip unplayable files, but never loop forever through a queue of broken files.
        errorStreak++
        val limit = minOf(queue.size, MAX_ERROR_SKIPS)
        if (errorStreak <= limit && queue.size > 1) {
            val step = queue.moveNext(fromAutoCompletion = false)
            val target = step.track
            if (target != null && target.id != trackId) {
                syncQueue()
                startTrack(target, 0L, autoPlay = true)
                return
            }
        }
        core.pause(0)
        stopTicker()
        _ui.update { it.copy(engineState = EngineState.ERROR) }
        updateSessionState()
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_DETACH)
            isForeground = false
        }
        refreshNotification()
        abandonFocus()
    }

    // ------------------------------------------------------------------ internals

    private fun startTrack(track: Track, startMs: Long, autoPlay: Boolean) {
        if (autoPlay && !requestFocus()) {
            core.release()
            _position.value = startMs
            _ui.update {
                it.copy(
                    currentTrack = track,
                    queue = queue.tracks,
                    currentIndex = queue.currentIndex,
                    engineState = EngineState.PAUSED,
                    durationMs = track.durationMs
                )
            }
            return
        }

        prefs.lastTrackId = track.id
        prefs.lastPositionMs = startMs
        _position.value = startMs
        _ui.update {
            it.copy(
                currentTrack = track,
                queue = queue.tracks,
                currentIndex = queue.currentIndex,
                // Optimistic: the previous track keeps playing until the new one is ready.
                engineState = if (autoPlay) EngineState.PLAYING else EngineState.PAUSED,
                durationMs = track.durationMs,
                shuffleEnabled = queue.shuffleEnabled,
                repeatMode = queue.repeatMode
            )
        }
        if (autoPlay) {
            promoteToForeground(track)
            startTicker()
        } else {
            stopTicker()
        }
        updateSessionMetadata(track, track.durationMs, if (notifArtTrackId == track.id) notifArt else null)
        updateSessionState()
        core.load(track, startMs, autoPlay)
    }

    private fun clearPlayback() {
        core.release()
        notifArt = null
        notifArtTrackId = -1L
        stopTicker()
        _position.value = 0L
        _ui.update {
            it.copy(
                currentTrack = null,
                queue = emptyList(),
                currentIndex = -1,
                engineState = EngineState.IDLE,
                durationMs = 0L
            )
        }
        removeNotification()
        abandonFocus()
        updateSessionState()
    }

    private fun dismissNotificationAndStop() {
        if (queue.currentTrack != null) {
            val pos = if (core.hasPlayer) core.positionMs() else _position.value
            prefs.lastPositionMs = pos
            _position.value = pos
            core.pause(0)
            _ui.update { it.copy(engineState = EngineState.PAUSED) }
            updateSessionState()
        }
        stopTicker()
        resumeOnFocusGain = false
        abandonFocus()
        removeNotification()
        stopSelf()
    }

    private fun afterQueueEdit(startIfNew: Boolean) {
        persistQueue()
        val current = queue.currentTrack
        syncQueue()
        if (startIfNew && current != null && !core.hasPlayer &&
            _ui.value.engineState != EngineState.PLAYING
        ) {
            startTrack(current, 0L, autoPlay = true)
        } else {
            preloadNext()
        }
    }

    private fun syncQueue() {
        _ui.update {
            it.copy(
                currentTrack = queue.currentTrack,
                queue = queue.tracks,
                currentIndex = queue.currentIndex,
                shuffleEnabled = queue.shuffleEnabled,
                repeatMode = queue.repeatMode
            )
        }
    }

    private fun persistQueue() {
        prefs.saveQueueIds(queue.baseIds)
    }

    /** Chain the track that follows the current one so the transition is gapless. */
    private fun preloadNext() {
        if (!::core.isInitialized) return
        if (_ui.value.engineState == EngineState.ERROR) return
        if (sleepTimer.mode == SleepTimer.Mode.END_OF_TRACK) {
            core.setNext(null)
            return
        }
        core.setNext(queue.peekNext())
    }

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        mainHandler.postDelayed(ticker, TICK_MS)
    }

    private fun stopTicker() {
        mainHandler.removeCallbacks(ticker)
        tickerRunning = false
    }

    // ------------------------------------------------------------------ notification + session

    private fun promoteToForeground(track: Track) {
        val cachedArt = if (notifArtTrackId == track.id) notifArt else null
        val notification = notifier.build(track, true, mediaSession.sessionToken, cachedArt)
        try {
            // Keeps the service alive even if it was only bound (e.g. after a notification dismiss).
            startService(Intent(this, PlayerService::class.java))
        } catch (ignored: Exception) {
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PlayerNotifier.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(PlayerNotifier.NOTIFICATION_ID, notification)
            }
            isForeground = true
        } catch (ignored: Exception) {
            // Android may refuse a foreground start from the background; playback still works.
            notifier.update(notification)
        }
        notificationActive = true
    }

    private fun removeNotification() {
        if (isForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForeground = false
        }
        notifier.cancel()
        notificationActive = false
    }

    private fun refreshNotification() {
        if (!notificationActive) return
        val track = queue.currentTrack ?: return
        val playing = _ui.value.engineState == EngineState.PLAYING
        val cachedArt = if (notifArtTrackId == track.id) notifArt else null
        notifier.update(notifier.build(track, playing, mediaSession.sessionToken, cachedArt))
    }

    private fun loadArtworkAsync(track: Track) {
        if (notifArtTrackId == track.id && notifArt != null) return
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { art.loadArtwork(track.uri, ART_PX) }
            if (bitmap != null && queue.currentTrack?.id == track.id) {
                notifArt = bitmap
                notifArtTrackId = track.id
                updateSessionMetadata(track, _ui.value.durationMs, bitmap)
                refreshNotification()
            }
        }
    }

    private fun setupMediaSession() {
        mediaSession = MediaSessionCompat(this, "HEiXA MUSIC").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    startPlayback()
                }

                override fun onPause() {
                    pausePlayback()
                }

                override fun onSkipToNext() {
                    skipNext()
                }

                override fun onSkipToPrevious() {
                    skipPrevious()
                }

                override fun onFastForward() {
                    seekBy(10_000L)
                }

                override fun onRewind() {
                    seekBy(-10_000L)
                }

                override fun onSeekTo(pos: Long) {
                    seekTo(pos)
                }

                override fun onStop() {
                    dismissNotificationAndStop()
                }
            })
            setSessionActivity(
                PendingIntent.getActivity(
                    this@PlayerService,
                    0,
                    Intent(this@PlayerService, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            isActive = true
        }
        updateSessionState()
    }

    private fun updateSessionMetadata(track: Track, durationMs: Long, artwork: Bitmap?) {
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
        if (artwork != null) {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artwork)
        }
        mediaSession.setMetadata(builder.build())
    }

    private fun updateSessionState() {
        val state = _ui.value.engineState
        val code = when (state) {
            EngineState.PLAYING -> PlaybackStateCompat.STATE_PLAYING
            EngineState.IDLE -> PlaybackStateCompat.STATE_NONE
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_FAST_FORWARD or
            PlaybackStateCompat.ACTION_REWIND or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        val speed = if (state == EngineState.PLAYING) _ui.value.speed else 0f
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(code, _position.value, speed)
                .build()
        )
    }

    // ------------------------------------------------------------------ audio focus

    private fun requestFocus(): Boolean {
        if (hasFocus) return true
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusRequest = request
        hasFocus = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }

    private fun abandonFocus() {
        if (!hasFocus) return
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        hasFocus = false
    }

    private fun registerNoisyReceiver() {
        if (noisyRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(noisyReceiver, filter)
        }
        noisyRegistered = true
    }

    companion object {
        const val ACTION_TOGGLE = "com.helilxa.music.action.TOGGLE"
        const val ACTION_PREV = "com.helilxa.music.action.PREV"
        const val ACTION_NEXT = "com.helilxa.music.action.NEXT"
        const val ACTION_REWIND = "com.helilxa.music.action.REWIND"
        const val ACTION_FORWARD = "com.helilxa.music.action.FORWARD"
        const val ACTION_DISMISS = "com.helilxa.music.action.DISMISS"

        private const val TICK_MS = 250L
        private const val PAUSE_FADE_MS = 12
        private const val SLEEP_FADE_MS = 2500
        private const val MAX_ERROR_SKIPS = 5
        private const val ART_PX = 256
    }
}
