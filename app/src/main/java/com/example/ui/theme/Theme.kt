package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DroidDarkColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = NavyDeepest,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanGlow,
    secondary = ElectricBlue,
    onSecondary = Color.White,
    secondaryContainer = ElectricBlueContainer,
    onSecondaryContainer = Color(0xFFB3D1FF),
    tertiary = EmeraldActive,
    onTertiary = NavyDeepest,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldActive,
    background = NavyDeepest,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyDeepest,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavyCard,
    surfaceContainerHigh = NavyCardElevated,
    surfaceContainerHighest = Color(0xFF1D2F4F),
    outline = NavyBorder,
    outlineVariant = Color(0xFF16243D),
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFFFFB4B4),
)

private val DroidLightColorScheme = lightColorScheme(
    primary = LightBluePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF001C52),
    secondary = LightCyanSecondary,
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    outline = Color(0xFFCBD7EA),
    error = Color(0xFFD32F2F),
    onError = Color.White,
)

val DroidTunnelShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DroidTunnelTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DroidDarkColorScheme else DroidLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = DroidTunnelTypography,
        shapes = DroidTunnelShapes,
        content = content,
    )
}
