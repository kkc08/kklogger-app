package com.zui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal data class ChatSource(val title: String, val url: String)
internal data class ChatLine(val role: String, val text: String, val sources: List<ChatSource> = emptyList(), val searched: Boolean = false, val truncated: Boolean = false, val attachmentName: String? = null)

internal data class ChatSession(val id: String, val title: String, val updatedAt: Long, val messages: List<ChatLine>)

private suspend fun readCapturedPhonePhoto(context: android.content.Context, uri: android.net.Uri): PhoneAiAttachment = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) } ?: error("Could not read the captured photo.")
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    var bitmap = resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) } ?: error("Could not decode the captured photo.")
    try {
        var attachment: PhoneAiAttachment? = null
        while (attachment == null) {
            var bytes: ByteArray? = null
            for (quality in listOf(82, 72, 62, 52, 42)) {
                val output = java.io.ByteArrayOutputStream()
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
                if (output.size() <= 3 * 1024 * 1024) { bytes = output.toByteArray(); break }
            }
            if (bytes != null) {
                attachment = PhoneAiAttachment("photo.jpg", "image/jpeg", base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
            } else {
                val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width / 2).coerceAtLeast(1), (bitmap.height / 2).coerceAtLeast(1), true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
                require(bitmap.width > 1 && bitmap.height > 1) { "Could not compress the photo to a supported size." }
            }
        }
        attachment ?: error("Could not process the captured photo.")
    } finally { bitmap.recycle() }
}

internal class ChatState {
    val messages = mutableStateListOf<ChatLine>()
    val sessions = mutableStateListOf<ChatSession>()
    var currentSessionId by mutableStateOf("")
    var keys by mutableStateOf<List<JSONObject>>(emptyList())
    var selectedId by mutableStateOf("")
    var model by mutableStateOf("")
    var prompt by mutableStateOf("")
    var attachment by mutableStateOf<PhoneAiAttachment?>(null)
    var loadingAttachment by mutableStateOf(false)
    var webSearch by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var loadingKeys by mutableStateOf(false)
    var status by mutableStateOf("")

