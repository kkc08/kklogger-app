package com.zui.notes

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Html
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

internal data class WikimediaAudioResult(
    val pageId: Long,
    val title: String,
    val artist: String,
    val fileUrl: String,
    val pageUrl: String,
    val mimeType: String,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
)

internal suspend fun searchWikimediaAudio(query: String): List<WikimediaAudioResult> = withContext(Dispatchers.IO) {
    val cleaned = query.trim().take(120)
    require(cleaned.isNotBlank()) { "Enter a song or artist to search." }
    val encoded = URLEncoder.encode("filetype:audio $cleaned", Charsets.UTF_8.name())
    val endpoint = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=30&prop=imageinfo&iiprop=url%7Cmime%7Cextmetadata&format=json&formatversion=2"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        requestMethod = "GET"
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Notepad-Android-Music/1.0 (on-device audio search)")
    }
    try {
        check(connection.responseCode in 200..299) { "Open-license music search is unavailable (HTTP ${connection.responseCode})." }
        val text = connection.inputStream.bufferedReader().use { reader ->
            val out = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                check(out.length + count <= 3_000_000) { "Music search response was too large." }
                out.append(buffer, 0, count)
            }
            out.toString()
        }
        val pages = JSONObject(text).optJSONObject("query")?.optJSONArray("pages") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until pages.length()) {
                val page = pages.optJSONObject(index) ?: continue
                val pageId = page.optLong("pageid", 0L)
                val title = page.optString("title").removePrefix("File:")
                if (title.isBlank()) continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = info.optString("mime").lowercase()
                val fileUrl = info.optString("url")
                if (!isSupportedAudioMime(mime) || !isAllowedWikimediaMediaUrl(fileUrl)) continue
                val ext = info.optJSONObject("extmetadata") ?: continue
                val license = plainText(ext.optJSONObject("LicenseShortName")?.optString("value").orEmpty()).take(160)
                val rawLicenseUrl = ext.optJSONObject("LicenseUrl")?.optString("value").orEmpty().trim()
                val licenseUrl = if (rawLicenseUrl.startsWith("http://creativecommons.org/", ignoreCase = true)) {
                    rawLicenseUrl.replaceFirst("http://", "https://", ignoreCase = true)
                } else rawLicenseUrl
                if (!isAllowedOpenLicense(license, licenseUrl)) continue
                val artist = plainText(
                    (ext.optJSONObject("Artist")?.optString("value")
                        ?: ext.optJSONObject("Credit")?.optString("value")).orEmpty(),
                ).take(300)
                val pageUrl = "https://commons.wikimedia.org/wiki/${Uri.encode(page.optString("title").replace(' ', '_'))}"
                val attribution = listOf(
                    title,
                    artist,
                    license,
                    "Source: $pageUrl",
                    licenseUrl.takeIf { it.isNotBlank() }?.let { "License: $it" },
                ).filter { !it.isNullOrBlank() }.joinToString(" — ").take(1500)
                add(WikimediaAudioResult(pageId, title.take(300), artist, fileUrl, pageUrl, mime, license, licenseUrl, attribution))
            }
        }
    } finally {
        connection.disconnect()
    }
}

internal fun isAllowedOpenLicense(shortName: String, licenseUrl: String): Boolean {
    val name = shortName.lowercase()
    val uri = runCatching { URI(licenseUrl) }.getOrNull()
    val path = uri?.path.orEmpty().lowercase()
    val allowedUrl = uri?.scheme.equals("https", ignoreCase = true) &&
        uri?.host?.equals("creativecommons.org", ignoreCase = true) == true &&
        (path.startsWith("/licenses/by/") ||
            path.startsWith("/licenses/by-sa/") ||
            path.startsWith("/publicdomain/zero/") ||
            path.startsWith("/publicdomain/mark/"))
    return allowedUrl || name.contains("public domain") || name == "pdm" || name.startsWith("cc0")
}

internal fun isAllowedWikimediaMediaUrl(value: String): Boolean {
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    val host = uri.host?.lowercase().orEmpty()
    return uri.scheme.equals("https", ignoreCase = true) &&
        (uri.port == -1 || uri.port == 443) &&
        uri.rawUserInfo == null &&
        uri.rawQuery == null &&
        uri.rawFragment == null &&
        host == "upload.wikimedia.org" &&
        uri.rawPath?.startsWith("/wikipedia/commons/") == true
}

