package com.zui.notes

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val BASE = "https://kk.tail86341f.ts.net/api/notepad/v1"
data class OnlineSession(val token: String, val id: String, val username: String, val isAdmin: Boolean)

private suspend fun request(path: String, method: String = "GET", token: String? = null, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
    val conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
        requestMethod = method; instanceFollowRedirects = false; connectTimeout = 12000; readTimeout = 30000
        setRequestProperty("Accept", "application/json")
        if (token != null) setRequestProperty("Authorization", "Bearer $token")
    }
    try {
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val status = conn.responseCode
        val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        val result = try { JSONObject(text) } catch (_: Exception) { JSONObject() }
        if (status !in 200..299) throw IllegalStateException(if (status == 409) "Conflict: the server changed. Sync again to review." else result.optString("detail", "Server request failed (HTTP $status)"))
        result
    } finally { conn.disconnect() }
}

@Composable fun ModeApp(secure: SharedPreferences, openDb: (String) -> NotesDb) {
    var mode by remember { mutableStateOf("") }
    var session by remember { mutableStateOf<OnlineSession?>(null) }
    val db = remember(mode, session?.id) {
        when {
            mode == "offline" -> openDb("notepad.db")
            mode == "online" && session != null -> openDb("notepad-online-${session!!.id}.db")
            else -> null
        }
    }
    DisposableEffect(db) { onDispose { db?.close() } }
    if (db != null) {
        Notepad(db, secure, session) { session = null; mode = "" }
    } else if (mode == "login") {
        LoginScreen(onBack = { mode = "" }, onLogin = { session = it; mode = "online" })
    } else {
        MaterialTheme { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Notepad", style = MaterialTheme.typography.headlineMedium)
            Text("Choose how to use this device. Offline and online data are kept separately.")
            Button(onClick = { session = null; mode = "offline" }, modifier = Modifier.fillMaxWidth()) { Text("Offline mode") }
            Text("Offline data stays only on this device, without backup or sync. Uninstalling or losing the device can lose it.")
            Button(onClick = { mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("Online mode") }
            Text("Online requires an approved account. Notes and calendar can be synchronized manually.")
        } }
    }
}

