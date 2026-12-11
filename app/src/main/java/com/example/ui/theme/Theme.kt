package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VoltGridDarkColorScheme = darkColorScheme(
    primary = VoltAmber,
    onPrimary = OnVoltAmber,
    primaryContainer = VoltAmberContainer,
    onPrimaryContainer = OnVoltAmberContainer,
    secondary = GridEmerald,
    onSecondary = OnGridEmerald,
    secondaryContainer = GridEmeraldContainer,
    onSecondaryContainer = OnGridEmeraldContainer,
    tertiary = CyberCyan,
    onTertiary = OnCyberCyan,
    tertiaryContainer = CyberCyanContainer,
    onTertiaryContainer = OnCyberCyanContainer,
    error = VoltageCoral,
    onError = OnVoltageCoral,
    errorContainer = VoltageCoralContainer,
    onErrorContainer = OnVoltageCoralContainer,
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = SlateSurface,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurfaceLow,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = SlateSurfaceHigh,
    surfaceContainerHighest = SlateSurfaceHighest,
    outline = GridOutline,
    outlineVariant = GridOutlineVariant
)

val VoltGridShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun VoltGridTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VoltGridDarkColorScheme,
        typography = VoltGridTypography,
        shapes = VoltGridShapes,
        content = content
    )
}
