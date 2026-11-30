package com.zui.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
internal data class ChatLine(val role: String, val text: String, val sources: List<ChatSource> = emptyList(), val searched: Boolean = false, val truncated: Boolean = false)

internal class ChatState {
    val messages = mutableStateListOf<ChatLine>()
    var keys by mutableStateOf<List<JSONObject>>(emptyList())
    var selectedId by mutableStateOf("")
    var model by mutableStateOf("")
    var prompt by mutableStateOf("")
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

@Composable internal fun AiChatScreen(session: OnlineSession, state: ChatState, scope: CoroutineScope) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val phoneKeys = remember(context) { try { PhoneAiKeys(context) } catch (_: Exception) { null } }
    var keyVersion by remember { mutableIntStateOf(0) }
    var showPhoneKey by remember { mutableStateOf(false) }
    val configured = remember(state.selectedId, keyVersion) { try { state.selectedId.isNotBlank() && phoneKeys?.get(session.id, state.selectedId) != null } catch (_: Exception) { false } }
    val listState = rememberLazyListState()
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
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("AI Chat", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { state.messages.clear(); state.status = "Chat cleared." }, enabled = !state.busy && state.messages.isNotEmpty()) { Text("Clear") }
        }
        if (state.keys.isEmpty()) {
            Text(if (state.loadingKeys) "Loading keys…" else "No keys available. Add an OpenRouter or NVIDIA NIM key in Settings.")
            TextButton(onClick = { loadKeys() }, enabled = !state.loadingKeys && !state.busy) { Text("Refresh keys") }
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.keys.forEach { key ->
                    val id = key.getString("id")
                    FilterChip(selected = id == state.selectedId, enabled = !state.busy, onClick = {
                        state.selectedId = id; state.model = defaultModel(key.getString("provider"))
                    }, label = { Text("${key.optString("name")} · ${key.optString("provider")}") })
                }
                TextButton(onClick = { loadKeys() }, enabled = !state.loadingKeys && !state.busy) { Text("Refresh") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (configured) "Phone key configured" else "Phone key not configured", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { showPhoneKey = true }, enabled = !state.busy && phoneKeys != null) { Text(if (configured) "Update phone key" else "Set phone key") }
            }
            if (phoneKeys == null) Text("Secure phone storage unavailable.", color = MaterialTheme.colorScheme.error)
            OutlinedTextField(value = state.model, onValueChange = { state.model = it.take(160) }, label = { Text("Model ID") },
                supportingText = { Text("Use a model available to the selected provider and key.") }, singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Search web", style = MaterialTheme.typography.titleSmall)
                    Text("SearXNG must be running in Termux on this phone. Your question goes to external search engines; chat goes directly to the AI provider. AI usage may cost money. Some models have their own web access.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = state.webSearch, onCheckedChange = { state.webSearch = it }, enabled = !state.busy)
            }
        }
        if (state.status.isNotBlank()) Text(state.status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.messages.isEmpty()) item { Text("Ask a question to start. This conversation is kept only while this screen session is alive.", style = MaterialTheme.typography.bodyMedium) }
            items(state.messages) { line ->
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (line.role == "user") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (line.role == "user") "You" else "Assistant", style = MaterialTheme.typography.labelMedium)
                        Text(line.text)
                        if (line.truncated) Text("Response may be truncated.", style = MaterialTheme.typography.bodySmall)
                        if (line.searched) Text("Search results provided to the model:", style = MaterialTheme.typography.labelMedium)
                        line.sources.forEach { source ->
                            TextButton(onClick = { try { uriHandler.openUri(source.url) } catch (_: Exception) { state.status = "Could not open link." } }) { Text(source.title + " · " + source.url) }
                        }
                    }
                }
            }
            if (state.busy) item { Text("Thinking…", style = MaterialTheme.typography.bodySmall) }
        }
        OutlinedTextField(value = state.prompt, onValueChange = { if (it.length <= 6000) state.prompt = it }, enabled = !state.busy,
            label = { Text("Your message") }, modifier = Modifier.fillMaxWidth(), maxLines = 4)
        Button(modifier = Modifier.fillMaxWidth(), enabled = !state.busy && !state.loadingKeys && configured && state.keys.any { it.optString("id") == state.selectedId } && state.model.isNotBlank() && state.prompt.isNotBlank(), onClick = {
            val question = state.prompt.trim()
            val messages = messagesForRequest(state.messages.toList(), question)
            val selectedId = state.selectedId
            val provider = state.keys.firstOrNull { it.optString("id") == selectedId }?.optString("provider").orEmpty()
            val model = state.model.trim(); val search = state.webSearch
            state.busy = true; state.status = ""
            scope.launch {
                try {
                    val secret = phoneKeys?.get(session.id, selectedId) ?: error("Set this key on the phone first.")
                    val result = phoneAiChat(provider, secret, model, messages, search)
                    state.messages.add(ChatLine("user", question))
                    state.messages.add(ChatLine("assistant", result.text, result.sources.map { ChatSource(it.title, it.url) }, search, result.truncated))
                    state.prompt = ""
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { state.status = e.message ?: "Could not get a reply. Your message is still in the input box." }
                finally { state.busy = false }
            }
        }) { Text(if (state.busy) "Thinking…" else "Send") }
    }
    if (showPhoneKey) {
        var secret by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { showPhoneKey = false }, title = { Text("Set phone AI key") },
            text = { Column {
                Text("Re-enter the selected provider key. It is encrypted on this phone and sent directly to the selected provider, not to the Notepad server. Previously stored server copies remain until removed separately.")
                OutlinedTextField(secret, { secret = it }, label = { Text("AI API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true)
            } },
            confirmButton = { TextButton(enabled = secret.isNotBlank(), onClick = {
                try { phoneKeys!!.save(session.id, state.selectedId, secret.trim()); keyVersion++; state.status = "Phone key saved."; showPhoneKey = false }
                catch (_: Exception) { state.status = "Could not save the phone key."; showPhoneKey = false }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { showPhoneKey = false }) { Text("Cancel") } })
    }
}
