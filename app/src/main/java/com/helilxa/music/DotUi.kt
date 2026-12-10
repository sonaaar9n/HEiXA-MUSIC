package com.helilxa.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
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

/** Ambient dot field: fine, pixel-level pitch. Drawn at ~10 fps while playing, static otherwise. */
@Composable
fun DotBackdrop(playing: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalDotPalette.current
    val step = rememberStep(playing, 10)
    Canvas(modifier = modifier.fillMaxSize()) {
        val cell = 14.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val s = if (playing) step.value else 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val wave = if (playing) {
                    max(0f, sin(c * 0.30f + s * 0.45f) * cos(r * 0.23f - s * 0.28f))
                } else {
                    0f
                }
                val alpha = 0.10f + 0.34f * wave
                val base = if (wave > 0.85f) palette.glyphSignal else palette.dotMid
                drawCircle(
                    color = base.copy(alpha = alpha),
                    radius = cell * 0.065f + cell * 0.075f * wave,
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

/**
 * Smooth rounded progress bar with a generous touch area. The bar thickens while touched,
 * dragging only previews, and the seek is committed once when the finger lifts.
 */
@Composable
fun DotScrubber(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalDotPalette.current
    val seek by rememberUpdatedState(onSeek)
    var drag by remember { mutableStateOf<Float?>(null) }
    val active = drag != null
    val target = (drag ?: progress).coerceIn(0f, 1f)
    val shown by animateFloatAsState(
        targetValue = target,
        animationSpec = if (active) snap() else androidx.compose.animation.core.tween(260, easing = LinearEasing),
        label = "scrub"
    )
    val thickness by animateDpAsState(
        targetValue = if (active) 10.dp else 5.dp,
        animationSpec = androidx.compose.animation.core.tween(140),
        label = "scrubThickness"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    drag = (down.position.x / w).coerceIn(0f, 1f)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull()
                        if (change != null) {
                            drag = (change.position.x / w).coerceIn(0f, 1f)
                            change.consume()
                        }
                    } while (event.changes.any { it.pressed })
                    drag?.let { seek(it) }
                    drag = null
                }
            }
    ) {
        val h = thickness.toPx()
        val cy = size.height / 2f
        val radius = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(
            color = palette.dotMid.copy(alpha = 0.35f),
            topLeft = Offset(0f, cy - h / 2f),
            size = Size(size.width, h),
            cornerRadius = radius
        )
        val filled = (size.width * shown).coerceAtLeast(h)
        drawRoundRect(
            color = palette.inkPrimary,
            topLeft = Offset(0f, cy - h / 2f),
            size = Size(filled.coerceAtMost(size.width), h),
            cornerRadius = radius
        )
        if (active) {
            drawCircle(palette.inkPrimary, 9.dp.toPx(), Offset(size.width * shown, cy))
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
                val n = 15
                val cell = size.minDimension / (n + 2)
                val mid = (n - 1) / 2f
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        val dx = c - mid
                        val dy = r - mid
                        val d = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (d > mid + 0.4f) continue
                        val ring = (sin(d * 1.15f) + 1f) / 2f
                        val fade = (1f - d / (mid + 1f)).coerceIn(0.25f, 1f)
                        val core = d < 1.2f
                        drawCircle(
                            color = if (core) palette.glyphSignal else palette.dotMid.copy(alpha = 0.25f + 0.45f * ring),
                            radius = cell * (0.10f + 0.26f * ring) * fade + (if (core) cell * 0.12f else 0f),
                            center = Offset((c + 1) * cell + cell / 2f, (r + 1) * cell + cell / 2f)
                        )
                    }
                }
            }
        }
    }
}

/** One lit dot of the boot wordmark, sampled from a rasterised word at LED-panel resolution. */
private class IntroMask(
    val cols: Int,
    val rows: Int,
    val count: Int,
    val col: IntArray,
    val row: IntArray,
    val cov: FloatArray,
    val line: IntArray,
    val accent: BooleanArray
)

