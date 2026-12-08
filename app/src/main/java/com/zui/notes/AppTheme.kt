package com.zui.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal object AppPalette {
    val Background = Color(0xFF07120B)
    val Surface = Color(0xFF0D1B12)
    val SurfaceElevated = Color(0xFF14261A)
    val SurfaceVariant = Color(0xFF1D3525)
    val Border = Color(0xFF34543C)
    val TextPrimary = Color(0xFFEAF5EC)
    val TextMuted = Color(0xFFB0C6B4)
    val Accent = Color(0xFF9BE7AE)
    val AccentContainer = Color(0xFF245333)
    val OnAccent = Color(0xFF092011)
    val Danger = Color(0xFFFFB4AB)
    val DangerContainer = Color(0xFF5A2420)
    val Warning = Color(0xFFFFD08A)
    val WarningContainer = Color(0xFF3B2D18)
}

private val NotepadDarkScheme = darkColorScheme(
    primary = AppPalette.Accent,
    onPrimary = AppPalette.OnAccent,
    primaryContainer = AppPalette.AccentContainer,
    onPrimaryContainer = AppPalette.TextPrimary,
    secondary = Color(0xFFC7E9CE),
    onSecondary = Color(0xFF18311F),
    secondaryContainer = Color(0xFF254632),
    onSecondaryContainer = AppPalette.TextPrimary,
    tertiary = Color(0xFFC2DCA8),
    onTertiary = Color(0xFF26351C),
    tertiaryContainer = Color(0xFF3A4D2F),
    onTertiaryContainer = AppPalette.TextPrimary,
    background = AppPalette.Background,
    onBackground = AppPalette.TextPrimary,
    surface = AppPalette.Surface,
    onSurface = AppPalette.TextPrimary,
    surfaceVariant = AppPalette.SurfaceVariant,
    onSurfaceVariant = AppPalette.TextMuted,
    outline = AppPalette.Border,
    error = AppPalette.Danger,
    onError = Color(0xFF690005),
    errorContainer = AppPalette.DangerContainer,
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
internal fun NotepadTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NotepadDarkScheme, content = content)
}
