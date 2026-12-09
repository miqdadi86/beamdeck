package com.beamdeck.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val TvBackground = Color(0xFF0B1220)
val TvSurface = Color(0xFF131C2E)
val TvSurfaceHigh = Color(0xFF1E293B)
val TvAccent = Color(0xFF38BDF8)
val TvText = Color(0xFFE2E8F0)
val TvMuted = Color(0xFF94A3B8)
val TvSuccess = Color(0xFF4ADE80)
val TvDanger = Color(0xFFF87171)

private val colors = darkColorScheme(
    primary = TvAccent,
    onPrimary = Color(0xFF04202E),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    background = TvBackground,
    onBackground = TvText,
    surface = TvSurface,
    onSurface = TvText,
    surfaceVariant = TvSurfaceHigh,
    onSurfaceVariant = TvMuted,
    outline = Color(0xFF334155),
    error = TvDanger,
)

@Composable
fun BeamTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
