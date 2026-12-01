package com.zui.notes

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal object AppPalette {
    val Background = Color(0xFF0A0D0B)
    val Surface = Color(0xFF131916)
    val SurfaceElevated = Color(0xFF1B241F)
    val SurfaceVariant = Color(0xFF26312B)
    val Border = Color(0xFF334239)
    val TextPrimary = Color(0xFFE6EEE8)
    val TextMuted = Color(0xFFAAB7AE)
    val Accent = Color(0xFF8DD6A8)
    val AccentContainer = Color(0xFF1D3A2A)
    val OnAccent = Color(0xFF092113)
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
    secondary = Color(0xFFB7CCBD),
    onSecondary = Color(0xFF20352A),
    secondaryContainer = Color(0xFF2A4033),
    onSecondaryContainer = AppPalette.TextPrimary,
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
