package com.zui.notes

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

internal data class DeezerTrackResult(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val previewUrl: String,
    val durationMs: Long,
    val coverUrl: String,
)

internal suspend fun searchDeezerTracks(query: String): List<DeezerTrackResult> = withContext(Dispatchers.IO) {
    val cleaned = query.trim().take(120)
    require(cleaned.isNotBlank()) { "Enter a song, artist, or album to search." }
    val encodedQuery = URLEncoder.encode(cleaned, Charsets.UTF_8.name())
    val connection = (URL("https://api.deezer.com/search/track?q=$encodedQuery&limit=30").openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Notepad-Android-Music/1.0")
    }
    try {
        check(connection.responseCode in 200..299) { "Music search is unavailable (HTTP ${connection.responseCode})." }
        val text = connection.inputStream.bufferedReader().use { reader ->
            val out = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                check(out.length + count <= 2_000_000) { "Music search response was too large." }
                out.append(buffer, 0, count)
            }
            out.toString()
        }
        val data = JSONObject(text).optJSONArray("data") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until data.length()) {
                val item = data.optJSONObject(index) ?: continue
                val id = item.optLong("id", 0L).takeIf { it > 0L }?.toString() ?: continue
                val preview = item.optString("preview").takeIf(::isAllowedDeezerPreviewUrl) ?: continue
                val artist = item.optJSONObject("artist")?.optString("name").orEmpty()
                val albumObject = item.optJSONObject("album")
                add(
                    DeezerTrackResult(
                        id = id,
                        title = item.optString("title").ifBlank { "Unknown track" }.take(300),
                        artist = artist.take(300),
                        album = albumObject?.optString("title").orEmpty().take(300),
                        previewUrl = preview,
                        durationMs = item.optLong("duration", 0L).coerceAtLeast(0L) * 1000L,
                        coverUrl = albumObject?.optString("cover_medium").orEmpty(),
                    ),
                )
            }
        }
    } finally {
        connection.disconnect()
    }
}

internal fun isAllowedDeezerPreviewUrl(value: String): Boolean {
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    return uri.scheme.equals("https", ignoreCase = true) &&
        uri.rawUserInfo == null &&
        uri.rawQuery == null &&
        uri.rawFragment == null &&
        (host == "dzcdn.net" || host.endsWith(".dzcdn.net"))
}

internal suspend fun saveDeezerPreview(context: Context, result: DeezerTrackResult): MusicTrack = withContext(Dispatchers.IO) {
    require(isAllowedDeezerPreviewUrl(result.previewUrl)) { "This preview URL is not trusted." }
    val directory = File(context.filesDir, "music_previews").apply { check(isDirectory || mkdirs()) }
    val destination = File(directory, "deezer_${result.id}.mp3")
    if (!destination.isFile || destination.length() == 0L) {
        val temporary = File(directory, "deezer_${result.id}.partial")
        val connection = (URL(result.previewUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            requestMethod = "GET"
        }
        try {
            check(connection.responseCode in 200..299) { "Could not download the Deezer preview." }
            connection.inputStream.use { input -> temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= MAX_PREVIEW_BYTES) { "The preview exceeded the download limit." }
                    output.write(buffer, 0, count)
                }
                check(total > 0L) { "The preview was empty." }
            } }
            check(temporary.renameTo(destination) || temporary.copyTo(destination, overwrite = true).exists()) {
                "Could not save the preview on this device."
            }
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }
    MusicTrack(
        id = "deezer-${result.id}",
        localUri = android.net.Uri.fromFile(destination).toString(),
        title = result.title,
        artist = result.artist,
        album = result.album,
        durationMs = PREVIEW_DURATION_MS,
        addedAt = System.currentTimeMillis(),
        source = "deezer",
        sourceUrl = "https://www.deezer.com/track/${result.id}",
        license = "Deezer 30-second preview",
        licenseUrl = "https://www.deezer.com/legal/cgu",
        attribution = result.artist,
    )
}

private const val MAX_PREVIEW_BYTES = 5L * 1024 * 1024
private const val PREVIEW_DURATION_MS = 30_000L
