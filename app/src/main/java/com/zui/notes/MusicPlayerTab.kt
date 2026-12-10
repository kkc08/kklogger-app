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
import com.mossmusic.app.model.DiscoverSource
import com.mossmusic.app.model.Track as DesignTrack
import com.mossmusic.app.ui.IntegratedMusicApp
import com.mossmusic.app.ui.MusicDesignActions
import com.mossmusic.app.ui.theme.MossColors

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

private fun MusicTrack.toDesignTrack() = com.mossmusic.app.model.Track(
    id = "local:$id",
    title = title,
    artist = artist,
    album = album.ifBlank { "On this device" },
    albumId = "local-album:${album.ifBlank { "Unknown" }}:${artist.ifBlank { "Unknown" }}".lowercase(),
    durationSeconds = (durationMs / 1_000L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    genre = license.ifBlank { "On device" },
    addedDaysAgo = ((System.currentTimeMillis() - addedAt).coerceAtLeast(0L) / 86_400_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    artworkSeed = (id.hashCode() and Int.MAX_VALUE),
)

private fun NavidromeTrack.toDesignTrack(config: NavidromeConfig? = null) = com.mossmusic.app.model.Track(
    id = "nav:$id",
    title = title,
    artist = artist,
    album = album.ifBlank { "Unknown album" },
    albumId = "nav-album:${album.ifBlank { "Unknown" }}:${artist.ifBlank { "Unknown" }}".lowercase(),
    durationSeconds = (durationMs / 1_000L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    genre = genre.ifBlank { "Unknown genre" },
    addedDaysAgo = ((System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L) / 86_400_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
    artworkSeed = (id.hashCode() and Int.MAX_VALUE),
    artworkUrl = config?.let { navidromeCoverArtUrl(it, coverArtId) }.orEmpty(),
)

private fun MusicPlaylist.toDesignPlaylist() = com.mossmusic.app.model.LocalPlaylist(
    id = "playlist:${name.trim().lowercase()}",
    name = name,
    description = "Stored on this device",
    trackIds = trackIds.map { id -> if (id.startsWith("navidrome:")) "nav:${id.removePrefix("navidrome:")}" else "local:$id" },
    artworkSeed = name.hashCode() and Int.MAX_VALUE,
)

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
    var navidromeBaseUrl by remember(context) { mutableStateOf(NAVIDROME_SERVER_URL) }
    var navidromeUsername by remember(context) { mutableStateOf(storedNavidrome?.username.orEmpty()) }
    var navidromePassword by remember { mutableStateOf("") }
    var navidromeConnected by remember(context) { mutableStateOf(storedNavidrome != null) }
    var navidromeConfigRevision by remember { mutableStateOf(0) }
    var editingNavidrome by remember(context) { mutableStateOf(storedNavidrome == null) }
    var navidromeTracks by remember { mutableStateOf<List<NavidromeTrack>>(emptyList()) }
    var navidromeLoading by remember { mutableStateOf(false) }
    var navidromeLibraryLoaded by remember { mutableStateOf(false) }
    var navidromeStatus by remember { mutableStateOf("") }
    var favoriteBusyId by remember { mutableStateOf<String?>(null) }
    var musicSection by remember { mutableStateOf("Home") }
    var playlists by remember(context) { mutableStateOf(loadMusicPlaylists(context)) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var randomPlaylistName by remember { mutableStateOf("") }
    var djBusy by remember { mutableStateOf(false) }
    var localFavoriteIds by remember(context) {
        mutableStateOf(context.getSharedPreferences("music_favorites", Context.MODE_PRIVATE).getStringSet("ids", emptySet())?.toSet().orEmpty())
    }
    var pendingPlayback by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingPlayback?.invoke()
        pendingPlayback = null
        if (!granted) status = "Playback started, but allow notifications for lock-screen controls."
    }

    LaunchedEffect(context) {
        withContext(Dispatchers.IO) { clearLegacyKikusanCredentials(context) }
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

    fun connectNavidrome(serverUrl: String = NAVIDROME_SERVER_URL, username: String = navidromeUsername, enteredPassword: String = navidromePassword) {
        if (navidromeLoading) return
        val cleanUsername = username.trim()
        if (cleanUsername.isBlank() || enteredPassword.isBlank()) {
            navidromeStatus = "Enter your Navidrome username and password."
            return
        }
        navidromeLoading = true
        navidromeStatus = "Checking your Navidrome login…"
        scope.launch {
            try {
                val fixedUrl = serverUrl.trimEnd('/')
                require(fixedUrl == NAVIDROME_SERVER_URL) { "This app build is configured for its bundled Navidrome server address." }
                val candidate = NavidromeConfig(NAVIDROME_SERVER_URL, cleanUsername, enteredPassword)
                testNavidromeConnection(candidate)
                saveNavidromeConfig(context, NAVIDROME_SERVER_URL, cleanUsername, enteredPassword)
                navidromeBaseUrl = NAVIDROME_SERVER_URL
                navidromeUsername = cleanUsername
                navidromePassword = ""
                navidromeConnected = true
                navidromeConfigRevision++
                editingNavidrome = false
                navidromeLibraryLoaded = false
                navidromeStatus = "Login successful. Loading your library…"
                navidromeLoading = false
                refreshNavidromeLibrary()
            } catch (e: kotlinx.coroutines.CancellationException) {
                navidromeLoading = false
                throw e
            } catch (e: Exception) {
                navidromeLoading = false
                navidromeConnected = false
                editingNavidrome = true
                navidromeStatus = e.message ?: "Could not log in to Navidrome. Check your username and password."
            }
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

    fun performDesignSearch(source: com.mossmusic.app.model.DiscoverSource, rawQuery: String) {
        val sourceName = when (source) {
            com.mossmusic.app.model.DiscoverSource.Deezer -> "Deezer previews"
            com.mossmusic.app.model.DiscoverSource.OpenLicense -> "Open-license tracks"
            com.mossmusic.app.model.DiscoverSource.YouTubeMusic -> "YouTube Music"
            com.mossmusic.app.model.DiscoverSource.Kikusan -> "Kikusan YT Music"
            com.mossmusic.app.model.DiscoverSource.DiscoveryMix -> "Open-license tracks"
        }
        searchSource = sourceName
        musicSection = if (source == com.mossmusic.app.model.DiscoverSource.DiscoveryMix) "Random playlists" else "Internet songs"
        if (searching) return
        val randomMode = source == com.mossmusic.app.model.DiscoverSource.DiscoveryMix
        val randomQuery = if (randomMode) listOf("jazz instrumental", "classical piano", "ambient electronic", "folk acoustic", "nature sounds").random() else ""
        val requestQuery = if (randomMode) rawQuery.trim().ifBlank { randomQuery } + " ${listOf("music", "instrumental", "live", "acoustic").random()}" else rawQuery.trim()
        if (requestQuery.isBlank()) { status = "Enter a song, artist, or album to search."; return }
        if (randomMode) {
            val name = "Discovery · ${requestQuery.take(40)}"
            if (playlists.none { it.name == name }) {
                playlists = playlists + MusicPlaylist(name, emptyList())
                saveMusicPlaylists(context, playlists)
            }
            randomPlaylistName = name
        }
        searching = true
        status = if (randomMode) "Discovering an open-license mix for $requestQuery…" else "Searching ${source.label}…"
        scope.launch {
            try {
                searchResults = emptyList()
                openTrackResults = emptyList()
                youtubeResults = emptyList()
                kikusanResults = emptyList()
                when (source) {
                    com.mossmusic.app.model.DiscoverSource.Kikusan -> {
                        val baseUrl = savedKikusanBaseUrl(context) ?: error("Log in to Navidrome first. Kikusan uses the same login.")
                        kikusanResults = searchKikusan(context, baseUrl, requestQuery)
                        status = if (kikusanResults.isEmpty()) "No Kikusan YouTube Music results found." else "${kikusanResults.size} results. Playback streams from Kikusan; queued downloads stay on that host."
                    }
                    com.mossmusic.app.model.DiscoverSource.OpenLicense, com.mossmusic.app.model.DiscoverSource.DiscoveryMix -> {
                        openTrackResults = searchWikimediaAudio(requestQuery)
                        status = if (openTrackResults.isEmpty()) "No matching open-license tracks found. Try another mood or search." else "${openTrackResults.size} open-license tracks found. License and attribution are shown on each result."
                    }
                    com.mossmusic.app.model.DiscoverSource.YouTubeMusic -> {
                        val key = youtubeKeyStore?.get().orEmpty()
                        check(key.isNotBlank()) { "Save your YouTube Data API key below before searching." }
                        youtubeResults = searchYouTubeMusic(requestQuery, key)
                        status = if (youtubeResults.isEmpty()) "No YouTube music-category videos found." else "${youtubeResults.size} results. Full playback opens in YouTube Music; this app does not download that audio."
                    }
                    com.mossmusic.app.model.DiscoverSource.Deezer -> {
                        searchResults = searchDeezerTracks(requestQuery)
                        status = if (searchResults.isEmpty()) "No preview tracks found." else "${searchResults.size} Deezer previews found. Playback is limited to 30 seconds."
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Music search failed."
            } finally {
                searching = false
            }
        }
    }

    fun queueKikusanDownload(track: com.mossmusic.app.model.Track) {
        val result = kikusanResults.firstOrNull { it.videoId == track.id.removePrefix("kikusan:") }
        val baseUrl = savedKikusanBaseUrl(context)
        if (result == null || baseUrl == null) {
            status = "Log in to Navidrome and search Kikusan again before queueing a download."
            return
        }
        if (downloadingKikusanId != null) {
            status = "A Kikusan download is already being queued or processed."
            return
        }
        downloadingKikusanId = result.videoId
        status = "Submitting ${result.title} to the Kikusan download queue…"
        scope.launch {
            try {
                val jobId = queueDownloadToKikusan(context, baseUrl, result)
                status = "Download queued on Kikusan. Waiting for its host-side queue…"
                waitForKikusanQueueJob(context, baseUrl, jobId) { update ->
                    val percent = update.progress.coerceIn(0.0, 100.0).toInt()
                    status = when (update.state) {
                        "completed" -> "Kikusan finished downloading ${result.title} on the host."
                        "failed" -> update.error ?: "Kikusan could not download ${result.title}."
                        else -> "Kikusan download ${update.state}: $percent%"
                    }
                }
                status = "Kikusan finished downloading ${result.title} on the host."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Could not queue this download on Kikusan."
            } finally {
                downloadingKikusanId = null
            }
        }
    }

    fun createAiDjPlaylist() {
        if (online == null || djBusy) return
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
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "AI DJ could not create a playlist."
            } finally {
                djBusy = false
            }
        }
    }

    fun playDesignQueue(source: List<com.mossmusic.app.model.Track>, selected: com.mossmusic.app.model.Track) {
        val config = loadNavidromeConfig(context)
        fun playbackItem(track: com.mossmusic.app.model.Track): MusicPlaybackItem? = when {
            track.id.startsWith("local:") -> tracks.firstOrNull { it.id == track.id.removePrefix("local:") }?.let { local ->
                local.localUri?.takeIf { it.isNotBlank() }?.let { uri -> MusicPlaybackItem(local.id, local.title, local.artist, uri, local.durationMs) }
            }
            track.id.startsWith("nav:") -> {
                val navTrack = navidromeTracks.firstOrNull { it.id == track.id.removePrefix("nav:") }
                if (navTrack == null || config == null) null else MusicPlaybackItem(
                    id = "navidrome-${navTrack.id}", title = navTrack.title, artist = navTrack.artist,
                    uri = navidromeStreamUrl(config, navTrack.id), durationMs = navTrack.durationMs,
                )
            }
            track.id.startsWith("deezer:") -> searchResults.firstOrNull { it.id == track.id.removePrefix("deezer:") }?.let { result ->
                MusicPlaybackItem("deezer-${result.id}", result.title, result.artist, result.previewUrl, result.durationMs)
            }
            track.id.startsWith("kikusan:") -> {
                val result = kikusanResults.firstOrNull { it.videoId == track.id.removePrefix("kikusan:") }
                val base = savedKikusanBaseUrl(context)
                if (result == null || base == null) null else MusicPlaybackItem(
                    id = "kikusan-${result.videoId}", title = result.title, artist = result.artist,
                    uri = kikusanPreviewUrl(base, result.videoId), durationMs = parseKikusanDurationMs(result.duration),
                    headers = kikusanPlaybackHeaders(context),
                )
            }
            else -> null
        }
        val prepared = source.mapNotNull { playbackItem(it) }
        val selectedItem = playbackItem(selected)
        val startAt = prepared.indexOfFirst { it.id == selectedItem?.id }
        if (startAt < 0) {
            status = if (selected.id.startsWith("youtube:")) "YouTube Music results open in the YouTube Music app; they are not streamed here." else "This item has no playable audio on this device yet."
            return
        }
        runWithNotificationPermission {
            service?.let { startServiceIfNeeded(); it.playQueue(prepared, startAt) }
                ?: run { status = "Player is still starting; try again in a moment." }
        }
    }

    fun toggleDesignFavorite(track: com.mossmusic.app.model.Track) {
        if (track.id.startsWith("nav:")) {
            navidromeTracks.firstOrNull { it.id == track.id.removePrefix("nav:") }?.let(::toggleNavidromeFavorite)
        } else {
            val next = if (track.id in localFavoriteIds) localFavoriteIds - track.id else localFavoriteIds + track.id
            localFavoriteIds = next
            context.getSharedPreferences("music_favorites", Context.MODE_PRIVATE).edit().putStringSet("ids", next).apply()
        }
    }

    fun forgetNavidrome() {
        try {
            if (service?.currentItem?.id?.let { it.startsWith("navidrome-") || it.startsWith("kikusan-") } == true) service?.stopPlayback()
            forgetNavidromeConfig(context)
            navidromeConnected = false
            navidromeConfigRevision++
            editingNavidrome = true
            navidromeTracks = emptyList()
            navidromeLibraryLoaded = false
            navidromeBaseUrl = NAVIDROME_SERVER_URL
            navidromeUsername = ""
            navidromePassword = ""
            navidromeStatus = ""
        } catch (e: Exception) {
            navidromeStatus = e.message ?: "Could not remove the connection."
        }
    }

    fun downloadOpenLicenseTrack(track: com.mossmusic.app.model.Track) {
        val pageId = track.id.removePrefix("commons:").toLongOrNull() ?: return
        val result = openTrackResults.firstOrNull { it.pageId == pageId } ?: run {
            status = "Search for this open-license item again before downloading it."
            return
        }
        status = "Downloading open-license track to this device…"
        scope.launch {
            try {
                val saved = downloadWikimediaAudio(context, result)
                db.musicTracks().put(saved)
                if (musicSection == "Random playlists" && randomPlaylistName.isNotBlank()) {
                    playlists = playlists.map { p -> if (p.name == randomPlaylistName && saved.id !in p.trackIds) p.copy(trackIds = p.trackIds + saved.id) else p }
                    saveMusicPlaylists(context, playlists)
                }
                status = if (musicSection == "Random playlists") "Saved locally and added to $randomPlaylistName." else "Full track downloaded with license attribution."
            } catch (e: Exception) {
                status = e.message ?: "Could not download this track."
            }
        }
    }

    fun saveDeezerDesignTrack(track: com.mossmusic.app.model.Track, playlistName: String? = null) {
        val id = track.id.removePrefix("deezer:")
        val result = searchResults.firstOrNull { it.id == id } ?: service?.currentItem?.takeIf { it.id == "deezer-$id" }?.let { item ->
            DeezerTrackResult(id, item.title, item.artist, track.album, item.uri, item.durationMs, "")
        } ?: run {
            status = "Search for this Deezer preview again before saving it."
            return
        }
        status = "Saving the 30-second preview on this device…"
        scope.launch {
            try {
                val saved = saveDeezerPreview(context, result)
                db.musicTracks().put(saved)
                if (playlistName != null) {
                    playlists = playlists.map { p -> if (p.name == playlistName && saved.id !in p.trackIds) p.copy(trackIds = p.trackIds + saved.id) else p }
                    saveMusicPlaylists(context, playlists)
                    status = "Preview saved and added to $playlistName."
                } else status = "Preview saved on this device."
            } catch (e: Exception) {
                status = e.message ?: "Could not save this preview."
            }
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
    LaunchedEffect(service?.playbackError) {
        val error = service?.playbackError.orEmpty()
        if (error.isNotBlank()) status = error
    }

    val designLocalTracks = tracks.map(MusicTrack::toDesignTrack)
    val navidromeArtworkConfig = remember(context, navidromeConfigRevision) { loadNavidromeConfig(context) }
    val designServerTracks = remember(navidromeTracks, navidromeConfigRevision) {
        navidromeTracks.map { it.toDesignTrack(navidromeArtworkConfig) }
    }
    val designLibraryTracks = (designServerTracks + designLocalTracks).distinctBy { it.id }
    val designPlaylists = playlists.map(MusicPlaylist::toDesignPlaylist)
    val designFavorites = localFavoriteIds + navidromeTracks.filter { it.isStarred }.map { "nav:${it.id}" }
    val designDiscoveryResults: List<DesignTrack> = when (searchSource) {
        "Deezer previews" -> searchResults.map { result -> DesignTrack(
            id = "deezer:${result.id}", title = result.title, artist = result.artist, album = result.album.ifBlank { "Deezer" },
            albumId = "deezer:${result.album}", durationSeconds = 30, genre = "Preview", addedDaysAgo = 0,
            artworkSeed = result.id.hashCode() and Int.MAX_VALUE,
        ) }
        "YouTube Music" -> youtubeResults.map { result -> DesignTrack(
            id = "youtube:${result.videoId}", title = result.title, artist = result.channel, album = "YouTube Music",
            albumId = "youtube:${result.channel}", durationSeconds = 0, genre = "Music", addedDaysAgo = 0,
            artworkSeed = result.videoId.hashCode() and Int.MAX_VALUE,
        ) }
        "Kikusan YT Music" -> kikusanResults.map { result -> DesignTrack(
            id = "kikusan:${result.videoId}", title = result.title, artist = result.artist, album = result.album.ifBlank { "Kikusan YT Music" },
            albumId = "kikusan:${result.album}", durationSeconds = (parseKikusanDurationMs(result.duration) / 1_000L).toInt(),
            genre = "YouTube Music", addedDaysAgo = 0, artworkSeed = result.videoId.hashCode() and Int.MAX_VALUE,
        ) }
        else -> openTrackResults.map { result -> DesignTrack(
            id = "commons:${result.pageId}", title = result.title, artist = result.artist.ifBlank { "Creator not listed" },
            album = result.license.ifBlank { "Open-license audio" }, albumId = "commons:${result.license}", durationSeconds = 0,
            genre = result.license.ifBlank { "Open license" }, addedDaysAgo = 0, artworkSeed = result.pageId.hashCode() and Int.MAX_VALUE,
            licenseUrl = result.licenseUrl, attribution = result.attribution, sourceUrl = result.pageUrl,
        ) }
    }
    val currentDesignTrack = service?.currentItem?.let { item ->
        when {
            item.id.startsWith("navidrome-") -> navidromeTracks.firstOrNull { it.id == item.id.removePrefix("navidrome-") }?.toDesignTrack(navidromeArtworkConfig)
            item.id.startsWith("deezer-") -> tracks.firstOrNull { it.id == item.id }?.toDesignTrack() ?: searchResults.firstOrNull { it.id == item.id.removePrefix("deezer-") }?.let { result ->
                DesignTrack("deezer:${result.id}", result.title, result.artist, result.album.ifBlank { "Deezer" }, "deezer:${result.album}", 30, "Preview", 0, result.id.hashCode() and Int.MAX_VALUE)
            }
            item.id.startsWith("kikusan-") -> kikusanResults.firstOrNull { it.videoId == item.id.removePrefix("kikusan-") }?.let { result ->
                DesignTrack("kikusan:${result.videoId}", result.title, result.artist, result.album, "kikusan:${result.album}", (item.durationMs / 1_000L).toInt(), "YouTube Music", 0, result.videoId.hashCode() and Int.MAX_VALUE)
            }
            else -> tracks.firstOrNull { it.id == item.id }?.toDesignTrack() ?: DesignTrack(
                id = "local:${item.id}", title = item.title, artist = item.artist, album = "On this device", albumId = "local:unknown",
                durationSeconds = (item.durationMs / 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), genre = "On device", addedDaysAgo = 0,
                artworkSeed = item.id.hashCode() and Int.MAX_VALUE,
            )
        }
    }
    val serverSummary = when {
        !navidromeConnected && navidromeStatus.isNotBlank() -> navidromeStatus
        !navidromeConnected -> "Not connected"
        navidromeStatus.isNotBlank() -> navidromeStatus
        navidromeLoading -> "Connecting and loading your library…"
        else -> "Connected · ${navidromeTracks.size} tracks"
    }
    val currentDuration = service?.currentItem?.durationMs ?: 0L
    val currentProgress = if (currentDuration > 0L) (service?.positionMs ?: 0L).toFloat() / currentDuration.toFloat() else 0f
    val queueLabel = if ((service?.queueCount ?: 0) > 0) "${service?.queuePosition ?: 1} of ${service?.queueCount ?: 1}" else "1 of 1"

    IntegratedMusicApp(
        tracks = designLibraryTracks,
        localTracks = designLocalTracks,
        favoriteIds = designFavorites,
        playlists = designPlaylists,
        serverConnected = navidromeConnected && !editingNavidrome,
        serverStatus = serverSummary,
        serverUrl = navidromeBaseUrl,
        serverUsername = navidromeUsername,
        serverRefreshing = navidromeLoading,
        discoveryResults = designDiscoveryResults,
        discoverySearching = searching,
        discoveryStatus = status.ifBlank { navidromeStatus },
        statusMessage = status,
        currentTrack = currentDesignTrack,
        isPlaying = service?.isPlaying == true,
        queuePosition = queueLabel,
        progress = currentProgress,
        aiDjBusy = djBusy,
        providerSettings = {
            if (searchSource == "YouTube Music") Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = youtubeKeyInput,
                    onValueChange = { youtubeKeyInput = it.take(256) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("YouTube Data API key") },
                    supportingText = { Text("Searches official music-category videos. The key is encrypted on this phone; playback opens YouTube Music or a browser.") },
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        try { youtubeKeyStore?.save(youtubeKeyInput) ?: error("Secure key storage is unavailable."); status = "YouTube API key saved securely on this phone." }
                        catch (e: Exception) { status = e.message ?: "Could not save the YouTube API key." }
                    }, enabled = youtubeKeyInput.isNotBlank()) { Text("Save key") }
                    TextButton(onClick = {
                        try { youtubeKeyStore?.remove(); youtubeKeyInput = ""; status = "YouTube API key removed from this phone." }
                        catch (e: Exception) { status = e.message ?: "Could not remove the YouTube API key." }
                    }, enabled = youtubeKeyInput.isNotBlank()) { Text("Clear") }
                }
            }
        },
        actions = MusicDesignActions(
            onPlayTrack = { track, queue -> playDesignQueue(queue, track) },
            onPlayQueue = { queue, shuffle ->
                val ordered = if (shuffle) queue.shuffled() else queue
                ordered.firstOrNull()?.let { playDesignQueue(ordered, it) } ?: run { status = "There are no tracks to play yet." }
            },
            onFavorite = ::toggleDesignFavorite,
            onConnectServer = { url, username, password -> connectNavidrome(url, username, password) },
            onRefreshServer = ::refreshNavidromeLibrary,
            onForgetServer = ::forgetNavidrome,
            onSearch = ::performDesignSearch,
            onDiscoverSourceChanged = { source ->
                searchSource = when (source) {
                    DiscoverSource.Deezer -> "Deezer previews"
                    DiscoverSource.OpenLicense, DiscoverSource.DiscoveryMix -> "Open-license tracks"
                    DiscoverSource.YouTubeMusic -> "YouTube Music"
                    DiscoverSource.Kikusan -> "Kikusan YT Music"
                }
                musicSection = if (source == DiscoverSource.DiscoveryMix) "Random playlists" else "Internet songs"
                searchResults = emptyList(); openTrackResults = emptyList(); youtubeResults = emptyList(); kikusanResults = emptyList()
                status = ""
            },
            onDiscoverAction = { track, source ->
                when (source) {
                    DiscoverSource.Deezer -> saveDeezerDesignTrack(track)
                    DiscoverSource.OpenLicense, DiscoverSource.DiscoveryMix -> downloadOpenLicenseTrack(track)
                    DiscoverSource.YouTubeMusic -> try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, youTubeMusicWatchUri(track.id.removePrefix("youtube:"))))
                    } catch (_: Exception) { status = "Could not open YouTube Music. Check that a browser or YouTube Music app is installed." }
                    DiscoverSource.Kikusan -> queueKikusanDownload(track)
                }
            },
            onCreatePlaylist = { name ->
                val cleaned = name.trim().take(80)
                if (cleaned.isNotBlank() && playlists.none { it.name.equals(cleaned, true) }) {
                    playlists = playlists + MusicPlaylist(cleaned, emptyList())
                    saveMusicPlaylists(context, playlists)
                    status = "Created $cleaned on this device."
                } else if (cleaned.isNotBlank()) status = "A playlist with that name already exists."
            },
            onAddTracks = { playlistId, ids ->
                val targetName = designPlaylists.firstOrNull { it.id == playlistId }?.name
                if (targetName == null) status = "This playlist is no longer available."
                else {
                    val additions = ids.mapNotNull { id -> when {
                        id.startsWith("local:") -> id.removePrefix("local:")
                        id.startsWith("nav:") -> "navidrome:${id.removePrefix("nav:")}"
                        else -> null
                    } }
                    val deezerIds = ids.filter { it.startsWith("deezer:") }
                    if (additions.size != ids.size - deezerIds.size) status = "Save or download external tracks locally before adding them to a device playlist."
                    val updated = playlists.map { p -> if (p.name == targetName) p.copy(trackIds = (p.trackIds + additions).distinct()) else p }
                    playlists = updated
                    saveMusicPlaylists(context, updated)
                    if (additions.isNotEmpty()) status = "Added ${additions.size} track(s) to $targetName."
                    deezerIds.forEach { id ->
                        val designResult = designDiscoveryResults.firstOrNull { it.id == id } ?: currentDesignTrack?.takeIf { it.id == id }
                        if (designResult != null) saveDeezerDesignTrack(designResult, targetName)
                    }
                }
            },
            onPlayPlaylist = { playlist, shuffle ->
                val wanted = playlist.trackIds.mapNotNull { id -> designLibraryTracks.firstOrNull { it.id == id } }
                val ordered = if (shuffle) wanted.shuffled() else wanted
                ordered.firstOrNull()?.let { playDesignQueue(ordered, it) } ?: run { status = "Add playable tracks to this playlist first." }
            },
            onAddLocalAudio = { filePicker.launch(arrayOf("audio/*")) },
            onAiDj = if (online != null) ::createAiDjPlaylist else null,
            onPrevious = { service?.skip(-1) },
            onPlayPause = { service?.togglePlayback() },
            onNext = { service?.skip(1) },
            onSeek = { fraction -> if (currentDuration > 0L) service?.seekTo((currentDuration * fraction.coerceIn(0f, 1f)).toLong()) },
        ),
    )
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