private fun buildIntroMask(cols: Int, rows: Int): IntroMask {
    val ss = 3
    val w = cols * ss
    val h = rows * ss
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 800, false)
    }
    val bounds = android.graphics.Rect()

    // line 1: HEiXA (large)
    val big = "HEiXA"
    paint.letterSpacing = 0.05f
    paint.textSize = 100f
    paint.textSize = 100f * (0.76f * w) / paint.measureText(big)
    paint.getTextBounds(big, 0, big.length, bounds)
    val bigH = bounds.height().toFloat()
    val bigW = paint.measureText(big)
    val bigX = (w - bigW) / 2f

    // line 2: MUSIC (smaller, wide tracking) - measured first to centre the pair
    val small = "MUSIC"
    val sp = android.graphics.Paint(paint)
    sp.letterSpacing = 0.55f
    sp.textSize = 100f
    sp.textSize = 100f * (0.44f * w) / sp.measureText(small)
    val sb = android.graphics.Rect()
    sp.getTextBounds(small, 0, small.length, sb)
    val smallH = sb.height().toFloat()
    val smallW = sp.measureText(small)
    val gap = bigH * 0.34f

    val total = bigH + gap + smallH
    val top = (h - total) / 2f
    val bigBase = top - bounds.top
    val smallBase = top + bigH + gap - sb.top
    val smallX = (w - smallW) / 2f

    canvas.drawText(big, bigX, bigBase, paint)
    val iStart = bigX + paint.measureText("HE")
    val iEnd = bigX + paint.measureText("HEi")
    val bigRowEnd = (top + bigH + gap * 0.5f)

    canvas.drawText(small, smallX, smallBase, sp)

    val pixels = IntArray(w * h)
    bmp.getPixels(pixels, 0, w, 0, 0, w, h)
    bmp.recycle()

    val maxCount = cols * rows
    val col = IntArray(maxCount)
    val row = IntArray(maxCount)
    val cov = FloatArray(maxCount)
    val line = IntArray(maxCount)
    val accent = BooleanArray(maxCount)
    var n = 0
    for (r in 0 until rows) {
        for (c in 0 until cols) {
            var sum = 0
            for (yy in 0 until ss) {
                for (xx in 0 until ss) {
                    sum += pixels[(r * ss + yy) * w + (c * ss + xx)] ushr 24
                }
            }
            val coverage = sum / (255f * ss * ss)
            if (coverage > 0.12f) {
                col[n] = c
                row[n] = r
                cov[n] = coverage
                val centerY = (r + 0.5f) * ss
                line[n] = if (centerY < bigRowEnd) 0 else 1
                val centerX = (c + 0.5f) * ss
                accent[n] = line[n] == 0 && centerX >= iStart && centerX <= iEnd
                n++
            }
        }
    }
    return IntroMask(cols, rows, n, col, row, cov, line, accent)
}

private const val INTRO_FADE_AT = 2350L
private const val INTRO_TOTAL_MS = 2750L

private fun introAlpha(t: Long): Float =
    if (t < INTRO_FADE_AT) 1f else (1f - (t - INTRO_FADE_AT).toFloat() / (INTRO_TOTAL_MS - INTRO_FADE_AT)).coerceIn(0f, 1f)

private fun introScan(t: Long, startMs: Long, lengthMs: Long, cols: Int): Float {
    val f = ((t - startMs).toFloat() / lengthMs).coerceIn(0f, 1f)
    return FastOutSlowInEasing.transform(f) * (cols + 12) - 6f
}

/**
 * Boot intro, shown on every launch. An LED-panel of fine dots; the wordmark is rasterised into the
 * panel and revealed by a scan line (HEiXA first, then MUSIC). Tap to skip.
 */
@Composable
fun BootIntro(onFinished: () -> Unit) {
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

    val void = NothingOsPalette.voidBlack
    val lit = NothingOsPalette.dotBright
    val signal = NothingOsPalette.glyphSignal
    val gridColor = Color(0xFF2B3039)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = introAlpha(t) }
            .background(void)
            .pointerInput(Unit) { detectTapGestures { finished() } }
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val pitch = with(density) { 4.5.dp.toPx() }
        val cols = (widthPx / pitch).toInt().coerceAtLeast(20)
        val rows = (with(density) { 210.dp.toPx() } / pitch).toInt().coerceAtLeast(20)
        val originX = (widthPx - cols * pitch) / 2f
        val originY = (heightPx - rows * pitch) / 2f - with(density) { 24.dp.toPx() }
        val mask = remember(cols, rows) { buildIntroMask(cols, rows) }
        val dotR = pitch * 0.5f

        // static panel (recorded once; only its alpha animates)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (t / 350f).coerceIn(0f, 1f) }
        ) {
            val pts = ArrayList<Offset>(cols * rows)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    pts.add(Offset(originX + (c + 0.5f) * pitch, originY + (r + 0.5f) * pitch))
                }
            }
            drawPoints(
                points = pts,
                pointMode = PointMode.Points,
                color = gridColor,
                strokeWidth = pitch * 0.34f,
                cap = StrokeCap.Round
            )
        }

        // revealed wordmark + scan line
        Canvas(modifier = Modifier.fillMaxSize()) {
            val now = t
            val scan0 = introScan(now, 300L, 1100L, cols)
            val scan1 = introScan(now, 650L, 1000L, cols)
            for (i in 0 until mask.count) {
                val scan = if (mask.line[i] == 0) scan0 else scan1
                val passed = scan - mask.col[i]
                if (passed < 0f) continue
                val glow = (1f - passed / 7f).coerceIn(0f, 1f)
                val base = if (mask.accent[i]) signal else lit
                val color = lerp(base, signal, glow * 0.85f)
                drawCircle(
                    color = color,
                    radius = dotR * (0.42f + 0.58f * mask.cov[i]) * (1f + 0.35f * glow),
                    center = Offset(originX + (mask.col[i] + 0.5f) * pitch, originY + (mask.row[i] + 0.5f) * pitch)
                )
            }
            // scan bar
            for (scan in floatArrayOf(scan0, scan1)) {
                if (scan > -2f && scan < cols + 2f) {
                    val c = scan.toInt()
                    for (r in 0 until rows) {
                        drawCircle(
                            color = signal.copy(alpha = 0.55f),
                            radius = dotR * 0.5f,
                            center = Offset(originX + (c + 0.5f) * pitch, originY + (r + 0.5f) * pitch)
                        )
                    }
                }
            }
        }
    }
}
