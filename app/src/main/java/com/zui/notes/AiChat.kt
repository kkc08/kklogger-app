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

internal class ChatState {
    val messages = mutableStateListOf<ChatLine>()
    var keys by mutableStateOf<List<JSONObject>>(emptyList())
    var selectedId by mutableStateOf("")
    var model by mutableStateOf("")
    var prompt by mutableStateOf("")
    var attachment by mutableStateOf<PhoneAiAttachment?>(null)
    var loadingAttachment by mutableStateOf(false)
    var webSearch by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var loadingKeys by mutableStateOf(false)
    var status by mutableStateOf("")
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
    LaunchedEffect(session.id) { loadKeys() }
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
            IconButton(onClick = { showClearConfirmation = true }, enabled = !state.busy && state.messages.isNotEmpty()) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear conversation")
            }
        }
        if (state.keys.isEmpty()) {
            Surface(color = Color(0xFFEEF5F0), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, chatBorder)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.loadingKeys) "Loading API keys…" else "Add an API key in Settings to start.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = chatInk)
                    TextButton(onClick = onOpenSettings, enabled = !state.loadingKeys && !state.busy) { Text("Settings") }
                }
            }
        } else if (!configured) {
            Surface(color = Color(0xFFFFF7EA), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFE9D8B8))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (phoneKeys == null) "Secure phone storage unavailable." else "Set this key on your phone to chat.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = chatInk)
                    TextButton(onClick = { phoneKeyTarget = state.selectedId }, enabled = !state.busy && !state.loadingKeys && phoneKeys != null && selectedKey != null) { Text("Set key") }
                }
            }
        }
        if (state.status.isNotBlank()) {
            Surface(color = Color(0xFFFFF7EA), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE9D8B8))) {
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
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, border = BorderStroke(1.dp, chatBorder)) {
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
                                state.messages.add(ChatLine("assistant", result.text, result.sources.map { ChatSource(it.title, it.url) }, search, result.truncated))
                                state.prompt = ""
                                state.attachment = null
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
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (state.loadingAttachment) "Reading…" else "Attach file")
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
        text = { Text("This removes the current conversation from this session.") },
        confirmButton = { TextButton(onClick = { state.messages.clear(); state.attachment = null; state.status = "Chat cleared."; showClearConfirmation = false }) { Text("Clear") } },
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
                Text("Search requires SearXNG in Termux on this phone. When on, your question goes to external search engines. Chat goes directly to the AI provider; usage may cost money. Some models have their own web access.", style = MaterialTheme.typography.bodySmall, color = chatMuted)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
