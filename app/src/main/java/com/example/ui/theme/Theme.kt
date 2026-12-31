package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FretPulseColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = ElectricCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = FretGreen,
    onSecondary = ObsidianBg,
    secondaryContainer = StageSurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = NeonMagenta,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = StageSurface,
    onSurface = TextPrimary,
    surfaceVariant = StageSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = StageSurfaceBorder,
    error = JudgeMiss,
    onError = TextPrimary
)

private val FretPulseShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun FretPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FretPulseColorScheme,
        typography = Typography,
        shapes = FretPulseShapes,
        content = content
    )
}
