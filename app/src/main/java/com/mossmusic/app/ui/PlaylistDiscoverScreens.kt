package com.mossmusic.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossmusic.app.model.DiscoverSource
import com.mossmusic.app.model.LocalPlaylist
import com.mossmusic.app.model.Track
import com.mossmusic.app.model.durationLabel
import com.mossmusic.app.ui.components.ActionButtons
import com.mossmusic.app.ui.components.ArtworkTile
import com.mossmusic.app.ui.components.EmptyState
import com.mossmusic.app.ui.components.InfoPill
import com.mossmusic.app.ui.components.SearchField
import com.mossmusic.app.ui.components.SectionHeading
import com.mossmusic.app.ui.components.SourceChipRow
import com.mossmusic.app.ui.components.TrackRow
import com.mossmusic.app.ui.theme.MossColors

@Composable
fun PlaylistsScreen(
    modifier: Modifier,
    tracks: List<Track>,
    playlists: List<LocalPlaylist>,
    selectedPlaylistId: String,
    onSelectPlaylist: (String) -> Unit,
    onBack: () -> Unit,
    onCreatePlaylist: () -> Unit,
    onAddTracks: () -> Unit,
    onPlayPlaylist: (LocalPlaylist) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    favoriteIds: Set<String>,
    onAddLocalAudio: () -> Unit = {},
    onAiDj: (() -> Unit)? = null,
    aiDjBusy: Boolean = false,
) {
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
    if (selectedPlaylist == null) {
        LazyColumn(
            modifier = modifier.testTag("playlist-list"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            item(key = "playlist-intro") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SectionHeading(
                        title = "Made by you",
                        subtitle = "On-device playlists · private to this device",
                    )
                }
            }
            item(key = "playlist-create") {
                Button(
                    onClick = onCreatePlaylist,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(17.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create a playlist")
                }
            }
            item(key = "playlist-local-actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAddLocalAudio, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text("Add local audio", maxLines = 1)
                    }
                    if (onAiDj != null) OutlinedButton(onClick = onAiDj, enabled = !aiDjBusy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Explore, contentDescription = null)
                        Spacer(Modifier.width(5.dp))
                        Text(if (aiDjBusy) "Curating…" else "AI DJ", maxLines = 1)
                    }
                }
            }
            item(key = "playlist-local-note") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(19.dp),
                    color = MossColors.Surface,
                ) {
                    Row(
                        modifier = Modifier.padding(15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ArtworkTile(seed = 20, icon = Icons.Outlined.MusicNote, modifier = Modifier.size(50.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Your local collection", color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium)
                            Text("Add tracks from this device to a playlist.", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item(key = "playlist-list-heading") {
                SectionHeading("Playlists", "${playlists.size} on this device")
            }
            if (playlists.isEmpty()) {
                item(key = "playlist-empty") {
                    EmptyState(
                        title = "Start your first playlist",
                        body = "Bring a few favorite tracks together for a moment, a mood, or a long drive.",
                        actionLabel = "Create playlist",
                        onAction = onCreatePlaylist,
                        icon = Icons.Outlined.QueueMusic,
                    )
                }
            } else {
                items(playlists, key = LocalPlaylist::id) { playlist ->
                    PlaylistCard(
                        playlist = playlist,
                        trackCount = playlist.trackIds.size,
                        selected = false,
                        onClick = { onSelectPlaylist(playlist.id) },
                        onPlay = { onPlayPlaylist(playlist) },
                    )
                }
            }
            item(key = "playlist-requirements-note") {
                Text(
                    "Playlists are stored on this device. Add local audio to build your listening sets.",
                    color = MossColors.MutedDark,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    } else {
        val playlistTracks = selectedPlaylist.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
        Column(modifier = modifier.fillMaxSize()) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
            ) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = null, tint = MossColors.Mint)
                Spacer(Modifier.width(6.dp))
                Text("All playlists", color = MossColors.Mint)
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("playlist-detail-list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "playlist-detail-header") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ArtworkTile(
                            seed = selectedPlaylist.artworkSeed,
                            icon = Icons.Outlined.QueueMusic,
                            description = "Artwork for ${selectedPlaylist.name}",
                            modifier = Modifier.size(82.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(selectedPlaylist.name, color = MossColors.OnBackground, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(selectedPlaylist.description, color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("On this device · ${playlistTracks.size} tracks", color = MossColors.MutedDark, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                item(key = "playlist-detail-actions") {
                    ActionButtons(
                        onPlayAll = { onPlayPlaylist(selectedPlaylist) },
                        onShuffle = { onPlayPlaylist(selectedPlaylist.copy(trackIds = selectedPlaylist.trackIds.shuffled())) },
                        playLabel = "Play playlist",
                    )
                }
                item(key = "playlist-add-tracks") {
                    OutlinedButton(
                        onClick = onAddTracks,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 13.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(7.dp))
                        Text("Add local tracks")
                    }
                }
                if (playlistTracks.isEmpty()) {
                    item(key = "playlist-detail-empty") {
                        EmptyState(
                            title = "Ready for a first track",
                            body = "Add music from your local collection to start shaping this playlist.",
                            actionLabel = "Add tracks",
                            onAction = onAddTracks,
                            icon = Icons.Outlined.QueueMusic,
                        )
                    }
                } else {
                    item(key = "playlist-track-heading") { SectionHeading("Tracks", "${playlistTracks.size} songs") }
                    items(playlistTracks, key = { "playlist-${selectedPlaylist.id}-${it.id}" }) { track ->
                        TrackRow(
                            track = track,
                            isFavorite = track.id in favoriteIds,
                            onFavorite = { onFavorite(track) },
                            onPlay = { onPlayTrack(track, playlistTracks) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: LocalPlaylist,
    trackCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(21.dp),
        border = BorderStroke(1.dp, if (selected) MossColors.MintStrong else MossColors.Outline.copy(alpha = 0.7f)),
        colors = CardDefaults.cardColors(containerColor = if (selected) MossColors.SurfaceSoft else MossColors.Surface),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtworkTile(
                seed = playlist.artworkSeed,
                icon = Icons.Outlined.QueueMusic,
                description = "Artwork for ${playlist.name}",
                modifier = Modifier.size(70.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(playlist.name, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(playlist.description, color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$trackCount tracks", color = MossColors.MutedDark, style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = "Play ${playlist.name}", tint = MossColors.Mint)
            }
        }
    }
}

@Composable
fun DiscoverScreen(
    modifier: Modifier,
    tracks: List<Track>,
    favoriteIds: Set<String>,
    source: DiscoverSource,
    onSourceChange: (DiscoverSource) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onResultAction: (Track) -> Unit,
    sourceResults: List<Track>? = null,
    isSearching: Boolean = false,
    resultSubtitle: String? = null,
    providerSettings: (@Composable () -> Unit)? = null,
) {
    val availableResults = sourceResults ?: tracks
    val results = if (query.isBlank() || sourceResults != null) availableResults else availableResults.filter { track ->
        val needle = query.trim().lowercase()
        track.title.lowercase().contains(needle) || track.artist.lowercase().contains(needle) || track.album.lowercase().contains(needle)
    }
    LazyColumn(
        modifier = modifier.testTag("discover-results-list"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "discover-intro") {
            SectionHeading(
                title = "Find your next favorite",
                subtitle = "Choose a source, then search or explore.",
            )
        }
        item(key = "discover-sources") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("SOURCES", color = MossColors.Muted, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp)
                SourceChipRow(selected = source, onSelect = onSourceChange)
            }
        }
        item(key = "discover-search") {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search ${source.label}",
                tag = "discover-search-field",
                onSearch = onSearch,
            )
        }
        item(key = "discover-search-action") {
            Button(
                onClick = onSearch,
                enabled = !isSearching,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
            ) {
                Icon(Icons.Outlined.Explore, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(when { isSearching -> "Searching…"; source == DiscoverSource.DiscoveryMix -> "Build a discovery mix"; else -> "Search ${source.label}" })
            }
        }
        item(key = "discover-source-info") {
            SourceInfoCard(source)
        }
        if (providerSettings != null) item(key = "discover-provider-settings") { providerSettings() }
        item(key = "discover-result-heading") {
            SectionHeading(
                title = if (query.isBlank()) "A few to get you started" else "Results",
                subtitle = resultSubtitle ?: "${results.size} tracks returned by ${source.label}",
            )
        }
        if (results.isEmpty()) {
            item(key = "discover-empty") {
                EmptyState(
                    title = "No results found",
                    body = "Try a different search, or choose another source.",
                    icon = Icons.Outlined.Search,
                )
            }
        } else {
            items(results, key = { "discover-${source.name}-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    isFavorite = track.id in favoriteIds,
                    onFavorite = { onFavorite(track) },
                    onPlay = {
                        when (source) {
                            DiscoverSource.Deezer, DiscoverSource.Kikusan -> onPlayTrack(track, results)
                            else -> onResultAction(track)
                        }
                    },
                    sourceLabel = source.label,
                    trailingActionLabel = when (source) {
                        DiscoverSource.Deezer -> "Save preview"
                        DiscoverSource.OpenLicense -> "Attribution"
                        DiscoverSource.YouTubeMusic -> "Open"
                        DiscoverSource.Kikusan -> "Save to server"
                        DiscoverSource.DiscoveryMix -> "Download"
                    },
                    trailingActionIcon = when (source) {
                        DiscoverSource.Deezer -> Icons.Outlined.Download
                        DiscoverSource.OpenLicense -> Icons.Outlined.Download
                        DiscoverSource.YouTubeMusic -> Icons.Outlined.OpenInNew
                        DiscoverSource.Kikusan -> Icons.Outlined.Download
                        DiscoverSource.DiscoveryMix -> Icons.Outlined.Download
                    },
                    onTrailingAction = { onResultAction(track) },
                )
            }
        }
        item(key = "discover-footer") {
            Text(
                "Source availability, playback rights, licensing, and download behavior depend on the selected provider.",
                color = MossColors.MutedDark,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun SourceInfoCard(source: DiscoverSource) {
    val detail = when (source) {
        DiscoverSource.Deezer -> "Preview playback is limited to 30 seconds when a source connection is available."
        DiscoverSource.OpenLicense -> "Full tracks should include clear creator and license attribution before download."
        DiscoverSource.YouTubeMusic -> "Search results should open in YouTube Music or your browser; playback is not simulated here."
        DiscoverSource.Kikusan -> "Tap a result to stream. Save to server downloads it to the Kikusan host, not the Navidrome library."
        DiscoverSource.DiscoveryMix -> "Build a fresh queue from your search. Open-license limitations remain visible per track."
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = MossColors.Surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Surface(shape = RoundedCornerShape(13.dp), color = MossColors.SurfaceSoft, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when (source) {
                            DiscoverSource.Deezer -> Icons.Outlined.Headphones
                            DiscoverSource.OpenLicense -> Icons.Outlined.Album
                            DiscoverSource.YouTubeMusic -> Icons.Outlined.OpenInNew
                            DiscoverSource.Kikusan -> Icons.Outlined.QueueMusic
                            DiscoverSource.DiscoveryMix -> Icons.Outlined.Shuffle
                        },
                        contentDescription = null,
                        tint = MossColors.Mint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(source.helper, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium)
                Text(detail, color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
