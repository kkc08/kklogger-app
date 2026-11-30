package com.zui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal const val BASE = "https://kk.tail86341f.ts.net/api/notepad/v1"
data class OnlineSession(val token: String, val id: String, val username: String, val isAdmin: Boolean)
internal class ServerRequestException(val status: Int, message: String) : IllegalStateException(message)

internal suspend fun request(path: String, method: String = "GET", token: String? = null, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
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
        val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { reader ->
            val out = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                ensureActive()
                val n = reader.read(buffer)
                if (n < 0) break
                check(out.length + n <= 10_000_000) { "Server response is too large to process safely." }
                out.append(buffer, 0, n)
            }
            out.toString()
        }.orEmpty()
        ensureActive()
        val result = try { JSONObject(text) } catch (_: Exception) {
            if (status in 200..299) throw IllegalStateException("Server returned an invalid response.")
            JSONObject()
        }
        if (status !in 200..299) throw ServerRequestException(status, if (status == 409) "Conflict: the server changed. Sync again to review." else result.optString("detail", "Server request failed (HTTP $status)"))
        result
    } finally { conn.disconnect() }
}

class ModeViewModel : ViewModel() {
    var mode by mutableStateOf("")
    var session by mutableStateOf<OnlineSession?>(null)
    var restoreFinished by mutableStateOf(false)
    var loginNotice by mutableStateOf("")
}

@Composable fun ModeApp(openDb: (String) -> NotesDb, model: ModeViewModel = viewModel()) {
    val context = LocalContext.current
    var restoreBusy by remember { mutableStateOf(false) }
    var restoreError by remember { mutableStateOf("") }
    var restoreAttempt by remember { mutableIntStateOf(0) }
    fun disableReports(): Boolean = try { PhoneReportScheduler.disable(context); true }
        catch (_: Exception) { Toast.makeText(context, "Could not disable phone reports. Try again before switching modes.", Toast.LENGTH_LONG).show(); false }
    fun clearSavedSession(): Boolean = try {
        if (SessionStore.exists(context)) SessionStore(context).clear()
        true
    } catch (_: Exception) {
        Toast.makeText(context, "Could not remove the saved session. Try again.", Toast.LENGTH_LONG).show()
        false
    }

    LaunchedEffect(model, restoreAttempt) {
        if (!model.restoreFinished) {
            restoreBusy = true
            restoreError = ""
            try {
                val saved = withContext(Dispatchers.IO) {
                    if (SessionStore.exists(context)) SessionStore(context).read() else null
                }
                if (saved == null) {
                    model.restoreFinished = true
                } else {
                    try {
                        val result = request("/auth/session", token = saved.token)
                        val id = UUID.fromString(result.getString("id")).toString()
                        check(restoredAccountMatches(saved.id, id)) { "Account did not match the saved session" }
                        val restored = OnlineSession(saved.token, id, result.getString("username"), result.getBoolean("is_admin"))
                        withContext(Dispatchers.IO) { SessionStore(context).save(restored) }
                        model.session = restored
                        model.mode = "online"
                        model.restoreFinished = true
                    } catch (e: ServerRequestException) {
                        if (sessionRestoreFailure(e.status) != SessionRestoreFailure.SIGN_IN_AGAIN) throw e
                        check(disableReports()) { "Could not disable phone reports" }
                        check(withContext(Dispatchers.IO) { SessionStore(context).clear(); true })
                        model.loginNotice = "Your session expired or was revoked. Please sign in again."
                        model.mode = "login"
                        model.restoreFinished = true
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                restoreError = "Could not restore the saved session. Check the connection and retry. Your local data has not been removed."
            } finally { restoreBusy = false }
        }
    }

    if (!model.restoreFinished) {
        MaterialTheme { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Restoring online session", style = MaterialTheme.typography.headlineSmall)
            if (restoreBusy) Text("Checking your saved session with the server…")
            if (restoreError.isNotBlank()) {
                Text(restoreError)
                Button(onClick = { restoreAttempt++ }, enabled = !restoreBusy) { Text("Retry") }
                OutlinedButton(onClick = {
                    if (disableReports() && clearSavedSession()) {
                        model.session = null; model.mode = "offline"; model.restoreFinished = true
                    }
                }, enabled = !restoreBusy) { Text("Use separate offline mode") }
                TextButton(onClick = {
                    if (disableReports() && clearSavedSession()) {
                        model.session = null; model.mode = ""; model.restoreFinished = true
                    }
                }, enabled = !restoreBusy) { Text("Forget sign-in and choose mode") }
                Text("Forgetting sign-in does not delete your notes or other local data.")
            }
        } }
        return
    }

    val mode = model.mode
    val session = model.session
    val db = remember(mode, session?.id) {
        when {
            mode == "offline" -> openDb("notepad.db")
            mode == "online" && session != null -> openDb("notepad-online-${session.id}.db")
            else -> null
        }
    }
    DisposableEffect(db) { onDispose { db?.close() } }
    if (db != null) {
        Notepad(db, session) {
            if (disableReports() && clearSavedSession()) { model.session = null; model.mode = "" }
        }
    } else if (mode == "login") {
        LoginScreen(notice = model.loginNotice, onBack = { model.loginNotice = ""; model.mode = "" }, onLogin = {
            val otherAccount = try { PhoneReportStore(context).activeAccount()?.let { account -> account != it.id } == true } catch (_: Exception) { true }
            check(!otherAccount || disableReports()) { "Could not disable reports for the previous account" }
            withContext(Dispatchers.IO) { SessionStore(context).save(it) }
            model.loginNotice = ""; model.session = it; model.mode = "online"
        })
    } else {
        MaterialTheme { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Notepad", style = MaterialTheme.typography.headlineMedium)
            Text("Choose how to use this device. Offline and online data are kept separately.")
            Button(onClick = { if (disableReports() && clearSavedSession()) { model.session = null; model.mode = "offline" } }, modifier = Modifier.fillMaxWidth()) { Text("Offline mode") }
            Text("Offline data stays only on this device, without backup or sync. Uninstalling or losing the device can lose it.")
            Button(onClick = { model.mode = "login" }, modifier = Modifier.fillMaxWidth()) { Text("Online mode") }
            Text("Online requires an approved account. The phone securely stores a session token for automatic sign-in; the password is not saved. Choosing offline mode clears the saved session and disables scheduled phone reports.")
        } }
    }
}

