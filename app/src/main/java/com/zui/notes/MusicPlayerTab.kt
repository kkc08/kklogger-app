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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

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
    var searching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pendingPlayback by remember { mutableStateOf<(() -> Unit)?>(null) }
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

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.MusicNote, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text("On-device music", style = MaterialTheme.typography.titleLarge)
                        Text("Search, downloads, and playback run from this phone.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (online != null) Icon(Icons.Default.CloudSync, contentDescription = "Metadata syncs online")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = searchSource == "Deezer previews",
                        onClick = { searchSource = "Deezer previews" },
                        label = { Text("Deezer previews") },
                    )
                    FilterChip(
                        selected = searchSource == "Open-license tracks",
                        onClick = { searchSource = "Open-license tracks" },
                        label = { Text("Open-license tracks") },
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search songs or artists") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        if (query.isBlank()) return@Button
                        searching = true
                        status = if (searchSource == "Deezer previews") "Searching Deezer…" else "Searching open-license audio…"
                        scope.launch {
                            try {
                                if (searchSource == "Deezer previews") {
                                    searchResults = searchDeezerTracks(query)
                                    openTrackResults = emptyList()
                                    status = if (searchResults.isEmpty()) "No preview tracks found." else "${searchResults.size} preview tracks found."
                                } else {
                                    openTrackResults = searchWikimediaAudio(query)
                                    searchResults = emptyList()
                                    status = if (openTrackResults.isEmpty()) "No downloadable open-license tracks found." else "${openTrackResults.size} full-track downloads available."
                                }
                            } catch (e: Exception) {
                                status = e.message ?: "Music search failed."
                            } finally {
                                searching = false
                            }
                        }
                    }, enabled = !searching && query.isNotBlank()) {
                        if (searching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Search, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Search")
                    }
                    Button(onClick = { filePicker.launch(arrayOf("audio/*")) }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add local audio")
                    }
                }
                Text(
                    "Deezer offers 30-second previews. Open-license full tracks can be downloaded from Wikimedia Commons. Audio stays on this device; only metadata and license attribution sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val activeItem = service?.currentItem
        if (activeItem != null) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(16.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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

        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (online != null && (syncStatus?.startsWith("Sync failed") == true || syncStatus?.contains("Music metadata stays on this device") == true)) {
            Text(syncStatus.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (searchResults.isNotEmpty()) {
                item { Text("DEEZER PREVIEWS · ${searchResults.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(searchResults, key = { "deezer-${it.id}" }) { result ->
                    val alreadySaved = tracks.any { it.id == "deezer-${result.id}" && !it.localUri.isNullOrBlank() }
                    Card {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text(result.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            if (openTrackResults.isNotEmpty()) {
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
                                            status = "Full track downloaded on this device. Attribution and license saved."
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
            item { Text("ON-DEVICE LIBRARY · ${tracks.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (tracks.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                        Text("Search for a preview or add audio from your device.", Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
            }
            items(tracks, key = { "local-${it.id}" }) { track ->
                val available = !track.localUri.isNullOrBlank()
                Card(modifier = Modifier.fillMaxWidth().clickable { playLocalTrack(track) }) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null)
                        Column(Modifier.weight(1f)) {
                            Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        IconButton(onClick = { playLocalTrack(track) }, enabled = available || service != null) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play ${track.title}")
                        }
                    }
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

private fun formatMusicTime(value: Long): String {
    val seconds = (value / 1000).coerceAtLeast(0)
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
