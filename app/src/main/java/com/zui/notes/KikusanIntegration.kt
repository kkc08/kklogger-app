package com.zui.notes

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

private const val KIKUSAN_PREFS = "kikusan_connection"
private const val KIKUSAN_URL_PREF = "base_url"
private const val KIKUSAN_TRUSTED_PREF = "trusted_host_acknowledged"
private const val KIKUSAN_AUTH_PREFS = "kikusan_auth_secure"
private const val KIKUSAN_USER_PREF = "username"
private const val KIKUSAN_PASSWORD_PREF = "password"
private const val KIKUSAN_COOKIE_LIMIT = 1024 * 1024

internal data class KikusanTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val artists: List<String>,
    val album: String,
    val duration: String,
)

/** Returns the saved, HTTPS-only Kikusan base URL. Cookie data is never saved in these preferences. */
internal fun savedKikusanBaseUrl(context: Context): String? {
    val preferences = context.getSharedPreferences(KIKUSAN_PREFS, Context.MODE_PRIVATE)
    if (!preferences.getBoolean(KIKUSAN_TRUSTED_PREF, false)) return null
    val value = preferences.getString(KIKUSAN_URL_PREF, null) ?: return null
    return runCatching { validateKikusanBaseUrl(value) }.getOrNull()
}

private fun validateKikusanBaseUrl(raw: String): String {
    val uri = URI(raw.trim().trimEnd('/'))
    require(uri.scheme.equals("https", ignoreCase = true)) { "Use an HTTPS URL for the Kikusan server; cookies are account credentials." }
    require(!uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) {
        "Enter a base URL such as https://music.example.net (no username, password, query, or fragment)."
    }
    return uri.toASCIIString().trimEnd('/')
}

private fun endpoint(baseUrl: String, path: String): String = validateKikusanBaseUrl(baseUrl) + path

/** Suggests a separate /kikusan reverse-proxy path on Navidrome's HTTPS origin. */
private fun sameHostKikusanUrl(navidromeBaseUrl: String): String? = runCatching {
    val uri = URI(navidromeBaseUrl.trim())
    require(uri.scheme.equals("https", ignoreCase = true) && !uri.rawAuthority.isNullOrBlank())
    require(uri.rawUserInfo == null)
    "${uri.scheme}://${uri.rawAuthority}/kikusan"
}.getOrNull()

private fun secureKikusanPrefs(context: Context) = EncryptedSharedPreferences.create(
    context.applicationContext,
    KIKUSAN_AUTH_PREFS,
    MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
)

private data class KikusanCredentials(val username: String, val password: String)

private fun savedKikusanCredentials(context: Context): KikusanCredentials? {
    return runCatching {
        val prefs = secureKikusanPrefs(context)
        val username = prefs.getString(KIKUSAN_USER_PREF, null)?.takeIf { it.isNotBlank() } ?: return@runCatching null
        val password = prefs.getString(KIKUSAN_PASSWORD_PREF, null)?.takeIf { it.isNotEmpty() } ?: return@runCatching null
        KikusanCredentials(username, password)
    }.getOrNull()
}

private fun kikusanAuthHeader(context: Context): String {
    val credentials = savedKikusanCredentials(context)
        ?: error("Save the Kikusan reverse-proxy username and password in Settings first.")
    val bytes = "${credentials.username}:${credentials.password}".toByteArray(Charsets.UTF_8)
    return "Basic ${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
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
                401, 403 -> "Kikusan rejected the request. Its reverse-proxy access policy may block this app."
                404 -> "Kikusan endpoint not found. Check the server URL and update Kikusan."
                else -> result.optString("detail").takeIf { it.isNotBlank() }
                    ?: "Kikusan request failed (HTTP $code). Check that your separate music host is online."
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

private suspend fun kikusanCookieStatus(context: Context, baseUrl: String): String = withContext(Dispatchers.IO) {
    val response = kikusanRequest(context, baseUrl, "/api/settings/cookies/status")
    if (!response.optBoolean("configured")) "No cookie file is configured on Kikusan."
    else "Kikusan reports a cookie file is configured (${response.optString("source", "unknown source")}). The cookie file stays on that host."
}

private suspend fun readSelectedCookieFile(context: Context, uri: Uri): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "cookies.txt"
    require(name.endsWith(".txt", ignoreCase = true)) { "Choose a Netscape-format cookies.txt file." }
    val input = resolver.openInputStream(uri) ?: error("Could not read the selected cookie file.")
    val output = ByteArrayOutputStream()
    input.use { stream ->
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= KIKUSAN_COOKIE_LIMIT) { "Cookie file is too large (maximum 1 MiB)." }
            output.write(buffer, 0, count)
        }
    }
    val bytes = output.toByteArray()
    val text = bytes.toString(Charsets.UTF_8)
    require(bytes.isNotEmpty() && '\u0000' !in text) { "Cookie file is empty or not UTF-8 text." }
    val hasCookieRow = text.lineSequence().any { line ->
        line.isNotBlank() && !line.startsWith('#') && line.split('\t').size == 7
    }
    require(hasCookieRow) { "Expected a Netscape cookies.txt file with tab-separated cookie rows." }
    "cookies.txt" to bytes
}

