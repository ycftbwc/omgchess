package com.omgchess.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object OmgColors {
    val BgDark = Color(0xFF121417)
    val SurfaceDark = Color(0xFF1C1F24)
    val SurfaceAlt = Color(0xFF262B33)
    val BorderSubtle = Color(0xFF313742)
    val AccentGreen = Color(0xFF4CAF50)
    val AccentAmber = Color(0xFFFFB300)
    val AccentRed = Color(0xFFEF5350)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFF9BA3B0)
}

private val DarkPalette = darkColorScheme(
    primary = OmgColors.AccentGreen,
    onPrimary = Color(0xFF0A140B),
    secondary = OmgColors.AccentAmber,
    background = OmgColors.BgDark,
    onBackground = OmgColors.TextPrimary,
    surface = OmgColors.SurfaceDark,
    onSurface = OmgColors.TextPrimary,
    surfaceVariant = OmgColors.SurfaceAlt,
    onSurfaceVariant = OmgColors.TextSecondary,
    error = OmgColors.AccentRed
)

@Composable
fun OmgChessTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
