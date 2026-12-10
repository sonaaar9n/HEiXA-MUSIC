package com.helilxa.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val EmptyUi = MutableStateFlow(PlayerUiState())
private val ZeroFlow = MutableStateFlow(0L)
private val EmptyEq = MutableStateFlow(EqState())

private enum class Dlg { NONE, EQ, SLEEP, QUEUE, SETTINGS }

@Composable
fun HeixaApp(
    service: PlayerService?,
    prefs: Prefs,
    tracks: List<Track>,
    loaded: Boolean,
    hasPermission: Boolean,
    onGrant: () -> Unit,
    onAppSettings: () -> Unit,
    themeStyle: AppThemeStyle,
    onTheme: (AppThemeStyle) -> Unit,
    sort: SortMode,
    onSort: (SortMode) -> Unit
) {
    val ui by (service?.ui ?: EmptyUi).collectAsState()
    var showNow by rememberSaveable { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(Dlg.NONE) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var infoTrack by remember { mutableStateOf<Track?>(null) }

    BackHandler(enabled = showNow) { showNow = false }

    Box(modifier = Modifier.fillMaxSize()) {
        DotBackdrop(playing = ui.engineState == EngineState.PLAYING && !showNow)

        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                LibraryScreen(
                    service = service,
                    prefs = prefs,
                    ui = ui,
                    tracks = tracks,
                    loaded = loaded,
                    hasPermission = hasPermission,
                    onGrant = onGrant,
                    onAppSettings = onAppSettings,
                    sort = sort,
                    onSort = onSort,
                    onEq = { dialog = Dlg.EQ },
                    onSleep = { dialog = Dlg.SLEEP },
                    onSettings = { dialog = Dlg.SETTINGS },
                    onMenu = { menuTrack = it }
                )
            }
            if (ui.currentTrack != null) {
                MiniPlayer(service = service, ui = ui, onOpen = { showNow = true })
            }
        }

        AnimatedVisibility(
            visible = showNow && ui.currentTrack != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            NowPlaying(
                service = service,
                ui = ui,
                onClose = { showNow = false },
                onEq = { dialog = Dlg.EQ },
                onSleep = { dialog = Dlg.SLEEP },
                onQueue = { dialog = Dlg.QUEUE },
                onInfo = { infoTrack = it }
            )
        }
    }

    when (dialog) {
        Dlg.EQ -> EqDialog(service) { dialog = Dlg.NONE }
        Dlg.SLEEP -> SleepDialog(service, ui) { dialog = Dlg.NONE }
        Dlg.QUEUE -> QueueDialog(service, ui) { dialog = Dlg.NONE }
        Dlg.SETTINGS -> SettingsDialog(themeStyle, onTheme) { dialog = Dlg.NONE }
        Dlg.NONE -> {}
    }

    val info = infoTrack
    if (info != null) {
        TrackInfoDialog(info) { infoTrack = null }
    }

    val menu = menuTrack
    if (menu != null) {
        DotDialog(title = "TRACK", onDismiss = { menuTrack = null }) {
            Text(
                text = menu.title,
                color = LocalDotPalette.current.inkPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = menu.artist, color = LocalDotPalette.current.inkSecondary, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(14.dp))
            DialogAction(stringResource(R.string.act_play_next)) {
                service?.playNextInQueue(menu)
                menuTrack = null
            }
            DialogAction(stringResource(R.string.act_add_queue)) {
                service?.addToQueue(menu)
                menuTrack = null
            }
            DialogAction(stringResource(R.string.act_track_info)) {
                infoTrack = menu
                menuTrack = null
            }
        }
    }
}

// ---------------------------------------------------------------------------- library

