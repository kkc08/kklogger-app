package com.zui.notes

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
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
    val id: String,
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
    var publicConversationId by remember(session.id) { mutableStateOf<String?>(null) }
    var privateConversationIds by remember(session.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var messages by remember(session.id) { mutableStateOf<List<ChatEntry>>(emptyList()) }
    var draft by remember(session.id) { mutableStateOf("") }
    var loadingPeers by remember(session.id) { mutableStateOf(true) }
    var chatSupported by remember(session.id) { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var status by remember(session.id) { mutableStateOf("") }
    val dateFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val activeConversationId = selectedPeerId?.let { privateConversationIds[it] } ?:
        if (selectedPeerId == null) publicConversationId else null

    LaunchedEffect(session.id) {
        loadingPeers = true
        status = ""
        try {
            val capabilities = request("/capabilities", token = session.token)
            check(capabilities.optInt("user_chat", 0) == 1) {
                "Chat is not enabled on this server yet. Ask the server administrator to deploy the updated Notepad server."
            }
            chatSupported = true

            val usersJson = request("/chat/users", token = session.token).getJSONArray("users")
            val allUsers = (0 until usersJson.length()).map { index ->
                usersJson.getJSONObject(index).let { ChatPeer(it.getString("id"), it.getString("username")) }
            }
            peers = allUsers.filterNot { it.id == session.id }

            // The server's public conversations are participant-scoped. Reuse the newest
            // room containing exactly the approved users; create one if membership changed.
            val expectedParticipants = (allUsers + ChatPeer(session.id, session.username))
                .map { it.username }.toSet()
            val conversations = request("/chat/conversations", token = session.token)
                .getJSONArray("conversations")
            val matchingPublic = (0 until conversations.length()).map { conversations.getJSONObject(it) }
                .filter { conversation ->
                    if (conversation.optString("type") != "public") return@filter false
                    val participants = conversation.optJSONArray("participants") ?: return@filter false
                    (0 until participants.length()).map { participants.optString(it) }.toSet() == expectedParticipants
                }
                .maxWithOrNull(compareBy<JSONObject> { it.optLong("created_at") }.thenBy { it.optString("id") })

            publicConversationId = matchingPublic?.getString("id") ?: run {
                val participantIds = JSONArray().apply {
                    allUsers.forEach { put(it.id) }
                    if (allUsers.none { it.id == session.id }) put(session.id)
                }
                request(
                    "/chat/conversations",
                    "POST",
                    session.token,
                    JSONObject().put("type", "public").put("participant_ids", participantIds),
                ).getString("id")
            }
            loadingPeers = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = e.message ?: "Could not load approved users."
            loadingPeers = false
        }
    }

    LaunchedEffect(session.id, selectedPeerId, chatSupported) {
        val peerId = selectedPeerId
        if (chatSupported && peerId != null && privateConversationIds[peerId] == null) {
            try {
                val result = request(
                    "/chat/conversations",
                    "POST",
                    session.token,
                    JSONObject().put("type", "private").put("participant_ids", JSONArray().put(peerId)),
                )
                privateConversationIds = privateConversationIds + (peerId to result.getString("id"))
                status = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = e.message ?: "Could not open the private conversation."
            }
        }
    }

    LaunchedEffect(session.id, activeConversationId) {
        while (isActive) {
            if (activeConversationId != null) {
                try {
                    val path = "/chat/messages?conversation_id=${Uri.encode(activeConversationId)}"
                    val result = request(path, token = session.token).getJSONArray("messages")
                    messages = result.toChatEntries()
                    if (status.startsWith("Could not refresh chat:")) status = ""
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = "Could not refresh chat: ${e.message ?: "check your connection"}"
                }
            } else {
                messages = emptyList()
            }
            delay(5_000)
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(10_000) },
                modifier = Modifier.weight(1f),
                label = { Text("Message") },
                enabled = chatSupported && activeConversationId != null,
                placeholder = { Text(if (selectedPeerId == null) "Write to everyone" else "Write privately") },
                minLines = 1,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
            )
            IconButton(
                enabled = chatSupported && activeConversationId != null && !sending && draft.isNotBlank(),
                onClick = {
                    val conversationId = activeConversationId ?: return@IconButton
                    val text = draft.trim()
                    if (text.isEmpty() || sending) return@IconButton
                    sending = true
                    scope.launch {
                        try {
                            request(
                                "/chat/messages",
                                "POST",
                                session.token,
                                JSONObject().put("conversation_id", conversationId).put("content", text),
                            )
                            draft = ""
                            status = ""
                            val path = "/chat/messages?conversation_id=${Uri.encode(conversationId)}"
                            messages = request(path, token = session.token).getJSONArray("messages").toChatEntries()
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
        val createdAt = item.getLong("created_at")
        ChatEntry(
            id = item.getString("id"),
            senderId = item.getString("sender_id"),
            sender = item.getString("sender_username"),
            body = item.getString("content"),
            createdAt = if (createdAt in 1..999_999_999_999L) createdAt * 1000 else createdAt,
        )
    }
}
