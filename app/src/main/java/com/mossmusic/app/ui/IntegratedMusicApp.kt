package com.mossmusic.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossmusic.app.model.BrowseFilter
import com.mossmusic.app.model.DiscoverSource
import com.mossmusic.app.model.LocalPlaylist
import com.mossmusic.app.model.MusicDestination
import com.mossmusic.app.model.Track
import com.mossmusic.app.ui.components.MiniPlayer
import com.mossmusic.app.ui.theme.MossColors
import com.mossmusic.app.ui.theme.MusicNotesTheme
import kotlinx.coroutines.launch

/** App-owned callbacks keep the design screens backed by the real repositories and player. */
data class MusicDesignActions(
    val onPlayTrack: (Track, List<Track>) -> Unit,
    val onPlayQueue: (List<Track>, Boolean) -> Unit,
    val onFavorite: (Track) -> Unit,
    val onConnectServer: (String, String, String) -> Unit,
    val onRefreshServer: () -> Unit,
    val onForgetServer: () -> Unit,
    val onSearch: (DiscoverSource, String) -> Unit,
    val onDiscoverSourceChanged: (DiscoverSource) -> Unit,
    val onDiscoverAction: (Track, DiscoverSource) -> Unit,
    val onCreatePlaylist: (String) -> Unit,
    val onAddTracks: (String, Set<String>) -> Unit,
    val onPlayPlaylist: (LocalPlaylist, Boolean) -> Unit,
    val onAddLocalAudio: () -> Unit,
    val onAiDj: (() -> Unit)?,
    val onPrevious: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Float) -> Unit,
)