@Composable
private fun LibraryScreen(
    service: PlayerService?,
    prefs: Prefs,
    ui: PlayerUiState,
    tracks: List<Track>,
    loaded: Boolean,
    hasPermission: Boolean,
    onGrant: () -> Unit,
    onAppSettings: () -> Unit,
    sort: SortMode,
    onSort: (SortMode) -> Unit,
    onEq: () -> Unit,
    onSleep: () -> Unit,
    onSettings: () -> Unit,
    onMenu: (Track) -> Unit
) {
    val palette = LocalDotPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(prefs.libraryTab) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    val selecting = selected.isNotEmpty()
    val listState = rememberLazyListState()
    var scrollRestored by remember { mutableStateOf(false) }
    var folderPath by rememberSaveable { mutableStateOf<String?>(null) }

    val sorted = remember(tracks, sort) { Library.sorted(tracks, sort) }
    val folders = remember(tracks) { Library.foldersOf(tracks) }
    val visible = remember(sorted, query, tab, folderPath) {
        val base = if (tab == 1 && folderPath != null) {
            sorted.filter { it.folderPath == folderPath }
        } else {
            sorted
        }
        Library.filtered(base, query)
    }
    val showFolderList = tab == 1 && folderPath == null

    BackHandler(enabled = selecting) { selected = emptySet() }
    BackHandler(enabled = !selecting && tab == 1 && folderPath != null) { folderPath = null }

    LaunchedEffect(tab) { prefs.libraryTab = tab }
    LaunchedEffect(visible.isNotEmpty(), tab) {
        if (!scrollRestored && tab == 0 && visible.isNotEmpty()) {
            listState.scrollToItem(prefs.libraryScroll.coerceIn(0, visible.size - 1))
            scrollRestored = true
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
            if (scrollRestored && tab == 0 && folderPath == null && query.isEmpty()) {
                prefs.libraryScroll = index
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        if (selecting) {
            val picked = visible.filter { it.id in selected }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconBtn(R.drawable.ic_close, "Cancel", { selected = emptySet() })
                Text(
                    text = stringResource(R.string.sel_count, selected.size),
                    color = palette.inkPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                DotChip(stringResource(R.string.sel_all), false) { selected = visible.map { it.id }.toSet() }
                DotChip(stringResource(R.string.sel_next), false) {
                    for (t in picked.asReversed()) service?.playNextInQueue(t)
                    selected = emptySet()
                }
                DotChip(stringResource(R.string.sel_queue), true) {
                    for (t in picked) service?.addToQueue(t)
                    selected = emptySet()
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DotMatrixText(text = "HEiXA MUSIC", cell = 2.dp, accentIndex = 2)
                Spacer(modifier = Modifier.weight(1f))
                IconBtn(R.drawable.ic_equalizer, "Equalizer", onEq)
                IconBtn(R.drawable.ic_timer, "Sleep timer", onSleep)
                IconBtn(R.drawable.ic_settings, "Settings", onSettings)
            }
        }

        if (!hasPermission) {
            PermissionPrompt(onGrant, onAppSettings)
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.matrixSurface)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = palette.inkSecondary,
                modifier = Modifier.size(20.dp)
            )
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.inkPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(palette.glyphSignal),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 13.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_hint),
                                color = palette.inkSecondary,
                                fontSize = 15.sp,
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                }
            )
            if (query.isNotEmpty()) {
                IconBtn(R.drawable.ic_close, "Clear", { query = "" }, size = 32.dp, iconSize = 18.dp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DotChip(stringResource(R.string.chip_tracks, tracks.size), tab == 0) {
                tab = 0
            }
            DotChip(stringResource(R.string.chip_folders, folders.size), tab == 1) {
                tab = 1
                folderPath = null
            }
            Spacer(modifier = Modifier.weight(1f))
            DotChip(stringResource(R.string.chip_sort, sort.label), false) { onSort(sort.next()) }
        }

        if (tab == 1 && folderPath != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { folderPath = null }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "<  " + (folders.firstOrNull { it.path == folderPath }?.name ?: ""),
                    color = palette.glyphSignal,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
        }

        val bottomPad = 12.dp
        when {
            !loaded && tracks.isEmpty() -> CenterNote("...")
            tracks.isEmpty() -> CenterNote(stringResource(R.string.empty_library))
            showFolderList -> {
                val shown = folders.filter {
                    query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)
                }
                LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = bottomPad)) {
                    items(shown, key = { it.path }) { folder ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { folderPath = folder.path }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_folder),
                                contentDescription = null,
                                tint = palette.glyphSignal,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = folder.name,
                                color = palette.inkPrimary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = folder.trackCount.toString(),
                                color = palette.inkSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
            visible.isEmpty() -> CenterNote(stringResource(R.string.empty_search))
            else -> {
                val showScroller = visible.size >= 25
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPad)
                    ) {
                        items(visible, key = { it.id }) { track ->
                            val isCurrent = ui.currentTrack?.id == track.id
                            TrackRow(
                                track = track,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && ui.engineState == EngineState.PLAYING,
                                selecting = selecting,
                                selected = track.id in selected,
                                onClick = {
                                    if (selecting) {
                                        selected = if (track.id in selected) selected - track.id else selected + track.id
                                    } else {
                                        service?.playTracks(visible, track.id)
                                    }
                                },
                                onLongClick = {
                                    selected = if (track.id in selected) selected - track.id else selected + track.id
                                },
                                onMore = { onMenu(track) }
                            )
                        }
                    }
                    if (showScroller) {
                        FastScroller(
                            state = listState,
                            itemCount = visible.size,
                            label = { i ->
                                val t = visible[i.coerceIn(0, visible.size - 1)]
                                when (sort) {
                                    SortMode.TITLE -> t.title.take(1).uppercase()
                                    SortMode.ARTIST -> t.artist.take(1).uppercase()
                                    SortMode.FORMAT -> t.format
                                    SortMode.RECENT -> (i + 1).toString()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/** Drag the thumb in the right gutter to scroll a long library quickly; a dot-matrix bubble shows where you are. */
@Composable
private fun FastScroller(state: LazyListState, itemCount: Int, label: (Int) -> String) {
    val palette = LocalDotPalette.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableStateOf(0f) }
    val maxIndex = (itemCount - 1).coerceAtLeast(1)
    val frac = if (dragging) dragFrac else (state.firstVisibleItemIndex.toFloat() / maxIndex).coerceIn(0f, 1f)
    val bubbleIndex = (frac * maxIndex).toInt()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .width(26.dp)
            .pointerInput(itemCount) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    val go: (Float) -> Unit = { y ->
                        val f = (y / size.height.toFloat()).coerceIn(0f, 1f)
                        dragFrac = f
                        val index = (f * (itemCount - 1)).toInt()
                        scope.launch { state.scrollToItem(index) }
                    }
                    go(down.position.y)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull()
                        if (change != null) {
                            go(change.position.y)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                    dragging = false
                }
            }
    ) {
        val thumbH = 56.dp
        val top = (maxHeight - thumbH) * frac
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = top)
                .width(if (dragging) 6.dp else 4.dp)
                .height(thumbH)
                .clip(RoundedCornerShape(50))
                .background(if (dragging) palette.glyphSignal else palette.inkSecondary.copy(alpha = 0.45f))
        )
        if (dragging) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-32).dp, y = top + 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.matrixElevated)
                    .border(1.dp, palette.hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                DotMatrixText(text = label(bubbleIndex), cell = 3.dp, accentIndex = -1)
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMore: () -> Unit
) {
    val palette = LocalDotPalette.current
    val tap by rememberUpdatedState(onClick)
    val longTap by rememberUpdatedState(onLongClick)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) palette.matrixElevated else Color.Transparent)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { tap() }, onLongPress = { longTap() })
            }
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(22.dp)
                    .clip(RoundedCornerShape(50))
                    .border(1.5.dp, if (selected) palette.glyphSignal else palette.dotMid, RoundedCornerShape(50))
                    .background(if (selected) palette.glyphSignal else Color.Transparent)
            )
        }
        ArtImage(track = track, px = 128, modifier = Modifier.size(50.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) palette.glyphSignal else palette.inkPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist + "  \u00B7  " + track.format,
                color = palette.inkSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (isCurrent) {
            DotVisualizer(active = isPlaying)
        } else {
            Text(
                text = formatDuration(track.durationMs),
                color = palette.inkSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp
            )
        }
        if (selecting) {
            Spacer(modifier = Modifier.size(44.dp))
        } else {
            IconBtn(R.drawable.ic_more, "More", onMore, tint = palette.inkSecondary)
        }
    }
}

