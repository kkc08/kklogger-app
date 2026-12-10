package com.mossmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mossmusic.app.model.AlbumSummary
import com.mossmusic.app.model.ArtistSummary
import com.mossmusic.app.model.BrowseFilter
import com.mossmusic.app.model.LocalPlaylist
import com.mossmusic.app.model.Track
import com.mossmusic.app.model.toAlbums
import com.mossmusic.app.model.toArtists
import com.mossmusic.app.ui.components.ActionButtons
import com.mossmusic.app.ui.components.ArtworkTile
import com.mossmusic.app.ui.components.TrackArtwork
import com.mossmusic.app.ui.components.EmptyState
import com.mossmusic.app.ui.components.FilterChipRow
import com.mossmusic.app.ui.components.SearchField
import com.mossmusic.app.ui.components.SectionHeading
import com.mossmusic.app.ui.components.TrackRow
import com.mossmusic.app.ui.theme.MossColors

@Composable
fun HomeScreen(
    modifier: Modifier,
    tracks: List<Track>,
    favoriteIds: Set<String>,
    playlists: List<LocalPlaylist>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchAll: () -> Unit,
    onConnect: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayAlbum: (Track, List<Track>) -> Unit,
    onPlayPlaylist: (LocalPlaylist) -> Unit,
    onFavorite: (Track) -> Unit,
    serverConnected: Boolean = false,
    serverStatus: String = "Not connected",
) {
    val visibleTracks = if (query.isBlank()) tracks else tracks.filter { it.matchesLibraryQuery(query) }
    LazyColumn(
        modifier = modifier.testTag("home-screen"),
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        item(key = "home-hero") { HomeHero(trackCount = tracks.size, albumCount = tracks.toAlbums().size) }
        if (playlists.isNotEmpty()) {
            item(key = "home-playlists") {
                HomePlaylistShelf(playlists = playlists, onPlayPlaylist = onPlayPlaylist)
            }
        }
        if (tracks.isNotEmpty()) {
            item(key = "home-albums") {
                HomeAlbumShelf(tracks = tracks, onPlayAlbum = { album ->
                    val albumTracks = tracks.filter { it.albumId == album.id }
                    albumTracks.firstOrNull()?.let { onPlayAlbum(it, albumTracks) }
                })
            }
        }
        item(key = "home-search") {
            SearchField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search songs, artists, albums",
                tag = "home-search-field",
                onSearch = onSearchAll,
            )
        }
        item(key = "home-actions") {
            ActionButtons(onPlayAll = onPlayAll, onShuffle = onShuffle)
        }
        item(key = "home-library-heading") {
            SectionHeading(
                title = if (query.isBlank()) "The collection" else "Matching tracks",
                subtitle = if (query.isBlank()) {
                    "${tracks.size} tracks in your library"
                } else {
                    "${visibleTracks.size} matching tracks"
                },
            )
        }
        if (visibleTracks.isEmpty()) {
            item(key = "home-empty") {
                EmptyState(
                    title = "No matching music",
                    body = "Try a different title, artist, or album name.",
                )
            }
        } else {
            items(visibleTracks, key = { "home-${it.id}" }) { track ->
                TrackRow(
                    track = track,
                    isFavorite = track.id in favoriteIds,
                    onFavorite = { onFavorite(track) },
                    onPlay = { onPlayTrack(track) },
                )
            }
        }
        if (!serverConnected) {
            item(key = "home-server") {
                ServerConnectionCard(status = serverStatus, onConnect = onConnect)
            }
        }
    }
}

@Composable
private fun HomeHero(trackCount: Int, albumCount: Int) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            buildAnnotatedString {
                append("Good ")
                withStyle(SpanStyle(color = MossColors.Mint, fontStyle = FontStyle.Italic)) { append("evening.") }
            },
            style = MaterialTheme.typography.displaySmall,
            color = MossColors.OnBackground,
        )
        Text("A quiet rotation, chosen for the hour.", style = MaterialTheme.typography.bodyMedium, color = MossColors.MutedDark)
        Text("$trackCount tracks · $albumCount albums", style = MaterialTheme.typography.labelSmall, color = MossColors.MutedDark, letterSpacing = 0.6.sp)
    }
}

