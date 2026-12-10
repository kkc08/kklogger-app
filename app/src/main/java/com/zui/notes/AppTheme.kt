package com.zui.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

/** Nocturne Editorial palette. MusicPlayerTab intentionally owns a separate Moss theme. */
internal object AppPalette {
    val Background = Color(0xFF0A0A0A)
    val Surface = Color(0xFF121212)
    val SurfaceElevated = Color(0xFF1A1A1A)
    val SurfaceVariant = Color(0xFF222222)
    val Border = Color(0xFF2A2A2A)
    val BorderSoft = Color(0xFF1C1C1C)
    val TextPrimary = Color(0xFFEBE6D5)
    val TextMuted = Color(0xFFC5C0A8)
    val TextFaint = Color(0xFF5A6552)
    val TextSubtle = Color(0xFF8A927F)
    val Accent = Color(0xFFC9A862)
    val AccentDeep = Color(0xFFA88948)
    val AccentContainer = Color(0xFF342D20)
    val OnAccent = Color(0xFF0A0A0A)
    val Danger = Color(0xFFDB887F)
    val DangerContainer = Color(0xFF3A201E)
    val Warning = Color(0xFFE3C27E)
    val WarningContainer = Color(0xFF352D1D)
}

private val NotepadColorScheme = darkColorScheme(
    primary = AppPalette.Accent,
    onPrimary = AppPalette.OnAccent,
    primaryContainer = AppPalette.AccentContainer,
    onPrimaryContainer = AppPalette.TextPrimary,
    secondary = AppPalette.TextMuted,
    onSecondary = AppPalette.OnAccent,
    secondaryContainer = AppPalette.SurfaceVariant,
    onSecondaryContainer = AppPalette.TextPrimary,
    tertiary = AppPalette.AccentDeep,
    onTertiary = AppPalette.OnAccent,
    tertiaryContainer = AppPalette.AccentContainer,
    onTertiaryContainer = AppPalette.TextPrimary,
    background = AppPalette.Background,
    onBackground = AppPalette.TextPrimary,
    surface = AppPalette.Surface,
    onSurface = AppPalette.TextPrimary,
    surfaceVariant = AppPalette.SurfaceVariant,
    onSurfaceVariant = AppPalette.TextMuted,
    outline = AppPalette.Border,
    outlineVariant = AppPalette.BorderSoft,
    error = AppPalette.Danger,
    onError = AppPalette.OnAccent,
    errorContainer = AppPalette.DangerContainer,
    onErrorContainer = AppPalette.TextPrimary,
)

private val EditorialTypography = Typography().let { base ->
    base.copy(
        displayLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp),
        displayMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp),
        displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.7).sp),
        headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.7).sp),
        headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = (-0.5).sp),
        headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 23.sp, lineHeight = 29.sp, letterSpacing = (-0.35).sp),
        titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.25).sp),
        titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
        titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 26.sp, letterSpacing = 0.sp),
        bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
        bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        labelLarge = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 15.sp, letterSpacing = 1.6.sp),
        labelMedium = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 9.sp, lineHeight = 14.sp, letterSpacing = 1.7.sp),
        labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Normal, fontSize = 9.sp, lineHeight = 14.sp, letterSpacing = 1.8.sp),
    )
}

private val EditorialShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(2.dp),
)

@Composable
internal fun NotepadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NotepadColorScheme,
        typography = EditorialTypography,
        shapes = EditorialShapes,
        content = content,
    )
}
