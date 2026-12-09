package com.helilxa.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** 5x7 dot-matrix font used for the HEiXA MUSIC brand, clocks and labels. */
object DotFont {
    private val glyphs: Map<Char, List<String>> = mapOf(
        'A' to listOf("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
        'B' to listOf("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
        'C' to listOf("01110", "10001", "10000", "10000", "10000", "10001", "01110"),
        'D' to listOf("11110", "10001", "10001", "10001", "10001", "10001", "11110"),
        'E' to listOf("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
        'F' to listOf("11111", "10000", "10000", "11110", "10000", "10000", "10000"),
        'G' to listOf("01110", "10001", "10000", "10111", "10001", "10001", "01111"),
        'H' to listOf("10001", "10001", "10001", "11111", "10001", "10001", "10001"),
        'I' to listOf("01110", "00100", "00100", "00100", "00100", "00100", "01110"),
        'J' to listOf("00111", "00010", "00010", "00010", "00010", "10010", "01100"),
        'K' to listOf("10001", "10010", "10100", "11000", "10100", "10010", "10001"),
        'L' to listOf("10000", "10000", "10000", "10000", "10000", "10000", "11111"),
        'M' to listOf("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
        'N' to listOf("10001", "11001", "10101", "10011", "10001", "10001", "10001"),
        'O' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
        'P' to listOf("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
        'Q' to listOf("01110", "10001", "10001", "10001", "10101", "10010", "01101"),
        'R' to listOf("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
        'S' to listOf("01111", "10000", "10000", "01110", "00001", "00001", "11110"),
        'T' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
        'U' to listOf("10001", "10001", "10001", "10001", "10001", "10001", "01110"),
        'V' to listOf("10001", "10001", "10001", "10001", "10001", "01010", "00100"),
        'W' to listOf("10001", "10001", "10001", "10101", "10101", "11011", "10001"),
        'X' to listOf("10001", "10001", "01010", "00100", "01010", "10001", "10001"),
        'Y' to listOf("10001", "10001", "01010", "00100", "00100", "00100", "00100"),
        'Z' to listOf("11111", "00001", "00010", "00100", "01000", "10000", "11111"),
        'i' to listOf("00100", "00000", "01100", "00100", "00100", "00100", "01110"),
        '0' to listOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to listOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to listOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to listOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to listOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to listOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to listOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to listOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to listOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to listOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        ':' to listOf("00000", "00100", "00000", "00000", "00000", "00100", "00000"),
        '-' to listOf("00000", "00000", "00000", "11111", "00000", "00000", "00000"),
        '.' to listOf("00000", "00000", "00000", "00000", "00000", "01100", "01100"),
        '+' to listOf("00000", "00100", "00100", "11111", "00100", "00100", "00000")
    )
    private val blank = List(7) { "00000" }

    fun rows(c: Char): List<String> = glyphs[c] ?: glyphs[c.uppercaseChar()] ?: blank
}

/** Draws text as a dot matrix. Unlit dots are shown dimly when [offColor] is not transparent. */
@Composable
fun DotMatrixText(
    text: String,
    modifier: Modifier = Modifier,
    cell: Dp = 4.dp,
    color: Color = LocalDotPalette.current.inkPrimary,
    offColor: Color = Color.Transparent,
    litCount: Int = Int.MAX_VALUE,
    litColumns: Int = Int.MAX_VALUE,
    accentIndex: Int = -1,
    accentColor: Color = LocalDotPalette.current.glyphSignal
) {
    val count = text.length
    val widthDp = cell * (6 * count - 1).coerceAtLeast(1)
    val heightDp = cell * 7
    Canvas(modifier = modifier.size(widthDp, heightDp)) {
        val c = cell.toPx()
        val radius = c * 0.38f
        var lit = 0
        for (i in 0 until count) {
            val rows = DotFont.rows(text[i])
            val accent = i == accentIndex
            for (y in 0 until 7) {
                for (x in 0 until 5) {
                    val on = rows[y][x] == '1'
                    val center = Offset((i * 6 + x) * c + c / 2f, y * c + c / 2f)
                    if (on) {
                        lit++
                        if (lit <= litCount && i * 6 + x < litColumns) {
                            drawCircle(if (accent) accentColor else color, radius, center)
                        } else if (offColor != Color.Transparent) {
                            drawCircle(offColor, radius, center)
                        }
                    } else if (offColor != Color.Transparent) {
                        drawCircle(offColor, radius * 0.55f, center)
                    }
                }
            }
        }
    }
}

/** Frame-stepped counter (stops when the window is not drawing). Stepped motion = dot-matrix feel, cheap. */
@Composable
fun rememberStep(enabled: Boolean, fps: Int): State<Int> {
    val step = remember { mutableIntStateOf(0) }
    LaunchedEffect(enabled, fps) {
        if (enabled) {
            val frameNs = 1_000_000_000L / fps
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    if (now - last >= frameNs) {
                        last = now
                        step.intValue = step.intValue + 1
                    }
                }
            }
        }
    }
    return step
}

/** Ambient dot field. Drawn at ~10 fps while playing, static otherwise. */
@Composable
fun DotBackdrop(playing: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalDotPalette.current
    val step = rememberStep(playing, 10)
    Canvas(modifier = modifier.fillMaxSize()) {
        val cell = 28.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val s = if (playing) step.value else 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val wave = if (playing) {
                    max(0f, sin(c * 0.55f + s * 0.45f) * cos(r * 0.42f - s * 0.28f))
                } else {
                    0f
                }
                val alpha = 0.10f + 0.30f * wave
                val base = if (wave > 0.82f) palette.glyphSignal else palette.dotMid
                drawCircle(
                    color = base.copy(alpha = alpha),
                    radius = cell * 0.06f + cell * 0.04f * wave,
                    center = Offset(c * cell + cell / 2f, r * cell + cell / 2f)
                )
            }
        }
    }
}

/** Small equalizer-style dot bars for the playing row. */
@Composable
fun DotVisualizer(active: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalDotPalette.current
    val step = rememberStep(active, 8)
    Canvas(modifier = modifier.size(22.dp, 22.dp)) {
        val cell = size.width / 4f
        val s = if (active) step.value else 0
        for (col in 0 until 4) {
            val level = if (active) {
                1 + ((sin(col * 1.7f + s * 0.9f) + 1f) * 1.9f).toInt()
            } else {
                1
            }
            for (row in 0 until 4) {
                val on = row >= 4 - level
                drawCircle(
                    color = if (on) palette.glyphSignal else palette.dotDim,
                    radius = cell * 0.32f,
                    center = Offset(col * cell + cell / 2f, row * cell + cell / 2f)
                )
            }
        }
    }
}

/** One-row dot progress bar. Dragging only previews; the seek is committed once on release. */
@Composable
fun DotScrubber(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDotPalette.current
    val seek by rememberUpdatedState(onSeek)
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = (drag ?: progress).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    seek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        drag = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        drag?.let { seek(it) }
                        drag = null
                    },
                    onDragCancel = { drag = null },
                    onDrag = { change, _ ->
                        change.consume()
                        drag = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    }
                )
            }
    ) {
        val count = (size.width / 9.dp.toPx()).toInt().coerceAtLeast(8)
        val gap = size.width / count
        val cy = size.height / 2f
        val head = (shown * (count - 1) + 0.5f).toInt().coerceIn(0, count - 1)
        for (i in 0 until count) {
            val center = Offset(i * gap + gap / 2f, cy)
            when {
                i == head -> drawCircle(palette.glyphSignal, gap * 0.46f, center)
                i < head -> drawCircle(palette.inkPrimary, gap * 0.22f, center)
                else -> drawCircle(palette.dotMid.copy(alpha = 0.5f), gap * 0.16f, center)
            }
        }
    }
}