@Composable private fun LoginScreen(onBack: () -> Unit, onLogin: (OnlineSession) -> Unit) {
    var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    MaterialTheme { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Online account", style = MaterialTheme.typography.headlineMedium)
        Text("Sign up requires administrator approval. Passwords must have at least 12 characters.")
        OutlinedTextField(name, { name = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Button(enabled = !busy && name.isNotBlank() && password.isNotBlank(), onClick = { scope.launch {
            busy = true
            try {
                val r = request("/auth/login", "POST", body = JSONObject().put("username", name).put("password", password))
                val id = UUID.fromString(r.getString("id")).toString()
                onLogin(OnlineSession(r.getString("token"), id, r.getString("username"), r.getBoolean("is_admin")))
                password = ""
            } catch (e: Exception) { status = e.message ?: "Sign in failed" } finally { busy = false }
        } }, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
        OutlinedButton(enabled = !busy && name.isNotBlank() && password.length >= 12, onClick = { scope.launch {
            busy = true
            try { status = request("/auth/register", "POST", body = JSONObject().put("username", name).put("password", password)).getString("message"); password = "" }
            catch (e: Exception) { status = e.message ?: "Registration failed" } finally { busy = false }
        } }, modifier = Modifier.fillMaxWidth()) { Text("Sign up") }
        TextButton(onClick = onBack, enabled = !busy) { Text("Back") }
        if (status.isNotBlank()) Text(status)
    } }
}

@Composable fun OfflineSettings() {
    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Offline mode", style = MaterialTheme.typography.headlineSmall)
        Text("Your notes and calendar remain on this device. This mode does not back up or sync. Losing or uninstalling the app may lose your data.")
    }
}

private fun noteJson(n: Note) = JSONObject().put("title", n.title).put("body", n.body).put("tags", n.tags).put("updated", n.updated).put("drawingData", n.drawingData ?: JSONObject.NULL)
private fun calendarJson(e: CalendarEntry) = JSONObject().put("text", e.text)
private fun canonical(kind: String, data: JSONObject?): String? {
    if (data == null) return null
    return if (kind == "note") JSONObject().put("title", data.getString("title")).put("body", data.getString("body")).put("tags", data.getString("tags")).put("updated", data.getLong("updated")).put("drawingData", if (data.isNull("drawingData")) JSONObject.NULL else data.getString("drawingData")).toString()
    else JSONObject().put("text", data.getString("text")).toString()
}
private data class RemoteRecord(val kind: String, val id: String, val version: Long, val canonical: String?)

/** Manual three-way sync. Conflicts are left untouched on both sides. */
private suspend fun synchronize(db: NotesDb, token: String): String {
    val local = mutableMapOf<String, String?>()
    db.notes().all().forEach { local["note:${it.id}"] = canonical("note", noteJson(it)) }
    db.calendar().all().forEach { local["calendar:${it.date}:${"%02d".format(it.hour)}"] = canonical("calendar", calendarJson(it)) }
    val baselines = db.baselines().all().associateBy { it.key }
    val remote = mutableMapOf<String, RemoteRecord>()
    val list = request("/records", token = token).getJSONArray("records")
    for (i in 0 until list.length()) {
        val item = list.getJSONObject(i); val kind = item.getString("kind"); val id = item.getString("id")
        require(kind == "note" || kind == "calendar") { "Unsupported server record" }
        val value = if (item.getBoolean("deleted")) null else canonical(kind, item.getJSONObject("data"))
        remote["$kind:$id"] = RemoteRecord(kind, id, item.getLong("version"), value)
    }
    val conflicts = mutableListOf<String>()
    val keys = (local.keys + baselines.keys + remote.keys).sorted()
    for (key in keys) {
        val parts = key.split(':', limit = 2); val kind = parts[0]; val id = parts[1]
        val l = local[key]; val base = baselines[key]; val r = remote[key]
        if (base != null && r == null) throw IllegalStateException("Server history is missing; no data was overwritten. Contact the administrator.")
        if (r == null) {
            if (l != null) {
                val body = JSONObject().put("kind", kind).put("id", id).put("base_version", 0).put("deleted", false).put("data", JSONObject(l))
                val version = request("/records", "PUT", token, body).getLong("version")
                db.baselines().put(SyncBaseline(key, version, l))
            }
            continue
        }
        val localChanged = if (base == null) l != null else l != base.canonical
        val remoteChanged = base == null || r.version != base.version
        when {
            localChanged && remoteChanged && l != r.canonical -> { conflicts.add(key); continue }
            localChanged && !remoteChanged -> {
                val body = JSONObject().put("kind", kind).put("id", id).put("base_version", r.version).put("deleted", l == null)
                if (l != null) body.put("data", JSONObject(l))
                val version = request("/records", "PUT", token, body).getLong("version")
                db.baselines().put(SyncBaseline(key, version, l))
            }
            remoteChanged && !localChanged -> db.withTransaction {
                if (kind == "note") {
                    if (r.canonical == null) db.notes().delete(id) else {
                        val obj = JSONObject(r.canonical)
                        val existing = db.notes().all().find { it.id == id }
                        db.notes().put(Note(id = id, title = obj.getString("title"), body = obj.getString("body"), tags = obj.getString("tags"), updated = obj.getLong("updated"), imageUri = existing?.imageUri, drawingData = if (obj.isNull("drawingData")) null else obj.getString("drawingData")))
                    }
                } else {
                    val index = id.lastIndexOf(':'); require(index > 0) { "Invalid calendar entry" }
                    val date = id.substring(0, index); val hour = id.substring(index + 1).toInt()
                    if (r.canonical == null) db.calendar().delete(date, hour) else db.calendar().put(CalendarEntry(date, hour, JSONObject(r.canonical).getString("text")))
                }
                db.baselines().put(SyncBaseline(key, r.version, r.canonical))
            }
            remoteChanged && l == r.canonical -> db.baselines().put(SyncBaseline(key, r.version, l))
        }
    }
    return if (conflicts.isEmpty()) "Sync complete. Photos, videos, books and study history are not synced." else "Conflicts left unchanged: ${conflicts.joinToString()}. Conflict resolution is not yet available."
}

@Composable fun OnlineSettings(db: NotesDb, session: OnlineSession, onExit: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }; var status by remember { mutableStateOf("") }
    var keys by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var bots by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var pending by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var showKey by remember { mutableStateOf(false) }; var showBot by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    fun array(value: JSONArray): List<JSONObject> = (0 until value.length()).map { value.getJSONObject(it) }
    suspend fun refresh() {
        keys = array(request("/keys", token = session.token).getJSONArray("keys"))
        bots = array(request("/bots", token = session.token).getJSONArray("bots"))
        if (session.isAdmin) pending = array(request("/admin/pending", token = session.token).getJSONArray("users"))
    }
    fun runAction(action: suspend () -> Unit) {
        scope.launch { busy = true; try { action() } catch (e: Exception) { status = e.message ?: "Request failed" } finally { busy = false } }
    }
    LaunchedEffect(session.id) { runAction { refresh() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Online · ${session.username}", style = MaterialTheme.typography.headlineSmall)
        Text("Notes and calendar sync only when you press Sync now. Photos, videos, books and study history stay on this device. Existing offline data stays separate.")
        Button(onClick = { runAction { status = synchronize(db, session.token) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Sync now") }
        if (status.isNotBlank()) Text(status)
        Text("Manage API keys", style = MaterialTheme.typography.titleMedium)
        Text("Keys are encrypted on the server. The daily update is a plain calendar summary and does not use the selected AI key.")
        keys.forEach { k -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${k.optString("name")} · ${k.optString("provider")}", Modifier.weight(1f))
            TextButton(onClick = { runAction { request("/keys/${k.getString("id")}", "DELETE", session.token); refresh(); status = "Key removed." } }) { Text("Remove") }
        } }
        OutlinedButton(onClick = { showKey = true }, enabled = !busy) { Text("Add API key") }
        Text("Manage bots", style = MaterialTheme.typography.titleMedium)
        bots.forEach { b -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${b.optString("name")} · ${b.optJSONArray("chats")?.length() ?: 0} chat(s)", Modifier.weight(1f))
            TextButton(onClick = { runAction { request("/bots/${b.getString("id")}", "DELETE", session.token); refresh(); status = "Bot removed." } }) { Text("Remove") }
        } }
        OutlinedButton(onClick = { showBot = true }, enabled = !busy && keys.isNotEmpty()) { Text("Add bot") }
        if (keys.isEmpty()) Text("Add a key before adding a bot.")
        if (session.isAdmin) {
            Text("Admin panel · pending registrations", style = MaterialTheme.typography.titleMedium)
            if (pending.isEmpty()) Text("No pending requests.")
            pending.forEach { u -> Column {
                Text(u.optString("username"))
                Row {
                    TextButton(onClick = { runAction { request("/admin/users/${u.getString("id")}/approve", "POST", session.token); refresh() } }) { Text("Approve") }
                    TextButton(onClick = { runAction { request("/admin/users/${u.getString("id")}/reject", "POST", session.token); refresh() } }) { Text("Reject") }
                }
            } }
        }
        OutlinedButton(onClick = { runAction { refresh(); status = "Settings refreshed." } }, enabled = !busy) { Text("Refresh") }
        OutlinedButton(onClick = { showPassword = true }, enabled = !busy) { Text("Change password") }
        TextButton(onClick = { runAction { request("/auth/logout", "POST", session.token); onExit() } }, enabled = !busy) { Text("Sign out") }
    }
    if (busy) AlertDialog(onDismissRequest = {}, title = { Text("Working…") }, text = { Text("Please wait for the server request to finish.") }, confirmButton = {})
    if (showKey) KeyDialog(onDismiss = { showKey = false }, onSave = { name, provider, secret ->
        showKey = false; runAction { request("/keys", "POST", session.token, JSONObject().put("name", name).put("provider", provider).put("secret", secret)); refresh(); status = "Key added." }
    })
    if (showBot) BotDialog(keys, onDismiss = { showBot = false }, onSave = { name, token, key, chats ->
        showBot = false; runAction { request("/bots", "POST", session.token, JSONObject().put("name", name).put("token", token).put("key_id", key).put("chats", JSONArray(chats))); refresh(); status = "Bot added." }
    })
    if (showPassword) PasswordDialog(onDismiss = { showPassword = false }, onSave = { old, new ->
        showPassword = false; runAction { request("/auth/change-password", "POST", session.token, JSONObject().put("current_password", old).put("new_password", new)); onExit() }
    })
}

@Composable private fun KeyDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }; var secret by remember { mutableStateOf("") }; var provider by remember { mutableStateOf("openrouter") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add API key") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        Row { listOf("openrouter", "nvidia").forEach { p -> FilterChip(selected = provider == p, onClick = { provider = p }, label = { Text(if (p == "nvidia") "NVIDIA NIM" else "OpenRouter") }) } }
        OutlinedTextField(name, { name = it }, label = { Text("Name") })
        OutlinedTextField(secret, { secret = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
    } }, confirmButton = { TextButton(enabled = name.isNotBlank() && secret.isNotBlank(), onClick = { onSave(name.trim(), provider, secret) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun BotDialog(keys: List<JSONObject>, onDismiss: () -> Unit, onSave: (String, String, String, List<String>) -> Unit) {
    var name by remember { mutableStateOf("") }; var token by remember { mutableStateOf("") }; var chats by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(keys.firstOrNull()?.optString("id") ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add Telegram bot") }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(name, { name = it }, label = { Text("Bot name") })
        OutlinedTextField(token, { token = it }, label = { Text("Bot token") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(chats, { chats = it }, label = { Text("Chat IDs, comma separated") })
        Text("Associated API key")
        keys.forEach { k -> FilterChip(selected = key == k.getString("id"), onClick = { key = k.getString("id") }, label = { Text("${k.optString("name")} · ${k.optString("provider")}") }) }
    } }, confirmButton = { TextButton(enabled = name.isNotBlank() && token.isNotBlank() && chats.isNotBlank() && key.isNotBlank(), onClick = { onSave(name.trim(), token.trim(), key, chats.split(',').map { it.trim() }.filter { it.isNotEmpty() }) }) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun PasswordDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var old by remember { mutableStateOf("") }; var new by remember { mutableStateOf("") }; var again by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Change password") }, text = { Column {
        OutlinedTextField(old, { old = it }, label = { Text("Current password") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(new, { new = it }, label = { Text("New password (12+ characters)") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(again, { again = it }, label = { Text("Repeat new password") }, visualTransformation = PasswordVisualTransformation())
        Text("Changing your password signs out all devices.")
    } }, confirmButton = { TextButton(enabled = old.isNotBlank() && new.length >= 12 && new == again, onClick = { onSave(old, new) }) { Text("Change") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