@Composable
fun IntegratedMusicApp(
    tracks: List<Track>,
    localTracks: List<Track>,
    favoriteIds: Set<String>,
    playlists: List<LocalPlaylist>,
    serverConnected: Boolean,
    serverStatus: String,
    serverUrl: String,
    serverUsername: String,
    serverRefreshing: Boolean,
    discoveryResults: List<Track>,
    discoverySearching: Boolean,
    discoveryStatus: String,
    statusMessage: String,
    currentTrack: Track?,
    isPlaying: Boolean,
    queuePosition: String,
    progress: Float,
    aiDjBusy: Boolean,
    providerSettings: @Composable () -> Unit,
    actions: MusicDesignActions,
) {
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }
    var destination by rememberSaveable { mutableStateOf(MusicDestination.Home) }
    var browseFilter by rememberSaveable { mutableStateOf(BrowseFilter.Songs) }
    var browseQuery by rememberSaveable { mutableStateOf("") }
    var homeQuery by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("All genres") }
    var albumId by rememberSaveable { mutableStateOf("") }
    var artist by rememberSaveable { mutableStateOf("") }
    var playlistId by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf(DiscoverSource.Deezer) }
    var discoverQuery by rememberSaveable { mutableStateOf("") }
    var showConnection by rememberSaveable { mutableStateOf(!serverConnected) }
    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }
    var showAddTracks by rememberSaveable { mutableStateOf(false) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showCurrentTrackPicker by rememberSaveable { mutableStateOf(false) }

    fun notify(message: String) {
        scope.launch { snackbarHost.showSnackbar(message) }
    }

    val visiblePlaylist = playlists.firstOrNull { it.id == playlistId }
    LaunchedEffect(serverConnected) {
        if (serverConnected) showConnection = false
    }
    LaunchedEffect(statusMessage) {
        if (statusMessage.isNotBlank()) snackbarHost.showSnackbar(statusMessage)
    }
    val currentProgress = progress.coerceIn(0f, 1f)
    val nowQueueLabel = queuePosition.ifBlank { "1 of 1" }

    MusicNotesTheme {
        Scaffold(
            containerColor = MossColors.Background,
            snackbarHost = { SnackbarHost(hostState = snackbarHost, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) },
            bottomBar = {
                Column {
                    if (currentTrack != null) {
                        MiniPlayer(
                            track = currentTrack,
                            isPlaying = isPlaying,
                            isFavorite = currentTrack.id in favoriteIds,
                            queuePosition = nowQueueLabel,
                            progress = currentProgress,
                            onPrevious = actions.onPrevious,
                            onPlayPause = actions.onPlayPause,
                            onNext = actions.onNext,
                            onToggleFavorite = { actions.onFavorite(currentTrack) },
                            onAddToPlaylist = { showCurrentTrackPicker = true },
                            onOpen = { showPlayer = true },
                        )
                    }
                    NavigationBar(containerColor = MossColors.Background, tonalElevation = 0.dp) {
                        MusicDestination.entries.forEach { item ->
                            NavigationBarItem(
                                selected = destination == item,
                                onClick = {
                                    destination = item
                                    if (item != MusicDestination.Browse) { albumId = ""; artist = "" }
                                    if (item != MusicDestination.Playlists) playlistId = ""
                                },
                                modifier = Modifier.testTag("destination-${item.key}"),
                                icon = { androidx.compose.material3.Icon(item.navigationIcon(), contentDescription = null) },
                                label = { Text(item.label.uppercase(), maxLines = 1, softWrap = false, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, letterSpacing = 0.6.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MossColors.Mint,
                                    selectedTextColor = MossColors.Mint,
                                    indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unselectedIconColor = MossColors.Muted,
                                    unselectedTextColor = MossColors.Muted,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                Column(Modifier.fillMaxSize()) {
                    if (serverConnected) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = actions.onRefreshServer, enabled = !serverRefreshing) {
                                if (serverRefreshing) {
                                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.fillMaxSize().padding(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh music library", tint = MossColors.Muted)
                                }
                            }
                            TextButton(
                                onClick = {
                                    actions.onForgetServer()
                                    showConnection = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Log out", color = MossColors.Muted, style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        val pageModifier = Modifier.align(Alignment.TopCenter).widthIn(max = 860.dp).fillMaxSize()
                        when (destination) {
                            MusicDestination.Home -> HomeScreen(
                                modifier = pageModifier,
                                tracks = tracks,
                                favoriteIds = favoriteIds,
                                playlists = playlists,
                                query = homeQuery,
                                onQueryChange = { homeQuery = it },
                                onSearchAll = { browseQuery = homeQuery; destination = MusicDestination.Browse },
                                onConnect = { showConnection = true },
                                onPlayAll = { actions.onPlayQueue(homeQueryTracks(tracks, homeQuery), false) },
                                onShuffle = { actions.onPlayQueue(homeQueryTracks(tracks, homeQuery), true) },
                                onPlayTrack = { track -> actions.onPlayTrack(track, homeQueryTracks(tracks, homeQuery)) },
                                onPlayAlbum = actions.onPlayTrack,
                                onPlayPlaylist = { actions.onPlayPlaylist(it, false) },
                                onFavorite = actions.onFavorite,
                                serverConnected = serverConnected,
                                serverStatus = serverStatus,
                            )
                            MusicDestination.Browse -> BrowseScreen(
                                modifier = pageModifier,
                                tracks = tracks,
                                favoriteIds = favoriteIds,
                                filter = browseFilter,
                                onFilterChange = { browseFilter = it; genre = "All genres"; albumId = ""; artist = "" },
                                query = browseQuery,
                                onQueryChange = { browseQuery = it },
                                selectedGenre = genre,
                                onGenreChange = { genre = it },
                                selectedAlbumId = albumId,
                                selectedArtist = artist,
                                onOpenAlbum = { albumId = it; artist = "" },
                                onOpenArtist = { artist = it; albumId = "" },
                                onBackFromDetail = { albumId = ""; artist = "" },
                                onPlayAll = {
                                    val list = browseTracksForUi(tracks, favoriteIds, browseFilter, browseQuery, genre, albumId, artist)
                                    actions.onPlayQueue(list, false)
                                },
                                onShuffle = {
                                    val list = browseTracksForUi(tracks, favoriteIds, browseFilter, browseQuery, genre, albumId, artist)
                                    actions.onPlayQueue(list, true)
                                },
                                onPlayTrack = actions.onPlayTrack,
                                onFavorite = actions.onFavorite,
                            )
                            MusicDestination.Playlists -> PlaylistsScreen(
                                modifier = pageModifier,
                                tracks = tracks,
                                playlists = playlists,
                                selectedPlaylistId = playlistId,
                                onSelectPlaylist = { playlistId = it },
                                onBack = { playlistId = "" },
                                onCreatePlaylist = { showCreatePlaylist = true },
                                onAddTracks = { if (visiblePlaylist != null) showAddTracks = true else notify("Open a playlist before adding tracks.") },
                                onPlayPlaylist = { actions.onPlayPlaylist(it, false) },
                                onPlayTrack = actions.onPlayTrack,
                                onFavorite = actions.onFavorite,
                                favoriteIds = favoriteIds,
                                onAddLocalAudio = actions.onAddLocalAudio,
                                onAiDj = actions.onAiDj,
                                aiDjBusy = aiDjBusy,
                            )
                            MusicDestination.Discover -> DiscoverScreen(
                                modifier = pageModifier,
                                tracks = tracks,
                                favoriteIds = favoriteIds,
                                source = source,
                                onSourceChange = { source = it; actions.onDiscoverSourceChanged(it) },
                                query = discoverQuery,
                                onQueryChange = { discoverQuery = it },
                                onSearch = { actions.onSearch(source, discoverQuery) },
                                onPlayTrack = actions.onPlayTrack,
                                onFavorite = actions.onFavorite,
                                onResultAction = { actions.onDiscoverAction(it, source) },
                                sourceResults = discoveryResults,
                                isSearching = discoverySearching,
                                resultSubtitle = discoveryStatus,
                                providerSettings = providerSettings,
                            )
                        }
                    }
                }
            }
        }

        if (showConnection) ConnectionDialog(
            onDismiss = { if (!serverRefreshing) showConnection = false },
            onSubmit = { url, user, pass -> actions.onConnectServer(url, user, pass) },
            passwordOptional = false,
            initialServerUrl = serverUrl,
            initialUsername = serverUsername,
            serverUrlEditable = false,
            submitting = serverRefreshing,
            statusMessage = if (serverConnected) "" else serverStatus.takeUnless { it == "Not connected" }.orEmpty(),
        )
        if (showCreatePlaylist) CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onCreate = { name -> actions.onCreatePlaylist(name); playlistId = playlistIdForName(name); showCreatePlaylist = false },
        )
        if (showAddTracks && visiblePlaylist != null) AddTracksDialog(
            tracks = localTracks,
            alreadyAdded = visiblePlaylist.trackIds.toSet(),
            onDismiss = { showAddTracks = false },
            onAdd = { ids -> actions.onAddTracks(visiblePlaylist.id, ids); showAddTracks = false },
        )
        if (showPlayer && currentTrack != null) NowPlayingDialog(
            track = currentTrack,
            isFavorite = currentTrack.id in favoriteIds,
            isPlaying = isPlaying,
            queuePosition = nowQueueLabel,
            progress = currentProgress,
            onProgressChange = actions.onSeek,
            onDismiss = { showPlayer = false },
            onPrevious = actions.onPrevious,
            onPlayPause = actions.onPlayPause,
            onNext = actions.onNext,
            onToggleFavorite = { actions.onFavorite(currentTrack) },
            onAddToPlaylist = { showCurrentTrackPicker = true },
        )
        if (showCurrentTrackPicker && currentTrack != null) AddCurrentTrackToPlaylistDialog(
            track = currentTrack,
            playlists = playlists,
            onDismiss = { showCurrentTrackPicker = false },
            onSelectPlaylist = { selected -> actions.onAddTracks(selected.id, setOf(currentTrack.id)); showCurrentTrackPicker = false },
        )
    }
}

private fun homeQueryTracks(tracks: List<Track>, query: String): List<Track> =
    if (query.isBlank()) tracks else tracks.filter { it.matchesIntegratedQuery(query) }

private fun browseTracksForUi(
    tracks: List<Track>, favorites: Set<String>, filter: BrowseFilter, query: String, genre: String, albumId: String, artist: String,
): List<Track> {
    var result = tracks
    if (albumId.isNotBlank()) result = result.filter { it.albumId == albumId }
    else if (artist.isNotBlank()) result = result.filter { it.artist == artist }
    if (filter == BrowseFilter.Liked) result = result.filter { it.id in favorites }
    if (filter == BrowseFilter.Recent) result = result.sortedBy(Track::addedDaysAgo)
    if (genre != "All genres") result = result.filter { it.genre == genre }
    if (query.isNotBlank()) result = result.filter { it.matchesIntegratedQuery(query) }
    return result
}

private fun Track.matchesIntegratedQuery(query: String): Boolean {
    val term = query.trim().lowercase()
    return title.lowercase().contains(term) || artist.lowercase().contains(term) || album.lowercase().contains(term)
}

private fun playlistIdForName(name: String): String = "playlist:${name.trim().lowercase()}"
