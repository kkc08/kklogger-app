package com.zui.notes

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.security.SecureRandom

internal data class NavidromeConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
)

internal data class NavidromeTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val coverArtId: String,
    val genre: String,
    val year: Int,
    val createdAtMs: Long,
    val isStarred: Boolean,
)

internal const val NAVIDROME_SERVER_URL = "https://kk.tail86341f.ts.net:8443/navidrome"
private const val LEGACY_NAVIDROME_SERVER_URL = "https://kk.tail86341f.ts.net:8443"
private const val NAVIDROME_PREFS = "navidrome_secure_connection"
private const val NAVIDROME_URL_KEY = "base_url"
private const val NAVIDROME_USER_KEY = "username"
private const val NAVIDROME_PASSWORD_KEY = "password"
private const val SUBSONIC_CLIENT = "Notepad"
private const val SUBSONIC_VERSION = "1.16.1"

private fun navidromeSecurePrefs(context: Context) = EncryptedSharedPreferences.create(
    context.applicationContext,
    NAVIDROME_PREFS,
    MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build(),
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
)

internal fun loadNavidromeConfig(context: Context): NavidromeConfig? = runCatching {
    val prefs = navidromeSecurePrefs(context)
    val savedUrl = prefs.getString(NAVIDROME_URL_KEY, null)?.let(::validateNavidromeUrl) ?: return@runCatching null
    if (savedUrl != NAVIDROME_SERVER_URL && savedUrl != LEGACY_NAVIDROME_SERVER_URL) return@runCatching null
    if (savedUrl == LEGACY_NAVIDROME_SERVER_URL) {
        check(prefs.edit().putString(NAVIDROME_URL_KEY, NAVIDROME_SERVER_URL).commit()) {
            "Could not update the saved Navidrome server address."
        }
    }
    val baseUrl = NAVIDROME_SERVER_URL
    val username = prefs.getString(NAVIDROME_USER_KEY, null)?.takeIf { it.isNotBlank() } ?: return@runCatching null
    val password = prefs.getString(NAVIDROME_PASSWORD_KEY, null)?.takeIf { it.isNotEmpty() } ?: return@runCatching null
    NavidromeConfig(baseUrl, username, password)
}.getOrNull()

internal fun saveNavidromeConfig(context: Context, baseUrl: String, username: String, password: String) {
    val validatedUrl = validateNavidromeUrl(baseUrl)
    require(validatedUrl == NAVIDROME_SERVER_URL) { "This app build is configured for its bundled Navidrome server address." }
    val cleanedUser = username.trim()
    require(cleanedUser.isNotBlank() && cleanedUser.length <= 200) { "Enter your Navidrome username." }
    require(password.isNotEmpty() && password.length <= 500) { "Enter your Navidrome password." }
    check(
        navidromeSecurePrefs(context).edit()
            .putString(NAVIDROME_URL_KEY, validatedUrl)
            .putString(NAVIDROME_USER_KEY, cleanedUser)
            .putString(NAVIDROME_PASSWORD_KEY, password)
            .commit(),
    ) { "Could not securely save the Navidrome connection." }
}

internal fun forgetNavidromeConfig(context: Context) {
    check(navidromeSecurePrefs(context).edit().clear().commit()) { "Could not remove the saved Navidrome connection." }
}

private fun validateNavidromeUrl(raw: String): String {
    val uri = URI(raw.trim().trimEnd('/'))
    require(uri.scheme.equals("https", ignoreCase = true)) {
        "Use your Navidrome HTTPS address. HTTPS protects your account credentials and playback links."
    }
    require(!uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) {
        "Enter a base URL such as https://music.example.net (no credentials, query, or fragment)."
    }
    return uri.toASCIIString().trimEnd('/')
}

private fun subsonicAuthParameters(config: NavidromeConfig): List<Pair<String, String>> {
    val saltBytes = ByteArray(16).also(SecureRandom()::nextBytes)
    val salt = saltBytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    val token = md5(config.password + salt)
    return listOf(
        "u" to config.username,
        "t" to token,
        "s" to salt,
        "v" to SUBSONIC_VERSION,
        "c" to SUBSONIC_CLIENT,
        "f" to "json",
    )
}

private fun md5(value: String): String = MessageDigest.getInstance("MD5")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it.toInt() and 0xff) }

private fun objectList(parent: JSONObject?, key: String): List<JSONObject> {
    val array = parent?.optJSONArray(key)
    if (array != null) return (0 until array.length()).mapNotNull(array::optJSONObject)
    return listOfNotNull(parent?.optJSONObject(key))
}

private fun encodedQuery(parameters: List<Pair<String, String>>): String = parameters.joinToString("&") { (key, value) ->
    "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
}

