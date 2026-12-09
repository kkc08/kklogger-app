package com.mossmusic.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.ui.graphics.vector.ImageVector
import com.mossmusic.app.model.MusicDestination

internal fun MusicDestination.navigationIcon(): ImageVector = when (this) {
    MusicDestination.Home -> Icons.Outlined.Home
    MusicDestination.Browse -> Icons.Outlined.Album
    MusicDestination.Playlists -> Icons.Outlined.QueueMusic
    MusicDestination.Discover -> Icons.Outlined.Explore
}
