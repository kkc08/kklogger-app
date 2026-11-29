package com.zui.notes

import android.os.Bundle
import android.content.Intent
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.room.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.launch
import java.util.UUID
import coil.compose.AsyncImage
import androidx.activity.result.PickVisualMediaRequest

@Entity(tableName = "notes")
data class Note(@PrimaryKey val id: String = UUID.randomUUID().toString(), val title: String, val body: String, val tags: String = "", val updated: Long = System.currentTimeMillis(), val imageUri: String? = null, val drawingData: String? = null)
@Dao interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updated DESC") fun observe(): kotlinx.coroutines.flow.Flow<List<Note>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(note: Note)
    @Query("DELETE FROM notes WHERE id=:id") suspend fun delete(id: String)
}
@Entity(tableName = "calendar_entries", primaryKeys = ["date", "hour"])
data class CalendarEntry(val date: String, val hour: Int, val text: String)
@Dao interface CalendarDao {
    @Query("SELECT * FROM calendar_entries WHERE date=:date") fun observeDay(date: String): kotlinx.coroutines.flow.Flow<List<CalendarEntry>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(entry: CalendarEntry)
    @Query("DELETE FROM calendar_entries WHERE date=:date AND hour=:hour") suspend fun delete(date: String, hour: Int)
}
@Entity(tableName = "library_items")
data class LibraryItem(@PrimaryKey val id: String = UUID.randomUUID().toString(), val name: String, val type: String, val parentId: String? = null)
@Dao interface LibraryDao {
    @Query("SELECT * FROM library_items ORDER BY name COLLATE NOCASE") fun observe(): kotlinx.coroutines.flow.Flow<List<LibraryItem>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(item: LibraryItem)
    @Query("DELETE FROM library_items WHERE id=:id OR parentId=:id") suspend fun deleteTree(id: String)
}
@Entity(tableName = "study_sessions")
data class StudySession(@PrimaryKey val id: String = UUID.randomUUID().toString(), val title: String, val startedAt: Long, val endedAt: Long, val breakSeconds: Long = 0)
@Dao interface SessionDao {
    @Query("SELECT * FROM study_sessions ORDER BY startedAt DESC") fun observe(): kotlinx.coroutines.flow.Flow<List<StudySession>>
    @Insert suspend fun put(session: StudySession)
}
@Database(entities = [Note::class, CalendarEntry::class, LibraryItem::class, StudySession::class], version = 5, exportSchema = true)
abstract class NotesDb : RoomDatabase() { abstract fun notes(): NoteDao; abstract fun calendar(): CalendarDao; abstract fun library(): LibraryDao; abstract fun sessions(): SessionDao }
private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS calendar_entries (date TEXT NOT NULL, hour INTEGER NOT NULL, text TEXT NOT NULL, PRIMARY KEY(date, hour))")
    }
}
private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE notes ADD COLUMN imageUri TEXT") }
}
private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE notes ADD COLUMN drawingData TEXT") }
}
private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS library_items (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, parentId TEXT)")
        db.execSQL("CREATE TABLE IF NOT EXISTS study_sessions (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, breakSeconds INTEGER NOT NULL)")
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Room.databaseBuilder(applicationContext, NotesDb::class.java, "notepad.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        val master = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        val secure = EncryptedSharedPreferences.create(this, "private_settings", master, EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        setContent { Notepad(db.notes(), db.calendar(), db.library(), db.sessions(), secure) }
    }
}

