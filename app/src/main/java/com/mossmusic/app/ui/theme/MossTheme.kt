package com.mossmusic.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object MossColors {
    val Background = Color(0xFF0A1712)
    val Surface = Color(0xFF10221A)
    val SurfaceRaised = Color(0xFF172D23)
    val SurfaceSoft = Color(0xFF1D382B)
    val Mint = Color(0xFFA7EBC1)
    val MintStrong = Color(0xFF61D092)
    val OnBackground = Color(0xFFF2F7F3)
    val OnSurface = Color(0xFFE7F0E9)
    val Muted = Color(0xFFAAC0B2)
    val MutedDark = Color(0xFF789182)
    val Outline = Color(0xFF2B4638)
    val Error = Color(0xFFFFB4AB)
}

private val MossColorScheme = darkColorScheme(
    primary = MossColors.Mint,
    onPrimary = Color(0xFF07301C),
    primaryContainer = Color(0xFF245D3E),
    onPrimaryContainer = Color(0xFFD4F7DE),
    secondary = Color(0xFFB7D5C3),
    onSecondary = Color(0xFF20372A),
    secondaryContainer = Color(0xFF294537),
    onSecondaryContainer = Color(0xFFD7EBDD),
    tertiary = Color(0xFFD6C99A),
    onTertiary = Color(0xFF373016),
    background = MossColors.Background,
    onBackground = MossColors.OnBackground,
    surface = MossColors.Surface,
    onSurface = MossColors.OnSurface,
    surfaceVariant = MossColors.SurfaceRaised,
    onSurfaceVariant = MossColors.Muted,
    outline = MossColors.Outline,
    outlineVariant = Color(0xFF20362A),
    error = MossColors.Error,
    onError = Color(0xFF601410),
)

private val MossTypography = androidx.compose.material3.Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 27.sp,
        lineHeight = 33.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

private val MossShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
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