/** Sends the selected cookie file directly to the configured Kikusan host over verified HTTPS. */
private suspend fun uploadCookiesToKikusan(context: Context, baseUrl: String, uri: Uri) = withContext(Dispatchers.IO) {
    val (name, content) = readSelectedCookieFile(context, uri)
    val boundary = "----NotepadKikusan${UUID.randomUUID()}"
    val prefix = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$name\"\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n".toByteArray(Charsets.UTF_8)
    val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
    val url = URL(endpoint(baseUrl, "/api/settings/cookies/upload"))
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 12_000
        readTimeout = 30_000
        instanceFollowRedirects = false
        doOutput = true
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Authorization", kikusanAuthHeader(context))
        setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        setFixedLengthStreamingMode(prefix.size + content.size + suffix.size)
    }
    try {
        connection.outputStream.use { output -> output.write(prefix); output.write(content); output.write(suffix) }
        check(connection.responseCode in 200..299) {
            "Cookie upload failed (HTTP ${connection.responseCode}). The selected file is not retained by Notepad; check Kikusan's endpoint and server logs without sharing cookie contents."
        }
    } finally {
        connection.disconnect()
    }
}

private suspend fun deleteKikusanCookies(context: Context, baseUrl: String) {
    kikusanRequest(context, baseUrl, "/api/settings/cookies", method = "DELETE")
}

