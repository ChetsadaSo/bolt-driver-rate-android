package com.chetsada.boltrate.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BoltRateColors {
    val Background = Color(0xFF0B1220)
    val Surface = Color(0xFF151F32)
    val SurfaceRaised = Color(0xFF1C2940)
    val RouteBlue = Color(0xFF3B82F6)
    val RouteBlueSoft = Color(0xFF1D3E6E)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFB8C4D6)
    val Outline = Color(0xFF334155)
}

private val BoltRateColorScheme = darkColorScheme(
    primary = BoltRateColors.RouteBlue,
    onPrimary = Color.White,
    primaryContainer = BoltRateColors.RouteBlueSoft,
    onPrimaryContainer = BoltRateColors.TextPrimary,
    secondary = BoltRateColors.Success,
    onSecondary = BoltRateColors.Background,
    background = BoltRateColors.Background,
    onBackground = BoltRateColors.TextPrimary,
    surface = BoltRateColors.Surface,
    onSurface = BoltRateColors.TextPrimary,
    surfaceVariant = BoltRateColors.SurfaceRaised,
    onSurfaceVariant = BoltRateColors.TextSecondary,
    outline = BoltRateColors.Outline,
    error = BoltRateColors.Error,
    onError = BoltRateColors.Background,
)

@Composable
fun BoltRateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BoltRateColorScheme,
        content = content,
    )
}