private val ink = Color(0xFF162522)
private val muted = Color(0xFF68716D)
private val accent = Color(0xFF286A54)

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Notepad(dao: NoteDao, calendarDao: CalendarDao, libraryDao: LibraryDao, sessionDao: SessionDao, secure: android.content.SharedPreferences) {
    var tab by remember { mutableStateOf("Notes") }
    val notes by dao.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf<Note?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf(secure.getString("server_url", "") ?: "") }
    var apiKey by remember { mutableStateOf(secure.getString("api_key", "") ?: "") }
    var botId by remember { mutableStateOf(secure.getString("bot_id", "") ?: "") }
    var connectors by remember { mutableStateOf(secure.getString("connectors", "") ?: "") }
    var keyVisible by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = lightColorScheme(primary = accent, background = Color(0xFFF7F8F5), surface = Color.White, onSurface = ink)) {
        Scaffold(containerColor = Color(0xFFF7F8F5), topBar = {
            Column(Modifier.fillMaxWidth().background(Color(0xFFF7F8F5)).padding(horizontal = 22.dp, vertical = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("ZUI / NOTEBOOK", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold); Text("Notepad", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = ink) }
                    Surface(color = Color(0xFFE5F0E9), shape = RoundedCornerShape(30.dp)) { Text("●  ON DEVICE", Modifier.padding(horizontal = 11.dp, vertical = 8.dp), color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Notes", "Calendar", "Study", "Books", "Settings").forEach { name -> FilterChip(selected = tab == name, onClick = { tab = name }, label = { Text(name) }, leadingIcon = if (name == "Notes") ({ Icon(Icons.Default.EditNote, null, Modifier.size(18.dp)) }) else null) }
                }
            }
        }, floatingActionButton = { if (tab == "Notes") FloatingActionButton(onClick = { edit = null; showEditor = true }, containerColor = accent, contentColor = Color.White) { Icon(Icons.Default.Add, "New note") } }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 20.dp)) {
                when (tab) {
                    "Notes" -> {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search notes or tags") }, leadingIcon = { Icon(Icons.Default.Search, null) }, shape = RoundedCornerShape(18.dp), singleLine = true)
                        Spacer(Modifier.height(14.dp))
                        Text("YOUR SPACE     ·     ${notes.size} NOTES", style = MaterialTheme.typography.labelSmall, color = muted, fontWeight = FontWeight.Bold)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                            items(notes.filter { (it.title + it.body + it.tags).contains(query, true) }, key = { it.id }) { note ->
                                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth().clickable { edit = note; showEditor = true }) {
                                    Column(Modifier.padding(18.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) { Text(note.title.ifBlank { "Untitled" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); IconButton(onClick = { scope.launch { dao.delete(note.id) } }) { Icon(Icons.Default.DeleteOutline, "Delete", tint = muted) } }
                                        if (!note.imageUri.isNullOrBlank()) AsyncImage(model = Uri.parse(note.imageUri), contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().height(150.dp))
                                        Text(note.body.ifBlank { "No content yet" }, color = muted, maxLines = 3, style = MaterialTheme.typography.bodyMedium)
                                        if (note.tags.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(note.tags.split(",").joinToString("   ·   ") { "#${it.trim()}" }, color = accent, style = MaterialTheme.typography.labelMedium) }
                                        if (!note.drawingData.isNullOrBlank()) Text("✎  Drawing attached", color = accent, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            if (notes.isEmpty()) item { EmptyCard("A quiet place for your thoughts.", "Tap + to create your first note.") }
                        }
                    }
                    "Calendar" -> CalendarScreen(calendarDao)
                    "Study" -> StudyScreen(sessionDao)
                    "Books" -> BooksScreen(libraryDao)
                    else -> SettingsScreen(serverUrl, { serverUrl = it; secure.edit().putString("server_url", it).apply() }, apiKey, { apiKey = it; secure.edit().putString("api_key", it).apply() }, botId, { botId = it; secure.edit().putString("bot_id", it).apply() }, connectors, { connectors = it; secure.edit().putString("connectors", it).apply() }, keyVisible, { keyVisible = it })
                }
            }
        }
    }
    if (showEditor) NoteEditor(edit, { showEditor = false }, { n -> scope.launch { dao.put(n) }; showEditor = false })
}

@Composable private fun EmptyCard(title: String, subtitle: String) { Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.fillMaxWidth().padding(24.dp)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, color = muted) } } }