@Composable
fun IconBtn(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalDotPalette.current.inkPrimary,
    size: Dp = 44.dp,
    iconSize: Dp = 24.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = icon),
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** Album art with a dot-glyph placeholder. */
@Composable
fun ArtImage(track: Track?, px: Int, modifier: Modifier = Modifier) {
    val palette = LocalDotPalette.current
    val context = LocalContext.current
    val loader = remember { ArtLoader.get(context) }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, track?.uri, px) {
        value = if (track == null) {
            null
        } else {
            withContext(Dispatchers.IO) { loader.loadArtwork(track.uri, px)?.asImageBitmap() }
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.matrixElevated),
        contentAlignment = Alignment.Center
    ) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cell = size.minDimension / 7f
                for (r in 0 until 5) {
                    for (c in 0 until 5) {
                        val lit = (r + c) % 4 == 0
                        drawCircle(
                            color = if (lit) palette.glyphSignal else palette.dotDim,
                            radius = cell * 0.28f,
                            center = Offset((c + 1) * cell + cell / 2f, (r + 1) * cell + cell / 2f)
                        )
                    }
                }
            }
        }
    }
}

/** Boot intro, shown on every launch: dot grid sweep, "HEiXA" then "MUSIC" light up column by column. */
@Composable
fun BootIntro(onFinished: () -> Unit) {
    val palette = LocalDotPalette.current
    val finished by rememberUpdatedState(onFinished)
    var t by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        var start = -1L
        var done = false
        while (!done) {
            done = withFrameNanos { now ->
                if (start < 0L) start = now
                t = (now - start) / 1_000_000L
                t >= INTRO_TOTAL_MS
            }
        }
        finished()
    }
    val alpha = if (t > INTRO_FADE_AT) (1f - (t - INTRO_FADE_AT).toFloat() / (INTRO_TOTAL_MS - INTRO_FADE_AT)).coerceIn(0f, 1f) else 1f
    val colsHeixa = (((t - 350L) / 1000f) * 29f).toInt().coerceIn(0, 29)
    val colsMusic = (((t - 1100L) / 1000f) * 29f).toInt().coerceIn(0, 29)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.voidBlack.copy(alpha = alpha))
            .pointerInput(Unit) { detectTapGestures { finished() } },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cell = 28.dp.toPx()
            val cols = (size.width / cell).toInt() + 1
            val rows = (size.height / cell).toInt() + 1
            val sweep = t / 28f
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val d = kotlin.math.abs((c + r * 0.6f) - sweep)
                    val near = if (d < 3f) 1f - d / 3f else 0f
                    val a = (0.10f + 0.55f * near) * alpha
                    drawCircle(
                        color = (if (near > 0.7f) palette.glyphSignal else palette.dotMid).copy(alpha = a),
                        radius = cell * 0.06f + cell * 0.05f * near,
                        center = Offset(c * cell + cell / 2f, r * cell + cell / 2f)
                    )
                }
            }
        }
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DotMatrixText(
                text = "HEiXA",
                cell = 9.dp,
                color = palette.dotBright.copy(alpha = alpha),
                offColor = palette.dotDim.copy(alpha = alpha),
                litColumns = colsHeixa,
                accentIndex = 2,
                accentColor = palette.glyphSignal.copy(alpha = alpha)
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(22.dp))
            DotMatrixText(
                text = "MUSIC",
                cell = 9.dp,
                color = palette.dotBright.copy(alpha = alpha),
                offColor = palette.dotDim.copy(alpha = alpha),
                litColumns = colsMusic,
                accentColor = palette.glyphSignal.copy(alpha = alpha)
            )
        }
    }
}

private const val INTRO_TOTAL_MS = 2800L
private const val INTRO_FADE_AT = 2400L