@Composable
internal fun KikusanSettingsSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { context.getSharedPreferences(KIKUSAN_PREFS, Context.MODE_PRIVATE) }
    var baseUrl by remember(context) { mutableStateOf(preferences.getString(KIKUSAN_URL_PREF, "") ?: "") }
    var authUsername by remember(context) { mutableStateOf(savedKikusanCredentials(context)?.username.orEmpty()) }
    var authPassword by remember { mutableStateOf("") }
    var hasSavedPassword by remember(context) { mutableStateOf(savedKikusanCredentials(context) != null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var trustedHost by remember(context) { mutableStateOf(preferences.getBoolean(KIKUSAN_TRUSTED_PREF, false)) }
    val sharedHostSuggestion = remember(context) {
        loadNavidromeConfig(context)?.baseUrl?.let(::sameHostKikusanUrl)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            busy = true
            scope.launch {
                try {
                    val saved = savedKikusanBaseUrl(context) ?: error("Save a valid HTTPS Kikusan URL first.")
                    uploadCookiesToKikusan(context, saved, uri)
                    status = "Cookie file uploaded directly to Kikusan. It was not sent to the Notepad account server or saved by this app."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { status = e.message ?: "Could not upload the cookie file." }
                finally { busy = false }
            }
        }
    }

    SettingsSection(Icons.Default.MusicNote, "Kikusan music host", "Connect the Music tab to your separately hosted Kikusan service") {
        SettingsBody("Kikusan provides YouTube Music search and media operations. It remains a separate service, but it can share Navidrome's HTTPS domain through a /kikusan reverse-proxy path. Notepad does not receive audio or cookie files.")
        if (sharedHostSuggestion != null) {
            SettingsSecondaryButton("Use Navidrome domain (/kikusan)", Icons.Default.MusicNote, enabled = !busy) {
                baseUrl = sharedHostSuggestion
                status = "Suggested URL filled. Your reverse proxy must route /kikusan/* to Kikusan and the Navidrome route to Navidrome. Keep Kikusan's proxy credentials separate."
            }
        }
        SettingsStatus("Kikusan has no built-in authentication. These credentials authenticate to your HTTPS reverse-proxy Basic Auth gateway; keep it tailnet/private and never expose the unauthenticated Kikusan port publicly.", prominent = true)
        OutlinedTextField(
            value = baseUrl,
            onValueChange = { baseUrl = it.take(500) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Kikusan HTTPS base URL") },
            placeholder = { Text("https://music.example.net") },
            supportingText = { Text("A shared-domain example is https://music.example.net/kikusan. Route that path to Kikusan at the HTTPS proxy; keep its credentials separate from Navidrome.") },
        )
        OutlinedTextField(
            value = authUsername,
            onValueChange = { authUsername = it.take(200) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Reverse-proxy username") },
        )
        OutlinedTextField(
            value = authPassword,
            onValueChange = { authPassword = it.take(500) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Reverse-proxy password") },
            placeholder = { Text(if (hasSavedPassword) "Saved securely; blank keeps current password" else "Required") },
            visualTransformation = PasswordVisualTransformation(),
        )
        SettingsPrimaryButton("Save Kikusan connection", Icons.Default.Check, enabled = !busy && trustedHost && baseUrl.isNotBlank() && authUsername.isNotBlank()) {
            try {
                val validated = validateKikusanBaseUrl(baseUrl)
                val oldUrl = preferences.getString(KIKUSAN_URL_PREF, null)
                val existing = savedKikusanCredentials(context)
                val passwordToSave = authPassword.takeIf { it.isNotEmpty() }
                    ?: existing?.password?.takeIf { oldUrl == validated }
                    ?: error("Enter a password for this server.")
                check(secureKikusanPrefs(context).edit().putString(KIKUSAN_USER_PREF, authUsername.trim()).putString(KIKUSAN_PASSWORD_PREF, passwordToSave).commit()) { "Could not securely save the Kikusan credentials." }
                check(preferences.edit().putString(KIKUSAN_URL_PREF, validated).putBoolean(KIKUSAN_TRUSTED_PREF, true).commit()) { "Could not save the Kikusan URL." }
                baseUrl = validated
                authUsername = authUsername.trim()
                authPassword = ""
                hasSavedPassword = true
                status = "HTTPS URL and reverse-proxy credentials saved on this device. The password is encrypted at rest."
            } catch (e: Exception) { status = e.message ?: "Enter a valid HTTPS URL and credentials." }
        }
        SettingsSecondaryButton("Forget saved credentials", Icons.Default.DeleteOutline, enabled = !busy && hasSavedPassword) {
            secureKikusanPrefs(context).edit().remove(KIKUSAN_USER_PREF).remove(KIKUSAN_PASSWORD_PREF).commit()
            authUsername = ""
            authPassword = ""
            hasSavedPassword = false
            status = "Kikusan credentials removed from this device."
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = trustedHost, onCheckedChange = { checked ->
                trustedHost = checked
                preferences.edit().putBoolean(KIKUSAN_TRUSTED_PREF, checked).apply()
            })
            Text("I control this HTTPS Kikusan host and trust its reverse-proxy Basic Auth gateway.", style = MaterialTheme.typography.bodySmall)
        }
        SettingsPrimaryButton("Choose and upload cookies.txt", Icons.Default.UploadFile, enabled = !busy && trustedHost && savedKikusanBaseUrl(context) != null && savedKikusanCredentials(context) != null) {
            filePicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
        }
        SettingsSecondaryButton("Check cookie status", Icons.Default.Refresh, enabled = !busy && savedKikusanBaseUrl(context) != null) {
            busy = true
            scope.launch {
                try { status = kikusanCookieStatus(context, savedKikusanBaseUrl(context) ?: error("Save a valid HTTPS URL first.")) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { status = e.message ?: "Could not reach Kikusan." }
                finally { busy = false }
            }
        }
        SettingsDangerButton("Delete uploaded cookies from Kikusan", Icons.Default.DeleteOutline, enabled = !busy && trustedHost && savedKikusanBaseUrl(context) != null && savedKikusanCredentials(context) != null) {
            busy = true
            scope.launch {
                try {
                    deleteKikusanCookies(context, savedKikusanBaseUrl(context) ?: error("Save a valid HTTPS URL first."))
                    status = "Uploaded cookie file deleted from Kikusan. Environment-configured cookies may remain on the host."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { status = e.message ?: "Could not delete Kikusan cookies." }
                finally { busy = false }
            }
        }
        SettingsBody("Cookie files are read into memory only for upload and sent directly to Kikusan over HTTPS; Notepad account sync never sees them. Export cookies using a trusted method and revoke that Google session if you suspect exposure. Kikusan/yt-dlp behavior is third-party and may change; follow YouTube's terms and applicable copyright law.")
        if (busy) SettingsStatus("Contacting Kikusan…")
        if (status.isNotBlank()) SettingsStatus(status, prominent = status.contains("failed", true) || status.contains("could not", true) || status.contains("error", true))
    }
}
