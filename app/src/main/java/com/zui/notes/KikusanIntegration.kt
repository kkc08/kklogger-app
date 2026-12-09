package com.zui.notes

import android.content.Context
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Kikusan's route is bundled in the app; users only enter their Navidrome username and password. */
internal const val KIKUSAN_BASE_URL = "https://kk.tail86341f.ts.net:8443/kikusan"
private const val KIKUSAN_LEGACY_AUTH_PREFS = "kikusan_auth_secure"

internal data class KikusanTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val artists: List<String>,
    val album: String,
    val duration: String,
)

/** Provides the hard-coded Kikusan route only while a Navidrome login is saved. */
internal fun savedKikusanBaseUrl(context: Context): String? =
    KIKUSAN_BASE_URL.takeIf { loadNavidromeConfig(context) != null }

/** Remove obsolete separately-stored Kikusan credentials; shared Navidrome credentials are used now. */
internal fun clearLegacyKikusanCredentials(context: Context) {
    context.getSharedPreferences("kikusan_connection", Context.MODE_PRIVATE).edit().clear().apply()
    runCatching {
        EncryptedSharedPreferences.create(
            context.applicationContext,
            KIKUSAN_LEGACY_AUTH_PREFS,
            MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        ).edit().clear().apply()
    }
}

/** Kikusan's gateway uses the same login saved for the configured Navidrome server. */
private fun kikusanAuthHeader(context: Context): String {
    val credentials = loadNavidromeConfig(context)
        ?: error("Log in to Navidrome first. Kikusan uses the same username and password.")
    val bytes = "${credentials.username}:${credentials.password}".toByteArray(Charsets.UTF_8)
    return "Basic ${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
}

private fun endpoint(baseUrl: String, path: String): String {
    require(baseUrl == KIKUSAN_BASE_URL) { "This app uses its built-in Kikusan address." }
    return KIKUSAN_BASE_URL + path
}

private suspend fun kikusanRequest(
    context: Context,
    baseUrl: String,
    path: String,
    method: String = "GET",
    json: JSONObject? = null,
    readTimeoutMs: Int = 90_000,
): JSONObject = withContext(Dispatchers.IO) {
    val connection = (URL(endpoint(baseUrl, path)).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 12_000
        readTimeout = readTimeoutMs
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Authorization", kikusanAuthHeader(context))
        if (json != null) {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
    }
    try {
        if (json != null) connection.outputStream.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                require(output.length + count <= 2_000_000) { "Kikusan response exceeded the safe size limit." }
                output.append(buffer, 0, count)
            }
            output.toString()
        }.orEmpty()
        val result = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        check(code in 200..299) {
            when (code) {
                401, 403 -> "Kikusan's gateway rejected your shared Navidrome login. Check your Navidrome username and password."
                404 -> "The built-in Kikusan route was not found on the server."
                else -> result.optString("detail").takeIf { it.isNotBlank() }
                    ?: "Kikusan request failed (HTTP $code). Check that the server is online."
            }
        }
        result
    } finally {
        connection.disconnect()
    }
}

internal suspend fun searchKikusan(context: Context, baseUrl: String, query: String): List<KikusanTrack> {
    val cleaned = query.trim().take(300)
    require(cleaned.isNotBlank()) { "Enter a song or artist to search." }
    val response = kikusanRequest(context, baseUrl, "/api/search?q=${URLEncoder.encode(cleaned, "UTF-8")}")
    val results = response.optJSONArray("results") ?: JSONArray()
    return buildList {
        for (index in 0 until results.length()) {
            val item = results.optJSONObject(index) ?: continue
            val id = item.optString("video_id")
            if (!id.matches(Regex("^[A-Za-z0-9_-]{11}$"))) continue
            val title = item.optString("title").take(300)
            if (title.isBlank()) continue
            val artistList = item.optJSONArray("artists")?.let { array -> (0 until array.length()).map { array.optString(it).take(200) }.filter { it.isNotBlank() } }.orEmpty()
            add(KikusanTrack(id, title, item.optString("artist").take(300), artistList, item.optString("album").take(300), item.optString("duration").take(40)))
        }
    }
}

internal fun kikusanPreviewUrl(baseUrl: String, videoId: String): String {
    require(videoId.matches(Regex("^[A-Za-z0-9_-]{11}$"))) { "Invalid YouTube Music video ID." }
    return endpoint(baseUrl, "/api/preview/$videoId")
}

internal fun kikusanPlaybackHeaders(context: Context): Map<String, String> = mapOf("Authorization" to kikusanAuthHeader(context))

internal data class KikusanQueueResult(val state: String, val progress: Double, val error: String?)

internal suspend fun queueDownloadToKikusan(context: Context, baseUrl: String, track: KikusanTrack): String {
    val response = kikusanRequest(
        context,
        baseUrl,
        "/api/queue/add",
        method = "POST",
        json = JSONObject()
            .put("video_id", track.videoId)
            .put("title", track.title)
            .put("artist", track.artist)
            .put("artists", JSONArray(track.artists))
            .put("audio_format", "opus"),
    )
    val jobId = response.optString("job_id")
    check(jobId.isNotBlank()) { "Kikusan accepted the request but returned no queue job ID." }
    return jobId
}

internal suspend fun waitForKikusanQueueJob(
    context: Context,
    baseUrl: String,
    jobId: String,
    onUpdate: (KikusanQueueResult) -> Unit = {},
) {
    repeat(600) { // 20 minutes; the service queue processes one job at a time.
        val response = kikusanRequest(context, baseUrl, "/api/queue/jobs")
        val jobs = response.optJSONArray("jobs") ?: JSONArray()
        var found: JSONObject? = null
        for (index in 0 until jobs.length()) {
            val job = jobs.optJSONObject(index) ?: continue
            if (job.optString("id") == jobId) { found = job; break }
        }
        val job = found ?: error("Kikusan no longer reports this queued job. Check its queue on the host.")
        val state = job.optString("status")
        val result = KikusanQueueResult(state, job.optDouble("progress", 0.0), job.optString("error").takeIf { it.isNotBlank() })
        onUpdate(result)
        when (state) {
            "completed" -> return
            "failed" -> error(result.error ?: "Kikusan download failed.")
        }
        delay(2_000)
    }
    error("The download is still queued or running on Kikusan. Check the host queue later; it will continue there.")
}
