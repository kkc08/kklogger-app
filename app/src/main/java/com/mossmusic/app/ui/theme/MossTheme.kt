package com.mossmusic.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colors and type inspired by the Music Notes editorial reference UI. */
object MossColors {
    val Background = Color(0xFF0E1512)
    val BackgroundDeep = Color(0xFF080D0B)
    val Surface = Color(0xFF16211C)
    val SurfaceRaised = Color(0xFF1E2C25)
    val SurfaceSoft = Color(0xFF26372E)
    val Mint = Color(0xFFC9A862)
    val MintStrong = Color(0xFFA88948)
    val OnBackground = Color(0xFFEBE6D5)
    val OnSurface = Color(0xFFEBE6D5)
    val Muted = Color(0xFFC5C0A8)
    val MutedDark = Color(0xFF8A927F)
    val Outline = Color(0xFF2B3D33)
    val Error = Color(0xFFB8764A)
}

private val MossColorScheme = darkColorScheme(
    primary = MossColors.Mint,
    onPrimary = MossColors.Background,
    primaryContainer = Color(0xFF3B3424),
    onPrimaryContainer = MossColors.OnBackground,
    secondary = MossColors.Muted,
    onSecondary = MossColors.Background,
    secondaryContainer = MossColors.SurfaceSoft,
    onSecondaryContainer = MossColors.OnBackground,
    tertiary = Color(0xFF6B8B5C),
    onTertiary = MossColors.Background,
    background = MossColors.Background,
    onBackground = MossColors.OnBackground,
    surface = MossColors.Surface,
    onSurface = MossColors.OnSurface,
    surfaceVariant = MossColors.SurfaceRaised,
    onSurfaceVariant = MossColors.Muted,
    outline = MossColors.Outline,
    outlineVariant = Color(0xFF1E2B24),
    error = MossColors.Error,
    onError = MossColors.Background,
)

private val MossTypography = androidx.compose.material3.Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 38.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-1.05).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 28.sp,
        lineHeight = 31.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-0.25).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.05).sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.5.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.5.sp,
    ),
)

private val MossShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(3.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(4.dp),
)

@Composable
fun MusicNotesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MossColorScheme,
        typography = MossTypography,
        shapes = MossShapes,
        content = content,
    )
}
