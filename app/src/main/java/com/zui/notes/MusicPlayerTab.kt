package com.zui.notes

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.content.ServiceConnection
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import coil.compose.AsyncImage

private data class MusicPlaylist(val name: String, val trackIds: List<String>)
private data class NavidromeBrowseGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val coverArtId: String,
    val trackCount: Int,
)
private fun loadMusicPlaylists(context: Context): List<MusicPlaylist> = runCatching {
    val array = context.getSharedPreferences("music_playlists", Context.MODE_PRIVATE).getString("items", "[]")
        ?.let(::JSONArray) ?: JSONArray()
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val ids = item.optJSONArray("tracks") ?: JSONArray()
        MusicPlaylist(item.optString("name").take(80), (0 until ids.length()).map { ids.optString(it) }.filter { it.isNotBlank() })
    }.filter { it.name.isNotBlank() }
}.getOrDefault(emptyList())
private fun saveMusicPlaylists(context: Context, playlists: List<MusicPlaylist>) {
    val array = JSONArray()
    playlists.forEach { playlist ->
        array.put(JSONObject().put("name", playlist.name.take(80)).put("tracks", JSONArray(playlist.trackIds.distinct())))
    }
    check(context.getSharedPreferences("music_playlists", Context.MODE_PRIVATE).edit().putString("items", array.toString()).commit())
}

