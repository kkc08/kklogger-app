package com.zui.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.DateFormat
import java.util.Date

private val NotesHomeBackground = Color(0xFFF5F7FA)
private val NotesHomeInk = Color(0xFF17212B)
private val NotesHomeMuted = Color(0xFF75818D)
private val NotesHomeBlue = Color(0xFF3978C5)
private val NotesHomeLine = Color(0xFFE7EBF0)

private val NotesHomeScheme = lightColorScheme(
    primary = NotesHomeBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4EFFD),
    onPrimaryContainer = NotesHomeInk,
    secondary = Color(0xFF596B7C),
    onSecondary = Color.White,
    background = NotesHomeBackground,
    onBackground = NotesHomeInk,
    surface = Color.White,
    onSurface = NotesHomeInk,
    surfaceVariant = Color(0xFFEEF2F6),
    onSurfaceVariant = NotesHomeMuted,
    outline = NotesHomeLine,
)

/** Approximate home rebuilt from the supplied compiled app package, wired to this app's notes database. */
@Composable
internal fun ReplicaNotesHome(
    notes: List<Note>,
    onOpenNote: (Note) -> Unit,
    onNewNote: () -> Unit,
    onBrandTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var newestFirst by remember { mutableStateOf(true) }

    MaterialTheme(colorScheme = NotesHomeScheme) {
        Surface(modifier.fillMaxSize(), color = NotesHomeBackground) {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Notepad",
                                modifier = Modifier.clickable(onClick = onBrandTap),
                                color = NotesHomeInk,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text("A quiet place for your ideas", color = NotesHomeMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                        Surface(shape = CircleShape, color = Color(0xFFE4EFFD)) {
                            Icon(Icons.Default.EditNote, contentDescription = null, tint = NotesHomeBlue, modifier = Modifier.padding(11.dp).size(25.dp))
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your notes", color = NotesHomeMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NotesHomeMuted) },
                        shape = RoundedCornerShape(18.dp),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        listOf("All", "Handwritten", "Images").forEach { option ->
                            FilterChip(
                                selected = filter == option,
                                onClick = { filter = option },
                                label = { Text(option) },
                                leadingIcon = when (option) {
                                    "Handwritten" -> ({ Icon(Icons.Default.Brush, null, Modifier.size(16.dp)) })
                                    "Images" -> ({ Icon(Icons.Default.Image, null, Modifier.size(16.dp)) })
                                    else -> null
                                },
                            )
                        }
                        androidx.compose.material3.IconButton(onClick = { newestFirst = !newestFirst }) {
                            Icon(Icons.Default.Sort, contentDescription = if (newestFirst) "Sort oldest first" else "Sort newest first", tint = NotesHomeMuted)
                        }
                    }
                    val visibleNotes = notes
                        .filter { note -> (note.title + " " + note.body + " " + note.tags).contains(query.trim(), ignoreCase = true) }
                        .filter { note -> when (filter) {
                            "Handwritten" -> !note.drawingData.isNullOrBlank()
                            "Images" -> !note.imageUri.isNullOrBlank()
                            else -> true
                        } }
                        .let { if (newestFirst) it.sortedByDescending(Note::updated) else it.sortedBy(Note::updated) }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(if (query.isBlank()) "MY NOTES" else "SEARCH RESULTS", color = NotesHomeMuted, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text("${visibleNotes.size}", color = NotesHomeMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (visibleNotes.isEmpty()) {
                        Column(
                            Modifier.weight(1f).fillMaxWidth().padding(bottom = 72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Surface(shape = CircleShape, color = Color(0xFFEAF1F8)) {
                                Icon(if (filter == "Handwritten") Icons.Default.Brush else Icons.Default.EditNote, null, Modifier.padding(20.dp).size(34.dp), tint = NotesHomeBlue)
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(if (query.isBlank() && notes.isEmpty()) "Start with a new note" else "No matching notes", color = NotesHomeInk, fontWeight = FontWeight.SemiBold)
                            Text("Your notes will appear here.", color = NotesHomeMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 100.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(visibleNotes, key = { it.id }) { note ->
                                HomeNoteTile(note = note, onClick = { onOpenNote(note) })
                            }
                        }
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = onNewNote,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                    containerColor = NotesHomeBlue,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("New note", fontWeight = FontWeight.SemiBold) },
                    shape = RoundedCornerShape(18.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeNoteTile(note: Note, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().height(if (!note.imageUri.isNullOrBlank()) 222.dp else 182.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(note.title.ifBlank { "Untitled" }, Modifier.weight(1f), color = NotesHomeInk, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!note.drawingData.isNullOrBlank()) Icon(Icons.Default.Brush, "Handwritten note", tint = NotesHomeBlue, modifier = Modifier.size(16.dp))
                else if (!note.imageUri.isNullOrBlank()) Icon(Icons.Default.Image, "Image note", tint = NotesHomeBlue, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(note.body.ifBlank { "Tap to continue writing…" }, color = NotesHomeMuted, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (!note.imageUri.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                AsyncImage(model = note.imageUri, contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)))
            } else Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.tags.isNotBlank()) {
                    Icon(Icons.Default.Checklist, null, tint = NotesHomeBlue, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(note.tags, color = NotesHomeBlue, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(note.updated)), color = NotesHomeMuted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
