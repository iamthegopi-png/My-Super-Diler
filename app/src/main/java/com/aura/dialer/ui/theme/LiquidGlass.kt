package com.aura.dialer.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object StudioColors {
    val VoidBlack = Color(0xFF030509)
    val DeepSlate = Color(0xFF0B101B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val OneUiBlue = Color(0xFF3E8BFF)
    val AppleGreen = Color(0xFF30D158)
    val AppleRed = Color(0xFFFF453A)
    val AppleAmber = Color(0xFFFFD60A)
    val StudioCyan = Color(0xFF32D2F2)
    val StudioViolet = Color(0xFF9F7AEA)
}

@Immutable
data class LiquidGlassConfig(
    /** 0f = iOS 27 Ultra-Clear Refraction, 1f = Deep Frosted One UI Obsidian */
    val tintStrength: Float = 0.48f
)

val LocalLiquidGlass = compositionLocalOf { LiquidGlassConfig() }

@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    elevated: Boolean = false,
    accentGlow: Color? = null,
    borderWidth: Dp = 1.dp
): Modifier {
    val tint = LocalLiquidGlass.current.tintStrength.coerceIn(0f, 1f)
    val baseAlpha = if (elevated) (0.14f + tint * 0.68f) else (0.07f + tint * 0.56f)
    val topSpecAlpha = (0.34f - tint * 0.14f).coerceIn(0.12f, 0.36f)
    val bottomSpecAlpha = 0.05f

    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1A2236).copy(alpha = (baseAlpha + 0.08f).coerceAtMost(0.95f)),
            Color(0xFF0B101C).copy(alpha = baseAlpha.coerceAtMost(0.92f))
        )
    )

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            (accentGlow ?: Color.White).copy(alpha = topSpecAlpha),
            Color.White.copy(alpha = 0.09f),
            Color.White.copy(alpha = bottomSpecAlpha)
        )
    )

    return this
        .clip(shape)
        .background(fillBrush)
        .border(borderWidth, rimBrush, shape)
}

private val StudioDarkScheme = darkColorScheme(
    primary = StudioColors.OneUiBlue,
    secondary = StudioColors.AppleGreen,
    background = StudioColors.VoidBlack,
    surface = StudioColors.DeepSlate,
    onPrimary = Color.White,
    onBackground = StudioColors.TextPrimary,
    onSurface = StudioColors.TextPrimary
)

@Composable
fun AuraStudioTheme(
    glassTint: Float = 0.48f,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLiquidGlass provides LiquidGlassConfig(glassTint)) {
        MaterialTheme(
            colorScheme = StudioDarkScheme,
            content = content
        )
    }
}