internal fun normalizedAudioMime(mime: String): String = when (mime.lowercase()) {
    "audio/mp3" -> "audio/mpeg"
    "audio/x-flac" -> "audio/flac"
    "audio/x-wav" -> "audio/wav"
    else -> mime.lowercase()
}

private fun isSupportedAudioMime(mime: String): Boolean = normalizedAudioMime(mime) in setOf(
    "audio/mpeg", "audio/ogg", "audio/opus", "audio/flac", "audio/wav", "audio/mp4", "audio/aac",
)

private fun plainText(value: String): String =
    Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

internal suspend fun downloadWikimediaAudio(context: Context, result: WikimediaAudioResult): MusicTrack = withContext(Dispatchers.IO) {
    require(result.pageId > 0 && isAllowedWikimediaMediaUrl(result.fileUrl)) { "This audio download URL is not trusted." }
    require(isSupportedAudioMime(result.mimeType) && isAllowedOpenLicense(result.license, result.licenseUrl)) { "This file does not have a supported open license." }
    val extension = extensionForAudioMime(result.mimeType)
    val directory = File(context.filesDir, "music_downloads").apply { check(isDirectory || mkdirs()) }
    val safeName = result.title.lowercase().replace(Regex("[^a-z0-9._-]+"), "_").trim('_', '.').take(64).ifBlank { "audio" }
    val destination = File(directory, "commons_${result.pageId}_$safeName.$extension")
    if (!destination.isFile || destination.length() == 0L) {
        val temporary = File(directory, "commons_${result.pageId}.partial")
        val connection = (URL(result.fileUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = false
            requestMethod = "GET"
            setRequestProperty("Accept", result.mimeType)
            setRequestProperty("User-Agent", "Notepad-Android-Music/1.0")
        }
        try {
            check(connection.responseCode in 200..299 && isAllowedWikimediaMediaUrl(connection.url.toString())) {
                "Could not download this audio file."
            }
            val responseMime = connection.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            check(responseMime.isBlank() || normalizedAudioMime(responseMime) == normalizedAudioMime(result.mimeType) || responseMime == "application/octet-stream") {
                "The download did not match the audio type listed by Wikimedia Commons."
            }
            val announcedSize = connection.contentLengthLong
            check(announcedSize <= MAX_OPEN_AUDIO_BYTES) { "This audio file exceeds the 150 MiB on-device download limit." }
            connection.inputStream.use { input -> temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= MAX_OPEN_AUDIO_BYTES) { "This audio file exceeds the 150 MiB on-device download limit." }
                    output.write(buffer, 0, count)
                }
                check(total > 0L) { "The downloaded audio file was empty." }
            } }
            check(temporary.renameTo(destination) || temporary.copyTo(destination, overwrite = true).exists()) {
                "Could not save the audio file on this device."
            }
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }
    val metadata = readAudioTags(destination, result.title, result.artist)
    MusicTrack(
        id = "commons-${result.pageId}",
        localUri = Uri.fromFile(destination).toString(),
        title = metadata.title.take(300),
        artist = metadata.artist.take(300),
        album = metadata.album.take(300),
        durationMs = metadata.durationMs,
        addedAt = System.currentTimeMillis(),
        source = "wikimedia",
        sourceUrl = result.pageUrl,
        license = result.license.take(160),
        licenseUrl = result.licenseUrl.take(1200),
        attribution = result.attribution.take(1500),
    )
}

private data class AudioTags(val title: String, val artist: String, val album: String, val durationMs: Long)

private fun readAudioTags(file: File, fallbackTitle: String, fallbackArtist: String): AudioTags {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        AudioTags(
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim().orEmpty().ifBlank { fallbackTitle },
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim().orEmpty().ifBlank { fallbackArtist },
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim().orEmpty(),
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceIn(0L, 86_400_000L) ?: 0L,
        )
    } catch (_: Exception) {
        AudioTags(fallbackTitle, fallbackArtist, "", 0L)
    } finally {
        runCatching { retriever.release() }
    }
}

private fun extensionForAudioMime(mime: String): String = when (mime) {
    "audio/mpeg", "audio/mp3" -> "mp3"
    "audio/ogg" -> "ogg"
    "audio/opus" -> "opus"
    "audio/flac", "audio/x-flac" -> "flac"
    "audio/wav", "audio/x-wav" -> "wav"
    "audio/mp4" -> "m4a"
    "audio/aac" -> "aac"
    else -> error("Unsupported audio type")
}

private const val MAX_OPEN_AUDIO_BYTES = 150L * 1024 * 1024