@Composable private fun LoginScreen(notice: String, onBack: () -> Unit, onLogin: suspend (OnlineSession) -> Unit) {
    var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var status by remember(notice) { mutableStateOf(notice) }; var busy by remember { mutableStateOf(false) }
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

private fun descriptor(binding: MediaBinding) = MediaDescriptor(binding.mediaId, binding.size, binding.sha256, binding.mediaType)
private fun mediaJson(item: MediaDescriptor) = JSONObject().put("id", item.id).put("size", item.size).put("sha256", item.sha256).put("media_type", item.mediaType)
private fun readMedia(data: JSONObject, kind: String): MediaDescriptor? {
    if (data.isNull("media")) return null
    val media = data.getJSONObject("media")
    val item = MediaDescriptor(media.getString("id"), media.getLong("size"), media.getString("sha256"), media.getString("media_type"))
    require(item.mediaType == if (kind == "note") "image" else "video") { "Invalid attachment type" }
    return item
}
private suspend fun localMedia(db: NotesDb, key: String, uri: String?): MediaDescriptor? {
    if (uri.isNullOrBlank()) return null
    val binding = db.mediaBindings().get(key)
    check(binding != null && binding.localUri == uri && binding.uploaded) { "Attachment changed; sync again." }
    return descriptor(binding)
}
private suspend fun noteJson(db: NotesDb, n: Note) = JSONObject().put("title", n.title).put("body", n.body).put("tags", n.tags).put("updated", n.updated).put("drawingData", n.drawingData ?: JSONObject.NULL).put("media", localMedia(db, "note:${n.id}", n.imageUri)?.let(::mediaJson) ?: JSONObject.NULL).put("libraryId", n.libraryId ?: JSONObject.NULL)
private fun calendarJson(e: CalendarEntry) = JSONObject().put("text", e.text)
private fun libraryJson(item: LibraryItem) = JSONObject().put("name", item.name).put("type", item.type).put("parentId", item.parentId ?: JSONObject.NULL)
private suspend fun studyJson(db: NotesDb, item: StudySession) = JSONObject().put("title", item.title).put("startedAt", item.startedAt).put("endedAt", item.endedAt).put("breakSeconds", item.breakSeconds).put("media", localMedia(db, "study:${item.id}", item.videoUri)?.let(::mediaJson) ?: JSONObject.NULL)
private fun canonical(kind: String, data: JSONObject?): String? {
    if (data == null) return null
    return when (kind) {
        "note" -> JSONObject().put("title", data.getString("title")).put("body", data.getString("body")).put("tags", data.getString("tags")).put("updated", data.getLong("updated")).put("drawingData", if (data.isNull("drawingData")) JSONObject.NULL else data.getString("drawingData")).put("media", readMedia(data, kind)?.let(::mediaJson) ?: JSONObject.NULL).put("libraryId", if (data.isNull("libraryId")) JSONObject.NULL else data.getString("libraryId").also { require(validLibraryId(it)) { "Invalid note location" } }).toString()
        "calendar" -> JSONObject().put("text", data.getString("text")).toString()
        "library" -> JSONObject().put("name", data.getString("name")).put("type", data.getString("type")).put("parentId", if (data.isNull("parentId")) JSONObject.NULL else data.getString("parentId")).toString()
        "study" -> JSONObject().put("title", data.getString("title")).put("startedAt", data.getLong("startedAt")).put("endedAt", data.getLong("endedAt")).put("breakSeconds", data.getLong("breakSeconds")).put("media", readMedia(data, kind)?.let(::mediaJson) ?: JSONObject.NULL).toString()
        else -> error("Unsupported record kind")
    }
}
internal data class RemoteRecord(val kind: String, val id: String, val version: Long, val canonical: String?)
internal data class SyncConflict(val key: String, val local: String?, val remote: RemoteRecord)
private data class SyncResult(val message: String, val conflicts: List<SyncConflict>)

private suspend fun remoteRecords(token: String): Map<String, RemoteRecord> {
    val remote = mutableMapOf<String, RemoteRecord>()
    val list = request("/records", token = token).getJSONArray("records")
    for (i in 0 until list.length()) {
        val item = list.getJSONObject(i); val kind = item.getString("kind"); val id = item.getString("id")
        val version = item.getLong("version")
        require(validRemoteRecord(kind, id, version)) { "Invalid server record; sync stopped." }
        val value = if (item.getBoolean("deleted")) null else canonical(kind, item.getJSONObject("data"))
        check(remote.put("$kind:$id", RemoteRecord(kind, id, version, value)) == null) { "Duplicate server record; sync stopped." }
    }
    return remote
}

private suspend fun localValue(db: NotesDb, key: String): String? {
    val parts = key.split(':', limit = 2)
    return when (parts[0]) {
        "note" -> db.notes().get(parts[1])?.let { canonical("note", noteJson(db, it)) }
        "library" -> db.library().get(parts[1])?.let { canonical("library", libraryJson(it)) }
        "study" -> db.sessions().get(parts[1])?.let { canonical("study", studyJson(db, it)) }
        "calendar" -> {
            val id = parts[1]; val index = id.lastIndexOf(':')
            require(index > 0) { "Invalid calendar entry" }
            val date = id.substring(0, index); val hour = id.substring(index + 1).toInt()
            db.calendar().get(date, hour)?.let { canonical("calendar", calendarJson(it)) }
        }
        else -> error("Unsupported record kind")
    }
}

private suspend fun prepareAttachment(db: NotesDb, transfer: MediaTransfer, kind: String, id: String, uri: String?) {
    if (uri.isNullOrBlank()) return
    val key = "$kind:$id"
    var binding = db.mediaBindings().get(key)
    if (binding == null || binding.localUri != uri) {
        val item = transfer.snapshot(Uri.parse(uri), if (kind == "note") "image" else "video")
        val privateUri = transfer.uriFor(item).toString()
        val created = MediaBinding(key, privateUri, item.id, item.size, item.sha256, item.mediaType, false)
        binding = created
        db.withTransaction {
            if (kind == "note") {
                val current = db.notes().get(id)
                check(current != null && current.imageUri == uri) { "Attachment changed during sync." }
                db.notes().put(current.copy(imageUri = privateUri))
            } else {
                val current = db.sessions().get(id)
                check(current != null && current.videoUri == uri) { "Attachment changed during sync." }
                db.sessions().put(current.copy(videoUri = privateUri))
            }
            db.mediaBindings().put(created)
        }
    }
    val pending = requireNotNull(binding)
    if (!pending.uploaded) {
        transfer.upload(descriptor(pending))
        db.withTransaction {
            check(db.mediaBindings().get(key) == pending) { "Attachment changed during upload." }
            db.mediaBindings().put(pending.copy(uploaded = true))
        }
    } else transfer.ensureLocal(descriptor(pending))
}

/** Download first, then atomically recheck the local record before applying it. */
private suspend fun applyRemote(db: NotesDb, transfer: MediaTransfer, key: String, record: RemoteRecord, expectedLocal: String?) {
    val attachment = if (record.canonical != null && record.kind in setOf("note", "study")) readMedia(JSONObject(record.canonical), record.kind) else null
    val restoredUri = attachment?.let { transfer.download(it).toString() }
    db.withTransaction {
        check(localValue(db, key) == expectedLocal) { "Local record changed; sync again before resolving." }
        if (record.kind == "note") {
            if (record.canonical == null) db.notes().delete(record.id) else {
                val obj = JSONObject(record.canonical)
                db.notes().put(Note(id = record.id, title = obj.getString("title"), body = obj.getString("body"), tags = obj.getString("tags"), updated = obj.getLong("updated"), imageUri = restoredUri, drawingData = if (obj.isNull("drawingData")) null else obj.getString("drawingData"), libraryId = if (obj.isNull("libraryId")) null else obj.getString("libraryId")))
            }
        } else if (record.kind == "calendar") {
            val index = record.id.lastIndexOf(':'); require(index > 0) { "Invalid calendar entry" }
            val date = record.id.substring(0, index); val hour = record.id.substring(index + 1).toInt()
            require(hour in 0..23) { "Invalid calendar hour" }
            java.time.LocalDate.parse(date)
            if (record.canonical == null) db.calendar().delete(date, hour) else db.calendar().put(CalendarEntry(date, hour, JSONObject(record.canonical).getString("text")))
        } else if (record.kind == "library") {
            if (record.canonical == null) db.library().delete(record.id) else {
                val obj = JSONObject(record.canonical)
                require(obj.getString("type") in setOf("BOOK", "CHAPTER", "SUBTOPIC"))
                db.library().put(LibraryItem(id = record.id, name = obj.getString("name"), type = obj.getString("type"), parentId = if (obj.isNull("parentId")) null else obj.getString("parentId")))
            }
        } else if (record.kind == "study") {
            if (record.canonical == null) db.sessions().delete(record.id) else {
                val obj = JSONObject(record.canonical)
                db.sessions().put(StudySession(id = record.id, title = obj.getString("title"), startedAt = obj.getLong("startedAt"), endedAt = obj.getLong("endedAt"), breakSeconds = obj.getLong("breakSeconds"), videoUri = restoredUri))
            }
        } else error("Unsupported record kind")
        if (record.kind in setOf("note", "study")) {
            if (attachment == null) db.mediaBindings().delete(key)
            else db.mediaBindings().put(MediaBinding(key, requireNotNull(restoredUri), attachment.id, attachment.size, attachment.sha256, attachment.mediaType, true))
        }
        db.baselines().put(SyncBaseline(key, record.version, record.canonical))
    }
}

private suspend fun pushRecord(token: String, key: String, value: String?, baseVersion: Long): Long {
    val parts = key.split(':', limit = 2)
    val body = JSONObject().put("kind", parts[0]).put("id", parts[1]).put("base_version", baseVersion).put("deleted", value == null).put("media_supported", true).put("hierarchy_supported", true)
    if (value != null) body.put("data", JSONObject(value))
    return request("/records", "PUT", token, body).getLong("version")
}

private suspend fun requireHierarchyCapability(token: String) {
    val capabilities = try { request("/capabilities", token = token) }
    catch (e: ServerRequestException) { if (e.status == 404) error("The server needs a book-view update before syncing safely.") else throw e }
    check(capabilities.optInt("note_hierarchy", 0) == 1) { "The server needs a book-view update before syncing safely." }
}

/** Manual three-way sync. A conflicting record is never overwritten without a user decision. */
private suspend fun synchronize(db: NotesDb, transfer: MediaTransfer, token: String): SyncResult {
    requireHierarchyCapability(token)
    db.notes().all().forEach { prepareAttachment(db, transfer, "note", it.id, it.imageUri) }
    db.sessions().all().forEach { prepareAttachment(db, transfer, "study", it.id, it.videoUri) }
    val local = mutableMapOf<String, String?>()
    db.notes().all().forEach { local["note:${it.id}"] = canonical("note", noteJson(db, it)) }
    db.calendar().all().forEach { local["calendar:${it.date}:${"%02d".format(java.util.Locale.ROOT, it.hour)}"] = canonical("calendar", calendarJson(it)) }
    db.library().all().forEach { local["library:${it.id}"] = canonical("library", libraryJson(it)) }
    db.sessions().all().forEach { local["study:${it.id}"] = canonical("study", studyJson(db, it)) }
    val baselines = db.baselines().all().associate { baseline ->
        val kind = baseline.key.substringBefore(':')
        baseline.key to baseline.copy(canonical = baseline.canonical?.let { canonical(kind, JSONObject(it)) })
    }
    val remote = remoteRecords(token)
    val conflicts = mutableListOf<SyncConflict>()
    val keys = (local.keys + baselines.keys + remote.keys).sorted()
    for (key in keys) {
        val l = local[key]; val base = baselines[key]; val r = remote[key]
        when (decideSync(l, base != null, base?.canonical, base?.version ?: 0, r != null, r?.canonical, r?.version ?: 0)) {
            SyncDecision.MISSING_HISTORY -> throw IllegalStateException("Server history is missing for $key. Sync stopped; other records may already have synced. Contact the administrator.")
            SyncDecision.INCONSISTENT_HISTORY -> throw IllegalStateException("Server history changed unexpectedly for $key. Sync stopped; contact the administrator before continuing.")
            SyncDecision.NOOP -> Unit
            SyncDecision.CONFLICT -> conflicts.add(SyncConflict(key, l, requireNotNull(r)))
            SyncDecision.PUSH -> {
                check(localValue(db, key) == l) { "Local record changed while syncing; try again." }
                val version = pushRecord(token, key, l, r?.version ?: 0)
                db.baselines().put(SyncBaseline(key, version, l))
            }
            SyncDecision.PULL -> {
                val record = requireNotNull(r)
                val hasAttachment = when (record.kind) {
                    "note" -> !db.notes().get(record.id)?.imageUri.isNullOrBlank()
                    "study" -> !db.sessions().get(record.id)?.videoUri.isNullOrBlank()
                    else -> false
                }
                if (needsAttachmentDeletionReview(record.kind, record.canonical, hasAttachment)) conflicts.add(SyncConflict(key, l, record))
                else applyRemote(db, transfer, key, record, l)
            }
            SyncDecision.ADVANCE -> db.baselines().put(SyncBaseline(key, requireNotNull(r).version, l))
        }
    }
    val message = if (conflicts.isEmpty()) "Records and attachments synced (experimental; verify on another device)." else "${conflicts.size} conflict(s) need your review. Other records were synced."
    return SyncResult(message, conflicts)
}

private suspend fun resolveConflict(db: NotesDb, transfer: MediaTransfer, token: String, conflict: SyncConflict, keepLocal: Boolean) {
    requireHierarchyCapability(token)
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
        applyRemote(db, transfer, conflict.key, verifiedRemote, conflict.local)
    }
}

