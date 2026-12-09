package com.beamdeck.phone.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BrandDark = Color(0xFF0B1220)
val BrandSurface = Color(0xFF131C2E)
val BrandSurfaceHigh = Color(0xFF1E293B)
val BrandAccent = Color(0xFF38BDF8)
val BrandAccentDeep = Color(0xFF0EA5E9)
val BrandText = Color(0xFFE2E8F0)
val BrandMuted = Color(0xFF94A3B8)
val BrandSuccess = Color(0xFF4ADE80)
val BrandDanger = Color(0xFFF87171)

private val BeamColors = darkColorScheme(
    primary = BrandAccent,
    onPrimary = Color(0xFF04202E),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF04202E),
    background = BrandDark,
    onBackground = BrandText,
    surface = BrandSurface,
    onSurface = BrandText,
    surfaceVariant = BrandSurfaceHigh,
    onSurfaceVariant = BrandMuted,
    outline = Color(0xFF334155),
    error = BrandDanger,
)

@Composable
fun BeamDeckTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // The app is intentionally dark-only: it mirrors the living-room look of
    // the TV receiver.
    MaterialTheme(colorScheme = BeamColors, content = content)
}