@Composable private fun NoteEditor(old: Note?, close: () -> Unit, save: (Note) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(old?.title ?: "") }; var body by remember { mutableStateOf(old?.body ?: "") }; var tags by remember { mutableStateOf(old?.tags ?: "") }; var imageUri by remember { mutableStateOf(old?.imageUri) }; var drawingData by remember { mutableStateOf(old?.drawingData) }; var showDrawing by remember { mutableStateOf(false) }; var ocrStatus by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { imageUri = uri.toString(); try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { } }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) try { val file = File(context.filesDir, "note-${UUID.randomUUID()}.jpg"); FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }; imageUri = Uri.fromFile(file).toString() } catch (_: Exception) { ocrStatus = "Could not save captured photo" }
    }
    AlertDialog(onDismissRequest = close, title = { Text(if (old == null) "New note" else "Edit note") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
        OutlinedTextField(body, { body = it }, label = { Text("Write something…") }, minLines = 4)
        OutlinedTextField(tags, { tags = it }, label = { Text("Tags · comma separated") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Default.Image, null); Text(" Add image") }
            OutlinedButton(onClick = { camera.launch(null) }) { Icon(Icons.Default.CameraAlt, null); Text(" Camera") }
            OutlinedButton(onClick = { showDrawing = true }) { Icon(Icons.Default.Draw, null); Text(" Draw") }
            if (imageUri != null) OutlinedButton(onClick = {
                ocrStatus = "Reading image…"
                try {
                    val image = InputImage.fromFilePath(context, Uri.parse(imageUri))
                    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(image)
                        .addOnSuccessListener { result -> body = if (body.isBlank()) result.text else "$body\\n\\n${result.text}"; ocrStatus = if (result.text.isBlank()) "No text found" else "Text added to note" }
                        .addOnFailureListener { ocrStatus = "Could not read text from this image" }
                } catch (_: Exception) { ocrStatus = "Could not open image" }
            }) { Icon(Icons.Default.DocumentScanner, null); Text(" OCR") }
        }
        if (imageUri != null) { AsyncImage(model = Uri.parse(imageUri), contentDescription = "Selected note image", modifier = Modifier.fillMaxWidth().height(120.dp)); TextButton(onClick = { imageUri = null }) { Text("Remove image") } }
        if (ocrStatus.isNotBlank()) Text(ocrStatus, color = accent, style = MaterialTheme.typography.bodySmall)
    } }, confirmButton = { TextButton(onClick = { save(Note(old?.id ?: UUID.randomUUID().toString(), title, body, tags, imageUri = imageUri, drawingData = drawingData)) }) { Text("Save") } }, dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
    if (showDrawing) DrawingDialog(drawingData, onClose = { showDrawing = false }, onSave = { drawingData = it; showDrawing = false })
}

private fun decodeStrokes(data: String?): List<MutableList<Offset>> = data.orEmpty().split('|').mapNotNull { stroke ->
    val pts = stroke.split(';').mapNotNull { pair -> val v = pair.split(','); if (v.size != 2) null else try { Offset(v[0].toFloat(), v[1].toFloat()) } catch (_: Exception) { null } }.toMutableList()
    pts.takeIf { it.isNotEmpty() }
}
private fun encodeStrokes(strokes: List<List<Offset>>): String = strokes.joinToString("|") { s -> s.joinToString(";") { "${it.x},${it.y}" } }

