package com.helilxa.music

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Persisted appearance choices. All concrete color values live in this file. */
enum class AppThemeStyle(val label: String) {
    NOTHING_OS("NOTHING OS"),
    APPLE_MUSIC("APPLE MUSIC"),
    NOTHING_WHITE("NOTHING WHITE")
}

@Immutable
data class DotPalette(
    val voidBlack: Color,
    val matrixSurface: Color,
    val matrixElevated: Color,
    val glyphSignal: Color,
    val glyphSoft: Color,
    val dotDim: Color,
    val dotMid: Color,
    val dotBright: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val hairline: Color,
    val isDark: Boolean = true
)

val NothingOsPalette = DotPalette(
    voidBlack = Color(0xFF050505),
    matrixSurface = Color(0xFF0E1013),
    matrixElevated = Color(0xFF171A1F),
    glyphSignal = Color(0xFFFF2A3C),
    glyphSoft = Color(0x40FF2A3C),
    dotDim = Color(0xFF1E2229),
    dotMid = Color(0xFF474E5B),
    dotBright = Color(0xFFF4F5F7),
    inkPrimary = Color(0xFFF6F7F9),
    inkSecondary = Color(0xFF9AA2B1),
    hairline = Color(0xFF252A33)
)

val AppleMusicPalette = DotPalette(
    voidBlack = Color(0xFF09090B),
    matrixSurface = Color(0xFF17171C),
    matrixElevated = Color(0xFF24242B),
    glyphSignal = Color(0xFFFA2D55),
    glyphSoft = Color(0x40FA2D55),
    dotDim = Color(0xFF292930),
    dotMid = Color(0xFF62626D),
    dotBright = Color(0xFFFFFFFF),
    inkPrimary = Color(0xFFF8F8FA),
    inkSecondary = Color(0xFFB0B0BA),
    hairline = Color(0xFF34343C)
)

val NothingWhitePalette = DotPalette(
    voidBlack = Color(0xFFF2F2F0),
    matrixSurface = Color(0xFFFFFFFF),
    matrixElevated = Color(0xFFE6E6E3),
    glyphSignal = Color(0xFFE5202F),
    glyphSoft = Color(0x40E5202F),
    dotDim = Color(0xFFD5D5D1),
    dotMid = Color(0xFF9A9A96),
    dotBright = Color(0xFF111111),
    inkPrimary = Color(0xFF0A0A0A),
    inkSecondary = Color(0xFF6B6B68),
    hairline = Color(0xFFD0D0CC),
    isDark = false
)

fun paletteFor(style: AppThemeStyle): DotPalette = when (style) {
    AppThemeStyle.NOTHING_OS -> NothingOsPalette
    AppThemeStyle.APPLE_MUSIC -> AppleMusicPalette
    AppThemeStyle.NOTHING_WHITE -> NothingWhitePalette
}

val LocalDotPalette = staticCompositionLocalOf { NothingOsPalette }