internal class SecretRestoreCoordinator(private val context: android.content.Context, private val session: OnlineSession) {
    private val mutex = Mutex()
    var status by mutableStateOf("Waiting to restore account keys")
        private set
    var busy by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set

    suspend fun restore() = mutex.withLock {
        busy = true; status = "Restoring account keys…"
        try {
            val aiStore = PhoneAiKeys(context)
            val botStore = PhoneReportStore(context)
            val aiSnapshot = aiStore.snapshot(session.id)
            val botSnapshot = botStore.bots(session.id).map { it.id }.toSet()
            val result = request("/restore/secrets", token = session.token)
            val keys = result.getJSONArray("keys")
            val bots = result.getJSONArray("bots")
            val ids = mutableSetOf<String>(); val botIds = mutableSetOf<String>()
            var unavailable = 0
            for (i in 0 until keys.length()) {
                val key = keys.getJSONObject(i); val id = UUID.fromString(key.getString("id")).toString()
                check(ids.add(id)) { "Duplicate key in restore response." }
                val secret = key.getString("secret")
                if (secret.isBlank()) unavailable++ else aiStore.save(session.id, id, secret)
            }
            for (i in 0 until bots.length()) {
                val bot = bots.getJSONObject(i); val id = UUID.fromString(bot.getString("id")).toString()
                check(botIds.add(id)) { "Duplicate bot in restore response." }
                val chats = bot.getJSONArray("chats")
                botStore.saveBot(session.id, id, bot.getString("name"), bot.getString("token"), (0 until chats.length()).map { chats.getString(it) })
            }
            aiStore.reconcile(session.id, ids, aiSnapshot)
            botSnapshot.filter { it !in botIds }.forEach { botStore.removeBot(session.id, it) }
            if (botStore.isActive(session.id) && botIds.isEmpty()) PhoneReportScheduler.disable(context)
            revision++
            status = if (unavailable == 0) "AI keys and bot tokens restored on this phone." else "$unavailable key(s) have no server secret and need re-entry."
        } catch (e: CancellationException) { status = "Account key restore interrupted."; throw e }
        catch (_: Exception) { status = "Could not restore account keys. Retry in Settings after updating the server."; throw IllegalStateException(status) }
        finally { busy = false }
    }
}

