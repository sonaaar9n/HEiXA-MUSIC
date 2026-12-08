package com.helilxa.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier

@Composable
fun HeixaTheme(
    palette: DotPalette = NothingOsPalette,
    content: @Composable () -> Unit
) {
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.glyphSignal,
            onPrimary = palette.inkPrimary,
            secondary = palette.dotBright,
            onSecondary = palette.voidBlack,
            background = palette.voidBlack,
            onBackground = palette.inkPrimary,
            surface = palette.matrixSurface,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.matrixElevated,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.glyphSignal,
            onPrimary = palette.voidBlack,
            secondary = palette.dotBright,
            onSecondary = palette.voidBlack,
            background = palette.voidBlack,
            onBackground = palette.inkPrimary,
            surface = palette.matrixSurface,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.matrixElevated,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline
        )
    }
    CompositionLocalProvider(LocalDotPalette provides palette) {
        MaterialTheme(colorScheme = colorScheme) {
            Box(modifier = Modifier.fillMaxSize().background(palette.voidBlack)) {
                content()
            }
        }
    }
}