@Composable
private fun PermissionPrompt(onGrant: () -> Unit, onAppSettings: () -> Unit) {
    val palette = LocalDotPalette.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.perm_needed),
            color = palette.inkSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        DotChip(stringResource(R.string.perm_grant), true, onClick = onGrant)
        Spacer(modifier = Modifier.height(10.dp))
        DotChip(stringResource(R.string.perm_settings), false, onClick = onAppSettings)
    }
}

@Composable
private fun CenterNote(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = LocalDotPalette.current.inkSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(32.dp)
        )
    }
}

@Composable
private fun DotChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = LocalDotPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) palette.inkPrimary else palette.matrixElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) palette.voidBlack else palette.inkPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

// ---------------------------------------------------------------------------- mini player

@Composable
private fun MiniPlayer(service: PlayerService?, ui: PlayerUiState, onOpen: () -> Unit) {
    val palette = LocalDotPalette.current
    val track = ui.currentTrack ?: return
    val position by (service?.position ?: ZeroFlow).collectAsState()
    val fraction = if (ui.durationMs > 0L) {
        (position.toFloat() / ui.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val playing = ui.engineState == EngineState.PLAYING

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.matrixSurface)
            .navigationBarsPadding()
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(palette.dotDim)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(2.dp)
                    .background(palette.glyphSignal)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtImage(track = track, px = 128, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = palette.inkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    color = palette.inkSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconBtn(
                if (playing) R.drawable.ic_pause else R.drawable.ic_play,
                if (playing) "Pause" else "Play",
                { service?.togglePlayPause() }
            )
            IconBtn(R.drawable.ic_next, "Next", { service?.skipNext() })
        }
    }
}