@Composable private fun DrawingDialog(initial: String?, onClose: () -> Unit, onSave: (String?) -> Unit) {
    val strokes = remember { mutableStateListOf<MutableList<Offset>>().apply { addAll(decodeStrokes(initial)) } }
    var revision by remember { mutableIntStateOf(0) }
    AlertDialog(onDismissRequest = onClose, title = { Text("Note drawing") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Draw with your finger. The sketch is stored with this note.", color = muted, style = MaterialTheme.typography.bodySmall)
            Canvas(Modifier.fillMaxWidth().height(280.dp).background(Color.White, RoundedCornerShape(12.dp)).pointerInput(Unit) {
                detectDragGestures(onDragStart = { p -> strokes.add(mutableListOf(Offset(p.x / size.width, p.y / size.height))); revision++ }, onDrag = { change, _ -> change.consume(); strokes.lastOrNull()?.add(Offset((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))); revision++ })
            }) {
                revision
                strokes.forEach { pts ->
                    if (pts.size == 1) drawCircle(accent, radius = 3.dp.toPx(), center = Offset(pts[0].x * size.width, pts[0].y * size.height))
                    else for (i in 1 until pts.size) drawLine(accent, Offset(pts[i-1].x * size.width, pts[i-1].y * size.height), Offset(pts[i].x * size.width, pts[i].y * size.height), strokeWidth = 3.dp.toPx())
                }
            }
            TextButton(onClick = { strokes.clear(); revision++ }) { Text("Clear drawing") }
        }
    }, confirmButton = { TextButton(onClick = { onSave(encodeStrokes(strokes).ifBlank { null }) }) { Text("Save sketch") } }, dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

@Composable private fun CalendarScreen(dao: CalendarDao) {
    var day by remember { mutableIntStateOf(0) }; var selected by remember { mutableIntStateOf(-1) }; var text by remember { mutableStateOf("") }
    val date = remember(day) { LocalDate.now().plusDays(day.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val entries by dao.observeDay(date).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val slots = entries.associate { it.hour to it.text }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) { IconButton(onClick = { day-- }) { Icon(Icons.Default.ChevronLeft, "Previous day") }; Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(if (day == 0) "TODAY" else date, color = muted, style = MaterialTheme.typography.labelSmall); Text(LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE, MMM d")), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }; IconButton(onClick = { day++ }) { Icon(Icons.Default.ChevronRight, "Next day") } }
        Text("24-HOUR PLAN     ·     SAVED ON DEVICE", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
        LazyColumn { items((0..23).toList()) { h -> Row(Modifier.fillMaxWidth().clickable { selected = h; text = slots[h] ?: "" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("%02d:00".format(h), Modifier.width(62.dp), color = muted, style = MaterialTheme.typography.labelMedium); Surface(color = if (slots.containsKey(h)) Color(0xFFEAF2EC) else Color.White, shape = RoundedCornerShape(13.dp), modifier = Modifier.weight(1f)) { Text(slots[h] ?: "Add an entry", Modifier.padding(13.dp), color = if (slots.containsKey(h)) ink else muted) } } } }
    }
    if (selected >= 0) AlertDialog(onDismissRequest = { selected = -1 }, title = { Text("${"%02d".format(selected)}:00") }, text = { OutlinedTextField(text, { text = it }, label = { Text("Plan this hour") }) }, confirmButton = { TextButton(onClick = { val hour = selected; scope.launch { if (text.isBlank()) dao.delete(date, hour) else dao.put(CalendarEntry(date, hour, text)) }; selected = -1 }) { Text("Save") } }, dismissButton = { TextButton(onClick = { selected = -1 }) { Text("Cancel") } })
}

@Composable private fun StudyScreen(dao: SessionDao) {
    val context = LocalContext.current
    val sessions by dao.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }; var preset by remember { mutableStateOf("Standard") }; var start by remember { mutableLongStateOf(0L) }; var breakUntil by remember { mutableLongStateOf(0L) }; var breaks by remember { mutableLongStateOf(0L) }; var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }; var showBreak by remember { mutableStateOf(false) }
    LaunchedEffect(start, breakUntil) { while (start != 0L) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val active = start != 0L
    val elapsed = if (active) ((tick - start) / 1000).coerceAtLeast(0) else 0
    val onBreak = active && breakUntil > tick
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text("STUDY RECORDER", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text("Make focus time count.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Offline focus sessions, break timer and session history are saved on this device. This session timer does not record video/audio.", color = muted)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Session title") }, singleLine = true, enabled = !active)
        Text("QUALITY PRESET", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Economy", "Standard", "Sharp").forEach { FilterChip(selected = preset == it, onClick = { preset = it }, label = { Text(it) }, enabled = !active) } }
        if (active) {
            Text(if (onBreak) "BREAK · ${((breakUntil - tick).coerceAtLeast(0) / 60000)} min left" else "FOCUS · ${elapsed / 60} min ${elapsed % 60} sec", color = accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showBreak = true }, enabled = !onBreak) { Icon(Icons.Default.Coffee, null); Text(" Break") }
                Button(onClick = { val ended = System.currentTimeMillis(); scope.launch { dao.put(StudySession(title = title.ifBlank { "Study session" }, startedAt = start, endedAt = ended, breakSeconds = breaks)) }; start = 0; breakUntil = 0; title = "" }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Stop, null); Text(" End session") }
            }
        } else Button(onClick = { start = System.currentTimeMillis(); breaks = 0; breakUntil = 0 }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.PlayArrow, null); Text(" Start study session") }
        Text("SESSION HISTORY · ${sessions.size}", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        sessions.take(12).forEach { s -> Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) { Column(Modifier.fillMaxWidth().padding(14.dp)) { Text(s.title, fontWeight = FontWeight.Bold); Text("${((s.endedAt - s.startedAt).coerceAtLeast(0) / 60000)} min · ${java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(s.startedAt))} · ${s.breakSeconds / 60} min breaks", color = muted, style = MaterialTheme.typography.bodySmall) } } }
    }
    if (showBreak) AlertDialog(onDismissRequest = { showBreak = false }, title = { Text("Take a break") }, text = { Column { Text("Choose a break duration.", color = muted); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(5, 10, 15, 30).forEach { mins -> TextButton(onClick = { breakUntil = System.currentTimeMillis() + mins * 60_000L; breaks += mins * 60L; showBreak = false }) { Text("${mins}m") } } } } }, confirmButton = { TextButton(onClick = { showBreak = false }) { Text("Cancel") } })
}

