package com.forgeyn.studio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * THE THEME — the arcforge design system on Material 3.
 * 4dp action radius (Google Cloud's law), 8dp spacing grid, hairline
 * separations, soft multi-layer elevation, flat surfaces.
 */
private val LightColors = lightColorScheme(
    primary = ForgePalette.lightPrimary,
    onPrimary = ForgePalette.lightOnPrimary,
    primaryContainer = ForgePalette.lightPrimaryContainer,
    onPrimaryContainer = ForgePalette.lightOnPrimaryContainer,
    background = ForgePalette.lightCanvas,
    onBackground = ForgePalette.lightInk,
    surface = ForgePalette.lightContainer,
    onSurface = ForgePalette.lightInk,
    surfaceVariant = ForgePalette.lightContainerHigh,
    onSurfaceVariant = ForgePalette.lightInkMuted,
    surfaceContainer = ForgePalette.lightContainer,
    surfaceContainerHigh = ForgePalette.lightContainerHigh,
    surfaceContainerHighest = ForgePalette.lightContainerHighest,
    surfaceTint = ForgePalette.lightPrimary,
    outline = ForgePalette.lightLine,
    outlineVariant = ForgePalette.lightHairline,
    error = ForgePalette.lightDestructive,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = ForgePalette.darkPrimary,
    onPrimary = ForgePalette.darkOnPrimary,
    primaryContainer = ForgePalette.darkPrimaryContainer,
    onPrimaryContainer = ForgePalette.darkOnPrimaryContainer,
    background = ForgePalette.darkCanvas,
    onBackground = ForgePalette.darkInk,
    surface = ForgePalette.darkContainer,
    onSurface = ForgePalette.darkInk,
    surfaceVariant = ForgePalette.darkContainerHigh,
    onSurfaceVariant = ForgePalette.darkInkMuted,
    surfaceContainer = ForgePalette.darkContainer,
    surfaceContainerHigh = ForgePalette.darkContainerHigh,
    surfaceContainerHighest = ForgePalette.darkContainerHighest,
    surfaceTint = ForgePalette.darkPrimary,
    outline = ForgePalette.darkHairline,
    outlineVariant = ForgePalette.darkHairline,
    error = ForgePalette.darkDestructive,
    onError = Color(0xFF442B29),
)

/** THE RADIUS LAWS: controls 4dp, nav pills full-round, cards 16–20dp, sheets 28dp. */
val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), // the action radius (MUI shape.borderRadius 4)
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp), // cards (1.25rem)
    extraLarge = RoundedCornerShape(28.dp), // hero tiles (1.6rem)
)

/** The platform's pill shape (the 9999px rows). */
val PillShape = RoundedCornerShape(50)

@Composable
fun ForgeynTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = ForgeShapes,
        content = content,
    )
}
