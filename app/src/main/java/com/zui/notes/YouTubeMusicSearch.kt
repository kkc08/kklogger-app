package com.zui.notes

import android.content.Context
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

internal data class YouTubeMusicResult(
    val videoId: String,
    val title: String,
    val channel: String,
)

/** User-supplied Google API key, encrypted at rest and never sent to the Notepad server. */
internal class YouTubeApiKeyStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context.applicationContext,
        "youtube_data_api",
        MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun get(): String? = prefs.getString("api_key", null)

    fun save(value: String) {
        val key = value.trim()
        require(key.length in 20..256 && key.none { it.isWhitespace() }) { "Enter a valid Google API key." }
        check(prefs.edit().putString("api_key", key).commit()) { "Could not securely save the YouTube API key." }
    }

    fun remove() {
        check(prefs.edit().remove("api_key").commit()) { "Could not remove the YouTube API key." }
    }
}

/** Search the official YouTube Data API (video search only); this is not an audio-stream endpoint. */
internal suspend fun searchYouTubeMusic(query: String, apiKey: String): List<YouTubeMusicResult> = withContext(Dispatchers.IO) {
    val cleaned = query.trim().take(150)
    require(cleaned.isNotBlank()) { "Enter a song, artist, or genre to search." }
    require(apiKey.length in 20..256 && apiKey.none { it.isWhitespace() }) { "Configure a valid YouTube Data API key first." }
    val encodedQuery = URLEncoder.encode(cleaned, Charsets.UTF_8.name())
    val encodedKey = URLEncoder.encode(apiKey, Charsets.UTF_8.name())
    val endpoint = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&videoCategoryId=10&maxResults=25&q=$encodedQuery&key=$encodedKey"
    val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        requestMethod = "GET"
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/json")
        setRequestProperty("User-Agent", "Notepad-Android-Music/1.0")
    }
    try {
        val code = connection.responseCode
        if (code !in 200..299) {
            val message = runCatching { JSONObject(connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()).optJSONObject("error")?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason") }.getOrNull()
            throw IllegalStateException(when (message) {
                "quotaExceeded", "dailyLimitExceeded" -> "YouTube Data API quota exceeded. Try again tomorrow or check your Google Cloud quota."
                "keyInvalid", "accessNotConfigured" -> "YouTube API key is invalid or YouTube Data API v3 is not enabled for its Google Cloud project."
                else -> "YouTube search failed (HTTP $code). Check the API key, quota, and network."
            })
        }
        val payload = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val result = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                require(result.length + count <= 2_000_000) { "YouTube search response was too large." }
                result.append(buffer, 0, count)
            }
            result.toString()
        }
        val items = JSONObject(payload).optJSONArray("items") ?: return@withContext emptyList()
        buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.optJSONObject("id")?.optString("videoId").orEmpty()
                if (!id.matches(Regex("^[A-Za-z0-9_-]{11}$"))) continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val title = snippet.optString("title").take(300)
                val channel = snippet.optString("channelTitle").take(200)
                if (title.isNotBlank()) add(YouTubeMusicResult(id, title, channel))
            }
        }
    } finally {
        connection.disconnect()
    }
}

internal fun youTubeMusicWatchUri(videoId: String): Uri {
    require(videoId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) { "Invalid YouTube video ID." }
    return Uri.parse("https://music.youtube.com/watch?v=$videoId")
}
