package com.chessvision.ai.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkChessColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = ObsidianBlack,
    primaryContainer = EmeraldDim,
    onPrimaryContainer = TextPrimary,
    secondary = GoldPrimary,
    onSecondary = ObsidianBlack,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = GoldPrimary,
    tertiary = SilverPrimary,
    onTertiary = ObsidianBlack,
    background = CharcoalBackground,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondary,
    outline = CharcoalBorder,
    error = CrimsonAlert,
    onError = TextPrimary
)

@Composable
fun ChessVisionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DarkChessColorScheme,
        typography = ChessVisionTypography,
        content = content
    )
}
