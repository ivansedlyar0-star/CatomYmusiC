package com.catom.ymusic.ui.theme

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.data.api.AccentPreset
import com.catom.ymusic.data.api.DesignStyle
import com.catom.ymusic.data.api.ThemeMode
import com.catom.ymusic.data.prefs.AppSettings

// Shared single easing curve (from unslop tokens.md)
val CatomEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Immutable
data class CatomPalette(
    val designStyle: DesignStyle,
    val isDark: Boolean,
    val background: Color,
    val deepestSurface: Color,
    val card: Color,
    val raised: Color,
    val hairline: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val positive: Color,
    val negative: Color,
    val islandSurface: Color,
    val panelRadius: Dp,
    val cardRadius: Dp,
    val controlRadius: Dp,
    val artworkRadius: Dp
) {
    val isLiquidGlass: Boolean get() = designStyle == DesignStyle.LIQUID_GLASS
}

val LocalCatomPalette = staticCompositionLocalOf {
    CatomPalette(
        designStyle = DesignStyle.LIQUID_GLASS,
        isDark = true,
        background = Color(0xFF141415),
        deepestSurface = Color(0xFF0F0F10),
        card = Color(0x8C232326),
        raised = Color(0x99303034),
        hairline = Color(0x1EFFFFFF),
        specularTop = Color(0x47FFFFFF),
        specularBottom = Color(0x14FFFFFF),
        textPrimary = Color(0xFFEDEDED),
        textSecondary = Color(0xFFB5B5BC),
        textMuted = Color(0xFF8A8A92),
        accent = Color(0xFFE05A2B),
        onAccent = Color(0xFFFFFFFF),
        positive = Color(0xFF4CC38A),
        negative = Color(0xFFE5484D),
        islandSurface = Color(0xE60B0B0D),
        panelRadius = 32.dp,
        cardRadius = 26.dp,
        controlRadius = 18.dp,
        artworkRadius = 22.dp
    )
}

private val CatomTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun CatomTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicScheme = if (settings.dynamicColor && supportsDynamic) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val accentColor = when {
        dynamicScheme != null -> dynamicScheme.primary
        settings.accentPreset == AccentPreset.GRAPHITE -> if (isDark) Color(0xFFEDEDED) else Color(0xFF171717)
        else -> Color(settings.accentPreset.colorHex)
    }
    val onAccentColor = if (accentColor.luminance() > 0.52f) Color(0xFF141415) else Color(0xFFFFFFFF)

    // Build exact palette for either Liquid Glass or Unslop (heydamir/unslop graphite tokens)
    val palette = if (settings.designStyle == DesignStyle.UNSLOP) {
        if (isDark) {
            CatomPalette(
                designStyle = DesignStyle.UNSLOP,
                isDark = true,
                background = Color(0xFF141415),
                deepestSurface = Color(0xFF0F0F10),
                card = Color(0xFF19191B),
                raised = Color(0xFF232325),
                hairline = Color(0x14EDEDED), // primary text @ 8%
                specularTop = Color(0x1FEDEDED),
                specularBottom = Color(0x0DEDEDED),
                textPrimary = Color(0xFFEDEDED),
                textSecondary = Color(0xFFA1A1A6),
                textMuted = Color(0xFF85858B),
                accent = accentColor,
                onAccent = onAccentColor,
                positive = Color(0xFF4CC38A),
                negative = Color(0xFFE5484D),
                islandSurface = Color(0xFF0F0F10),
                panelRadius = 16.dp,
                cardRadius = 12.dp,
                controlRadius = 8.dp,
                artworkRadius = 8.dp
            )
        } else {
            CatomPalette(
                designStyle = DesignStyle.UNSLOP,
                isDark = false,
                background = Color(0xFFFAFAFA),
                deepestSurface = Color(0xFFF4F4F5),
                card = Color(0xFFFFFFFF),
                raised = Color(0xFFF4F4F5),
                hairline = Color(0x14171717), // primary text @ 8%
                specularTop = Color(0x14171717),
                specularBottom = Color(0x0A171717),
                textPrimary = Color(0xFF171717),
                textSecondary = Color(0xFF525252),
                textMuted = Color(0xFF737373),
                accent = accentColor,
                onAccent = onAccentColor,
                positive = Color(0xFF16A34A),
                negative = Color(0xFFDC2626),
                islandSurface = Color(0xFF111113),
                panelRadius = 16.dp,
                cardRadius = 12.dp,
                controlRadius = 8.dp,
                artworkRadius = 8.dp
            )
        }
    } else {
        // Liquid Glass — elevated refined frosted aesthetic inspired by the mockup
        if (isDark) {
            CatomPalette(
                designStyle = DesignStyle.LIQUID_GLASS,
                isDark = true,
                background = Color(0xFF111214),
                deepestSurface = Color(0xFF090A0C),
                card = Color(0x522A2B30),
                raised = Color(0x663A3B42),
                hairline = Color(0x26FFFFFF),
                specularTop = Color(0x59FFFFFF),
                specularBottom = Color(0x14FFFFFF),
                textPrimary = Color(0xFFF3F4F6),
                textSecondary = Color(0xFFC0C2C9),
                textMuted = Color(0xFF9396A0),
                accent = accentColor,
                onAccent = onAccentColor,
                positive = Color(0xFF4CC38A),
                negative = Color(0xFFEF6461),
                islandSurface = Color(0xEB070709),
                panelRadius = 32.dp,
                cardRadius = 26.dp,
                controlRadius = 20.dp,
                artworkRadius = 22.dp
            )
        } else {
            CatomPalette(
                designStyle = DesignStyle.LIQUID_GLASS,
                isDark = false,
                background = Color(0xFFEBECEF),
                deepestSurface = Color(0xFFDFE1E6),
                card = Color(0xA6FFFFFF),
                raised = Color(0xD9FFFFFF),
                hairline = Color(0x24171717),
                specularTop = Color(0xE6FFFFFF),
                specularBottom = Color(0x40FFFFFF),
                textPrimary = Color(0xFF141517),
                textSecondary = Color(0xFF4B4E56),
                textMuted = Color(0xFF6B6F78),
                accent = accentColor,
                onAccent = onAccentColor,
                positive = Color(0xFF16A34A),
                negative = Color(0xFFDC2626),
                islandSurface = Color(0xF00B0B0D),
                panelRadius = 32.dp,
                cardRadius = 26.dp,
                controlRadius = 20.dp,
                artworkRadius = 22.dp
            )
        }
    }

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.raised,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.card,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.raised,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.hairline
        )
    }

    CompositionLocalProvider(LocalCatomPalette provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = CatomTypography,
            content = content
        )
    }
}
