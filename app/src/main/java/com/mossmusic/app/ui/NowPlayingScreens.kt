package com.mossmusic.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mossmusic.app.model.LocalPlaylist
import com.mossmusic.app.model.Track
import com.mossmusic.app.model.durationLabel
import com.mossmusic.app.ui.components.ArtworkTile
import com.mossmusic.app.ui.theme.MossColors

@Composable
fun NowPlayingDialog(
    track: Track,
    isFavorite: Boolean,
    isPlaying: Boolean,
    queuePosition: String,
    progress: Float,
    onProgressChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val currentProgress = progress.coerceIn(0f, 1f)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MossColors.Background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Close player", tint = MossColors.OnSurface)
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("NOW PLAYING", color = MossColors.Muted, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.2.sp)
                        Text("$queuePosition in queue", color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.size(48.dp))
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp)
                        .testTag("now-playing-content"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val artworkSize = minOf(maxWidth, 360.dp)
                        ArtworkTile(
                            seed = track.artworkSeed,
                            icon = Icons.Outlined.MusicNote,
                            description = "Artwork for ${track.album}",
                            modifier = Modifier.size(artworkSize),
                            shape = RoundedCornerShape(26.dp),
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            track.title,
                            modifier = Modifier.fillMaxWidth(),
                            color = MossColors.OnSurface,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track.artist,
                            modifier = Modifier.fillMaxWidth(),
                            color = MossColors.Muted,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "${track.album} · ${track.durationLabel()}",
                            modifier = Modifier.fillMaxWidth(),
                            color = MossColors.MutedDark,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "Genre · ${track.genre}",
                            modifier = Modifier.fillMaxWidth(),
                            color = MossColors.MutedDark,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Slider(
                            value = currentProgress,
                            onValueChange = onProgressChange,
                            modifier = Modifier.fillMaxWidth(),
                            colors = SliderDefaults.colors(
                                thumbColor = MossColors.Mint,
                                activeTrackColor = MossColors.MintStrong,
                                inactiveTrackColor = MossColors.Outline,
                            ),
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(elapsedLabel(track.durationSeconds, currentProgress), color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall)
                            Text(track.durationLabel(), color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onPrevious, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous track", tint = MossColors.OnSurface, modifier = Modifier.size(30.dp))
                        }
                        IconButton(onClick = onPlayPause, modifier = Modifier.size(68.dp)) {
                            Icon(
                                if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlaying) "Pause playback" else "Resume playback",
                                tint = MossColors.Mint,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = "Next track", tint = MossColors.OnSurface, modifier = Modifier.size(30.dp))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = if (isFavorite) MossColors.Mint else MossColors.OnSurface),
                        ) {
                            Icon(
                                if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isFavorite) "Liked" else "Add to favorites", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onAddToPlaylist,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        ) {
                            Icon(Icons.Outlined.PlaylistAdd, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add to playlist", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(17.dp),
                        colors = CardDefaults.cardColors(containerColor = MossColors.Surface),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("In your queue", color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium)
                            Text("Track $queuePosition · playback queue", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
fun AddCurrentTrackToPlaylistDialog(
    track: Track,
    playlists: List<LocalPlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (LocalPlaylist) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        containerColor = MossColors.Surface,
        title = { Text("Add to a playlist", color = MossColors.OnSurface, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Add ${track.title} by ${track.artist} to one of your playlists.",
                    color = MossColors.Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (playlists.isEmpty()) {
                    Text("Create a playlist first to save this track.", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag("current-track-playlist-list"),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(playlists, key = LocalPlaylist::id) { playlist ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onSelectPlaylist(playlist) },
                                shape = RoundedCornerShape(14.dp),
                                color = MossColors.SurfaceRaised,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(playlist.name, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${playlist.trackIds.size} tracks", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Icon(Icons.Outlined.PlaylistAdd, contentDescription = null, tint = MossColors.Mint)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = MossColors.Muted) } },
    )
}

private fun elapsedLabel(durationSeconds: Int, progress: Float): String {
    val elapsedSeconds = (durationSeconds * progress).toInt().coerceIn(0, durationSeconds)
    return "%d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60)
}
