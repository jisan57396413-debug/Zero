package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZeroDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = ObsidianSurfaceHigh,
    onPrimaryContainer = ElectricCyan,
    secondary = PlasmaIndigo,
    onSecondary = InkPrimary,
    secondaryContainer = ObsidianSurfaceElevated,
    onSecondaryContainer = InkPrimary,
    tertiary = LuminousTeal,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    outline = GlassStroke,
    error = WarmCoral,
    onError = ObsidianVoid,
)

private val ZeroShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun ZeroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZeroDarkColorScheme,
        typography = ZeroTypography,
        shapes = ZeroShapes,
        content = content,
    )
}