@Composable
private fun HomePlaylistShelf(playlists: List<LocalPlaylist>, onPlayPlaylist: (LocalPlaylist) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("Your playlists", "${playlists.size} on device")
        Column(modifier = Modifier.fillMaxWidth().background(MossColors.Outline), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            playlists.take(4).chunked(2).forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    row.forEachIndexed { columnIndex, playlist ->
                        Column(
                            modifier = Modifier.weight(1f).background(MossColors.Background)
                                .clickable(onClick = { onPlayPlaylist(playlist) }).padding(13.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                                ArtworkTile(seed = playlist.artworkSeed, modifier = Modifier.size(40.dp))
                                Text("%02d".format(rowIndex * 2 + columnIndex + 1), color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(playlist.name, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.trackIds.size} TRACKS", color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.8.sp)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeAlbumShelf(tracks: List<Track>, onPlayAlbum: (com.mossmusic.app.model.AlbumSummary) -> Unit) {
    val albums = tracks.toAlbums()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading("From the shelves", "${albums.size} albums")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 2.dp)) {
            items(albums.take(8), key = { "home-album-${it.id}" }) { album ->
                Column(
                    modifier = Modifier.width(148.dp).clickable(onClick = { onPlayAlbum(album) }),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    TrackArtwork(
                        track = tracks.firstOrNull { it.albumId == album.id },
                        seed = album.artworkSeed,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                    Text(album.title, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(album.artist.uppercase(), color = MossColors.MutedDark, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, letterSpacing = 0.6.sp)
                }
            }
        }
    }
}

@Composable
private fun ServerConnectionCard(
    status: String,
    onConnect: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(2.dp),
        colors = CardDefaults.cardColors(containerColor = MossColors.Surface),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(2.dp), color = MossColors.SurfaceSoft, modifier = Modifier.size(36.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = MossColors.Muted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Navidrome server", color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium)
                    Text(status, color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                "Connect securely to browse and play your server library.",
                color = MossColors.Muted,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onConnect) { Text("Log in") }
            }
        }
    }
}

@Composable
fun BrowseScreen(
    modifier: Modifier,
    tracks: List<Track>,
    favoriteIds: Set<String>,
    filter: BrowseFilter,
    onFilterChange: (BrowseFilter) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedGenre: String,
    onGenreChange: (String) -> Unit,
    selectedAlbumId: String,
    selectedArtist: String,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onBackFromDetail: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
) {
    if (selectedAlbumId.isNotBlank() || selectedArtist.isNotBlank()) {
        val detailTracks = when {
            selectedAlbumId.isNotBlank() -> tracks.filter { it.albumId == selectedAlbumId }
            else -> tracks.filter { it.artist == selectedArtist }
        }
        val visibleDetailTracks = if (query.isBlank()) detailTracks else detailTracks.filter { it.matchesLibraryQuery(query) }
        val detailTitle = detailTracks.firstOrNull()?.let { if (selectedAlbumId.isNotBlank()) it.album else it.artist } ?: "Library detail"
        Column(modifier = modifier.fillMaxSize()) {
            TextButton(
                onClick = onBackFromDetail,
                modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
            ) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = null, tint = MossColors.Mint)
                Spacer(Modifier.width(5.dp))
                Text("Back to Browse", color = MossColors.Mint)
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("browse-detail-list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "detail-heading") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        TrackArtwork(
                            track = detailTracks.firstOrNull(),
                            seed = detailTracks.firstOrNull()?.artworkSeed ?: 1,
                            icon = if (selectedAlbumId.isNotBlank()) Icons.Outlined.Album else Icons.Outlined.Person,
                            modifier = Modifier.size(76.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(detailTitle, color = MossColors.OnBackground, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (selectedAlbumId.isNotBlank()) "${detailTracks.firstOrNull()?.artist.orEmpty()} · ${detailTracks.size} tracks" else "${detailTracks.size} tracks",
                                color = MossColors.Muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                item(key = "detail-search") {
                    SearchField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "Search within ${if (selectedAlbumId.isNotBlank()) "album" else "artist"}",
                        tag = "browse-detail-search-field",
                    )
                }
                item(key = "detail-actions") {
                    ActionButtons(
                        onPlayAll = {
                            val playSource = visibleDetailTracks.ifEmpty { detailTracks }
                            playSource.firstOrNull()?.let { onPlayTrack(it, playSource) }
                        },
                        onShuffle = {
                            val shuffled = (visibleDetailTracks.ifEmpty { detailTracks }).shuffled()
                            shuffled.firstOrNull()?.let { onPlayTrack(it, shuffled) }
                        },
                        playLabel = "Play list",
                    )
                }
                if (visibleDetailTracks.isEmpty()) {
                    item(key = "detail-empty") {
                        EmptyState("No matching tracks", "Clear the search or try another title.")
                    }
                } else {
                    items(visibleDetailTracks, key = { "detail-${it.id}" }) { track ->
                        TrackRow(
                            track = track,
                            isFavorite = track.id in favoriteIds,
                            onFavorite = { onFavorite(track) },
                            onPlay = { onPlayTrack(track, visibleDetailTracks) },
                        )
                    }
                }
            }
        }
        return
    }

    val genreOptions = tracks.map(Track::genre).distinct().sorted()
    val filteredTracks = filterTracks(tracks, favoriteIds, filter, query, selectedGenre)
    when (filter) {
        BrowseFilter.Albums -> {
            val albums = filteredTracks.toAlbums()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                modifier = modifier.testTag("browse-album-grid"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "browse-header") {
                    BrowseHeader(
                        tracks = tracks,
                        favoriteIds = favoriteIds,
                        filter = filter,
                        onFilterChange = onFilterChange,
                        query = query,
                        onQueryChange = onQueryChange,
                        selectedGenre = selectedGenre,
                        onGenreChange = onGenreChange,
                        genreOptions = genreOptions,
                        onPlayAll = onPlayAll,
                        onShuffle = onShuffle,
                    )
                }
                if (albums.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "browse-empty") {
                        EmptyState("No albums found", "Try clearing your search or choosing another genre.")
                    }
                } else {
                    items(albums, key = { it.id }) { album ->
                        AlbumCard(album = album, onClick = { onOpenAlbum(album.id) })
                    }
                }
            }
        }
        BrowseFilter.Artists -> {
            val artists = filteredTracks.toArtists()
            LazyColumn(
                modifier = modifier.testTag("browse-artist-list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "browse-header") {
                    BrowseHeader(
                        tracks = tracks,
                        favoriteIds = favoriteIds,
                        filter = filter,
                        onFilterChange = onFilterChange,
                        query = query,
                        onQueryChange = onQueryChange,
                        selectedGenre = selectedGenre,
                        onGenreChange = onGenreChange,
                        genreOptions = genreOptions,
                        onPlayAll = onPlayAll,
                        onShuffle = onShuffle,
                    )
                }
                if (artists.isEmpty()) {
                    item(key = "browse-empty") { EmptyState("No artists found", "Try another search or clear the genre filter.") }
                } else {
                    items(artists, key = { it.name }) { artist ->
                        ArtistRow(artist = artist, onClick = { onOpenArtist(artist.name) })
                    }
                }
            }
        }
        else -> {
            LazyColumn(
                modifier = modifier.testTag(if (filter == BrowseFilter.Liked) "browse-liked-list" else "browse-song-list"),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "browse-header") {
                    BrowseHeader(
                        tracks = tracks,
                        favoriteIds = favoriteIds,
                        filter = filter,
                        onFilterChange = onFilterChange,
                        query = query,
                        onQueryChange = onQueryChange,
                        selectedGenre = selectedGenre,
                        onGenreChange = onGenreChange,
                        genreOptions = genreOptions,
                        onPlayAll = onPlayAll,
                        onShuffle = onShuffle,
                    )
                }
                if (filteredTracks.isEmpty()) {
                    item(key = "browse-empty") {
                        EmptyState(
                            title = if (filter == BrowseFilter.Liked) "No liked tracks yet" else "No matching tracks",
                            body = if (filter == BrowseFilter.Liked) "Tap the heart on a song to keep it close." else "Try clearing your search or selecting another genre.",
                        )
                    }
                } else {
                    items(filteredTracks, key = { it.id }) { track ->
                        TrackRow(
                            track = track,
                            isFavorite = track.id in favoriteIds,
                            onFavorite = { onFavorite(track) },
                            onPlay = { onPlayTrack(track, filteredTracks) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseHeader(
    tracks: List<Track>,
    favoriteIds: Set<String>,
    filter: BrowseFilter,
    onFilterChange: (BrowseFilter) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedGenre: String,
    onGenreChange: (String) -> Unit,
    genreOptions: List<String>,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(
            title = "Your library",
            subtitle = "${tracks.size} tracks · ${tracks.toAlbums().size} albums",
        )
        SearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "Songs, artists, albums",
            tag = "browse-search-field",
        )
        FilterChipRow(
            labels = BrowseFilter.entries.map(BrowseFilter::label),
            selected = filter.label,
            onSelect = { label -> BrowseFilter.entries.firstOrNull { it.label == label }?.let(onFilterChange) },
            tag = "browse-filter-row",
        )
        if (genreOptions.isNotEmpty()) {
            Text("GENRES", color = MossColors.Muted, style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp)
            FilterChipRow(
                labels = listOf("All genres") + genreOptions,
                selected = selectedGenre,
                onSelect = onGenreChange,
                tag = "browse-genre-row",
            )
        }
        ActionButtons(
            onPlayAll = onPlayAll,
            onShuffle = onShuffle,
            playLabel = when (filter) {
                BrowseFilter.Albums -> "Play library"
                BrowseFilter.Artists -> "Play library"
                BrowseFilter.Liked -> "Play liked"
                else -> "Play all"
            },
        )
        Text(
            text = when (filter) {
                BrowseFilter.Songs -> "Songs"
                BrowseFilter.Albums -> "Albums"
                BrowseFilter.Artists -> "Artists"
                BrowseFilter.Recent -> "Recently added"
                BrowseFilter.Liked -> "Liked songs · ${favoriteIds.size}"
            },
            color = MossColors.OnBackground,
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun AlbumCard(album: AlbumSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(2.dp),
        colors = CardDefaults.cardColors(containerColor = MossColors.Surface),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            ArtworkTile(
                seed = album.artworkSeed,
                icon = Icons.Outlined.Album,
                description = "Cover art for ${album.title}",
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                shape = RoundedCornerShape(2.dp),
            )
            Text(album.title, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${album.artist} · ${album.trackCount} tracks", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ArtistRow(artist: ArtistSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(2.dp))
            .background(MossColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkTile(
            seed = artist.artworkSeed,
            icon = Icons.Outlined.Person,
            description = "Artwork for ${artist.name}",
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(2.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(artist.name, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${artist.trackCount} tracks", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.Outlined.ArrowBack, contentDescription = null, tint = MossColors.Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BrowseDetailBackLabel(onBack: () -> Unit) {
    TextButton(onClick = onBack) {
        Icon(Icons.Outlined.ArrowBack, contentDescription = null, tint = MossColors.Mint)
        Text("Back to Browse", color = MossColors.Mint)
    }
}

private fun filterTracks(
    tracks: List<Track>,
    favoriteIds: Set<String>,
    filter: BrowseFilter,
    query: String,
    genre: String,
): List<Track> {
    var result = tracks
    if (filter == BrowseFilter.Liked) result = result.filter { it.id in favoriteIds }
    if (filter == BrowseFilter.Recent) result = result.sortedBy(Track::addedDaysAgo)
    if (genre != "All genres") result = result.filter { it.genre == genre }
    if (query.isNotBlank()) result = result.filter { it.matchesLibraryQuery(query) }
    return result
}

private fun Track.matchesLibraryQuery(query: String): Boolean {
    val needle = query.trim().lowercase()
    return title.lowercase().contains(needle) || artist.lowercase().contains(needle) || album.lowercase().contains(needle)
}