private suspend fun navidromeRequest(
    config: NavidromeConfig,
    method: String,
    parameters: List<Pair<String, String>> = emptyList(),
): JSONObject = withContext(Dispatchers.IO) {
    require(method.matches(Regex("^[A-Za-z0-9]+$"))) { "Invalid Subsonic API method." }
    val query = encodedQuery(subsonicAuthParameters(config) + parameters)
    val url = URL("${config.baseUrl}/rest/$method.view?$query")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 12_000
        readTimeout = 30_000
        instanceFollowRedirects = false
        setRequestProperty("Accept", "application/json")
    }
    try {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                require(output.length + count <= 8_000_000) { "Navidrome returned an unexpectedly large response." }
                output.append(buffer, 0, count)
            }
            output.toString()
        }.orEmpty()
        check(code in 200..299) {
            when (code) {
                401, 403 -> "Navidrome rejected the username or password. Check the account and server URL."
                404 -> "Navidrome's Subsonic API was not found. Check the base URL and confirm Subsonic API access is enabled."
                else -> "Navidrome request failed (HTTP $code)."
            }
        }
        val envelope = JSONObject(body).optJSONObject("subsonic-response")
            ?: error("Navidrome returned an invalid Subsonic response.")
        check(envelope.optString("status") == "ok") {
            val error = envelope.optJSONObject("error")
            when (error?.optInt("code")) {
                40, 41 -> "Navidrome rejected the username or password. Check the account and server URL."
                50 -> "This Navidrome account is not allowed to use the Subsonic API."
                else -> error?.optString("message")?.takeIf { it.isNotBlank() } ?: "Navidrome API request failed."
            }
        }
        envelope
    } finally {
        connection.disconnect()
    }
}

internal suspend fun testNavidromeConnection(config: NavidromeConfig) {
    navidromeRequest(config, "ping")
}

private fun parseServerDate(value: String): Long {
    if (value.isBlank()) return 0L
    val patterns = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false; timeZone = TimeZone.getTimeZone("UTC") }.parse(value)
        }.getOrNull()
        if (parsed != null) return parsed.time
    }
    return 0L
}

/** Reads every album page and its songs, using a small bounded number of concurrent album requests. */
internal suspend fun loadNavidromeLibrary(config: NavidromeConfig): List<NavidromeTrack> {
    testNavidromeConnection(config)
    val albums = mutableListOf<JSONObject>()
    var offset = 0
    val pageSize = 500
    while (offset < 50_000) {
        val envelope = navidromeRequest(
            config,
            "getAlbumList2",
            listOf("type" to "alphabeticalByName", "size" to pageSize.toString(), "offset" to offset.toString()),
        )
        val page = objectList(envelope.optJSONObject("albumList2"), "album")
        albums.addAll(page)
        if (page.size < pageSize) break
        offset += page.size
    }

    val semaphore = Semaphore(6)
    val songs = coroutineScope {
        albums.map { album ->
            async {
                semaphore.withPermit {
                    val albumId = album.optString("id")
                    if (albumId.isBlank()) return@withPermit emptyList()
                    val details = navidromeRequest(config, "getAlbum", listOf("id" to albumId))
                        .optJSONObject("album") ?: return@withPermit emptyList()
                    val albumSongs = objectList(details, "song")
                    buildList {
                        for (item in albumSongs) {
                            val id = item.optString("id")
                            val title = item.optString("title").trim()
                            if (id.isBlank() || title.isBlank()) continue
                            add(
                                NavidromeTrack(
                                    id = id,
                                    title = title.take(300),
                                    artist = item.optString("artist").take(300),
                                    album = item.optString("album", details.optString("name")).take(300),
                                    durationMs = item.optLong("duration", 0L).coerceAtLeast(0L).coerceAtMost(86_400L) * 1_000L,
                                    coverArtId = item.optString("coverArt", details.optString("coverArt")),
                                    genre = item.optString("genre", details.optString("genre")).take(100),
                                    year = item.optInt("year", details.optInt("year", 0)).coerceIn(0, 9999),
                                    createdAtMs = parseServerDate(item.optString("created")),
                                    isStarred = item.has("starred"),
                                ),
                            )
                        }
                    }
                }
            }
        }.awaitAll()
    }
    return songs.flatten().distinctBy { it.id }
}

internal suspend fun setNavidromeStarred(config: NavidromeConfig, trackId: String, starred: Boolean) {
    require(trackId.isNotBlank() && trackId.length <= 512) { "Invalid Navidrome track ID." }
    navidromeRequest(config, if (starred) "star" else "unstar", listOf("id" to trackId))
}

internal fun navidromeStreamUrl(config: NavidromeConfig, trackId: String): String {
    require(trackId.isNotBlank() && trackId.length <= 512) { "Invalid Navidrome track ID." }
    val query = encodedQuery(subsonicAuthParameters(config) + listOf("id" to trackId))
    return "${config.baseUrl}/rest/stream.view?$query"
}

internal fun navidromeCoverArtUrl(config: NavidromeConfig, coverArtId: String): String? {
    if (coverArtId.isBlank()) return null
    val query = encodedQuery(subsonicAuthParameters(config) + listOf("id" to coverArtId, "size" to "320"))
    return "${config.baseUrl}/rest/getCoverArt.view?$query"
}
