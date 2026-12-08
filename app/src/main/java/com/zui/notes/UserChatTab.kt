package com.zui.notes

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ChatPeer(val id: String, val username: String)
private data class ChatEntry(
    val id: Long,
    val senderId: String,
    val sender: String,
    val body: String,
    val createdAt: Long,
)

@Composable
internal fun UserChatTab(session: OnlineSession?, onChooseOnline: () -> Unit) {
    if (session == null) {
        Card {
            Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Groups, contentDescription = null)
                Text("Chat with server users", style = MaterialTheme.typography.titleLarge)
                Text("Sign in to an approved Notepad server account to join public chat or message another user privately.")
                Button(onClick = onChooseOnline) { Text("Choose online sign-in") }
            }
        }
        return
    }

    val scope = rememberCoroutineScope()
    var peers by remember(session.id) { mutableStateOf<List<ChatPeer>>(emptyList()) }
    var selectedPeerId by remember(session.id) { mutableStateOf<String?>(null) }
    var messages by remember(session.id) { mutableStateOf<List<ChatEntry>>(emptyList()) }
    var draft by remember(session.id) { mutableStateOf("") }
    var loadingPeers by remember(session.id) { mutableStateOf(true) }
    var chatSupported by remember(session.id) { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var status by remember(session.id) { mutableStateOf("") }
    val dateFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(session.id) {
        loadingPeers = true
        try {
            val capabilities = request("/capabilities", token = session.token)
            check(capabilities.optInt("user_chat", 0) == 1) {
                "Chat is not enabled on this server yet. Ask the server administrator to deploy the updated Notepad server."
            }
            chatSupported = true
            val result = request("/chat/users", token = session.token).getJSONArray("users")
            peers = (0 until result.length()).map { index ->
                result.getJSONObject(index).let { ChatPeer(it.getString("id"), it.getString("username")) }
            }
            loadingPeers = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = e.message ?: "Could not load approved users."
            loadingPeers = false
        }
    }

    LaunchedEffect(session.id, selectedPeerId) {
        while (isActive) {
            try {
                val peer = selectedPeerId?.let { "?peer_id=${Uri.encode(it)}" }.orEmpty()
                val result = request("/chat/messages$peer", token = session.token).getJSONArray("messages")
                messages = result.toChatEntries()
                if (status.startsWith("Chat unavailable") || status.startsWith("Could not refresh")) status = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Could not refresh chat: ${e.message ?: "check your connection"}"
            }
            delay(5_000)
        }
    }

    Column(Modifier.fillMaxSize().imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Groups, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text("Community chat", style = MaterialTheme.typography.titleLarge)
                        Text("Signed in as ${session.username}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Choose a room", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedPeerId == null,
                        onClick = { selectedPeerId = null },
                        label = { Text("Everyone · public") },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
                    )
                    peers.forEach { peer ->
                        FilterChip(
                            selected = selectedPeerId == peer.id,
                            onClick = { selectedPeerId = peer.id },
                            label = { Text(peer.username, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = if (selectedPeerId == peer.id) ({ Icon(Icons.Default.Lock, contentDescription = null) }) else null,
                        )
                    }
                }
                Text(
                    if (selectedPeerId == null) "Public room: visible to every approved server user."
                    else "Private conversation with ${peers.firstOrNull { it.id == selectedPeerId }?.username ?: "selected user"}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Messages are stored on the account server; private conversations are not end-to-end encrypted. New messages refresh every few seconds.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (loadingPeers) Text("Loading approved users…", style = MaterialTheme.typography.bodySmall)

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
                        Text("No messages yet. Start the conversation.", Modifier.fillMaxWidth().padding(16.dp))
                    }
                }
            }
            items(messages, key = { it.id }) { message ->
                val mine = message.senderId == session.id
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(0.88f),
                        color = if (mine) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (mine) "You" else message.sender, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                Text(dateFormat.format(Date(message.createdAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(message.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        if (!chatSupported) Text("You can draft a message now. Sending becomes available after the server confirms chat support.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(4000) },
                modifier = Modifier.weight(1f),
                label = { Text("Message") },
                // Keep drafting available while capabilities and conversation history load; only sending
                // is gated on server support. Previously this left the composer appearing dead.
                enabled = true,
                placeholder = { Text(if (selectedPeerId == null) "Write to everyone" else "Write privately") },
                minLines = 1,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (chatSupported && !sending && draft.isNotBlank()) {
                        val text = draft.trim()
                        sending = true
                        scope.launch {
                            try {
                                val payload = JSONObject().put("body", text)
                                selectedPeerId?.let { payload.put("recipient_id", it) }
                                request("/chat/messages", "POST", session.token, payload)
                                draft = ""
                                val peer = selectedPeerId?.let { "?peer_id=${Uri.encode(it)}" }.orEmpty()
                                messages = request("/chat/messages$peer", token = session.token).getJSONArray("messages").toChatEntries()
                                status = ""
                            } catch (e: CancellationException) { throw e }
                            catch (e: Exception) { status = e.message ?: "Message could not be sent." }
                            finally { sending = false }
                        }
                    }
                }),
                shape = RoundedCornerShape(16.dp),
            )
            IconButton(
                enabled = chatSupported && !sending && draft.isNotBlank(),
                onClick = {
                    val text = draft.trim()
                    if (text.isEmpty() || sending) return@IconButton
                    sending = true
                    scope.launch {
                        try {
                            val payload = JSONObject().put("body", text)
                            selectedPeerId?.let { payload.put("recipient_id", it) }
                            request("/chat/messages", "POST", session.token, payload)
                            draft = ""
                            status = ""
                            val peer = selectedPeerId?.let { "?peer_id=${Uri.encode(it)}" }.orEmpty()
                            messages = request("/chat/messages$peer", token = session.token).getJSONArray("messages").toChatEntries()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            status = e.message ?: "Message could not be sent."
                        } finally {
                            sending = false
                        }
                    }
                },
            ) {
                Icon(Icons.Default.Send, contentDescription = "Send message")
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

private fun JSONArray.toChatEntries(): List<ChatEntry> = (0 until length()).map { index ->
    getJSONObject(index).let { item ->
        ChatEntry(
            id = item.getLong("id"),
            senderId = item.getString("sender_id"),
            sender = item.getString("sender"),
            body = item.getString("body"),
            createdAt = item.getLong("created_at"),
        )
    }
}
