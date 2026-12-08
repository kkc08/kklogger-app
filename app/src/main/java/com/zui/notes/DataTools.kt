package com.zui.notes

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable fun DataToolsScreen(notes: NoteDao, calendar: CalendarDao, library: LibraryDao, sessions: SessionDao) {
    val textMuted = AppPalette.TextMuted; val accentColor = AppPalette.Accent
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = "Preparing local backup…"
            try {
                val payload = withContext(Dispatchers.IO) {
                    JSONObject().put("format", "notepad-local-backup").put("version", 1)
                        .put("notes", JSONArray().also { a -> notes.all().forEach { n -> a.put(JSONObject().put("id", n.id).put("title", n.title).put("body", n.body).put("tags", n.tags).put("updated", n.updated).put("imageUri", n.imageUri).put("drawingData", n.drawingData).put("libraryId", n.libraryId)) } })
                        .put("calendar", JSONArray().also { a -> calendar.all().forEach { e -> a.put(JSONObject().put("date", e.date).put("hour", e.hour).put("text", e.text)) } })
                        .put("library", JSONArray().also { a -> library.all().forEach { e -> a.put(JSONObject().put("id", e.id).put("name", e.name).put("type", e.type).put("parentId", e.parentId)) } })
                        .put("sessions", JSONArray().also { a -> sessions.all().forEach { e -> a.put(JSONObject().put("id", e.id).put("title", e.title).put("startedAt", e.startedAt).put("endedAt", e.endedAt).put("breakSeconds", e.breakSeconds).put("videoUri", e.videoUri)) } })
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toString(2).toByteArray(Charsets.UTF_8)) } ?: error("Could not open destination file")
                status = "Backup saved. Keep the file somewhere private."
            } catch (e: Exception) { status = "Backup failed: ${e.message}" }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            status = "Restoring local backup…"
            try {
                val text = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Could not read backup") }
                val root = JSONObject(text)
                require(root.optString("format") == "notepad-local-backup" && root.optInt("version") == 1) { "Unsupported backup format" }
                val na = root.optJSONArray("notes") ?: JSONArray(); for (i in 0 until na.length()) { val x = na.getJSONObject(i); notes.put(Note(id=x.getString("id"), title=x.optString("title"), body=x.optString("body"), tags=x.optString("tags"), updated=x.optLong("updated", System.currentTimeMillis()), imageUri=x.optString("imageUri").takeIf { it.isNotBlank() && it != "null" }, drawingData=x.optString("drawingData").takeIf { it.isNotBlank() && it != "null" }, libraryId=if (x.isNull("libraryId")) null else x.getString("libraryId").also { require(validLibraryId(it)) { "Invalid note section" } })) }
                val ca = root.optJSONArray("calendar") ?: JSONArray(); for (i in 0 until ca.length()) { val x = ca.getJSONObject(i); calendar.put(CalendarEntry(x.getString("date"), x.getInt("hour"), x.getString("text"))) }
                val la = root.optJSONArray("library") ?: JSONArray(); for (i in 0 until la.length()) { val x = la.getJSONObject(i); library.put(LibraryItem(id=x.getString("id"), name=x.getString("name"), type=x.getString("type"), parentId=x.optString("parentId").takeIf { it.isNotBlank() && it != "null" })) }
                val sa = root.optJSONArray("sessions") ?: JSONArray(); for (i in 0 until sa.length()) { val x = sa.getJSONObject(i); sessions.put(StudySession(id=x.getString("id"), title=x.optString("title"), startedAt=x.getLong("startedAt"), endedAt=x.getLong("endedAt"), breakSeconds=x.optLong("breakSeconds"), videoUri=x.optString("videoUri").takeIf { it.isNotBlank() && it != "null" })) }
                status = "Restore complete. Existing records with matching IDs/dates were replaced."
            } catch (e: Exception) { status = "Restore failed: ${e.message}" }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize().padding(bottom = 24.dp)) {
        Text("LOCAL DATA", color = textMuted, style = MaterialTheme.typography.labelSmall)
        Text("Back up or restore", style = MaterialTheme.typography.headlineSmall)
        Text("Export your notes, calendar, library, drawings and session history as JSON. Restore merges records into this device. Backup files can contain private information.", color = textMuted)
        Card(colors = CardDefaults.cardColors(containerColor = AppPalette.Surface), shape = RoundedCornerShape(20.dp)) { Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { exporter.launch("notepad-backup.json") }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CloudUpload, null); Text("  Export backup") }
            OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CloudDownload, null); Text("  Restore backup") }
        } }
        Text("Images and videos remain in app-private files or Android-provided URIs; JSON backup stores their references, not the media bytes. Copy media separately before moving to another device. Settings credentials and login tokens are never included.", color = textMuted, style = MaterialTheme.typography.bodySmall)
        if (status.isNotBlank()) Text(status, color = accentColor)
    }
}
