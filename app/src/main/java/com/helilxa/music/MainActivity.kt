package com.helilxa.music

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the scanned library alive across configuration changes. */
class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val library = Library(app)
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private var job: Job? = null

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    library.scan().tracks
                } catch (ignored: Exception) {
                    null
                }
            }
            if (result != null) _tracks.value = result
            _loaded.value = true
        }
    }
}

class MainActivity : ComponentActivity() {

    private val libraryVm: LibraryViewModel by viewModels()
    private lateinit var prefs: Prefs

    private var service by mutableStateOf<PlayerService?>(null)
    private var hasPermission by mutableStateOf(false)
    private var themeStyle by mutableStateOf(AppThemeStyle.NOTHING_OS)
    private var sortMode by mutableStateOf(SortMode.RECENT)
    private var bound = false
    private var askedOnce = false
    private var pendingOpen by mutableStateOf<Uri?>(null)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as? PlayerService.LocalBinder)?.getService()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            if (hasPermission) libraryVm.refresh()
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            updatePermission()
            if (hasPermission) libraryVm.refresh()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        prefs = Prefs(applicationContext)
        themeStyle = prefs.themeStyle
        sortMode = prefs.sortMode
        updatePermission()
        pendingOpen = viewUri(intent)

        setContent {
            val tracks by libraryVm.tracks.collectAsState()
            val loaded by libraryVm.loaded.collectAsState()
            var introDone by rememberSaveable { mutableStateOf(false) }
            val svc = service

            LaunchedEffect(svc, pendingOpen) {
                val uri = pendingOpen
                if (svc != null && uri != null) {
                    val track = withContext(Dispatchers.IO) {
                        TrackInfo.externalTrack(applicationContext, uri)
                    }
                    svc.playExternal(track)
                    pendingOpen = null
                }
            }

            LaunchedEffect(svc, tracks) {
                if (svc != null && tracks.isNotEmpty()) svc.restoreSession(tracks)
            }

            val activePalette = paletteFor(themeStyle)
            LaunchedEffect(activePalette.isDark) {
                if (activePalette.isDark) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
            }

            HeixaTheme(palette = activePalette) {
                Box(modifier = Modifier.fillMaxSize()) {
                    HeixaApp(
                        service = svc,
                        prefs = prefs,
                        tracks = tracks,
                        loaded = loaded,
                        hasPermission = hasPermission,
                        onGrant = { askPermissions() },
                        onAppSettings = { openAppSettings() },
                        themeStyle = themeStyle,
                        onTheme = {
                            themeStyle = it
                            prefs.themeStyle = it
                        },
                        sort = sortMode,
                        onSort = {
                            sortMode = it
                            prefs.sortMode = it
                        }
                    )
                    if (!introDone) {
                        BootIntro(onFinished = { introDone = true })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingOpen = viewUri(intent)
    }

    private fun viewUri(intent: Intent?): Uri? =
        if (intent?.action == Intent.ACTION_VIEW) intent.data else null

    override fun onStart() {
        super.onStart()
        updatePermission()
        try {
            startService(Intent(this, PlayerService::class.java))
        } catch (ignored: Exception) {
        }
        bound = bindService(
            Intent(this, PlayerService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )
        contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            mediaObserver
        )
        if (hasPermission) {
            libraryVm.refresh()
        } else if (!askedOnce) {
            askedOnce = true
            askPermissions()
        }
    }

    override fun onStop() {
        contentResolver.unregisterContentObserver(mediaObserver)
        if (bound) {
            unbindService(connection)
            bound = false
        }
        service = null
        super.onStop()
    }

    private fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun updatePermission() {
        hasPermission = ContextCompat.checkSelfPermission(this, audioPermission()) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun askPermissions() {
        val wanted = ArrayList<String>()
        wanted.add(audioPermission())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(wanted.toTypedArray())
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", packageName, null))
        startActivity(intent)
    }
}