@Composable private fun BooksScreen(dao: LibraryDao) {
    val libraryItems by dao.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var createType by remember { mutableStateOf<String?>(null) }; var parent by remember { mutableStateOf<String?>(null) }
    val books = libraryItems.filter { it.type == "BOOK" }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("STUDY LIBRARY", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold); Text("Books & topics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }; Button(onClick = { createType = "BOOK"; parent = null }) { Icon(Icons.Default.Add, null); Text(" Book") } }
        Text("Organize books, chapters and subtopics. Stored locally.", color = muted, modifier = Modifier.padding(vertical = 10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(books, key = { it.id }) { book ->
                val chapters = libraryItems.filter { it.type == "CHAPTER" && it.parentId == book.id }
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.MenuBook, null, tint = accent); Text(book.name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); TextButton(onClick = { parent = book.id; createType = "CHAPTER" }) { Text("+ Chapter") } }
                        chapters.forEach { chapter ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 12.dp)) { Icon(Icons.Default.BookmarkBorder, null, tint = muted); Text(chapter.name, Modifier.weight(1f).padding(start = 6.dp)); TextButton(onClick = { parent = chapter.id; createType = "SUBTOPIC" }) { Text("+ Topic") } }
                            libraryItems.filter { it.type == "SUBTOPIC" && it.parentId == chapter.id }.forEach { sub -> Text("•  ${sub.name}", Modifier.padding(start = 46.dp), color = muted, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            if (books.isEmpty()) item { EmptyCard("Your library starts here.", "Add a book, then organize it into chapters and subtopics.") }
        }
    }
    if (createType != null) LibraryItemDialog(createType!!, parent, onDismiss = { createType = null }, onSave = { name -> scope.launch { dao.put(LibraryItem(name = name, type = createType!!, parentId = parent)) }; createType = null })
}

@Composable private fun LibraryItemDialog(type: String, parent: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val label = when (type) { "BOOK" -> "Book"; "CHAPTER" -> "Chapter"; else -> "Subtopic" }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add $label") }, text = { OutlinedTextField(name, { name = it }, label = { Text("$label name") }, singleLine = true) }, confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name.trim()) }, enabled = name.isNotBlank()) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun SettingsScreen( server: String, setServer: (String) -> Unit, key: String, setKey: (String) -> Unit, bot: String, setBot: (String) -> Unit, connectors: String, setConnectors: (String) -> Unit, visible: Boolean, setVisible: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(13.dp), modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        Text("SETTINGS & PRIVACY", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Local-first by default", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Notes are stored in an on-device database. Nothing syncs unless you configure a server. Secrets below are encrypted with Android Keystore-backed storage.", color = muted)
            OutlinedTextField(server, setServer, Modifier.fillMaxWidth(), label = { Text("Optional server URL") }, singleLine = true)
            OutlinedTextField(key, setKey, Modifier.fillMaxWidth(), label = { Text("Server API key") }, singleLine = true, visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(), trailingIcon = { IconButton(onClick = { setVisible(!visible) }) { Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Toggle visibility") } })
            OutlinedTextField(bot, setBot, Modifier.fillMaxWidth(), label = { Text("Bot ID / chat ID") }, singleLine = true, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            OutlinedTextField(connectors, setConnectors, Modifier.fillMaxWidth(), label = { Text("Connectors (comma-separated)") }, placeholder = { Text("Telegram, Hermes…") })
            Text("Credentials are never shipped as defaults. Treat API keys as secrets; avoid sharing device backups.", color = muted, style = MaterialTheme.typography.bodySmall)
        } }
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) { Column(Modifier.padding(18.dp)) { Text("Offline status", fontWeight = FontWeight.Bold); Text("Local notes & calendar · active\nRemote sync · off until configured", color = muted) } }
    }
}
