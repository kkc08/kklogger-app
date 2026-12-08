package com.mossmusic.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mossmusic.app.model.Track
import com.mossmusic.app.ui.components.TrackArtwork
import com.mossmusic.app.ui.theme.MossColors

@Composable
fun ConnectionDialog(
    onDismiss: () -> Unit,
    onSubmit: (serverUrl: String, username: String, password: String) -> Unit,
    passwordOptional: Boolean = false,
    initialServerUrl: String = "",
    initialUsername: String = "",
    serverUrlEditable: Boolean = true,
    submitting: Boolean = false,
    statusMessage: String = "",
) {
    var serverUrl by remember(initialServerUrl) { mutableStateOf(initialServerUrl) }
    var username by remember(initialUsername) { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var validationMessage by remember { mutableStateOf("") }

    fun dismissAndClear() {
        password = ""
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = ::dismissAndClear,
        shape = RoundedCornerShape(26.dp),
        containerColor = MossColors.Surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Log in to Navidrome", color = MossColors.OnSurface, style = MaterialTheme.typography.titleLarge)
                Text("Your server address is built into this app", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (serverUrlEditable) "Use your Navidrome HTTPS address. Credentials are stored encrypted on this device."
                    else "Sign in to the configured Navidrome server. Credentials are stored encrypted on this device.",
                    color = MossColors.Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (serverUrlEditable) {
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it; validationMessage = "" },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Server URL") },
                        placeholder = { Text("https://music.example.com") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; validationMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Username") },
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; validationMessage = "" },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Password") },
                    supportingText = if (passwordOptional) ({ Text("Leave blank to keep the saved password.") }) else null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (validationMessage.isNotBlank()) {
                    Text(validationMessage, color = MossColors.Error, style = MaterialTheme.typography.bodyMedium)
                }
                if (statusMessage.isNotBlank()) {
                    Text(
                        statusMessage,
                        color = if (submitting) MossColors.Muted else MossColors.Error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = {
                    when {
                        !serverUrl.trim().startsWith("https://", ignoreCase = true) -> {
                            validationMessage = "Use an HTTPS server URL to continue."
                        }
                        username.isBlank() || (!passwordOptional && password.isBlank()) -> {
                            validationMessage = if (passwordOptional) "Enter the server username." else "Enter a username and password."
                        }
                        else -> {
                            val submittedPassword = password
                            password = ""
                            onSubmit(serverUrl.trim(), username.trim(), submittedPassword)
                        }
                    }
                },
            ) { Text(if (submitting) "Signing in…" else "Log in", color = MossColors.Mint) }
        },
        dismissButton = {
            TextButton(onClick = ::dismissAndClear, enabled = !submitting) { Text("Cancel", color = MossColors.Muted) }
        },
    )
}

@Composable
fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        containerColor = MossColors.Surface,
        title = { Text("Create playlist", color = MossColors.OnSurface, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Give this collection a name. It will appear in the on-device playlist list.", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Playlist name") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onCreate(name.trim()) }, enabled = name.isNotBlank()) {
                Text("Create", color = MossColors.Mint)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MossColors.Muted) } },
    )
}

@Composable
fun AddTracksDialog(
    tracks: List<Track>,
    alreadyAdded: Set<String>,
    onDismiss: () -> Unit,
    onAdd: (Set<String>) -> Unit,
) {
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    val candidates = tracks.filterNot { it.id in alreadyAdded }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(26.dp),
        containerColor = MossColors.Surface,
        title = { Text("Add local tracks", color = MossColors.OnSurface, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose audio tracks from this device's library.", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                if (candidates.isEmpty()) {
                    Text("All available local tracks are already in this playlist.", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(candidates, key = Track::id) { track ->
                            val checked = track.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedIds = if (checked) selectedIds - track.id else selectedIds + track.id }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TrackArtwork(track = track, seed = track.artworkSeed, modifier = Modifier.size(42.dp))
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, color = MossColors.OnSurface, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${track.artist} · ${track.album}", color = MossColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Checkbox(checked = checked, onCheckedChange = { shouldCheck ->
                                    selectedIds = if (shouldCheck) selectedIds + track.id else selectedIds - track.id
                                })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(selectedIds) }, enabled = selectedIds.isNotEmpty()) {
                Text("Add ${selectedIds.size}", color = MossColors.Mint)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MossColors.Muted) } },
    )
}
