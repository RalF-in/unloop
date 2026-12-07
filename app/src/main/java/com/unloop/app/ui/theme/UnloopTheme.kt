package com.unloop.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.unloop.app.data.UiConfig

data class AccentPalette(
    val name: String,
    val primary: Color,
    val glow: Color,
    val danger: Color = Color(0xFFFB7185),
    val success: Color = Color(0xFF34D399)
)

val UnloopAccents = listOf(
    AccentPalette("Ice Cyan", Color(0xFF38BDF8), Color(0xFF7DD3FC)),
    AccentPalette("Emerald", Color(0xFF34D399), Color(0xFF6EE7B7)),
    AccentPalette("Nebula", Color(0xFFA78BFA), Color(0xFFC4B5FD)),
    AccentPalette("Monochrome", Color(0xFFE2E8F0), Color(0xFFFFFFFF)),
    AccentPalette("Amber", Color(0xFFFBBF24), Color(0xFFFDE68A))
)

@Immutable
data class GlassTokens(
    val accent: AccentPalette,
    val glassOpacity: Float,
    val backdropDim: Float,
    val transparentWallpaper: Boolean
) {
    val surfaceColor: Color
        get() = Color(0xFF0E1525).copy(alpha = glassOpacity.coerceIn(0.08f, 0.75f))

    val elevatedSurfaceColor: Color
        get() = Color(0xFF152036).copy(alpha = (glassOpacity + 0.10f).coerceIn(0.14f, 0.85f))

    val borderTop: Color
        get() = Color.White.copy(alpha = 0.24f)

    val borderBottom: Color
        get() = Color.White.copy(alpha = 0.05f)

    val textPrimary: Color = Color(0xFFF8FAFC)
    val textSecondary: Color = Color(0xFFCBD5E1).copy(alpha = 0.78f)
    val textMuted: Color = Color(0xFF94A3B8).copy(alpha = 0.68f)
}

val LocalGlassTokens = staticCompositionLocalOf {
    GlassTokens(
        accent = UnloopAccents[0],
        glassOpacity = 0.20f,
        backdropDim = 0.48f,
        transparentWallpaper = true
    )
}

private val UnloopTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 42.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-1.2).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun UnloopTheme(
    uiConfig: UiConfig,
    content: @Composable () -> Unit
) {
    val palette = UnloopAccents[uiConfig.accentIndex.coerceIn(0, UnloopAccents.lastIndex)]
    val tokens = GlassTokens(
        accent = palette,
        glassOpacity = uiConfig.glassOpacity,
        backdropDim = uiConfig.backdropDim,
        transparentWallpaper = uiConfig.transparentWallpaperMode
    )

    val colorScheme = darkColorScheme(
        primary = palette.primary,
        onPrimary = Color(0xFF06101B),
        secondary = palette.glow,
        background = Color.Transparent,
        surface = tokens.surfaceColor,
        onBackground = tokens.textPrimary,
        onSurface = tokens.textPrimary,
        error = palette.danger
    )

    CompositionLocalProvider(LocalGlassTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UnloopTypography,
            content = content
        )
    }
}
