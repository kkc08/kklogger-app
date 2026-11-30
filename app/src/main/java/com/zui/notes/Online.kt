package com.zui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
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

class ModeViewModel : ViewModel() {
    var mode by mutableStateOf("")
    var session by mutableStateOf<OnlineSession?>(null)
}

@Composable fun ModeApp(openDb: (String) -> NotesDb, model: ModeViewModel = viewModel()) {
    val mode = model.mode
    val session = model.session
    val db = remember(mode, session?.id) {
        when {
            mode == "offline" -> openDb("notepad.db")
            mode == "online" && session != null -> openDb("notepad-online-${session!!.id}.db")
            else -> null
        }
    }
    DisposableEffect(db) { onDispose { db?.close() } }
    if (db != null) {
        Notepad(db, session) { model.session = null; model.mode = "" }
    } else if (mode == "login") {
        LoginScreen(onBack = { model.mode = "" }, onLogin = { model.session = it; model.mode = "online" })
    } else {
        MaterialTheme { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Notepad", style = MaterialTheme.typography.headlineMedium)
            Text("Choose how to use this device. Offline and online data are kept separately.")
            Button(onClick = { model.session = null; model.mode = "offline" }, modifier = Modifier.fillMaxWidth()) { Text("Offline mode") }
            Text("Offline data stays only on this device, without backup or sync. Uninstalling or losing the device can lose it.")
            Button(onClick = { model.mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("Online mode") }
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
            } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Sign in failed" } finally { busy = false }
        } }, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
        OutlinedButton(enabled = !busy && name.isNotBlank() && password.length >= 12, onClick = { scope.launch {
            busy = true
            try { status = request("/auth/register", "POST", body = JSONObject().put("username", name).put("password", password)).getString("message"); password = "" }
            catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Registration failed" } finally { busy = false }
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
private data class SyncConflict(val key: String, val local: String?, val remote: RemoteRecord)
private data class SyncResult(val message: String, val conflicts: List<SyncConflict>)

private suspend fun remoteRecords(token: String): Map<String, RemoteRecord> {
    val remote = mutableMapOf<String, RemoteRecord>()
    val list = request("/records", token = token).getJSONArray("records")
    for (i in 0 until list.length()) {
        val item = list.getJSONObject(i); val kind = item.getString("kind"); val id = item.getString("id")
        require(kind == "note" || kind == "calendar") { "Unsupported server record" }
        val value = if (item.getBoolean("deleted")) null else canonical(kind, item.getJSONObject("data"))
        remote["$kind:$id"] = RemoteRecord(kind, id, item.getLong("version"), value)
    }
    return remote
}

private suspend fun localValue(db: NotesDb, key: String): String? {
    val parts = key.split(':', limit = 2)
    return if (parts[0] == "note") {
        db.notes().all().find { it.id == parts[1] }?.let { canonical("note", noteJson(it)) }
    } else {
        val id = parts[1]; val index = id.lastIndexOf(':')
        require(index > 0) { "Invalid calendar entry" }
        val date = id.substring(0, index); val hour = id.substring(index + 1).toInt()
        db.calendar().all().find { it.date == date && it.hour == hour }?.let { canonical("calendar", calendarJson(it)) }
    }
}

/** The local-value check and remote application happen in the same database transaction. */
private suspend fun applyRemote(db: NotesDb, key: String, record: RemoteRecord, expectedLocal: String?) {
    db.withTransaction {
        check(localValue(db, key) == expectedLocal) { "Local record changed; sync again before resolving." }
        if (record.kind == "note") {
            if (record.canonical == null) db.notes().delete(record.id) else {
                val obj = JSONObject(record.canonical)
                val existing = db.notes().all().find { it.id == record.id }
                db.notes().put(Note(id = record.id, title = obj.getString("title"), body = obj.getString("body"), tags = obj.getString("tags"), updated = obj.getLong("updated"), imageUri = existing?.imageUri, drawingData = if (obj.isNull("drawingData")) null else obj.getString("drawingData")))
            }
        } else {
            val index = record.id.lastIndexOf(':'); require(index > 0) { "Invalid calendar entry" }
            val date = record.id.substring(0, index); val hour = record.id.substring(index + 1).toInt()
            require(hour in 0..23) { "Invalid calendar hour" }
            java.time.LocalDate.parse(date)
            if (record.canonical == null) db.calendar().delete(date, hour) else db.calendar().put(CalendarEntry(date, hour, JSONObject(record.canonical).getString("text")))
        }
        db.baselines().put(SyncBaseline(key, record.version, record.canonical))
    }
}

private suspend fun pushRecord(token: String, key: String, value: String?, baseVersion: Long): Long {
    val parts = key.split(':', limit = 2)
    val body = JSONObject().put("kind", parts[0]).put("id", parts[1]).put("base_version", baseVersion).put("deleted", value == null)
    if (value != null) body.put("data", JSONObject(value))
    return request("/records", "PUT", token, body).getLong("version")
}

/** Manual three-way sync. A conflicting record is never overwritten without a user decision. */
private suspend fun synchronize(db: NotesDb, token: String): SyncResult {
    val local = mutableMapOf<String, String?>()
    db.notes().all().forEach { local["note:${it.id}"] = canonical("note", noteJson(it)) }
    db.calendar().all().forEach { local["calendar:${it.date}:${"%02d".format(java.util.Locale.ROOT, it.hour)}"] = canonical("calendar", calendarJson(it)) }
    val baselines = db.baselines().all().associateBy { it.key }
    val remote = remoteRecords(token)
    val conflicts = mutableListOf<SyncConflict>()
    val keys = (local.keys + baselines.keys + remote.keys).sorted()
    for (key in keys) {
        val l = local[key]; val base = baselines[key]; val r = remote[key]
        when (decideSync(l, base != null, base?.canonical, base?.version ?: 0, r != null, r?.canonical, r?.version ?: 0)) {
            SyncDecision.MISSING_HISTORY -> throw IllegalStateException("Server history is missing for $key. Sync stopped; other records may already have synced. Contact the administrator.")
            SyncDecision.NOOP -> Unit
            SyncDecision.CONFLICT -> conflicts.add(SyncConflict(key, l, requireNotNull(r)))
            SyncDecision.PUSH -> {
                check(localValue(db, key) == l) { "Local record changed while syncing; try again." }
                val version = pushRecord(token, key, l, r?.version ?: 0)
                db.baselines().put(SyncBaseline(key, version, l))
            }
            SyncDecision.PULL -> applyRemote(db, key, requireNotNull(r), l)
            SyncDecision.ADVANCE -> db.baselines().put(SyncBaseline(key, requireNotNull(r).version, l))
        }
    }
    val message = if (conflicts.isEmpty()) "Sync complete. Photos, videos, books and study history are not synced." else "${conflicts.size} conflict(s) need your review. Other records were synced."
    return SyncResult(message, conflicts)
}

private suspend fun resolveConflict(db: NotesDb, token: String, conflict: SyncConflict, keepLocal: Boolean) {
    val latest = remoteRecords(token)[conflict.key]
    when (validateConflict(localValue(db, conflict.key), conflict.local, latest != null, latest?.version ?: 0, conflict.remote.version, latest?.canonical, conflict.remote.canonical)) {
        ConflictValidation.LOCAL_CHANGED -> error("Local record changed; sync again to review it.")
        ConflictValidation.SERVER_CHANGED -> error("Server record changed; sync again to review the latest copy.")
        ConflictValidation.READY -> Unit
    }
    val verifiedRemote = requireNotNull(latest)
    if (keepLocal) {
        val version = pushRecord(token, conflict.key, conflict.local, verifiedRemote.version)
        db.baselines().put(SyncBaseline(conflict.key, version, conflict.local))
    } else {
        applyRemote(db, conflict.key, verifiedRemote, conflict.local)
    }
}

@Composable fun OnlineSettings(db: NotesDb, session: OnlineSession, onExit: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }; var status by remember { mutableStateOf("") }
    var keys by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var bots by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var pending by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var conflicts by remember { mutableStateOf<List<SyncConflict>>(emptyList()) }
    var reviewing by remember { mutableStateOf<SyncConflict?>(null) }
    var showKey by remember { mutableStateOf(false) }; var showBot by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    fun array(value: JSONArray): List<JSONObject> = (0 until value.length()).map { value.getJSONObject(it) }
    suspend fun refresh() {
        keys = array(request("/keys", token = session.token).getJSONArray("keys"))
        bots = array(request("/bots", token = session.token).getJSONArray("bots"))
        if (session.isAdmin) pending = array(request("/admin/pending", token = session.token).getJSONArray("users"))
    }
    fun runAction(action: suspend () -> Unit) {
        scope.launch { busy = true; try { action() } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Request failed" } finally { busy = false } }
    }
    LaunchedEffect(session.id) { runAction { refresh() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Online · ${session.username}", style = MaterialTheme.typography.headlineSmall)
        Text("Notes and calendar sync only when you press Sync now. Photos, videos, books and study history stay on this device. Existing offline data stays separate.")
        Button(onClick = { runAction { val result = synchronize(db, session.token); conflicts = result.conflicts; status = result.message } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Sync now") }
        if (status.isNotBlank()) Text(status)
        if (conflicts.isNotEmpty()) {
            Text("Conflicts to review", style = MaterialTheme.typography.titleMedium)
            Text("Each choice replaces the other copy. Review both before choosing.")
            conflicts.forEach { conflict ->
                OutlinedButton(onClick = { reviewing = conflict }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Review ${conflict.key}") }
            }
        }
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
    reviewing?.takeIf { !busy }?.let { conflict ->
        ConflictDialog(conflict, status, onDismiss = { reviewing = null }, onChoose = { keepLocal ->
            runAction {
                resolveConflict(db, session.token, conflict, keepLocal)
                conflicts = conflicts.filterNot { it.key == conflict.key }
                reviewing = null
                status = "Conflict resolved. ${conflicts.size} remaining."
            }
        })
    }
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

private fun describeConflictValue(key: String, value: String?): String {
    if (value == null) return "Deleted"
    val data = JSONObject(value)
    return if (key.startsWith("note:")) {
        val drawing = if (data.isNull("drawingData") || data.optString("drawingData").isBlank()) "No drawing" else "Drawing included"
        "Title: ${data.optString("title")}\n\n${data.optString("body")}\n\nTags: ${data.optString("tags")}\n$drawing"
    } else data.optString("text")
}

@Composable private fun ConflictDialog(conflict: SyncConflict, status: String, onDismiss: () -> Unit, onChoose: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review conflict") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(conflict.key, style = MaterialTheme.typography.labelMedium)
                Text("Device copy", style = MaterialTheme.typography.titleSmall)
                Text(describeConflictValue(conflict.key, conflict.local))
                HorizontalDivider()
                Text("Server copy", style = MaterialTheme.typography.titleSmall)
                Text(describeConflictValue(conflict.key, conflict.remote.canonical))
                HorizontalDivider()
                Text("Keeping one copy replaces the other, including any drawing; drawings are not previewed here. Deletions also propagate. Note images stay local and are not synced; choosing a deleted copy removes the note on this device.")
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onChoose(true) }) { Text("Keep device copy") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Later") }
                TextButton(onClick = { onChoose(false) }) { Text("Keep server copy") }
            }
        },
    )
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