internal class SyncCoordinator(context: android.content.Context, private val db: NotesDb, private val session: OnlineSession) {
    private val transfer = MediaTransfer(context, session.id, session.token)
    private val mutex = Mutex()
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf("Waiting to sync")
        private set
    var conflicts by mutableStateOf<List<SyncConflict>>(emptyList())
        private set

    suspend fun sync() = mutex.withLock {
        busy = true
        status = "Syncing…"
        try {
            val result = synchronize(db, transfer, session.token)
            conflicts = result.conflicts
            status = result.message
        } catch (e: CancellationException) {
            status = "Sync interrupted; it will retry when online."
            throw e
        } catch (e: Exception) {
            status = if (e is ServerRequestException && e.status == 401) "Session expired or revoked. Exit and sign in again." else "Sync failed: ${e.message ?: "unknown error"}. Retry when connected."
            throw e
        } finally {
            busy = false
        }
    }

    suspend fun resolve(conflict: SyncConflict, keepLocal: Boolean) = mutex.withLock {
        busy = true
        try {
            resolveConflict(db, transfer, session.token, conflict, keepLocal)
            conflicts = conflicts.filterNot { it.key == conflict.key }
            status = if (conflicts.isEmpty()) "Conflict resolved. Sync will continue." else "${conflicts.size} conflict(s) need review."
        } finally {
            busy = false
        }
    }
}

