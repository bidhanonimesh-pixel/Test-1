package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.ThemePreset

data class OmniThemeTokens(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentTertiary: Color,
    val cardSurface: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val cornerRadiusDp: Int,
    val isLight: Boolean
)

val LocalOmniTokens = staticCompositionLocalOf {
    OmniThemeTokens(
        bgTop = ObsidianTop,
        bgMid = ObsidianMid,
        bgBottom = ObsidianBottom,
        accentPrimary = NeonPink,
        accentSecondary = NeonPurple,
        accentTertiary = NeonCyan,
        cardSurface = GlassSurface,
        cardBorder = GlassBorder,
        textPrimary = TextPrimaryDark,
        textSecondary = TextSecondaryDark,
        cornerRadiusDp = 22,
        isLight = false
    )
}

private fun parseHexOrNull(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return null
    return try {
        val colorLong = if (clean.length == 6) {
            ("FF$clean").toLong(16)
        } else {
            clean.toLong(16)
        }
        Color(colorLong)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun OmniPersonaTheme(
    preset: ThemePreset = ThemePreset.AURORA_NEON,
    cornerRadiusDp: Int = 22,
    customAccentHex: String = "",
    content: @Composable () -> Unit
) {
    val overrideAccent = parseHexOrNull(customAccentHex)
    val primary = overrideAccent ?: Color(preset.accentPrimary)
    val secondary = Color(preset.accentSecondary)
    val tertiary = Color(preset.accentTertiary)

    val tokens = OmniThemeTokens(
        bgTop = Color(preset.bgTop),
        bgMid = Color(preset.bgMid),
        bgBottom = Color(preset.bgBottom),
        accentPrimary = primary,
        accentSecondary = secondary,
        accentTertiary = tertiary,
        cardSurface = if (preset.isLight) GlassSurfaceLight else GlassSurface,
        cardBorder = if (preset.isLight) GlassBorderLight else primary.copy(alpha = 0.28f),
        textPrimary = if (preset.isLight) TextPrimaryLight else TextPrimaryDark,
        textSecondary = if (preset.isLight) TextSecondaryLight else TextSecondaryDark,
        cornerRadiusDp = cornerRadiusDp.coerceIn(10, 34),
        isLight = preset.isLight
    )

    val colorScheme = if (preset.isLight) {
        lightColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            background = tokens.bgTop,
            surface = tokens.cardSurface,
            onPrimary = Color.White,
            onBackground = tokens.textPrimary,
            onSurface = tokens.textPrimary
        )
    } else {
        darkColorScheme(
            primary = primary,
            secondary = secondary,
            tertiary = tertiary,
            background = tokens.bgTop,
            surface = tokens.cardSurface,
            onPrimary = Color.White,
            onBackground = tokens.textPrimary,
            onSurface = tokens.textPrimary
        )
    }

    CompositionLocalProvider(LocalOmniTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