// ---------------------------------------------------------------------------- now playing

@Composable
private fun NowPlaying(
    service: PlayerService?,
    ui: PlayerUiState,
    onClose: () -> Unit,
    onEq: () -> Unit,
    onSleep: () -> Unit,
    onQueue: () -> Unit,
    onInfo: (Track) -> Unit
) {
    val palette = LocalDotPalette.current
    val track = ui.currentTrack ?: return
    val playing = ui.engineState == EngineState.PLAYING
    var seekHint by remember { mutableStateOf(0) }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }

    LaunchedEffect(seekHint) {
        if (seekHint != 0) {
            kotlinx.coroutines.delay(700)
            seekHint = 0
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBlack)
            .clickable(interactionSource = interaction, indication = null) { }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBtn(R.drawable.ic_down, "Close", onClose)
            Spacer(modifier = Modifier.weight(1f))
            DotMatrixText(text = "NOW PLAYING", cell = 2.dp, color = palette.inkSecondary)
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.size(44.dp))
        }

        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val side = minOf(maxWidth, maxHeight)
            Box(
                modifier = Modifier
                    .size(side)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, palette.hairline, RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                service?.seekBy(-10_000L)
                                seekHint = -1
                            } else {
                                service?.seekBy(10_000L)
                                seekHint = 1
                            }
                        })
                    },
                contentAlignment = if (seekHint < 0) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                ArtImage(track = track, px = 640, modifier = Modifier.fillMaxSize())
                if (seekHint != 0) {
                    Box(
                        modifier = Modifier
                            .padding(18.dp)
                            .clip(RoundedCornerShape(50))
                            .background(palette.voidBlack.copy(alpha = 0.72f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        DotMatrixText(
                            text = if (seekHint < 0) "-10" else "+10",
                            cell = 3.dp,
                            color = palette.inkPrimary
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = palette.inkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist + "  \u00B7  " + track.album,
                    color = palette.inkSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onInfo(track) }
                    .border(1.dp, palette.hairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = track.format,
                    color = palette.inkSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        NowProgress(service = service, durationMs = ui.durationMs)

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SpeedButton(speed = ui.speed, onCycle = { service?.setPlaybackSpeed(it) })
            IconBtn(R.drawable.ic_prev, "Previous", { service?.skipPrevious() }, size = 56.dp, iconSize = 32.dp)
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.inkPrimary)
                    .clickable { service?.togglePlayPause() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = palette.voidBlack,
                    modifier = Modifier.size(38.dp)
                )
            }
            IconBtn(R.drawable.ic_next, "Next", { service?.skipNext() }, size = 56.dp, iconSize = 32.dp)
            IconBtn(
                if (ui.repeatMode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                "Repeat", { service?.cycleRepeat() },
                tint = if (ui.repeatMode == RepeatMode.OFF) palette.inkSecondary else palette.glyphSignal
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
        ) {
            DotChip(stringResource(R.string.chip_queue, ui.queue.size), false, onClick = onQueue)
            DotChip("EQ", false, onClick = onEq)
            DotChip(
                if (ui.sleepMode == SleepTimer.Mode.OFF) stringResource(R.string.chip_sleep) else stringResource(R.string.chip_sleep_on),
                ui.sleepMode != SleepTimer.Mode.OFF,
                onClick = onSleep
            )
        }
    }
}

private val SPEEDS = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun SpeedButton(speed: Float, onCycle: (Float) -> Unit) {
    val palette = LocalDotPalette.current
    val label = if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x"
    val active = kotlin.math.abs(speed - 1f) > 0.01f
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                var i = 2
                for (k in SPEEDS.indices) if (kotlin.math.abs(SPEEDS[k] - speed) < 0.01f) i = k
                onCycle(SPEEDS[(i + 1) % SPEEDS.size])
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) palette.glyphSignal else palette.inkSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

/** Own composable so the 4x/second position updates only recompose this small part. */
@Composable
private fun NowProgress(service: PlayerService?, durationMs: Long) {
    val palette = LocalDotPalette.current
    val position by (service?.position ?: ZeroFlow).collectAsState()
    val fraction = if (durationMs > 0L) {
        (position.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    DotScrubber(
        progress = fraction,
        onSeek = { f -> service?.seekTo((f * durationMs).toLong()) }
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formatDuration(position),
            color = palette.inkSecondary,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
        )
        Text(
            text = "-" + formatDuration((durationMs - position).coerceAtLeast(0L)),
            color = palette.inkSecondary,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
        )
    }
}

// ---------------------------------------------------------------------------- dialogs

@Composable
private fun DotDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val palette = LocalDotPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.matrixSurface)
                .border(1.dp, palette.hairline, RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            DotMatrixText(text = title, cell = 2.5.dp, accentIndex = 0)
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun DialogAction(label: String, onClick: () -> Unit) {
    val palette = LocalDotPalette.current
    Text(
        text = label,
        color = palette.inkPrimary,
        fontFamily = FontFamily.Monospace,
        fontSize = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp)
    )
}

@Composable
private fun EqDialog(service: PlayerService?, onDismiss: () -> Unit) {
    val palette = LocalDotPalette.current
    val eq = service?.eq
    val state by (eq?.state ?: EmptyEq).collectAsState()
    val sliderColors = SliderDefaults.colors(
        thumbColor = palette.glyphSignal,
        activeTrackColor = palette.glyphSignal,
        inactiveTrackColor = palette.dotDim
    )

    DotDialog(title = "SOUND", onDismiss = onDismiss) {
        Column(
            modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())
        ) {
            if (!state.available && !state.bassSupported && !state.loudSupported) {
                Text(
                    text = stringResource(R.string.eq_unavailable),
                    color = palette.inkSecondary,
                    fontSize = 14.sp
                )
            }
            if (state.available) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.eq_equalizer),
                        color = palette.inkPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { eq?.setEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.voidBlack,
                            checkedTrackColor = palette.glyphSignal,
                            uncheckedThumbColor = palette.inkSecondary,
                            uncheckedTrackColor = palette.dotDim
                        )
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (preset in EqPreset.values()) {
                        DotChip(preset.label, false) {
                            eq?.applyPreset(preset)
                            eq?.setEnabled(true)
                        }
                    }
                }
                for (band in state.bands) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (band.centerHz >= 1000) "${band.centerHz / 1000}k" else "${band.centerHz}",
                            color = palette.inkSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            modifier = Modifier.width(40.dp)
                        )
                        Slider(
                            value = band.levelMb.toFloat(),
                            onValueChange = { eq?.setBandLevel(band.index, it.toInt()) },
                            onValueChangeFinished = { eq?.persistBands() },
                            valueRange = state.minMb.toFloat()..state.maxMb.toFloat(),
                            colors = sliderColors,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            if (state.bassSupported) {
                Text(stringResource(R.string.eq_bass), color = palette.inkPrimary, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Slider(
                    value = state.bassStrength.toFloat(),
                    onValueChange = { eq?.setBass(it.toInt()) },
                    valueRange = 0f..1000f,
                    colors = sliderColors
                )
            }
            if (state.loudSupported) {
                Text(stringResource(R.string.eq_loudness), color = palette.inkPrimary, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Slider(
                    value = state.loudGainMb.toFloat(),
                    onValueChange = { eq?.setLoudness(it.toInt()) },
                    valueRange = 0f..1500f,
                    colors = sliderColors
                )
            }
        }
    }
}

@Composable
private fun SleepDialog(service: PlayerService?, ui: PlayerUiState, onDismiss: () -> Unit) {
    val palette = LocalDotPalette.current
    val remaining by (service?.sleepRemaining ?: ZeroFlow).collectAsState()
    DotDialog(title = "SLEEP", onDismiss = onDismiss) {
        when (ui.sleepMode) {
            SleepTimer.Mode.COUNTDOWN -> Text(
                text = stringResource(R.string.sleep_stops_in, formatDuration(remaining)),
                color = palette.glyphSignal,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            SleepTimer.Mode.END_OF_TRACK -> Text(
                text = stringResource(R.string.sleep_stops_eot),
                color = palette.glyphSignal,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            SleepTimer.Mode.OFF -> {}
        }
        for (minutes in listOf(15, 30, 45, 60, 90)) {
            DialogAction(stringResource(R.string.sleep_min, minutes)) {
                service?.sleepTimer?.startMinutes(minutes)
                onDismiss()
            }
        }
        DialogAction(stringResource(R.string.sleep_eot)) {
            service?.sleepTimer?.startEndOfTrack()
            onDismiss()
        }
        if (ui.sleepMode != SleepTimer.Mode.OFF) {
            DialogAction(stringResource(R.string.sleep_cancel)) {
                service?.sleepTimer?.cancel()
                onDismiss()
            }
        }
    }
}

@Composable
private fun QueueDialog(service: PlayerService?, ui: PlayerUiState, onDismiss: () -> Unit) {
    val palette = LocalDotPalette.current
    DotDialog(title = "QUEUE", onDismiss = onDismiss) {
        LazyColumn(modifier = Modifier.heightIn(max = 440.dp)) {
            itemsIndexed(ui.queue, key = { _, t -> t.id }) { index, t ->
                val current = index == ui.currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { service?.playQueueIndex(index) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = t.title,
                            color = if (current) palette.glyphSignal else palette.inkPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = t.artist,
                            color = palette.inkSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val currentIndex by rememberUpdatedState(index)
                    var dragY by remember { mutableStateOf(0f) }
                    Text(
                        text = "=",
                        color = palette.inkSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { dragY = 0f },
                                    onDragEnd = { dragY = 0f },
                                    onDragCancel = { dragY = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragY += amount.y
                                        val rowPx = 52.dp.toPx()
                                        if (dragY > rowPx) {
                                            service?.moveQueueItem(currentIndex, currentIndex + 1)
                                            dragY = 0f
                                        } else if (dragY < -rowPx) {
                                            service?.moveQueueItem(currentIndex, currentIndex - 1)
                                            dragY = 0f
                                        }
                                    }
                                )
                            }
                    )
                    IconBtn(
                        R.drawable.ic_close, "Remove", { service?.removeQueueItem(index) },
                        tint = palette.inkSecondary, size = 36.dp, iconSize = 18.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackInfoDialog(track: Track, onDismiss: () -> Unit) {
    val palette = LocalDotPalette.current
    val context = LocalContext.current
    val details by produceState(TrackDetails(), track.uri) {
        value = withContext(Dispatchers.IO) { TrackInfo.load(context, track) }
    }
    val dash = "-"
    val codec = details.mime.removePrefix("audio/")
    val format = if (codec.isNotBlank()) track.format + "  (" + codec + ")" else track.format
    val bitrate = if (details.bitrateKbps > 0) details.bitrateKbps.toString() + " kbps" else dash
    val sample = if (details.sampleRateHz > 0) {
        java.lang.String.format(java.util.Locale.US, "%.1f kHz", details.sampleRateHz / 1000.0)
    } else dash
    val channels = when (details.channels) {
        0 -> dash
        1 -> stringResource(R.string.info_mono)
        2 -> stringResource(R.string.info_stereo)
        else -> details.channels.toString()
    }
    val added = if (track.dateAdded > 0L) {
        java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(track.dateAdded * 1000L))
    } else dash

    DotDialog(title = "INFO", onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            Text(
                text = track.title,
                color = palette.inkPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = track.artist, color = palette.inkSecondary, fontSize = 13.sp)
            Spacer(modifier = Modifier.height(14.dp))
            InfoRow(stringResource(R.string.info_format), format)
            InfoRow(stringResource(R.string.info_bitrate), bitrate)
            InfoRow(stringResource(R.string.info_sample), sample)
            InfoRow(stringResource(R.string.info_channels), channels)
            InfoRow(stringResource(R.string.info_duration), if (track.durationMs > 0L) formatDuration(track.durationMs) else dash)
            InfoRow(stringResource(R.string.info_size), TrackInfo.formatSize(details.sizeBytes))
            InfoRow(stringResource(R.string.info_folder), track.folderPath.ifBlank { dash })
            InfoRow(stringResource(R.string.info_added), added)
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = LocalDotPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(
            text = label,
            color = palette.inkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            color = palette.inkPrimary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SettingsDialog(
    themeStyle: AppThemeStyle,
    onTheme: (AppThemeStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalDotPalette.current
    DotDialog(title = "SETTINGS", onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.set_theme),
            color = palette.inkSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp
        )
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (style in AppThemeStyle.values()) {
                DotChip(style.label, style == themeStyle, modifier = Modifier.fillMaxWidth()) { onTheme(style) }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.set_about),
            color = palette.inkSecondary,
            fontSize = 12.sp
        )
    }
}