    fun restore(context: android.content.Context, account: String) {
        val pref = context.getSharedPreferences("phone_chat_history", android.content.Context.MODE_PRIVATE)
        val data = try { JSONObject(pref.getString(account, "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val list = data.optJSONArray("sessions") ?: JSONArray()
        val restored = mutableListOf<ChatSession>()
        for (i in 0 until list.length()) try {
            val item = list.getJSONObject(i); val lines = item.optJSONArray("messages") ?: JSONArray()
            val chatLines = (0 until lines.length()).mapNotNull { j -> lines.optJSONObject(j)?.let { line ->
                ChatLine(line.optString("role"), line.optString("text"), (line.optJSONArray("sources") ?: JSONArray()).let { sources -> (0 until sources.length()).mapNotNull { k -> sources.optJSONObject(k)?.let { ChatSource(it.optString("title"), it.optString("url")) } } }, line.optBoolean("searched"), line.optBoolean("truncated"), line.optString("attachment").takeIf { it.isNotBlank() })
            } }
            restored += ChatSession(item.optString("id"), item.optString("title", "New chat"), item.optLong("updatedAt"), chatLines)
        } catch (_: Exception) { }
        sessions.clear(); sessions.addAll(restored.sortedByDescending { it.updatedAt })
        val wanted = data.optString("current", "")
        val current = sessions.firstOrNull { it.id == wanted } ?: sessions.firstOrNull()
        if (current == null) createSession(context, account) else openSession(current.id)
    }

    fun persist(context: android.content.Context, account: String) {
        val array = JSONArray()
        sessions.forEach { session ->
            val lines = JSONArray()
            session.messages.forEach { line ->
                val sources = JSONArray(); line.sources.forEach { sources.put(JSONObject().put("title", it.title).put("url", it.url)) }
                lines.put(JSONObject().put("role", line.role).put("text", line.text).put("sources", sources).put("searched", line.searched).put("truncated", line.truncated).put("attachment", line.attachmentName ?: ""))
            }
            array.put(JSONObject().put("id", session.id).put("title", session.title).put("updatedAt", session.updatedAt).put("messages", lines))
        }
        context.getSharedPreferences("phone_chat_history", android.content.Context.MODE_PRIVATE).edit().putString(account, JSONObject().put("current", currentSessionId).put("sessions", array).toString()).apply()
    }

    fun saveCurrent(context: android.content.Context, account: String) {
        if (currentSessionId.isBlank()) return createSession(context, account)
        val old = sessions.firstOrNull { it.id == currentSessionId }
        val title = messages.firstOrNull { it.role == "user" }?.text?.replace(Regex("\\s+"), " ")?.take(48)?.ifBlank { "New chat" } ?: "New chat"
        val updated = ChatSession(currentSessionId, title, System.currentTimeMillis(), messages.toList())
        if (old == null) sessions.add(0, updated) else { val index = sessions.indexOf(old); sessions[index] = updated }
        val ordered = sessions.sortedByDescending { it.updatedAt }.take(20)
        sessions.clear(); sessions.addAll(ordered)
        persist(context, account)
    }

    fun createSession(context: android.content.Context? = null, account: String = "") {
        val now = System.currentTimeMillis(); currentSessionId = java.util.UUID.randomUUID().toString(); messages.clear(); attachment = null; prompt = ""
        sessions.add(0, ChatSession(currentSessionId, "New chat", now, emptyList()))
        while (sessions.size > 20) sessions.removeAt(sessions.lastIndex)
        if (context != null) persist(context, account)
    }

    fun openSession(id: String) {
        sessions.firstOrNull { it.id == id }?.let { currentSessionId = id; messages.clear(); messages.addAll(it.messages); attachment = null; prompt = "" }
    }

    fun deleteCurrent(context: android.content.Context, account: String) {
        sessions.removeAll { it.id == currentSessionId }
        createSession()
        persist(context, account)
    }
}

private fun defaultModel(provider: String) = if (provider == "nvidia") "meta/llama-3.3-70b-instruct" else "openrouter/auto"

private fun messagesForRequest(lines: List<ChatLine>, question: String): JSONArray {
    // Keep the most recent context under the server's limits without truncating the current question.
    var remaining = 24000 - question.length
    val selected = mutableListOf<ChatLine>()
    for (line in lines.takeLast(19).asReversed()) {
        val text = line.text.take(6000)
        if (text.length > remaining) break
        selected.add(line.copy(text = text)); remaining -= text.length
    }
    val ordered = selected.asReversed().dropWhile { it.role != "user" }
    return JSONArray().apply {
        ordered.forEach { put(JSONObject().put("role", it.role).put("content", it.text)) }
        put(JSONObject().put("role", "user").put("content", question))
    }
}

@Composable internal fun AiChatScreen(session: OnlineSession, state: ChatState, scope: CoroutineScope, restoreRevision: Int, onOpenSettings: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val phoneKeys = remember(context) { try { PhoneAiKeys(context) } catch (_: Exception) { null } }
    var keyVersion by remember { mutableIntStateOf(0) }
    var phoneKeyTarget by remember { mutableStateOf<String?>(null) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var showChatSettings by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val configured = remember(state.selectedId, keyVersion, restoreRevision) { try { state.selectedId.isNotBlank() && phoneKeys?.get(session.id, state.selectedId) != null } catch (_: Exception) { false } }
    val listState = rememberLazyListState()
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            state.loadingAttachment = true
            state.status = "Reading selected file…"
            scope.launch {
                try {
                    state.attachment = readPhoneAiAttachment(context, uri)
                    state.status = "File attached. It will be sent to the selected AI provider with your next message."
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { state.status = e.message ?: "Could not attach this file." }
                finally { state.loadingAttachment = false }
            }
        }
    }
    val cameraCapture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val uri = cameraUri
        if (captured && uri != null) {
            state.loadingAttachment = true
            scope.launch {
                try { state.attachment = readCapturedPhonePhoto(context, uri); state.status = "Photo attached. It will be sent to the selected AI provider with your next message." }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { state.status = e.message ?: "Could not attach the photo." }
                finally { state.loadingAttachment = false; cameraUri = null }
            }
        } else cameraUri = null
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val uri = cameraUri
        if (granted && uri != null) {
            try { cameraCapture.launch(uri) }
            catch (_: Exception) { cameraUri = null; state.status = "Could not start a camera app. Check that a camera app is installed and enabled." }
        } else { cameraUri = null; state.status = "Camera permission is required to take a photo. Allow it in Android Settings and try again." }
    }
    fun loadKeys() {
        if (state.loadingKeys || state.busy) return
        state.loadingKeys = true
        scope.launch {
            try {
                val snapshot = phoneKeys?.snapshot(session.id).orEmpty()
                val array = request("/keys", token = session.token).getJSONArray("keys")
                val keys = (0 until array.length()).map { array.getJSONObject(it) }
                phoneKeys?.reconcile(session.id, keys.map { it.getString("id") }.toSet(), snapshot)
                state.keys = keys
                keyVersion++
                if (keys.none { it.getString("id") == state.selectedId }) {
                    state.selectedId = keys.firstOrNull()?.getString("id").orEmpty()
                    state.model = keys.firstOrNull()?.let { defaultModel(it.getString("provider")) }.orEmpty()
                }
                state.status = if (keys.isEmpty()) "Add an AI key in Settings first." else ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { state.keys = emptyList(); state.selectedId = ""; state.status = e.message ?: "Could not load AI keys." }
            finally { state.loadingKeys = false }
        }
    }
    LaunchedEffect(session.id) {
        state.restore(context.applicationContext, session.id)
        loadKeys()
    }
    LaunchedEffect(state.messages.size, state.busy) {
        if (state.messages.isNotEmpty() || state.busy) {
            val expected = state.messages.size + if (state.busy) 2 else 0
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it >= expected }
            listState.animateScrollToItem(expected - 1)
        }
    }
    val selectedKey = state.keys.firstOrNull { it.optString("id") == state.selectedId }
    val canSend = !state.busy && !state.loadingKeys && !state.loadingAttachment && configured && selectedKey != null && state.model.isNotBlank() && state.prompt.isNotBlank()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { showChatSettings = true }, enabled = !state.busy,
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(15.dp),
                border = BorderStroke(1.dp, chatBorder), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Default.AutoAwesome, null, tint = chatGreen, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.model.ifBlank { "Choose a model" }, maxLines = 1, overflow = TextOverflow.Ellipsis, color = chatInk, style = MaterialTheme.typography.labelLarge)
                    Text(selectedKey?.optString("name")?.ifBlank { "API key" } ?: "Select API key", maxLines = 1, overflow = TextOverflow.Ellipsis, color = chatMuted, style = MaterialTheme.typography.labelSmall)
                }
                Icon(Icons.Default.ExpandMore, null, tint = chatGreen)
            }
            Box {
                IconButton(onClick = { showHistory = true }, enabled = !state.busy) {
                    Icon(Icons.Default.History, contentDescription = "Chat history")
                }
                DropdownMenu(expanded = showHistory, onDismissRequest = { showHistory = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    DropdownMenuItem(text = { Text("New chat") }, leadingIcon = { Icon(Icons.Default.Add, null) }, onClick = {
                        state.createSession(context, session.id); showHistory = false; state.status = "New chat started."
                    })
                    HorizontalDivider()
                    state.sessions.forEach { chatSession ->
                        DropdownMenuItem(
                            text = { Column { Text(chatSession.title, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${chatSession.messages.size} messages", style = MaterialTheme.typography.labelSmall, color = chatMuted) } },
                            leadingIcon = { if (chatSession.id == state.currentSessionId) Icon(Icons.Default.Check, null) else Icon(Icons.Default.ChatBubbleOutline, null) },
                            onClick = { state.openSession(chatSession.id); showHistory = false; state.status = "" },
                        )
                    }
                }
            }
            IconButton(onClick = { state.createSession(context, session.id); state.status = "New chat started." }, enabled = !state.busy) {
                Icon(Icons.Default.Add, contentDescription = "New chat")
            }
            IconButton(onClick = { showClearConfirmation = true }, enabled = !state.busy && state.messages.isNotEmpty()) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear conversation")
            }
        }
        if (state.keys.isEmpty()) {
            Surface(color = AppPalette.AccentContainer, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, chatBorder)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.loadingKeys) "Loading API keys…" else "Add an API key in Settings to start.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = chatInk)
                    TextButton(onClick = onOpenSettings, enabled = !state.loadingKeys && !state.busy) { Text("Settings") }
                }
            }
        } else if (!configured) {
            Surface(color = AppPalette.WarningContainer, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, AppPalette.Warning.copy(alpha = 0.45f))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (phoneKeys == null) "Secure phone storage unavailable." else "Set this key on your phone to chat.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = chatInk)
                    TextButton(onClick = { phoneKeyTarget = state.selectedId }, enabled = !state.busy && !state.loadingKeys && phoneKeys != null && selectedKey != null) { Text("Set key") }
                }
            }
        }
        if (state.status.isNotBlank()) {
            Surface(color = AppPalette.WarningContainer, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, AppPalette.Warning.copy(alpha = 0.45f))) {
                Text(state.status, Modifier.fillMaxWidth().heightIn(max = 96.dp).verticalScroll(rememberScrollState()).padding(10.dp), style = MaterialTheme.typography.bodySmall, color = chatInk)
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.messages.isEmpty() && !state.busy) item { ChatWelcome() }
            items(state.messages) { line ->
                ChatBubble(line) { source -> try { uriHandler.openUri(source.url) } catch (_: Exception) { state.status = "Could not open link." } }
            }
            if (state.busy) {
                item { ChatBubble(ChatLine("user", state.prompt.trim(), attachmentName = state.attachment?.name)) { } }
                item {
                    Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = chatGreen)
                        Text("Thinking…", style = MaterialTheme.typography.bodySmall, color = chatMuted)
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(22.dp), color = AppPalette.Surface, border = BorderStroke(1.dp, chatBorder)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    TextField(
                        value = state.prompt, onValueChange = { if (it.length <= 6000) state.prompt = it }, enabled = !state.busy,
                        placeholder = { Text("Message AI…") }, modifier = Modifier.weight(1f).semantics { contentDescription = "Message AI" }, maxLines = 4,
                        colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent),
                    )
                    FilledIconButton(enabled = canSend, onClick = {
                        val question = state.prompt.trim()
                        val attachment = state.attachment
                        val messages = messagesForRequest(state.messages.toList(), question)
                        val selectedId = state.selectedId
                        val provider = state.keys.firstOrNull { it.optString("id") == selectedId }?.optString("provider").orEmpty()
                        val model = state.model.trim(); val search = state.webSearch
                        state.busy = true; state.status = ""
                        scope.launch {
                            try {
                                val secret = phoneKeys?.get(session.id, selectedId) ?: error("Set this key on the phone first.")
                                val result = phoneAiChat(provider, secret, model, messages, search, attachment)
                                state.messages.add(ChatLine("user", question, attachmentName = attachment?.name))
                                state.messages.add(ChatLine("assistant", result.text, result.sources.map { ChatSource(it.title, it.url) }, result.sources.isNotEmpty(), result.truncated))
                                state.prompt = ""
                                state.attachment = null
                                state.status = if (search && result.sources.isEmpty()) "Message sent without web results; phone search was unavailable or returned no results." else ""
                                state.saveCurrent(context.applicationContext, session.id)
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { state.status = e.message ?: "Could not get a reply. Your message is still in the input box." }
                            finally { state.busy = false }
                        }
                    }, modifier = Modifier.padding(bottom = 6.dp).size(48.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = chatGreen)) {
                        Icon(Icons.Default.Send, contentDescription = "Send message")
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = !state.busy && !state.loadingAttachment,
                        onClick = { attachmentPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "text/*", "application/json", "application/xml")) },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (state.loadingAttachment) "Reading…" else "File")
                    }
                    TextButton(
                        enabled = !state.busy && !state.loadingAttachment,
                        onClick = {
                            try {
                                val captureDir = java.io.File(context.cacheDir, "ai-chat").apply { mkdirs() }
                                val photo = java.io.File(captureDir, "${java.util.UUID.randomUUID()}.jpg")
                                cameraUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photo)
                                if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                    cameraCapture.launch(requireNotNull(cameraUri))
                                } else cameraPermission.launch(android.Manifest.permission.CAMERA)
                            } catch (e: Exception) { state.status = "Could not open the camera. Check that a camera app is available." }
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Photo")
                    }
                    if (state.attachment == null) {
                        Text("Images ≤3 MiB or text ≤128 KiB; sent to the selected AI provider.", Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.labelSmall, color = chatMuted)
                    } else {
                        Text(state.attachment!!.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = chatMuted)
                        IconButton(onClick = { state.attachment = null }, enabled = !state.busy) {
                            Icon(Icons.Default.Close, contentDescription = "Remove attached file")
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = state.webSearch, onClick = { state.webSearch = !state.webSearch }, enabled = !state.busy,
                        label = { Text(if (state.webSearch) "Web on" else "Web off") }, leadingIcon = { Icon(Icons.Default.Language, null, Modifier.size(16.dp)) })
                    Spacer(Modifier.width(10.dp))
                    Text(if (state.webSearch) "Queries go to external search engines; AI may charge." else "AI provider usage may cost money.", style = MaterialTheme.typography.labelSmall, color = chatMuted)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
    if (showChatSettings) ChatSettingsDialog(
        state = state, configured = configured, phoneStorageAvailable = phoneKeys != null,
        onDismiss = { showChatSettings = false }, onRefresh = { loadKeys() },
        onConfigure = { showChatSettings = false; phoneKeyTarget = state.selectedId },
        onOpenSettings = { showChatSettings = false; onOpenSettings() },
    )
    if (showClearConfirmation) AlertDialog(
        onDismissRequest = { showClearConfirmation = false }, title = { Text("Clear conversation?") },
        text = { Text("This removes the current conversation from this phone's chat history.") },
        confirmButton = { TextButton(onClick = { state.messages.clear(); state.attachment = null; state.saveCurrent(context.applicationContext, session.id); state.status = "Chat cleared."; showClearConfirmation = false }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { showClearConfirmation = false }) { Text("Cancel") } },
    )
    phoneKeyTarget?.let { target ->
        var secret by remember(target) { mutableStateOf("") }
        AlertDialog(onDismissRequest = { phoneKeyTarget = null }, title = { Text("Set phone AI key") },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Set a local phone copy only. To save a key for automatic restoration across devices, add it in Settings. Stored server keys are restored automatically at sign-in.")
                OutlinedTextField(secret, { secret = it }, label = { Text("AI API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true)
            } },
            confirmButton = { TextButton(enabled = secret.isNotBlank() && !state.loadingKeys, onClick = {
                try {
                    check(state.selectedId == target && state.keys.any { it.optString("id") == target })
                    phoneKeys!!.save(session.id, target, secret.trim()); keyVersion++; state.status = "Phone key saved."; phoneKeyTarget = null
                } catch (_: Exception) { state.status = "Could not save the phone key. Check the selected key and try again."; phoneKeyTarget = null }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { phoneKeyTarget = null }) { Text("Cancel") } })
    }
}

@Composable
private fun ChatSettingsDialog(
    state: ChatState,
    configured: Boolean,
    phoneStorageAvailable: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onConfigure: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var keyMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    val selected = state.keys.firstOrNull { it.optString("id") == state.selectedId }
    val suggestions = suggestedChatModels(selected?.optString("provider").orEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Model & connection", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("API key", style = MaterialTheme.typography.labelLarge, color = chatInk)
                Box {
                    OutlinedButton(onClick = { keyMenu = true }, enabled = state.keys.isNotEmpty() && !state.loadingKeys,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text(selected?.let { "${it.optString("name")} · ${it.optString("provider")}" } ?: "No API key selected", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ExpandMore, null)
                    }
                    DropdownMenu(expanded = keyMenu, onDismissRequest = { keyMenu = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                        state.keys.forEach { key ->
                            DropdownMenuItem(text = { Text("${key.optString("name")} · ${key.optString("provider")}") }, onClick = {
                                val id = key.getString("id")
                                if (id != state.selectedId) {
                                    state.selectedId = id
                                    state.model = defaultModel(key.getString("provider"))
                                }
                                keyMenu = false
                            }, leadingIcon = if (key.optString("id") == state.selectedId) ({ Icon(Icons.Default.Check, null) }) else null)
                        }
                    }
                }
                Text(if (configured) "Phone key is ready." else "Phone key is not configured.", style = MaterialTheme.typography.bodySmall, color = chatMuted)
                if (selected != null) SettingsSecondaryButton(if (configured) "Update phone key" else "Set phone key", Icons.Default.PhoneAndroid, enabled = phoneStorageAvailable && !state.loadingKeys, onClick = onConfigure)
                if (!phoneStorageAvailable) Text("Secure phone storage is unavailable.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                SettingsSecondaryButton(if (state.loadingKeys) "Refreshing keys…" else "Refresh keys", Icons.Default.Refresh, enabled = !state.loadingKeys, onClick = onRefresh)
                TextButton(onClick = onOpenSettings, enabled = !state.loadingKeys) { Text("Manage API keys in Settings") }
                HorizontalDivider(color = chatBorder)
                Text("Model", style = MaterialTheme.typography.labelLarge, color = chatInk)
                Box {
                    OutlinedButton(onClick = { modelMenu = true }, enabled = suggestions.isNotEmpty() && !state.loadingKeys,
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text("Choose an example model", Modifier.weight(1f))
                        Icon(Icons.Default.ExpandMore, null)
                    }
                    DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                        suggestions.forEach { model -> DropdownMenuItem(text = { Text(model) }, onClick = { state.model = model; modelMenu = false }) }
                    }
                }
                OutlinedTextField(value = state.model, onValueChange = { state.model = it.take(160) },
                    label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = selected != null && !state.loadingKeys,
                    supportingText = { Text("Edit the ID or choose an example. Availability and pricing depend on your provider and key.") })
                HorizontalDivider(color = chatBorder)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Web search", style = MaterialTheme.typography.labelLarge, color = chatInk)
                        Text(if (state.webSearch) "On" else "Off", style = MaterialTheme.typography.bodySmall, color = chatMuted)
                    }
                    Switch(checked = state.webSearch, onCheckedChange = { state.webSearch = it })
                }
                Text("Search is optional and off by default. When enabled, this phone tries SearXNG in Termux; if it is unavailable, chat still continues without search results. Search questions go to external search engines. AI provider usage may cost money.", style = MaterialTheme.typography.bodySmall, color = chatMuted)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