@Composable
internal fun MusicPlayerTab(db: NotesDb, online: OnlineSession?, syncStatus: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tracks by db.musicTracks().observe().collectAsState(initial = emptyList())
    var service by remember { mutableStateOf<MusicPlaybackService?>(null) }
    var query by remember { mutableStateOf("") }
    var searchSource by remember { mutableStateOf("Deezer previews") }
    var searchResults by remember { mutableStateOf<List<DeezerTrackResult>>(emptyList()) }
    var openTrackResults by remember { mutableStateOf<List<WikimediaAudioResult>>(emptyList()) }
    var kikusanResults by remember { mutableStateOf<List<KikusanTrack>>(emptyList()) }
    var downloadingKikusanId by remember { mutableStateOf<String?>(null) }
    var youtubeResults by remember { mutableStateOf<List<YouTubeMusicResult>>(emptyList()) }
    val youtubeKeyStore = remember(context) { runCatching { YouTubeApiKeyStore(context) }.getOrNull() }
    var youtubeKeyInput by remember(context) { mutableStateOf(runCatching { youtubeKeyStore?.get().orEmpty() }.getOrDefault("")) }
    var searching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val storedNavidrome = remember(context) { loadNavidromeConfig(context) }
    var navidromeBaseUrl by remember(context) { mutableStateOf(storedNavidrome?.baseUrl.orEmpty()) }
    var navidromeUsername by remember(context) { mutableStateOf(storedNavidrome?.username.orEmpty()) }
    var navidromePassword by remember { mutableStateOf("") }
    var navidromeConnected by remember(context) { mutableStateOf(storedNavidrome != null) }
    var navidromeConfigRevision by remember { mutableStateOf(0) }
    var editingNavidrome by remember(context) { mutableStateOf(storedNavidrome == null) }
    var navidromeTracks by remember { mutableStateOf<List<NavidromeTrack>>(emptyList()) }
    var navidromeLoading by remember { mutableStateOf(false) }
    var navidromeLibraryLoaded by remember { mutableStateOf(false) }
    var navidromeStatus by remember { mutableStateOf("") }
    var libraryFilter by remember { mutableStateOf("") }
    var libraryView by remember { mutableStateOf("Songs") }
    var genreFilter by remember { mutableStateOf("All genres") }
    var selectedAlbumKey by remember { mutableStateOf<String?>(null) }
    var selectedArtist by remember { mutableStateOf<String?>(null) }
    var favoriteBusyId by remember { mutableStateOf<String?>(null) }
    var musicSection by remember { mutableStateOf("Home") }
    var playlists by remember(context) { mutableStateOf(loadMusicPlaylists(context)) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var randomPlaylistName by remember { mutableStateOf("") }
    var newPlaylistName by remember { mutableStateOf("") }
    var djBusy by remember { mutableStateOf(false) }
    var pendingPlayback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingPlayback?.invoke()
        pendingPlayback = null
        if (!granted) status = "Playback started, but allow notifications for lock-screen controls."
    }

    val connection = remember(context) {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = (binder as? MusicPlaybackService.MusicBinder)?.service()
            }
            override fun onServiceDisconnected(name: ComponentName?) { service = null }
        }
    }
    DisposableEffect(context, connection) {
        val bound = context.bindService(Intent(context, MusicPlaybackService::class.java), connection, Context.BIND_AUTO_CREATE)
        onDispose {
            if (bound) runCatching { context.unbindService(connection) }
        }
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pendingPlayback = action
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else action()
    }

    fun startServiceIfNeeded() {
        val intent = Intent(context, MusicPlaybackService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent) else context.startService(intent)
    }
    fun playLocalTrack(track: MusicTrack) {
        val playable = tracks.filter { !it.localUri.isNullOrBlank() }
        val index = playable.indexOfFirst { it.id == track.id }
        if (index < 0) {
            status = "This track's details synced from another device. Add its audio file here to play it."
            return
        }
        runWithNotificationPermission {
            service?.let {
                startServiceIfNeeded()
                it.playQueue(playable.map { item ->
                    MusicPlaybackItem(item.id, item.title, item.artist, item.localUri.orEmpty(), item.durationMs)
                }, index)
            } ?: run { status = "Player is still starting; try again in a moment." }
        }
    }
    fun refreshNavidromeLibrary() {
        if (navidromeLoading) return
        val config = loadNavidromeConfig(context)
        if (config == null) {
            navidromeConnected = false
            editingNavidrome = true
            navidromeStatus = "Connect your Navidrome server to browse its music library here."
            return
        }
        navidromeLoading = true
        navidromeStatus = "Loading every album and track from Navidrome…"
        scope.launch {
            try {
                navidromeTracks = loadNavidromeLibrary(config)
                navidromeLibraryLoaded = true
                navidromeStatus = if (navidromeTracks.isEmpty()) "Connected, but no tracks were found in the Navidrome library." else "${navidromeTracks.size} tracks loaded from your server."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                navidromeLibraryLoaded = true
                navidromeStatus = e.message ?: "Could not load the Navidrome library."
            } finally {
                navidromeLoading = false
            }
        }
    }

    fun connectNavidrome() {
        try {
            val old = loadNavidromeConfig(context)
            val password = navidromePassword.ifBlank {
                if (old?.baseUrl == navidromeBaseUrl.trimEnd('/') && old.username == navidromeUsername.trim()) old.password
                else error("Enter the Navidrome password for this server.")
            }
            saveNavidromeConfig(context, navidromeBaseUrl, navidromeUsername, password)
            navidromeBaseUrl = loadNavidromeConfig(context)?.baseUrl.orEmpty()
            navidromeUsername = navidromeUsername.trim()
            navidromePassword = ""
            navidromeConnected = true
            navidromeConfigRevision++
            editingNavidrome = false
            navidromeLibraryLoaded = false
            refreshNavidromeLibrary()
        } catch (e: Exception) {
            navidromeStatus = e.message ?: "Could not connect to Navidrome."
        }
    }

    fun playNavidromeTrack(track: NavidromeTrack, queueTracks: List<NavidromeTrack> = navidromeTracks) {
        val config = loadNavidromeConfig(context) ?: run {
            navidromeStatus = "Reconnect to Navidrome to play this track."
            return
        }
        val index = queueTracks.indexOfFirst { it.id == track.id }
        if (index < 0) return
        val queue = queueTracks.map { item ->
            MusicPlaybackItem(
                id = "navidrome-${item.id}",
                title = item.title,
                artist = item.artist,
                uri = navidromeStreamUrl(config, item.id),
                durationMs = item.durationMs,
            )
        }
        runWithNotificationPermission {
            service?.let {
                startServiceIfNeeded()
                it.playQueue(queue, index)
            } ?: run { status = "Player is still starting; try again in a moment." }
        }
    }

    fun toggleNavidromeFavorite(track: NavidromeTrack) {
        if (favoriteBusyId != null) return
        val config = loadNavidromeConfig(context) ?: run {
            navidromeStatus = "Reconnect to Navidrome to update favorites."
            return
        }
        val starred = !track.isStarred
        favoriteBusyId = track.id
        scope.launch {
            try {
                setNavidromeStarred(config, track.id, starred)
                navidromeTracks = navidromeTracks.map { if (it.id == track.id) it.copy(isStarred = starred) else it }
                navidromeStatus = if (starred) "Added to Navidrome favorites." else "Removed from Navidrome favorites."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                navidromeStatus = e.message ?: "Could not update Navidrome favorites."
            } finally {
                favoriteBusyId = null
            }
        }
    }

    fun playSearchResults(index: Int) {
        val results = searchResults.filter { it.previewUrl.isNotBlank() }
        if (index !in results.indices) return
        runWithNotificationPermission {
            service?.let {
                startServiceIfNeeded()
                it.playQueue(results.map { result ->
                    MusicPlaybackItem("deezer-${result.id}", result.title, result.artist, result.previewUrl, 30_000L)
                }, index)
            } ?: run { status = "Player is still starting; try again in a moment." }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selected ->
        if (selected.isNotEmpty()) {
            status = "Reading ${selected.size} audio file(s)…"
            scope.launch {
                var added = 0
                var skipped = 0
                for (uri in selected) {
                    try {
                        withContext(Dispatchers.IO) {
                            try {
                                context.contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            } catch (_: Exception) {
                                // Some document providers grant a temporary but usable URI only.
                            }
                            db.musicTracks().put(extractMusicTrack(context, uri))
                        }
                        added++
                    } catch (_: Exception) {
                        skipped++
                    }
                }
                status = if (skipped == 0) "$added track(s) added. Metadata will sync when online." else "$added added; $skipped could not be read."
            }
        }
    }

    LaunchedEffect(musicSection, navidromeConnected, navidromeLibraryLoaded) {
        if (musicSection == "Home" && navidromeConnected && !navidromeLibraryLoaded && !navidromeLoading) {
            refreshNavidromeLibrary()
        }
    }

    val filteredNavidromeTracks = remember(navidromeTracks, libraryFilter, libraryView, genreFilter, selectedAlbumKey, selectedArtist) {
        val filter = libraryFilter.trim()
        navidromeTracks.filter { track ->
            val matchesText = filter.isBlank() || track.title.contains(filter, ignoreCase = true) ||
                track.artist.contains(filter, ignoreCase = true) || track.album.contains(filter, ignoreCase = true)
            val matchesGenre = genreFilter == "All genres" || track.genre.equals(genreFilter, ignoreCase = true)
            val matchesAlbum = selectedAlbumKey == null || "${track.album.ifBlank { "Unknown album" }}|${track.artist}" == selectedAlbumKey
            val matchesArtist = selectedArtist == null || (if (selectedArtist == "Unknown artist") track.artist.isBlank() else track.artist.equals(selectedArtist, ignoreCase = true))
            val matchesView = libraryView != "Favorites" || track.isStarred
            matchesText && matchesGenre && matchesAlbum && matchesArtist && matchesView
        }.let { result -> if (libraryView == "Recently added") result.sortedByDescending { it.createdAtMs } else result }
    }
    val libraryGenres = remember(navidromeTracks) {
        listOf("All genres") + navidromeTracks.map { it.genre.trim() }.filter { it.isNotBlank() }.distinct().sorted().take(8)
    }
    val albumGroups = remember(filteredNavidromeTracks) {
        filteredNavidromeTracks.groupBy { "${it.album.ifBlank { "Unknown album" }}|${it.artist}" }
            .map { (key, songs) ->
                val first = songs.first()
                NavidromeBrowseGroup(key, first.album.ifBlank { "Unknown album" }, first.artist.ifBlank { "Various artists" }, first.coverArtId, songs.size)
            }
            .sortedBy { it.title.lowercase() }
    }
    val artistGroups = remember(filteredNavidromeTracks) {
        filteredNavidromeTracks.groupBy { it.artist.ifBlank { "Unknown artist" } }
            .map { (artist, songs) -> NavidromeBrowseGroup(artist, artist, "Artist", songs.first().coverArtId, songs.size) }
            .sortedBy { it.title.lowercase() }
    }
    val activeNavidromeConfig = remember(navidromeConnected, navidromeConfigRevision) {
        if (navidromeConnected) loadNavidromeConfig(context) else null
    }
    val activeItem = service?.currentItem

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = AppPalette.Surface),
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF32A96B), Color(0xFF17603A), Color(0xFF0A2516))))
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                if (musicSection == "Home" && navidromeConnected) "YOUR MUSIC · YOUR SERVER" else "YOUR SOUND · YOUR WAY",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD6FFE2),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                            )
                            Text(
                                when (musicSection) { "Home" -> "Your music, in one place"; "Playlists" -> "Your library"; "Internet songs" -> "Discover music"; else -> "Find your mix" },
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.6).sp,
                            )
                            Text(
                                when (musicSection) {
                                    "Home" -> if (navidromeConnected) "${navidromeTracks.size} tracks on your server" else "Connect Navidrome to browse your server library"
                                    "Playlists" -> "${tracks.count { !it.localUri.isNullOrBlank() }} tracks · yours to play"
                                    "Internet songs" -> "Search, stream, and save your next favorite"
                                    else -> "Build a mood and let the music flow"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFD5E9DD),
                            )
                        }
                        Surface(
                            modifier = Modifier.size(58.dp),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFFC5F5D6), modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                }
                if (musicSection in setOf("Internet songs", "Random playlists")) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MusicSectionPill("Discover songs", musicSection == "Internet songs") { musicSection = "Internet songs" }
                    MusicSectionPill("Surprise me", musicSection == "Random playlists") { musicSection = "Random playlists" }
                }
                if (musicSection == "Playlists") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = newPlaylistName, onValueChange = { newPlaylistName = it.take(80) }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("New playlist") }, shape = RoundedCornerShape(14.dp))
                        IconButton(onClick = {
                            val name = newPlaylistName.trim()
                            if (name.isNotEmpty() && playlists.none { it.name.equals(name, true) }) {
                                playlists = playlists + MusicPlaylist(name, emptyList())
                                saveMusicPlaylists(context, playlists)
                                selectedPlaylist = name
                                newPlaylistName = ""
                            }
                        }, enabled = newPlaylistName.isNotBlank()) { Icon(Icons.Default.Add, contentDescription = "Create playlist") }
                        if (online != null) IconButton(onClick = {
                            if (djBusy) return@IconButton
                            djBusy = true
                            status = "AI DJ is curating your on-device library…"
                            scope.launch {
                                try {
                                    val secretStore = PhoneAiKeys(context)
                                    val keyList = request("/keys", token = online.token).getJSONArray("keys")
                                    val key = (0 until keyList.length()).map { keyList.getJSONObject(it) }.firstNotNullOfOrNull { item ->
                                        val id = item.optString("id")
                                        val provider = item.optString("provider")
                                        val secret = runCatching { secretStore.get(online.id, id) }.getOrNull()
                                        if (secret.isNullOrBlank() || provider !in setOf("openrouter", "nvidia")) null else Triple(provider, secret, item.optString("model"))
                                    } ?: error("Add an OpenRouter or NVIDIA key in AI settings first.")
                                    val pool = tracks.filter { !it.localUri.isNullOrBlank() }.take(80)
                                    check(pool.isNotEmpty()) { "Add local audio before asking AI DJ to curate a playlist." }
                                    val catalog = JSONArray().apply { pool.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)) } }
                                    val prompt = "Curate a coherent listening set of up to 20 tracks from this catalog. Return only the selected track IDs, one per line, exactly as given. Do not invent IDs. Catalog: $catalog"
                                    val answer = phoneAiChat(key.first, key.second, key.third.ifBlank { if (key.first == "nvidia") "meta/llama-3.3-70b-instruct" else "openrouter/auto" }, JSONArray().put(JSONObject().put("role", "user").put("content", prompt)), false).text
                                    val allowed = pool.associateBy { it.id }
                                    val chosen = answer.lines().map { it.trim().removePrefix("-").trim().trim('`', '"') }.mapNotNull { allowed[it]?.id }.distinct().take(20)
                                    check(chosen.isNotEmpty()) { "AI DJ returned no matching tracks. Try again or check the selected provider model." }
                                    val name = "AI DJ · ${System.currentTimeMillis() % 100000}"
                                    playlists = playlists + MusicPlaylist(name, chosen)
                                    saveMusicPlaylists(context, playlists)
                                    selectedPlaylist = name
                                    status = "AI DJ made a $name playlist from your local tracks."
                                } catch (e: Exception) { status = e.message ?: "AI DJ could not create a playlist." }
                                finally { djBusy = false }
                            }
                        }, enabled = !djBusy) {
                            if (djBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.AutoAwesome, contentDescription = "AI DJ")
                        }
                    }
                } else if (musicSection == "Home") {
                    if (navidromeConnected && !editingNavidrome) {
                        Surface(color = AppPalette.AccentContainer, shape = RoundedCornerShape(18.dp)) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 13.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.CloudSync, contentDescription = null, tint = AppPalette.Accent)
                                Column(Modifier.weight(1f)) {
                                    Text("CONNECTED TO NAVIDROME", style = MaterialTheme.typography.labelMedium, color = AppPalette.Accent, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                                    Text(navidromeBaseUrl, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { refreshNavidromeLibrary() }, enabled = !navidromeLoading) {
                                    if (navidromeLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Default.Refresh, contentDescription = "Refresh server library")
                                }
                                IconButton(onClick = { editingNavidrome = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Navidrome connection")
                                }
                            }
                        }
                        OutlinedTextField(
                            value = libraryFilter,
                            onValueChange = { libraryFilter = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Filter your server music") },
                            placeholder = { Text("Song, artist, or album") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                        )
                        Text("QUICK BROWSE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Songs", "Albums", "Artists", "Recently added", "Favorites").forEach { view ->
                                MusicSourcePill(
                                    label = when (view) { "Favorites" -> "♥  Liked"; "Recently added" -> "◷  Recent"; else -> view },
                                    selected = libraryView == view,
                                    onClick = {
                                        libraryView = view
                                        selectedAlbumKey = null
                                        selectedArtist = null
                                    },
                                )
                            }
                        }
                        if (libraryGenres.size > 1) Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            libraryGenres.forEach { genre ->
                                MusicSourcePill(genre, genreFilter == genre) { genreFilter = genre }
                            }
                        }
                        if (selectedAlbumKey != null || selectedArtist != null) {
                            TextButton(onClick = {
                                selectedAlbumKey = null
                                selectedArtist = null
                                libraryView = "Albums"
                            }) { Text("← Back to albums and artists") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { filteredNavidromeTracks.firstOrNull()?.let { playNavidromeTrack(it, filteredNavidromeTracks) } },
                                enabled = filteredNavidromeTracks.isNotEmpty(),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Play all")
                            }
                            Button(
                                onClick = {
                                    val shuffled = filteredNavidromeTracks.shuffled()
                                    shuffled.firstOrNull()?.let { playNavidromeTrack(it, shuffled) }
                                },
                                enabled = filteredNavidromeTracks.isNotEmpty(),
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Shuffle")
                            }
                        }
                    } else {
                        Text("Connect to your Navidrome library", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = navidromeBaseUrl,
                            onValueChange = { navidromeBaseUrl = it.take(500) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Navidrome HTTPS address") },
                            placeholder = { Text("https://music.example.net") },
                        )
                        OutlinedTextField(
                            value = navidromeUsername,
                            onValueChange = { navidromeUsername = it.take(200) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Username") },
                        )
                        OutlinedTextField(
                            value = navidromePassword,
                            onValueChange = { navidromePassword = it.take(500) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Password") },
                            placeholder = { Text(if (navidromeConnected) "Saved securely · blank keeps current password" else "Required") },
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { connectNavidrome() }, enabled = !navidromeLoading && navidromeBaseUrl.isNotBlank() && navidromeUsername.isNotBlank()) {
                                if (navidromeLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.CloudSync, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (navidromeConnected) "Save & reload" else "Connect & load music")
                            }
                            if (navidromeConnected) TextButton(onClick = {
                                navidromeBaseUrl = loadNavidromeConfig(context)?.baseUrl.orEmpty()
                                navidromeUsername = loadNavidromeConfig(context)?.username.orEmpty()
                                navidromePassword = ""
                                editingNavidrome = false
                            }) { Text("Cancel") }
                            if (navidromeConnected) TextButton(onClick = {
                                try {
                                    forgetNavidromeConfig(context)
                                    navidromeConnected = false
                                    navidromeConfigRevision++
                                    editingNavidrome = true
                                    navidromeTracks = emptyList()
                                    navidromeLibraryLoaded = false
                                    navidromeBaseUrl = ""
                                    navidromeUsername = ""
                                    navidromePassword = ""
                                    navidromeStatus = "Navidrome connection removed from this device."
                                } catch (e: Exception) { navidromeStatus = e.message ?: "Could not remove the connection." }
                            }) { Text("Forget") }
                        }
                    }
                    if (navidromeStatus.isNotBlank()) {
                        Surface(color = AppPalette.SurfaceElevated, shape = RoundedCornerShape(14.dp)) {
                            Text(navidromeStatus, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (editingNavidrome || !navidromeConnected) Text(
                        "Your library streams directly from Navidrome. The password is encrypted on this device, never synced to Notepad. Use an HTTPS server address.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    if (musicSection == "Internet songs") Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("Deezer previews", "Open-license tracks", "YouTube Music", "Kikusan YT Music").forEach { source ->
                            MusicSourcePill(
                                label = when (source) {
                                    "Deezer previews" -> "Deezer"
                                    "Open-license tracks" -> "Open license"
                                    "Kikusan YT Music" -> "Kikusan"
                                    else -> source
                                },
                                selected = searchSource == source,
                                onClick = { searchSource = source },
                            )
                        }
                    }
                    if (musicSection == "Internet songs" && searchSource == "YouTube Music") {
                        OutlinedTextField(
                            value = youtubeKeyInput,
                            onValueChange = { youtubeKeyInput = it.take(256) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("YouTube Data API key") },
                            supportingText = { Text("Official video search only. Get a key from Google Cloud Console with YouTube Data API v3 enabled; saved encrypted on this phone.") },
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = {
                                try {
                                    youtubeKeyStore?.save(youtubeKeyInput) ?: error("Secure key storage is unavailable on this device.")
                                    status = "YouTube API key saved securely on this phone."
                                } catch (e: Exception) { status = e.message ?: "Could not save the YouTube API key." }
                            }, enabled = youtubeKeyInput.isNotBlank()) { Icon(Icons.Default.Check, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Save key") }
                            Button(onClick = {
                                try { youtubeKeyStore?.remove(); youtubeKeyInput = ""; status = "YouTube API key removed from this phone." }
                                catch (e: Exception) { status = e.message ?: "Could not remove the YouTube API key." }
                            }, enabled = youtubeKeyInput.isNotBlank()) { Icon(Icons.Default.Close, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Clear") }
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (musicSection == "Random playlists") "What mood are you in?" else "Search songs, artists, or albums") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = {
                            searching = true
                            val randomQuery = if (musicSection == "Random playlists") listOf("jazz instrumental", "classical piano", "ambient electronic", "folk acoustic", "nature sounds").random() else ""
                            val requestQuery = if (musicSection == "Random playlists") (query.trim().ifBlank { randomQuery } + " ${listOf("music", "instrumental", "live", "acoustic").random()}") else query.trim()
                            if (requestQuery.isBlank()) { searching = false; return@Button }
                            if (musicSection == "Random playlists") {
                                val name = "Discovery · ${requestQuery.take(40)}"
                                if (playlists.none { it.name == name }) { playlists = playlists + MusicPlaylist(name, emptyList()); saveMusicPlaylists(context, playlists) }
                                randomPlaylistName = name
                                selectedPlaylist = name
                            }
                            status = if (musicSection == "Random playlists") "Discovering an open-license mix for $requestQuery…" else "Searching ${when (searchSource) { "Deezer previews" -> "Deezer previews"; "YouTube Music" -> "YouTube music videos"; "Kikusan YT Music" -> "your Kikusan music host"; else -> "open-license audio" }}…"
                            scope.launch {
                                try {
                                    kikusanResults = emptyList()
                                    if (musicSection == "Internet songs" && searchSource == "Kikusan YT Music") {
                                        val baseUrl = savedKikusanBaseUrl(context) ?: error("Set your HTTPS Kikusan URL and reverse-proxy credentials in Settings first.")
                                        kikusanResults = searchKikusan(context, baseUrl, requestQuery)
                                        searchResults = emptyList()
                                        openTrackResults = emptyList()
                                        youtubeResults = emptyList()
                                        status = if (kikusanResults.isEmpty()) "No Kikusan YouTube Music results found." else "${kikusanResults.size} results. Playback streams from Kikusan; queued downloads stay on that host."
                                    } else if (musicSection == "Random playlists" || searchSource == "Open-license tracks") {
                                        openTrackResults = searchWikimediaAudio(requestQuery); searchResults = emptyList(); youtubeResults = emptyList()
                                        status = if (openTrackResults.isEmpty()) "No matching open-license tracks found. Try another mood." else "Found ${openTrackResults.size} open-license tracks. Save individual tracks on this phone to build a playlist."
                                    } else if (searchSource == "YouTube Music") {
                                        val key = youtubeKeyStore?.get().orEmpty()
                                        check(key.isNotBlank()) { "Save your YouTube Data API key above before searching." }
                                        youtubeResults = searchYouTubeMusic(requestQuery, key); searchResults = emptyList(); openTrackResults = emptyList()
                                        status = if (youtubeResults.isEmpty()) "No YouTube music-category videos found." else "${youtubeResults.size} results. Tap one to open it in YouTube Music; playback happens there."
                                    } else {
                                        searchResults = searchDeezerTracks(requestQuery); openTrackResults = emptyList(); youtubeResults = emptyList()
                                        status = if (searchResults.isEmpty()) "No preview tracks found." else "${searchResults.size} preview tracks found."
                                    }
                                } catch (e: Exception) { status = e.message ?: "Music search failed." }
                                finally { searching = false }
                            }
                        }, enabled = !searching && (query.isNotBlank() || musicSection == "Random playlists")) {
                            if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.width(6.dp)); Text(if (musicSection == "Random playlists") "Surprise me" else "Search")
                        }
                        if (musicSection == "Internet songs") Button(onClick = { filePicker.launch(arrayOf("audio/*")) }) {
                            Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("Add local audio")
                        }
                    }
                    Text(
                        when {
                            musicSection == "Internet songs" && searchSource == "Kikusan YT Music" -> "Kikusan runs separately from Notepad. Search and preview use its authenticated HTTPS API; queued downloads are stored on that host only. Configure the gateway credentials in Settings."
                            musicSection == "Internet songs" && searchSource == "YouTube Music" -> "YouTube has no supported public Music playback API. Search uses the official YouTube Data API; full playback opens the YouTube Music app or website. Search quota and Google API terms apply. Notepad never downloads or syncs that audio."
                            else -> "Audio is played or saved on this phone. Notepad sync sends metadata and license attribution only; Internet availability and rights depend on each source."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (activeItem != null) {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { showNowPlaying = true },
                color = AppPalette.SurfaceElevated,
                shape = RoundedCornerShape(18.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MusicArtwork(id = activeItem.id, modifier = Modifier.size(46.dp))
                    Column(Modifier.weight(1f)) {
                        Text(activeItem.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${service?.queuePosition ?: 0}/${service?.queueCount ?: 0} · " + when {
                                service?.isPreparing == true -> "Preparing…"
                                service?.playbackError?.isNotBlank() == true -> service?.playbackError.orEmpty()
                                service?.isPlaying == true -> "${formatMusicTime(service?.positionMs ?: 0L)} · ${formatMusicTime(activeItem.durationMs)}"
                                else -> "Paused"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = { service?.skip(-1) }) { Icon(Icons.Default.SkipPrevious, "Previous") }
                    IconButton(onClick = { service?.togglePlayback() }, enabled = service?.isPreparing != true) {
                        Icon(if (service?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow, if (service?.isPlaying == true) "Pause" else "Play")
                    }
                    IconButton(onClick = { service?.skip(1) }) { Icon(Icons.Default.SkipNext, "Next") }
                }
            }
        }

        if (status.isNotBlank()) {
            Surface(color = AppPalette.SurfaceElevated, shape = RoundedCornerShape(14.dp)) {
                Text(status, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (online != null && (syncStatus?.startsWith("Sync failed") == true || syncStatus?.contains("Music metadata stays on this device") == true)) {
            Text(syncStatus.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (musicSection == "Home") {
                item {
                    Text(
                        if (libraryFilter.isBlank() && genreFilter == "All genres" && libraryView == "Songs") "YOUR SERVER LIBRARY · ${navidromeTracks.size} TRACKS" else "${filteredNavidromeTracks.size} RESULTS · ${navidromeTracks.size} TRACKS ON SERVER",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!navidromeConnected) item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                        Text("Connect your Navidrome server above to see and play its complete music collection here.", Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
                if (navidromeConnected && navidromeLoading && navidromeTracks.isEmpty()) item {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Reading your server library…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (navidromeConnected && !navidromeLoading && filteredNavidromeTracks.isEmpty()) item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(18.dp)) {
                        Text(
                            when {
                                navidromeTracks.isEmpty() -> "No tracks are available yet. Refresh the library or check your Navidrome music folders."
                                libraryView == "Favorites" -> "No liked songs yet. Tap the heart beside a track to save a favorite."
                                libraryView == "Albums" -> "No albums match the current search or genre filter."
                                libraryView == "Artists" -> "No artists match the current search or genre filter."
                                else -> "No songs match this filter. Try another title, artist, album, or genre."
                            },
                            Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                }
                if (libraryView == "Albums") {
                    item { Text("ALBUMS · ${albumGroups.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(albumGroups, key = { "album-${it.key}" }) { group ->
                        Card(onClick = {
                            selectedAlbumKey = group.key
                            selectedArtist = null
                            libraryView = "Songs"
                        }, shape = RoundedCornerShape(20.dp)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                MusicArtwork(
                                    id = group.key,
                                    imageUrl = activeNavidromeConfig?.let { navidromeCoverArtUrl(it, group.coverArtId) },
                                    modifier = Modifier.size(68.dp),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(group.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                    Text("${group.trackCount} songs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Icon(Icons.Default.PlayArrow, contentDescription = "Browse ${group.title}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                } else if (libraryView == "Artists") {
                    item { Text("ARTISTS · ${artistGroups.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(artistGroups, key = { "artist-${it.key}" }) { group ->
                        Card(onClick = {
                            selectedArtist = group.key
                            selectedAlbumKey = null
                            libraryView = "Songs"
                        }, shape = RoundedCornerShape(20.dp)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(shape = CircleShape, color = AppPalette.SurfaceVariant) {
                                    MusicArtwork(
                                        id = group.key,
                                        imageUrl = activeNavidromeConfig?.let { navidromeCoverArtUrl(it, group.coverArtId) },
                                        modifier = Modifier.size(62.dp).clip(CircleShape),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${group.trackCount} tracks in your library", style = MaterialTheme.typography.bodySmall)
                                }
                                Icon(Icons.Default.PlayArrow, contentDescription = "Browse ${group.title}", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                } else {
                    item {
                        Text(
                            when {
                                selectedAlbumKey != null -> "ALBUM TRACKS · ${filteredNavidromeTracks.size}"
                                selectedArtist != null -> "ARTIST TRACKS · ${filteredNavidromeTracks.size}"
                                libraryView == "Favorites" -> "YOUR LIKED SONGS · ${filteredNavidromeTracks.size}"
                                libraryView == "Recently added" -> "FRESH FROM YOUR SERVER · ${filteredNavidromeTracks.size}"
                                else -> "ALL SONGS · ${filteredNavidromeTracks.size}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(filteredNavidromeTracks, key = { "navidrome-${it.id}" }) { track ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { playNavidromeTrack(track) },
                            shape = RoundedCornerShape(18.dp),
                            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = AppPalette.Surface),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                MusicArtwork(
                                    id = track.id,
                                    imageUrl = activeNavidromeConfig?.let { config -> navidromeCoverArtUrl(config, track.coverArtId) },
                                    modifier = Modifier.size(58.dp),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        listOf(track.artist, track.album, track.year.takeIf { it > 0 }?.toString(), track.genre.takeIf { it.isNotBlank() })
                                            .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Navidrome server" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Text(formatMusicTime(track.durationMs), style = MaterialTheme.typography.labelSmall)
                                IconButton(onClick = { toggleNavidromeFavorite(track) }, enabled = favoriteBusyId == null) {
                                    Icon(
                                        if (track.isStarred) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                        contentDescription = if (track.isStarred) "Remove from favorites" else "Add to favorites",
                                        tint = if (track.isStarred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { playNavidromeTrack(track) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play ${track.title}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
            if (musicSection == "Playlists") {
                item { Text("YOUR PLAYLISTS · ${playlists.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (playlists.isEmpty()) item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                        Text("Create a playlist, then choose it and tap the playlist icon beside a local track. AI DJ can curate one from your saved AI key.", Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
                items(playlists, key = { "playlist-${it.name}" }) { playlist ->
                    val isSelected = selectedPlaylist == playlist.name
                    Card(onClick = { selectedPlaylist = if (isSelected) null else playlist.name }) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MusicArtwork(id = playlist.name, modifier = Modifier.size(52.dp))
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${playlist.trackIds.size} tracks · stored only on this device", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = {
                                val playable = playlist.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id && !it.localUri.isNullOrBlank() } }
                                if (playable.isEmpty()) status = "Add playable tracks to this playlist first."
                                else {
                                    val queue = playable.map { track -> MusicPlaybackItem(track.id, track.title, track.artist, track.localUri.orEmpty(), track.durationMs) }
                                    runWithNotificationPermission {
                                        service?.let { startServiceIfNeeded(); it.playQueue(queue, 0) } ?: run { status = "Player is still starting; try again." }
                                    }
                                }
                            }) { Icon(Icons.Default.PlayArrow, contentDescription = "Play ${playlist.name}") }
                        }
                    }
                }
                val selected = playlists.firstOrNull { it.name == selectedPlaylist }
                item { Text(if (selected == null) "ON-DEVICE LIBRARY · ${tracks.count { !it.localUri.isNullOrBlank() }}" else "${selected.name.uppercase()} · ${selected.trackIds.size} TRACKS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (musicSection == "Internet songs" && kikusanResults.isNotEmpty()) {
                item { Text("KIKUSAN · YOUTUBE MUSIC · ${kikusanResults.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(kikusanResults, key = { "kikusan-${it.videoId}" }) { track ->
                    Card {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MusicArtwork(id = track.videoId, fetchYouTubeThumbnail = true, modifier = Modifier.size(54.dp))
                            Column(Modifier.weight(1f)) {
                                Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(listOf(track.artist, track.album, track.duration).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = {
                                try {
                                    val base = savedKikusanBaseUrl(context) ?: error("Save the Kikusan URL and gateway credentials in Settings first.")
                                    runWithNotificationPermission {
                                        service?.let {
                                            startServiceIfNeeded()
                                            it.playQueue(listOf(MusicPlaybackItem("kikusan-${track.videoId}", track.title, track.artist, kikusanPreviewUrl(base, track.videoId), parseKikusanDurationMs(track.duration), kikusanPlaybackHeaders(context))), 0)
                                        } ?: run { status = "Player is still starting; try again in a moment." }
                                    }
                                } catch (e: Exception) { status = e.message ?: "Could not play this Kikusan stream." }
                            }) { Icon(Icons.Default.PlayArrow, contentDescription = "Stream from Kikusan") }
                            IconButton(onClick = {
                                if (downloadingKikusanId != null) return@IconButton
                                downloadingKikusanId = track.videoId
                                scope.launch {
                                    try {
                                        val base = savedKikusanBaseUrl(context) ?: error("Save the Kikusan URL and gateway credentials in Settings first.")
                                        val jobId = queueDownloadToKikusan(context, base, track)
                                        status = "Queued on Kikusan (job ${jobId.take(8)}…). Waiting for its single download worker…"
                                        waitForKikusanQueueJob(context, base, jobId) { job ->
                                            status = when (job.state) {
                                                "downloading" -> "Kikusan is downloading ${job.progress.toInt().coerceIn(0, 100)}%…"
                                                else -> "Kikusan download is queued…"
                                            }
                                        }
                                        status = "Download completed on your Kikusan music host. Audio was not sent to the Notepad server or saved by Notepad."
                                    } catch (e: Exception) { status = e.message ?: "Kikusan download failed." }
                                    finally { downloadingKikusanId = null }
                                }
                            }, enabled = downloadingKikusanId == null) {
                                if (downloadingKikusanId == track.videoId) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.Download, contentDescription = "Queue download on Kikusan host")
                            }
                        }
                    }
                }
            }
            if (musicSection == "Internet songs" && youtubeResults.isNotEmpty()) {
                item { Text("YOUTUBE MUSIC SEARCH · ${youtubeResults.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(youtubeResults, key = { "youtube-${it.videoId}" }) { result ->
                    Card(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, youTubeMusicWatchUri(result.videoId))) }
                            .onFailure { status = "Could not open YouTube Music. Check that a browser or YouTube Music app is installed." }
                    }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MusicArtwork(id = result.videoId, fetchYouTubeThumbnail = true, modifier = Modifier.size(54.dp))
                            Column(Modifier.weight(1f)) {
                                Text(result.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(result.channel, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                            Icon(Icons.Default.PlayArrow, contentDescription = "Open in YouTube Music")
                        }
                    }
                }
            }
            if (musicSection == "Internet songs" && searchResults.isNotEmpty()) {
                item { Text("DEEZER PREVIEWS · ${searchResults.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(searchResults, key = { "deezer-${it.id}" }) { result ->
                    val alreadySaved = tracks.any { it.id == "deezer-${result.id}" && !it.localUri.isNullOrBlank() }
                    Card {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MusicArtwork(id = result.id, imageUrl = result.coverUrl, modifier = Modifier.size(54.dp))
                            Column(Modifier.weight(1f)) {
                                Text(result.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(listOf(result.artist, result.album).filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { playSearchResults(searchResults.indexOf(result)) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play preview")
                            }
                            IconButton(
                                enabled = !alreadySaved,
                                onClick = {
                                    status = "Saving 30-second preview on this device…"
                                    scope.launch {
                                        try {
                                            val track = saveDeezerPreview(context, result)
                                            db.musicTracks().put(track)
                                            status = "Preview saved on this device."
                                        } catch (e: Exception) {
                                            status = e.message ?: "Could not save this preview."
                                        }
                                    }
                                },
                            ) {
                                Icon(Icons.Default.Download, contentDescription = if (alreadySaved) "Preview saved" else "Save preview on device")
                            }
                        }
                    }
                }
            }
            if (musicSection != "Home" && musicSection != "Playlists" && openTrackResults.isNotEmpty()) {
                item { Text("OPEN-LICENSE FULL TRACKS · ${openTrackResults.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(openTrackResults, key = { "commons-${it.pageId}" }) { result ->
                    val alreadySaved = tracks.any { it.id == "commons-${result.pageId}" && !it.localUri.isNullOrBlank() }
                    Card {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(result.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                            Text(result.artist.ifBlank { "Creator not listed" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Text("License: ${result.license}${result.licenseUrl.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Source: ${result.pageUrl}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Attribution: ${result.attribution}", maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Button(
                                enabled = !alreadySaved,
                                onClick = {
                                    status = "Downloading open-license track to this device…"
                                    scope.launch {
                                        try {
                                            val track = downloadWikimediaAudio(context, result)
                                            db.musicTracks().put(track)
                                            if (musicSection == "Random playlists" && randomPlaylistName.isNotBlank()) {
                                                playlists = playlists.map { playlist -> if (playlist.name == randomPlaylistName && track.id !in playlist.trackIds) playlist.copy(trackIds = playlist.trackIds + track.id) else playlist }
                                                saveMusicPlaylists(context, playlists)
                                            }
                                            status = if (musicSection == "Random playlists") "Saved on this device and added to $randomPlaylistName. Metadata only syncs to Notepad." else "Full track downloaded on this device. Attribution and license saved."
                                        } catch (e: Exception) {
                                            status = e.message ?: "Could not download this track."
                                        }
                                    }
                                },
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (alreadySaved) "Downloaded" else "Download full track")
                            }
                        }
                    }
                }
            }
            if (musicSection == "Playlists") item { Text("ON-DEVICE LIBRARY · ${tracks.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (musicSection == "Playlists" && tracks.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                        Text("Search for a preview or add audio from your device.", Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
            }
            if (musicSection == "Playlists") items(tracks, key = { "local-${it.id}" }) { track ->
                val available = !track.localUri.isNullOrBlank()
                Card(modifier = Modifier.fillMaxWidth().clickable { playLocalTrack(track) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MusicArtwork(id = track.id, modifier = Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { if (available) "On this device" else "Metadata only · add audio to play" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (track.license.isNotBlank()) {
                                Text("${track.license} · ${track.attribution}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(formatMusicTime(track.durationMs), style = MaterialTheme.typography.labelSmall)
                        IconButton(onClick = {
                            val targetName = selectedPlaylist ?: playlists.firstOrNull()?.name
                            if (targetName == null) status = "Create a playlist first."
                            else {
                                playlists = playlists.map { playlist ->
                                    if (playlist.name == targetName && track.id !in playlist.trackIds) playlist.copy(trackIds = playlist.trackIds + track.id) else playlist
                                }
                                saveMusicPlaylists(context, playlists)
                                selectedPlaylist = targetName
                                status = "Added ${track.title} to $targetName."
                            }
                        }, enabled = playlists.isNotEmpty()) { Icon(Icons.Default.PlaylistAdd, contentDescription = "Add ${track.title} to selected playlist") }
                        IconButton(onClick = { playLocalTrack(track) }, enabled = available || service != null) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play ${track.title}")
                        }
                    }
                }
            }
        }
        NavigationBar(containerColor = AppPalette.Surface, tonalElevation = 0.dp) {
            val activeItemForNav = service?.currentItem
            listOf("Home", "Browse", "Playlists", "Discover", "Now Playing").forEach { destination ->
                val selected = when (destination) {
                    "Home" -> musicSection == "Home" && libraryView != "Albums"
                    "Browse" -> musicSection == "Home" && libraryView == "Albums"
                    "Playlists" -> musicSection == "Playlists"
                    "Discover" -> musicSection == "Internet songs" || musicSection == "Random playlists"
                    else -> showNowPlaying
                }
                NavigationBarItem(
                    selected = selected,
                    onClick = {
                        when (destination) {
                            "Home" -> { musicSection = "Home"; showNowPlaying = false }
                            "Browse" -> { musicSection = "Home"; libraryView = "Albums"; showNowPlaying = false }
                            "Playlists" -> { musicSection = "Playlists"; showNowPlaying = false }
                            "Discover" -> { musicSection = "Internet songs"; showNowPlaying = false }
                            else -> if (activeItemForNav != null) showNowPlaying = true else status = "Start a track to open Now Playing."
                        }
                    },
                    icon = {
                        Icon(
                            when (destination) {
                                "Home" -> Icons.Default.MusicNote
                                "Browse" -> Icons.Default.Search
                                "Playlists" -> Icons.Default.PlaylistAdd
                                "Discover" -> Icons.Default.AutoAwesome
                                else -> if (service?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow
                            },
                            contentDescription = destination,
                        )
                    },
                    label = { Text(destination, maxLines = 1) },
                    alwaysShowLabel = false,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AppPalette.Accent,
                        indicatorColor = AppPalette.AccentContainer,
                    ),
                )
            }
        }
    }
    if (showNowPlaying && activeItem != null) {
        Dialog(onDismissRequest = { showNowPlaying = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = AppPalette.Background,
            ) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showNowPlaying = false }) { Icon(Icons.Default.Close, "Close player") }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, color = AppPalette.Accent, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                            Text("${service?.queuePosition ?: 0} of ${service?.queueCount ?: 0}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { service?.skip(1) }) { Icon(Icons.Default.SkipNext, "Next track") }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        MusicArtwork(
                            id = activeItem.id,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(30.dp)),
                        )
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(activeItem.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(activeItem.artist.ifBlank { "On-device playback" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LinearProgressIndicator(
                                progress = { if (activeItem.durationMs > 0L) (service?.positionMs ?: 0L).toFloat().div(activeItem.durationMs).coerceIn(0f, 1f) else 0f },
                                modifier = Modifier.fillMaxWidth(),
                                color = AppPalette.Accent,
                                trackColor = AppPalette.SurfaceElevated,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(formatMusicTime(service?.positionMs ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatMusicTime(activeItem.durationMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { service?.skip(-1) }) { Icon(Icons.Default.SkipPrevious, "Previous track", modifier = Modifier.size(34.dp)) }
                            Surface(
                                modifier = Modifier.size(72.dp).clip(CircleShape).clickable(enabled = service?.isPreparing != true) { service?.togglePlayback() },
                                shape = CircleShape,
                                color = AppPalette.Accent,
                                contentColor = AppPalette.OnAccent,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(if (service?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause", modifier = Modifier.size(38.dp))
                                }
                            }
                            IconButton(onClick = { service?.skip(1) }) { Icon(Icons.Default.SkipNext, "Next track", modifier = Modifier.size(34.dp)) }
                        }
                    }
                    Text("Playback stays connected to your local and Navidrome library", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private suspend fun extractMusicTrack(context: Context, uri: Uri): MusicTrack {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)
    require(mime == null || mime.startsWith("audio/", ignoreCase = true)) { "Not an audio file" }
    var name = uri.lastPathSegment?.substringAfterLast('/')?.substringBefore('?').orEmpty()
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) name = cursor.getString(0).orEmpty().ifBlank { name }
        }
    }
    val fallbackTitle = name.substringAfterLast(':').substringBeforeLast('.').ifBlank { "Unknown track" }
    val retriever = MediaMetadataRetriever()
    var title = fallbackTitle
    var artist = ""
    var album = ""
    var duration = 0L
    try {
        retriever.setDataSource(context, uri)
        title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.ifBlank { fallbackTitle } ?: fallbackTitle
        artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty()
        album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty()
        duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    } catch (_: Exception) {
        // Keep a usable filename-only entry if the container has no readable tags.
    } finally {
        runCatching { retriever.release() }
    }
    val safeDuration = duration.coerceAtMost(86_400_000L)
    val key = listOf(title.take(300), artist.take(300), album.take(300), safeDuration.toString()).joinToString("\u0000").lowercase().toByteArray()
    val id = MessageDigest.getInstance("SHA-256").digest(key).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    return MusicTrack(id, uri.toString(), title.take(300), artist.take(300), album.take(300), safeDuration, System.currentTimeMillis())
}

@Composable
private fun MusicSectionPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) AppPalette.Accent else AppPalette.SurfaceElevated,
        contentColor = if (selected) AppPalette.OnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun MusicSourcePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) AppPalette.Accent else AppPalette.SurfaceElevated,
        contentColor = if (selected) AppPalette.OnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun MusicArtwork(
    id: String,
    imageUrl: String? = null,
    fetchYouTubeThumbnail: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = when ((id.hashCode() and Int.MAX_VALUE) % 4) {
        0 -> listOf(Color(0xFF276749), Color(0xFF102A20))
        1 -> listOf(Color(0xFF6952A3), Color(0xFF2D2447))
        2 -> listOf(Color(0xFFB76E3E), Color(0xFF492E24))
        else -> listOf(Color(0xFF287A83), Color(0xFF17383C))
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(26.dp))
        val resolvedImage = imageUrl ?: if (fetchYouTubeThumbnail) "https://i.ytimg.com/vi/${Uri.encode(id)}/hqdefault.jpg" else null
        if (resolvedImage != null) {
            AsyncImage(
                model = resolvedImage,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

private fun formatMusicTime(value: Long): String {
    val seconds = (value / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

private fun parseKikusanDurationMs(value: String): Long {
    val parts = value.split(':').map { it.toLongOrNull() ?: return 0L }
    if (parts.size !in 2..3 || parts.any { it !in 0..86_400 }) return 0L
    val seconds = when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3_600 + parts[1] * 60 + parts[2]
        else -> return 0L
    }
    return seconds.coerceIn(0, 86_400) * 1_000
}