@Composable internal fun OnlineSettings(session: OnlineSession, sync: SyncCoordinator, secretRestore: SecretRestoreCoordinator, onExit: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val phoneStore = remember(context) { try { PhoneReportStore(context) } catch (_: Exception) { null } }
    val phoneAiKeys = remember(context) { try { PhoneAiKeys(context) } catch (_: Exception) { null } }
    var phoneRevision by remember { mutableIntStateOf(0) }
    var configurePhoneBot by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }; var status by remember { mutableStateOf("") }
    var keys by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var bots by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var pending by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val conflicts = sync.conflicts
    var reviewing by remember { mutableStateOf<SyncConflict?>(null) }
    var showKey by remember { mutableStateOf(false) }; var showBot by remember { mutableStateOf(false) }
    var removeKey by remember { mutableStateOf<JSONObject?>(null) }; var removeBot by remember { mutableStateOf<JSONObject?>(null) }
    var showPassword by remember { mutableStateOf(false) }
    fun array(value: JSONArray): List<JSONObject> = (0 until value.length()).map { value.getJSONObject(it) }
    suspend fun refresh() {
        keys = array(request("/keys", token = session.token).getJSONArray("keys"))
        bots = array(request("/bots", token = session.token).getJSONArray("bots"))
        phoneStore?.updateChats(session.id, bots)
        val localIds = phoneStore?.bots(session.id)?.map { it.id }?.toSet().orEmpty()
        if (phoneStore?.isActive(session.id) == true && (bots.isEmpty() || bots.any { it.getString("id") !in localIds })) {
            PhoneReportScheduler.disable(context)
            phoneStore.status("Reports disabled: configure phone tokens for all current bots and enable again.")
        }
        phoneRevision++
        if (session.isAdmin) pending = array(request("/admin/pending", token = session.token).getJSONArray("users"))
    }
    fun runAction(action: suspend () -> Unit) {
        scope.launch { busy = true; try { action() } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Request failed" } finally { busy = false } }
    }
    LaunchedEffect(session.id) { runAction {
        if (phoneStore?.isActive(session.id) == true) PhoneReportScheduler.schedule(context)
        refresh()
    } }
    val localBots = remember(phoneRevision, secretRestore.revision, session.id) { phoneStore?.bots(session.id).orEmpty() }
    val phoneEnabled = remember(phoneRevision, secretRestore.revision, session.id) { phoneStore?.isActive(session.id) == true }
    val exactAllowed = remember(phoneRevision) { PhoneReportScheduler.exactAllowed(context) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Online · ${session.username}", style = MaterialTheme.typography.headlineSmall)
        Text("Online sync for notes, calendar, library, study history and attachments is experimental. Keep backups until multi-device recovery is tested. Existing offline data stays separate. Current test limits: 512 MiB per attachment and 2 GiB per account; larger files will not sync.")
        Button(onClick = { runAction { sync.sync() } }, enabled = !busy && !sync.busy, modifier = Modifier.fillMaxWidth()) { Text("Sync now") }
        Text(sync.status)
        if (status.isNotBlank()) Text(status)
        if (conflicts.isNotEmpty()) {
            Text("Conflicts to review", style = MaterialTheme.typography.titleMedium)
            Text("Each choice replaces the other copy. Review both before choosing.")
            conflicts.forEach { conflict ->
                OutlinedButton(onClick = { reviewing = conflict }, enabled = !busy && !sync.busy, modifier = Modifier.fillMaxWidth()) { Text("Review ${conflict.key}") }
            }
        }
        Text("Manage API keys", style = MaterialTheme.typography.titleMedium)
        Text("AI keys and Telegram bot tokens are encrypted on the server and restored to your signed-in devices. AI chat and Telegram reports are sent from this phone.")
        Text(secretRestore.status, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { runAction { secretRestore.restore(); refresh() } }, enabled = !busy && !secretRestore.busy) { Text("Restore account keys") }
        keys.forEach { k -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${k.optString("name")} · ${k.optString("provider")}", Modifier.weight(1f))
            TextButton(onClick = { removeKey = k }, enabled = !busy && !secretRestore.busy) { Text("Remove") }
        } }
        OutlinedButton(onClick = { showKey = true }, enabled = !busy && !secretRestore.busy) { Text("Add API key") }
        Text("Manage bots", style = MaterialTheme.typography.titleMedium)
        bots.forEach { b ->
            val associatedKey = keys.find { it.optString("id") == b.optString("key_id") }
            val chats = b.optJSONArray("chats")
            val chatList = if (chats == null) "" else (0 until chats.length()).joinToString(", ") { chats.optString(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(b.optString("name"))
                    Text("API key: ${associatedKey?.optString("name") ?: "Unknown"} · Chats: $chatList", style = MaterialTheme.typography.bodySmall)
                    Text(if (localBots.any { it.id == b.optString("id") }) "Phone token configured" else "Phone token not configured", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { configurePhoneBot = b }, enabled = !busy && !secretRestore.busy && phoneStore != null) { Text("Set phone token") }
                }
                TextButton(onClick = { removeBot = b }, enabled = !busy && !secretRestore.busy) { Text("Remove") }
            }
        }
        OutlinedButton(onClick = { showBot = true }, enabled = !busy && !secretRestore.busy && keys.isNotEmpty()) { Text("Add bot") }
        if (keys.isEmpty()) Text("Add a key before adding a bot.")
        Text("Daily Telegram reports", style = MaterialTheme.typography.titleMedium)
        Text("This phone sends the previous day's calendar at midnight Kerala time. Enable on only one phone per account to avoid duplicates. The phone must be on and connected; Android may delay delivery. Install the updated server to disable its old scheduler.")
        if (phoneStore == null) Text("Secure phone storage is unavailable; reports cannot be enabled.")
        else {
            Text(if (phoneEnabled) "Phone reports enabled" else "Phone reports off")
            Text("Configured tokens: ${localBots.size} of ${bots.size}. ${phoneStore.status()}", style = MaterialTheme.typography.bodySmall)
            if (!exactAllowed) Text("Exact alarms are not allowed; reports may be late. Allow alarms in system settings and refresh.")
            if (Build.VERSION.SDK_INT >= 31 && !exactAllowed) OutlinedButton(onClick = {
                try { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
                catch (_: Exception) { status = "Could not open alarm permission settings." }
            }) { Text("Allow exact alarms") }
            if (phoneEnabled) OutlinedButton(onClick = {
                try { PhoneReportScheduler.disable(context); phoneRevision++; status = "Phone reports disabled." }
                catch (_: Exception) { status = "Could not disable phone reports." }
            }) { Text("Disable phone reports") }
            else Button(enabled = !busy && bots.isNotEmpty() && bots.all { b -> localBots.any { it.id == b.optString("id") } }, onClick = {
                try {
                    phoneStore.enable(session.id)
                    try { PhoneReportScheduler.schedule(context) } catch (e: Exception) { phoneStore.disable(); throw e }
                    phoneRevision++; status = "Phone reports scheduled. Delivery can be delayed by Android or connectivity."
                } catch (_: Exception) { status = "Could not schedule phone reports." }
            }) { Text("Enable on this phone") }
            if (bots.isEmpty() || bots.any { b -> localBots.none { it.id == b.optString("id") } }) Text("Configure a phone token for every listed bot before enabling.")
            TextButton(onClick = {
                try { if (phoneStore.isActive(session.id)) PhoneReportScheduler.schedule(context); phoneRevision++ }
                catch (_: Exception) { status = "Could not refresh the phone schedule." }
            }) { Text("Refresh phone status") }
        }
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
    removeKey?.let { key ->
        AlertDialog(onDismissRequest = { removeKey = null }, title = { Text("Remove API key?") }, text = { Text("Remove ${key.optString("name")}? Bots using it must be removed first.") }, confirmButton = {
            TextButton(onClick = { removeKey = null; runAction {
                request("/keys/${key.getString("id")}", "DELETE", session.token)
                phoneAiKeys?.remove(session.id, key.getString("id"))
                refresh(); status = "Key removed. Refresh AI Chat on other phones to remove their local copies."
            } }) { Text("Remove") }
        }, dismissButton = { TextButton(onClick = { removeKey = null }) { Text("Cancel") } })
    }
    configurePhoneBot?.let { bot ->
        var token by remember(bot.optString("id")) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { configurePhoneBot = null }, title = { Text("Phone token for ${bot.optString("name")}") },
            text = { Column {
                Text("Re-enter this bot's Telegram token. It stays encrypted on this phone and is used for direct Telegram delivery. Use the token for this exact bot.")
                OutlinedTextField(token, { token = it }, label = { Text("Bot token") }, visualTransformation = PasswordVisualTransformation())
            } },
            confirmButton = { TextButton(onClick = {
                try {
                    val chats = bot.getJSONArray("chats")
                    phoneStore!!.saveBot(session.id, bot.getString("id"), bot.getString("name"), token.trim(), (0 until chats.length()).map { chats.getString(it) })
                    phoneRevision++; status = "Phone token saved."; configurePhoneBot = null
                } catch (_: Exception) { status = "Could not save token; check its format and chat IDs."; configurePhoneBot = null }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { configurePhoneBot = null }) { Text("Cancel") } })
    }
    removeBot?.let { bot ->
        AlertDialog(onDismissRequest = { removeBot = null }, title = { Text("Remove bot?") }, text = { Text("Remove ${bot.optString("name")}? Its daily messages will stop.") }, confirmButton = {
            TextButton(onClick = { removeBot = null; runAction {
                request("/bots/${bot.getString("id")}", "DELETE", session.token)
                phoneStore?.removeBot(session.id, bot.getString("id")); phoneRevision++
                refresh(); status = "Bot removed. Refresh settings on other configured phones too."
            } }) { Text("Remove") }
        }, dismissButton = { TextButton(onClick = { removeBot = null }) { Text("Cancel") } })
    }
    reviewing?.takeIf { !busy }?.let { conflict ->
        ConflictDialog(conflict, status, onDismiss = { reviewing = null }, onChoose = { keepLocal ->
            runAction {
                sync.resolve(conflict, keepLocal)
                reviewing = null
                status = sync.status
            }
        })
    }
    if (showKey) KeyDialog(onDismiss = { showKey = false }, onSave = { name, provider, secret ->
        showKey = false; runAction {
            val result = request("/keys", "POST", session.token, JSONObject().put("name", name).put("provider", provider).put("secret", secret))
            val saved = try { phoneAiKeys?.save(session.id, result.getString("id"), secret); phoneAiKeys != null } catch (_: Exception) { false }
            refresh()
            status = if (saved) "Key added and stored securely on this phone." else "Key name added, but phone storage failed. Re-enter the key in AI Chat."
        }
    })
    if (showBot) BotDialog(keys, onDismiss = { showBot = false }, onSave = { name, token, key, chats ->
        showBot = false; runAction {
            val result = request("/bots", "POST", session.token, JSONObject().put("name", name).put("token", token).put("key_id", key).put("chats", JSONArray(chats)))
            val id = result.getString("id")
            val saved = try { phoneStore?.saveBot(session.id, id, name, token, chats); phoneStore != null } catch (_: Exception) { false }
            refresh()
            status = if (saved) "Bot added. Phone token saved securely." else "Bot added on server, but its phone token was not saved. Set phone token before enabling reports."
        }
    })
    if (showPassword) PasswordDialog(onDismiss = { showPassword = false }, onSave = { old, new ->
        showPassword = false; runAction { request("/auth/change-password", "POST", session.token, JSONObject().put("current_password", old).put("new_password", new)); onExit() }
    })
}

private fun describeConflictValue(key: String, value: String?): String {
    if (value == null) return "Deleted"
    val data = JSONObject(value)
    val media = data.optJSONObject("media")
    val attachment = if (media == null) "No attachment" else "${media.optString("media_type")} attachment · ${media.optLong("size")} bytes · ${media.optString("sha256").take(12)}"
    return if (key.startsWith("note:")) {
        val drawing = if (data.isNull("drawingData") || data.optString("drawingData").isBlank()) "No drawing" else "Drawing included"
        val section = if (data.isNull("libraryId")) "Unfiled" else "Book section ID: ${data.getString("libraryId")}"
        "Title: ${data.optString("title")}\n\n${data.optString("body")}\n\nTags: ${data.optString("tags")}\n$drawing\n$attachment\n$section"
    } else if (key.startsWith("library:")) "${data.optString("type")}: ${data.optString("name")}\nParent: ${data.optString("parentId", "none")}"
    else if (key.startsWith("study:")) "${data.optString("title")}\nStart: ${data.optLong("startedAt")}\nEnd: ${data.optLong("endedAt")}\nBreak seconds: ${data.optLong("breakSeconds")}\n$attachment"
    else data.optString("text")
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
                Text("Keeping one copy replaces the other, including its attachment. Drawings, photos and videos are not previewed here. Deletions also propagate; choosing a deleted copy removes that record on this device.")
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
        OutlinedTextField(secret, { secret = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true)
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
