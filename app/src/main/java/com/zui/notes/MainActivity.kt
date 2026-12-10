package com.zui.notes

import android.os.Bundle
import android.os.SystemClock
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.widget.MediaController
import android.widget.VideoView
import java.io.File
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.graphics.drawscope.Stroke
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import coil.compose.AsyncImage
import androidx.activity.result.PickVisualMediaRequest
import com.mossmusic.app.ui.theme.MusicNotesTheme

@Entity(tableName = "notes")
data class Note(@PrimaryKey val id: String = UUID.randomUUID().toString(), val title: String, val body: String, val tags: String = "", val updated: Long = System.currentTimeMillis(), val imageUri: String? = null, val drawingData: String? = null, val libraryId: String? = null)
@Dao interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updated DESC") fun observe(): kotlinx.coroutines.flow.Flow<List<Note>>
    @Query("SELECT * FROM notes") suspend fun all(): List<Note>
    @Query("SELECT * FROM notes WHERE id=:id") suspend fun get(id: String): Note?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(note: Note)
    @Query("DELETE FROM notes WHERE id=:id") suspend fun delete(id: String)
}
@Entity(tableName = "calendar_entries", primaryKeys = ["date", "hour"])
data class CalendarEntry(val date: String, val hour: Int, val text: String)
@Dao interface CalendarDao {
    @Query("SELECT * FROM calendar_entries WHERE date=:date") fun observeDay(date: String): kotlinx.coroutines.flow.Flow<List<CalendarEntry>>
    @Query("SELECT * FROM calendar_entries") suspend fun all(): List<CalendarEntry>
    @Query("SELECT * FROM calendar_entries WHERE date=:date AND hour=:hour") suspend fun get(date: String, hour: Int): CalendarEntry?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(entry: CalendarEntry)
    @Query("DELETE FROM calendar_entries WHERE date=:date AND hour=:hour") suspend fun delete(date: String, hour: Int)
}
@Entity(tableName = "library_items")
data class LibraryItem(@PrimaryKey val id: String = UUID.randomUUID().toString(), val name: String, val type: String, val parentId: String? = null)
@Dao interface LibraryDao {
    @Query("SELECT * FROM library_items ORDER BY name COLLATE NOCASE") fun observe(): kotlinx.coroutines.flow.Flow<List<LibraryItem>>
    @Query("SELECT * FROM library_items") suspend fun all(): List<LibraryItem>
    @Query("SELECT * FROM library_items WHERE id=:id") suspend fun get(id: String): LibraryItem?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(item: LibraryItem)
    @Query("DELETE FROM library_items WHERE id=:id") suspend fun delete(id: String)
    @Query("DELETE FROM library_items WHERE id=:id OR parentId=:id OR parentId IN (SELECT id FROM library_items WHERE parentId=:id)") suspend fun deleteTree(id: String)
}
@Entity(tableName = "study_sessions")
data class StudySession(@PrimaryKey val id: String = UUID.randomUUID().toString(), val title: String, val startedAt: Long, val endedAt: Long, val breakSeconds: Long = 0, val videoUri: String? = null)
@Dao interface SessionDao {
    @Query("SELECT * FROM study_sessions ORDER BY startedAt DESC") fun observe(): kotlinx.coroutines.flow.Flow<List<StudySession>>
    @Query("SELECT * FROM study_sessions") suspend fun all(): List<StudySession>
    @Query("SELECT * FROM study_sessions WHERE id=:id") suspend fun get(id: String): StudySession?
    @Query("DELETE FROM study_sessions WHERE id=:id") suspend fun delete(id: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(session: StudySession)
}
@Entity(tableName = "sync_baselines")
data class SyncBaseline(@PrimaryKey val key: String, val version: Long, val canonical: String?)
@Dao interface SyncBaselineDao {
    @Query("SELECT * FROM sync_baselines") suspend fun all(): List<SyncBaseline>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(value: SyncBaseline)
}
@Entity(tableName = "media_bindings")
data class MediaBinding(@PrimaryKey val key: String, val localUri: String, val mediaId: String, val size: Long, val sha256: String, val mediaType: String, val uploaded: Boolean)
@Dao interface MediaBindingDao {
    @Query("SELECT * FROM media_bindings WHERE `key`=:key") suspend fun get(key: String): MediaBinding?
    @Query("SELECT * FROM media_bindings") suspend fun all(): List<MediaBinding>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(value: MediaBinding)
    @Query("DELETE FROM media_bindings WHERE `key`=:key") suspend fun delete(key: String)
}
@Entity(tableName = "music_tracks")
data class MusicTrack(
    @PrimaryKey val id: String,
    val localUri: String?,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val addedAt: Long,
    @ColumnInfo(defaultValue = "'local'") val source: String = "local",
    @ColumnInfo(defaultValue = "''") val sourceUrl: String = "",
    @ColumnInfo(defaultValue = "''") val license: String = "",
    @ColumnInfo(defaultValue = "''") val licenseUrl: String = "",
    @ColumnInfo(defaultValue = "''") val attribution: String = "",
)
@Dao interface MusicTrackDao {
    @Query("SELECT * FROM music_tracks ORDER BY title COLLATE NOCASE, artist COLLATE NOCASE") fun observe(): kotlinx.coroutines.flow.Flow<List<MusicTrack>>
    @Query("SELECT * FROM music_tracks") suspend fun all(): List<MusicTrack>
    @Query("SELECT * FROM music_tracks WHERE id=:id") suspend fun get(id: String): MusicTrack?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(track: MusicTrack)
    @Query("DELETE FROM music_tracks WHERE id=:id") suspend fun delete(id: String)
}
@Database(entities = [Note::class, CalendarEntry::class, LibraryItem::class, StudySession::class, SyncBaseline::class, MediaBinding::class, ZenithStateEntity::class, MusicTrack::class], version = 12, exportSchema = true)
abstract class NotesDb : RoomDatabase() { abstract fun notes(): NoteDao; abstract fun calendar(): CalendarDao; abstract fun library(): LibraryDao; abstract fun sessions(): SessionDao; abstract fun baselines(): SyncBaselineDao; abstract fun mediaBindings(): MediaBindingDao; abstract fun zenith(): ZenithStateDao; abstract fun musicTracks(): MusicTrackDao }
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
private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) { db.execSQL("ALTER TABLE study_sessions ADD COLUMN videoUri TEXT") }
}

private val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS sync_baselines (`key` TEXT NOT NULL PRIMARY KEY, version INTEGER NOT NULL, canonical TEXT)")
    }
}

private val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS media_bindings (`key` TEXT NOT NULL PRIMARY KEY, localUri TEXT NOT NULL, mediaId TEXT NOT NULL, size INTEGER NOT NULL, sha256 TEXT NOT NULL, mediaType TEXT NOT NULL, uploaded INTEGER NOT NULL)")
    }
}

private val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE notes ADD COLUMN libraryId TEXT")
    }
}
private val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS zenith_state (`key` TEXT NOT NULL PRIMARY KEY, json TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
    }
}
private val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS music_tracks (id TEXT NOT NULL PRIMARY KEY, localUri TEXT, title TEXT NOT NULL, artist TEXT NOT NULL, album TEXT NOT NULL, durationMs INTEGER NOT NULL, addedAt INTEGER NOT NULL)")
    }
}
private val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE music_tracks ADD COLUMN source TEXT NOT NULL DEFAULT 'local'")
        db.execSQL("ALTER TABLE music_tracks ADD COLUMN sourceUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE music_tracks ADD COLUMN license TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE music_tracks ADD COLUMN licenseUrl TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE music_tracks ADD COLUMN attribution TEXT NOT NULL DEFAULT ''")
    }
}

internal fun openNotesDb(context: Context, name: String): NotesDb =
    Room.databaseBuilder(context.applicationContext, NotesDb::class.java, name)
        // Use rollback journaling with full sync for durable local commits, including media bindings.
        .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
        .addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA synchronous=FULL")
            }
        })
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12).build()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.hasCategory("android.intent.category.APP_FILES") == true) {
            startActivity(Intent(this, com.twig.app.MainActivity::class.java))
            finish()
            return
        }
        window.statusBarColor = android.graphics.Color.rgb(10, 13, 11)
        window.navigationBarColor = android.graphics.Color.rgb(10, 13, 11)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent { AppLockGate(openDb = { name -> openNotesDb(applicationContext, name) }) }
    }
}

class NoteDraftViewModel : ViewModel() {
    var visible by mutableStateOf(false)
    var original by mutableStateOf<Note?>(null)
    var noteId by mutableStateOf("")
    var title by mutableStateOf("")
    var body by mutableStateOf("")
    var tags by mutableStateOf("")
    var imageUri by mutableStateOf<String?>(null)
    var drawingData by mutableStateOf<String?>(null)
    var libraryId by mutableStateOf<String?>(null)
    var status by mutableStateOf("")
    var saving by mutableStateOf(false)
    var reading by mutableStateOf(false)
    var generation by mutableStateOf("")

    fun open(note: Note?, newLibraryId: String? = null) {
        original = note
        noteId = note?.id ?: UUID.randomUUID().toString()
        title = note?.title.orEmpty(); body = note?.body.orEmpty(); tags = note?.tags.orEmpty()
        imageUri = note?.imageUri; drawingData = note?.drawingData; libraryId = note?.libraryId ?: newLibraryId
        status = ""; saving = false; reading = false
        generation = UUID.randomUUID().toString()
        visible = true
    }
}

class StudyViewModel : ViewModel() {
    var title by mutableStateOf("")
    var start by mutableLongStateOf(0L)
    var breakStartedAt by mutableLongStateOf(0L)
    var breakUntil by mutableLongStateOf(0L)
    var completedBreakSeconds by mutableLongStateOf(0L)
    var recordedVideo by mutableStateOf<String?>(null)
    var pendingVideoPath by mutableStateOf<String?>(null)
    var status by mutableStateOf("")
    var saving by mutableStateOf(false)
}

private val ink = AppPalette.TextPrimary
private val muted = AppPalette.TextMuted
private val accent = AppPalette.Accent

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Notepad(db: NotesDb, online: OnlineSession?, onExit: () -> Unit) {
    val dao = db.notes(); val calendarDao = db.calendar(); val libraryDao = db.library(); val sessionDao = db.sessions()
    val context = LocalContext.current
    val openZenithRevision = (context as? Activity)?.intent?.getBooleanExtra("openZenithRevision", false) == true
    val openMusic = (context as? Activity)?.intent?.getBooleanExtra("openMusic", false) == true
    val requestedBrowserUrl = remember(context) {
        (context as? Activity)?.intent?.takeIf { it.action == Intent.ACTION_VIEW }
            ?.dataString?.takeIf(::isHttpOrHttpsUrl)
    }
    var tab by remember { mutableStateOf(if (openMusic) "Music" else if (requestedBrowserUrl != null) "PW" else if (openZenithRevision) "Zenith" else "Notes") }
    var classicAppOpen by rememberSaveable { mutableStateOf(openZenithRevision || requestedBrowserUrl != null || openMusic) }
    var brandTapCount by remember { mutableIntStateOf(0) }
    var lastBrandTapAt by remember { mutableLongStateOf(0L) }
    var pwFullscreen by remember { mutableStateOf(false) }
    val revealClassicApp = {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBrandTapAt > 1_500L) brandTapCount = 0
        brandTapCount += 1
        lastBrandTapAt = now
        if (brandTapCount >= 3) {
            classicAppOpen = true
            brandTapCount = 0
        }
    }
    val notes by dao.observe().collectAsState(initial = emptyList())
    val libraryItems by libraryDao.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val draft: NoteDraftViewModel = viewModel(key = "note-draft-${online?.id ?: "offline"}")
    var deleteNote by remember { mutableStateOf<Note?>(null) }
    var deleteError by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var calendarEditing by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var bookView by remember { mutableStateOf(false) }
    var moveNote by remember { mutableStateOf<Note?>(null) }
    var moving by remember { mutableStateOf(false) }
    var moveError by remember { mutableStateOf("") }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val sync = remember(db, online?.id) { online?.let { SyncCoordinator(context.applicationContext, db, it) } }
    val secretRestore = remember(online?.id) { online?.let { SecretRestoreCoordinator(context.applicationContext, it) } }
    LaunchedEffect(secretRestore) {
        if (secretRestore != null) try { secretRestore.restore() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
    LaunchedEffect(sync, lifecycle, draft.visible, calendarEditing, deleteNote != null, moveNote != null) {
        if (sync == null || !mayStartAutomaticSync(true, draft.visible, calendarEditing, deleteNote != null || moveNote != null, false)) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var retryDelay = 15_000L
            while (isActive) {
                if (mayStartAutomaticSync(true, draft.visible, calendarEditing, deleteNote != null || moveNote != null, sync.conflicts.isNotEmpty())) {
                    try { sync.sync(); retryDelay = 15_000L }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { retryDelay = (retryDelay * 2).coerceAtMost(300_000L) }
                }
                delay(retryDelay)
            }
        }
    }
    NotepadTheme {
        if (!classicAppOpen) {
            ReplicaNotesHome(
                onBrandTap = revealClassicApp,
                onOpenMusic = { tab = "Music"; classicAppOpen = true },
                onOpenBookView = { tab = "Notes"; bookView = true; classicAppOpen = true },
                onOpenAiChat = {
                    tab = "AI Chat"
                    classicAppOpen = true
                    online?.let { context.startActivity(KelivoActivity.createIntent(context, it)) }
                },
            )
        } else {
        Scaffold(containerColor = AppPalette.Background, topBar = {
            if (tab != "PW" || !pwFullscreen) {
                val syncLabel = if (sync != null && tab !in setOf("AI Chat", "Chat", "Zenith", "Files", "Music", "PW")) {
                    if (sync.busy) "SYNCING…" else if (sync.conflicts.isNotEmpty()) "SYNC NEEDS REVIEW IN SETTINGS" else sync.status.uppercase()
                } else null
                EditorialAppHeader(
                    tab = tab,
                    syncLabel = syncLabel,
                    exitLabel = if (online == null) "Offline · Exit" else "${online.username} · Exit",
                    onLock = { classicAppOpen = false },
                    onExit = onExit,
                    onTabClick = { name ->
                        tab = name
                        if (name == "Files") context.startActivity(Intent(context, com.twig.app.MainActivity::class.java))
                        if (name == "AI Chat") online?.let { context.startActivity(KelivoActivity.createIntent(context, it)) }
                    },
                )
            }
        }, floatingActionButton = {
            if (tab == "Notes") {
                Surface(
                    modifier = Modifier.padding(end = 6.dp, bottom = 6.dp).height(44.dp)
                        .clickable { draft.open(null) },
                    shape = RoundedCornerShape(2.dp),
                    color = accent,
                    contentColor = AppPalette.OnAccent,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text(
                            "NEW NOTE",
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.6.sp,
                        )
                    }
                }
            }
        }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = when { tab == "PW" && pwFullscreen -> 0.dp; tab == "Music" -> 20.dp; else -> 22.dp })) {
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(tween(260, delayMillis = 25)) + slideInVertically(tween(320)) { it / 18 }) togetherWith
                            (fadeOut(tween(140)) + slideOutVertically(tween(170)) { -it / 28 })
                    },
                    label = "notepad-section-transition",
                ) { activeTab ->
                when (activeTab) {
                    "Files" -> FilesTabScreen {
                        context.startActivity(Intent(context, com.twig.app.MainActivity::class.java))
                    }
                    "Music" -> MusicNotesTheme { MusicPlayerTab(db, online, sync?.status) }
                    "Chat" -> UserChatTab(online) { onExit() }
                    "PW" -> PwTabScreen(
                        isFullscreen = pwFullscreen,
                        onFullscreenChange = { pwFullscreen = it },
                        initialUrl = requestedBrowserUrl,
                    )
                    "Notes" -> {
                        val filtered = notes.filter { (it.title + it.body + it.tags).contains(query, true) }
                        Column(
                            Modifier.fillMaxSize().padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            var searchFocused by remember { mutableStateOf(false) }
                            Column(Modifier.fillMaxWidth()) {
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = AppPalette.TextPrimary,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                                        fontSize = 14.sp,
                                    ),
                                    cursorBrush = SolidColor(AppPalette.Accent),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)
                                        .onFocusChanged { searchFocused = it.isFocused },
                                    decorationBox = { inner ->
                                        if (query.isEmpty()) Text(
                                            "SEARCH THE NOTEBOOK",
                                            color = AppPalette.TextFaint,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 9.sp,
                                            letterSpacing = 1.8.sp,
                                        )
                                        inner()
                                    },
                                )
                                Box(
                                    Modifier.fillMaxWidth().height(1.dp)
                                        .background(if (searchFocused) AppPalette.Accent else AppPalette.Border),
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    if (bookView) "Your library" else "Your space",
                                    Modifier.weight(1f),
                                    color = AppPalette.TextPrimary,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                    fontSize = 20.sp,
                                    lineHeight = 24.sp,
                                    letterSpacing = (-0.25).sp,
                                )
                                Text(
                                    "${notes.size} NOTES",
                                    color = AppPalette.TextFaint,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.5.sp,
                                )
                                TextButton(
                                    onClick = { bookView = !bookView },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        if (bookView) "NOTES" else "BOOK VIEW",
                                        color = AppPalette.Accent,
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                        fontSize = 9.sp,
                                        letterSpacing = 1.2.sp,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(AppPalette.BorderSoft))
                            if (bookView) {
                                BooksScreen(
                                    libraryDao, libraryItems, notes, filtered,
                                    onOpen = { draft.open(it) },
                                    onNew = { draft.open(null, it) },
                                    onMove = { moveError = ""; moveNote = it },
                                    onDelete = { deleteError = ""; deleteNote = it },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                    contentPadding = PaddingValues(bottom = 88.dp),
                                ) {
                                    items(filtered, key = { it.id }) { note ->
                                        NoteCard(
                                            note,
                                            onOpen = { draft.open(note) },
                                            onMove = { moveError = ""; moveNote = note },
                                            onDelete = { deleteError = ""; deleteNote = note },
                                        )
                                    }
                                    if (notes.isEmpty()) item {
                                        EmptyCard("Nothing filed yet.", "The first page is the hardest. Begin with a single line — the rest tends to follow.")
                                    } else if (filtered.isEmpty()) item {
                                        EmptyCard("No matching notes.", "Try another search.")
                                    }
                                }
                            }
                        }
                    }
                    "Calendar" -> CalendarScreen(db) { calendarEditing = it }
                    "Study" -> StudyScreen(db, online?.id, viewModel(key = "study-${online?.id ?: "offline"}"))
                    "Zenith" -> ZenithScreen(db.zenith(), scope)
                    "AI Chat" -> KelivoAiEntry(
                        online = online,
                        onOpen = { session -> context.startActivity(KelivoActivity.createIntent(context, session)) },
                    )
                    else -> if (online == null || sync == null || secretRestore == null) OfflineSettings() else OnlineSettings(online, sync, secretRestore, db, onExit)
                }
                }
            }
        }
        }
    }
    if (draft.visible) NoteEditor(draft, close = { if (!draft.saving) draft.visible = false }, save = { note ->
        if (!draft.saving) {
            draft.saving = true
            scope.launch {
                try {
                    db.withTransaction {
                        val original = draft.original
                        if (original != null && dao.get(original.id) != original) {
                            error("This note changed while you were editing. Copy your draft, cancel, and reopen the note before saving.")
                        }
                        if (original == null && note.libraryId != null) check(libraryDao.get(note.libraryId) != null) { "That section no longer exists. Copy your draft, cancel, and choose another section." }
                        dao.put(note)
                    }
                    draft.visible = false
                }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { draft.status = e.message ?: "Could not save this note. Please try again." }
                finally { draft.saving = false }
            }
        }
    })
    deleteNote?.let { note ->
        AlertDialog(onDismissRequest = { if (!deleting) deleteNote = null }, title = { Text("Delete note?") }, text = { Column { Text("Delete ${note.title.ifBlank { "Untitled" }}? This cannot be undone."); if (deleteError.isNotBlank()) Text(deleteError) } },
            confirmButton = { TextButton(enabled = !deleting, onClick = {
                deleting = true
                scope.launch {
                    try {
                        db.withTransaction {
                            check(dao.get(note.id) == note) { "This note changed. Cancel and review it before deleting." }
                            dao.delete(note.id)
                        }
                        deleteNote = null
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { deleteError = e.message ?: "Could not delete note." }
                    finally { deleting = false }
                }
            }) { Text(if (deleting) "Deleting…" else "Delete") } },
            dismissButton = { TextButton(enabled = !deleting, onClick = { deleteNote = null }) { Text("Cancel") } })
    }
    moveNote?.let { note ->
        MoveNoteDialog(note, libraryItems, moving, moveError, onDismiss = { if (!moving) moveNote = null }, onMove = { target ->
            moving = true; moveError = ""
            scope.launch {
                try {
                    db.withTransaction {
                        check(dao.get(note.id) == note) { "This note changed. Cancel and review it before moving." }
                        if (target != null) check(libraryDao.get(target) != null) { "That section no longer exists." }
                        dao.put(note.copy(libraryId = target, updated = System.currentTimeMillis()))
                    }
                    moveNote = null
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { moveError = e.message ?: "Could not move the note." }
                finally { moving = false }
            }
        })
    }
}

@Composable
private fun KelivoAiEntry(online: OnlineSession?, onOpen: (OnlineSession) -> Unit) {
    if (online == null) {
        EmptyCard(
            "Kelivo AI is online only",
            "Sign in to Notepad first. Kelivo will reuse your saved AI keys and account session.",
        )
        return
    }
    Column(
        Modifier.fillMaxSize().padding(top = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "YOUR INTEGRATED AI WORKSPACE",
            color = AppPalette.TextFaint,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 1.8.sp,
        )
        Text(
            "Kelivo",
            color = AppPalette.TextPrimary,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.5).sp,
        )
        Text(
            "Open the integrated Kelivo assistant. It shares your Notepad sign-in and saved AI provider keys.",
            color = AppPalette.TextMuted,
            fontSize = 14.sp,
            lineHeight = 22.sp,
        )
        Button(
            onClick = { onOpen(online) },
            colors = ButtonDefaults.buttonColors(
                containerColor = AppPalette.Accent,
                contentColor = AppPalette.OnAccent,
            ),
            shape = RoundedCornerShape(2.dp),
        ) {
            Text(
                "OPEN KELIVO AI",
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun EditorialAppHeader(
    tab: String,
    syncLabel: String?,
    exitLabel: String,
    onLock: () -> Unit,
    onExit: () -> Unit,
    onTabClick: (String) -> Unit,
) {
    val title = when (tab) {
        "Zenith", "Files", "Music", "Chat", "Calendar", "Study", "Settings" -> tab
        "PW" -> "Browser"
        "AI Chat" -> "AI Chat"
        else -> "Notepad"
    }
    Column(
        Modifier.fillMaxWidth()
            .background(AppPalette.Background)
            .padding(horizontal = 22.dp)
            .padding(top = if (tab == "AI Chat") 10.dp else 16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppBrandMark(diameter = 38.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    "THE NOTEBOOK · PRIVATE SPACE",
                    color = AppPalette.TextFaint,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = 1.9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    title,
                    color = AppPalette.TextPrimary,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    fontSize = 23.sp,
                    lineHeight = 27.sp,
                    letterSpacing = (-0.45).sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!syncLabel.isNullOrBlank()) Text(
                    syncLabel,
                    color = AppPalette.TextFaint,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 8.sp,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "LOCK",
                modifier = Modifier.clickable(onClick = onLock).padding(vertical = 6.dp),
                color = AppPalette.TextMuted,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.6.sp,
            )
            Text(
                exitLabel.uppercase(),
                modifier = Modifier.clickable(onClick = onExit).padding(vertical = 6.dp),
                color = AppPalette.TextMuted,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = 1.6.sp,
                maxLines = 1,
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            listOf("Notes", "Files", "Music", "Chat", "PW", "Calendar", "Study", "Zenith", "AI Chat", "Settings").forEach { name ->
                EditorialShellTab(name = name, selected = tab == name, onClick = { onTabClick(name) })
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(AppPalette.BorderSoft))
    }
}

@Composable
private fun EditorialShellTab(name: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick).padding(top = 12.dp, bottom = 0.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            name.uppercase(),
            color = if (selected) AppPalette.TextPrimary else AppPalette.TextFaint,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            fontSize = 9.5.sp,
            letterSpacing = 1.7.sp,
            maxLines = 1,
            softWrap = false,
        )
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .background(if (selected) AppPalette.Accent else Color.Transparent),
        )
    }
}

@Composable private fun EmptyCard(title: String, subtitle: String) { Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = AppPalette.Surface)) { Column(Modifier.fillMaxWidth().padding(24.dp)) { Text(title, fontWeight = FontWeight.SemiBold); Text(subtitle, color = muted) } } }

@Composable private fun NoteEditor(draft: NoteDraftViewModel, close: () -> Unit, save: (Note) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            draft.imageUri = uri.toString()
            try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            catch (_: Exception) { draft.status = "Image access may not persist; check the attachment after restarting." }
        }
    }
    var showInAppCamera by remember { mutableStateOf(false) }
    var cameraOutputFile by remember { mutableStateOf<File?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text(if (draft.original == null) "New note" else "Edit note") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(draft.title, { draft.title = it }, label = { Text("Title") }, singleLine = true, enabled = !draft.saving)
            OutlinedTextField(draft.body, { draft.body = it }, label = { Text("Write something…") }, minLines = 4, enabled = !draft.saving)
            OutlinedTextField(draft.tags, { draft.tags = it }, label = { Text("Tags · comma separated") }, singleLine = true, enabled = !draft.saving)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !draft.saving, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Default.Image, null); Text(" Add image") }
                OutlinedButton(enabled = !draft.saving, onClick = {
                    cameraOutputFile = File(context.filesDir, "note-${UUID.randomUUID()}.jpg")
                    showInAppCamera = true
                }) { Icon(Icons.Default.CameraAlt, null); Text(" Camera") }
                OutlinedButton(enabled = !draft.saving, onClick = {
                    val previousDrawing = draft.drawingData
                    val oldDrawing = previousDrawing?.takeUnless { it.startsWith("inklus://") }
                    try {
                        draft.drawingData = "inklus://${draft.noteId}"
                        context.startActivity(InklusDrawingActivity.createIntent(context, draft.noteId, oldDrawing))
                        draft.status = "Inklus editor opened. Drawing changes save automatically."
                    } catch (e: Exception) {
                        draft.drawingData = previousDrawing
                        draft.status = e.localizedMessage ?: "Could not start the Inklus drawing editor."
                    }
                }) { Icon(Icons.Default.Draw, null); Text(if (draft.drawingData?.startsWith("inklus://") == true) " Open drawing" else " Draw") }
                if (draft.imageUri != null) OutlinedButton(enabled = !draft.saving && !draft.reading, onClick = {
                    val uri = draft.imageUri
                    if (uri != null) {
                        draft.status = "Reading image…"
                        draft.reading = true
                        val generation = draft.generation
                        try {
                            val image = InputImage.fromFilePath(context, Uri.parse(uri))
                            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                            recognizer.process(image)
                                .addOnSuccessListener { result ->
                                    if (draft.visible && draft.generation == generation && draft.imageUri == uri) {
                                        if (result.text.isNotBlank()) draft.body = if (draft.body.isBlank()) result.text else "${draft.body}\n\n${result.text}"
                                        draft.status = if (result.text.isBlank()) "No text found" else "Text added to note"
                                    }
                                }
                                .addOnFailureListener { if (draft.visible && draft.generation == generation) draft.status = "Could not read text from this image" }
                                .addOnCompleteListener { recognizer.close(); if (draft.generation == generation) draft.reading = false }
                        } catch (_: Exception) { draft.reading = false; draft.status = "Could not open image" }
                    }
                }) { Icon(Icons.Default.DocumentScanner, null); Text(" OCR") }
            }
            if (draft.imageUri != null) {
                AsyncImage(model = Uri.parse(draft.imageUri), contentDescription = "Selected note image", modifier = Modifier.fillMaxWidth().height(120.dp))
                TextButton(enabled = !draft.saving, onClick = { draft.imageUri = null }) { Text("Remove image") }
            }
            if (draft.status.isNotBlank()) Text(draft.status, color = accent, style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(enabled = !draft.saving && !draft.reading, onClick = {
        save(Note(draft.noteId, draft.title, draft.body, draft.tags, imageUri = draft.imageUri, drawingData = draft.drawingData, libraryId = draft.libraryId))
    }) { Text(if (draft.saving) "Saving…" else "Save") } }, dismissButton = { TextButton(enabled = !draft.saving, onClick = close) { Text("Cancel") } })
    if (showInAppCamera) {
        val output = cameraOutputFile ?: File(context.filesDir, "note-${UUID.randomUUID()}.jpg").also { cameraOutputFile = it }
        InAppCameraDialog(
            mode = InAppCameraMode.PHOTO,
            outputFile = output,
            onPhotoCaptured = { file -> draft.imageUri = Uri.fromFile(file).toString(); draft.status = "Photo added to this note."; showInAppCamera = false; cameraOutputFile = null },
            onDismiss = { output.delete(); showInAppCamera = false; cameraOutputFile = null },
        )
    }
}

@Composable private fun CalendarScreen(db: NotesDb, onEditingChange: (Boolean) -> Unit) {
    val dao = db.calendar()
    var day by remember { mutableIntStateOf(0) }; var selected by remember { mutableIntStateOf(-1) }
    var text by remember { mutableStateOf("") }; var original by remember { mutableStateOf<String?>(null) }
    var editingDate by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }; var error by remember { mutableStateOf("") }
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) { while (isActive) { delay(60_000); today = LocalDate.now() } }
    val date = remember(day, today) { today.plusDays(day.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val entries by dao.observeDay(date).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val slots = entries.associate { it.hour to it.text }
    DisposableEffect(Unit) { onDispose { onEditingChange(false) } }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) { IconButton(onClick = { day-- }) { Icon(Icons.Default.ChevronLeft, "Previous day") }; Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(if (day == 0) "TODAY" else date, color = muted, style = MaterialTheme.typography.labelSmall); Text(LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE, MMM d")), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }; IconButton(onClick = { day++ }) { Icon(Icons.Default.ChevronRight, "Next day") } }
        Text("24-HOUR PLAN     ·     SAVED ON DEVICE", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 10.dp))
        LazyColumn { items((0..23).toList()) { h -> Row(Modifier.fillMaxWidth().clickable { selected = h; editingDate = date; original = slots[h]; text = slots[h] ?: ""; error = ""; onEditingChange(true) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("%02d:00".format(h), Modifier.width(62.dp), color = muted, style = MaterialTheme.typography.labelMedium); Surface(color = if (slots.containsKey(h)) AppPalette.AccentContainer else AppPalette.Surface, shape = RoundedCornerShape(13.dp), modifier = Modifier.weight(1f)) { Text(slots[h] ?: "Add an entry", Modifier.padding(13.dp), color = if (slots.containsKey(h)) ink else muted) } } } }
    }
    if (selected >= 0) AlertDialog(
        onDismissRequest = { if (!saving) { selected = -1; onEditingChange(false) } },
        title = { Text("$editingDate · ${"%02d".format(selected)}:00") },
        text = { Column { OutlinedTextField(text, { text = it }, enabled = !saving, label = { Text("Plan this hour") }); if (error.isNotBlank()) Text(error) } },
        confirmButton = { TextButton(enabled = !saving, onClick = {
            val hour = selected; val value = text; val selectedDate = editingDate; val expected = original
            saving = true
            scope.launch {
                try {
                    db.withTransaction {
                        val current = dao.get(selectedDate, hour)?.text
                        check(current == expected) { "This entry changed while editing. Copy your text, cancel and reopen before saving." }
                        if (value.isBlank()) dao.delete(selectedDate, hour) else dao.put(CalendarEntry(selectedDate, hour, value))
                    }
                    selected = -1; onEditingChange(false)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { error = e.message ?: "Could not save entry." }
                finally { saving = false }
            }
        }) { Text(if (saving) "Saving…" else "Save") } },
        dismissButton = { TextButton(enabled = !saving, onClick = { selected = -1; onEditingChange(false) }) { Text("Cancel") } },
    )
}

private fun managedStudyVideoFile(context: Context, uriText: String, accountId: String?): File? {
    return try {
        val uri = Uri.parse(uriText)
        if (uri.scheme != "content" || uri.authority != "${context.packageName}.fileprovider") return null
        val parts = uri.pathSegments
        val filesRoot = context.filesDir.canonicalFile
        val file = when {
            parts.size == 2 && parts[0] == "recordings" && parts[1].matches(Regex("study-[A-Za-z0-9._-]+\\.mp4")) ->
                File(filesRoot, "recordings/${parts[1]}")
            parts.size == 3 && parts[0] == "account-media" && accountId != null && parts[1] == accountId && parts[2].matches(Regex("[A-Za-z0-9._-]+")) ->
                File(filesRoot, "account-media/$accountId/${parts[2]}")
            else -> return null
        }.canonicalFile
        if (!file.path.startsWith(filesRoot.path + File.separator)) null else file
    } catch (_: Exception) { null }
}

private fun deleteManagedStudyVideo(context: Context, uriText: String, accountId: String?): Boolean? {
    val file = managedStudyVideoFile(context, uriText, accountId) ?: return null
    return !file.exists() || file.delete()
}

@Composable private fun StudyScreen(db: NotesDb, accountId: String?, study: StudyViewModel) {
    val context = LocalContext.current
    val dao = db.sessions()
    val sessions by dao.observe().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var title by study::title; var start by study::start; var breakUntil by study::breakUntil
    var recordedVideo by study::recordedVideo; var status by study::status
    var removeVideoSession by remember { mutableStateOf<StudySession?>(null) }
    var deleteSession by remember { mutableStateOf<StudySession?>(null) }
    var deletingSession by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }; var showBreak by remember { mutableStateOf(false) }
    var showStudyCamera by remember { mutableStateOf(false) }
    LaunchedEffect(start, breakUntil) { while (start != 0L) { tick = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val active = start != 0L
    val elapsed = if (active) (((tick - start) / 1000) - study.completedBreakSeconds - elapsedBreakSeconds(study.breakStartedAt, breakUntil, tick)).coerceAtLeast(0) else 0
    val onBreak = active && breakUntil > tick
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text("STUDY RECORDER", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text("Make focus time count.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Focus sessions and break history are saved on this device. During a session, you can optionally record a video clip and keep or remove it before saving.", color = muted)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Session title") }, singleLine = true, enabled = !active)
        Text("Video quality is selected automatically by CameraX based on the available hardware.", color = muted, style = MaterialTheme.typography.bodySmall)
        if (active) {
            Text(if (onBreak) "BREAK · ${((breakUntil - tick).coerceAtLeast(0) / 60000)} min left" else "FOCUS · ${elapsed / 60} min ${elapsed % 60} sec", color = accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showBreak = true }, enabled = !onBreak) { Icon(Icons.Default.Coffee, null); Text(" Break") }
                OutlinedButton(enabled = !study.saving, onClick = {
                    try {
                        val dir = File(context.filesDir, "recordings")
                        check(dir.isDirectory || dir.mkdirs()) { "Could not create private video storage." }
                        val file = File(dir, "study-${UUID.randomUUID()}.mp4")
                        study.pendingVideoPath = file.absolutePath
                        showStudyCamera = true
                    } catch (_: Exception) {
                        study.pendingVideoPath?.let { File(it).delete() }
                        study.pendingVideoPath = null; status = "Could not prepare private video storage for the in-app camera."
                    }
                }) { Icon(Icons.Default.Videocam, null); Text(" Video") }
                Button(enabled = !study.saving, onClick = {
                    val ended = System.currentTimeMillis()
                    val session = StudySession(title = title.ifBlank { "Study session" }, startedAt = start, endedAt = ended,
                        breakSeconds = study.completedBreakSeconds + elapsedBreakSeconds(study.breakStartedAt, breakUntil, ended), videoUri = recordedVideo)
                    study.saving = true
                    scope.launch {
                        try {
                            dao.put(session)
                            start = 0; breakUntil = 0; study.breakStartedAt = 0; study.completedBreakSeconds = 0
                            title = ""; recordedVideo = null; status = "Session saved."
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Could not save session. Please try again." }
                        finally { study.saving = false }
                    }
                }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Stop, null); Text(if (study.saving) " Saving…" else " End session") }
            }
            recordedVideo?.let { video ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Preview · video will be saved with this session.", Modifier.weight(1f), color = accent, style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !study.saving, onClick = {
                            deleteManagedStudyVideo(context, video, accountId)
                            recordedVideo = null
                            status = "Recorded video removed."
                        }) { Icon(Icons.Default.DeleteOutline, null); Text("Remove") }
                    }
                    AndroidView(
                        factory = { viewContext ->
                            VideoView(viewContext).apply {
                                setVideoURI(Uri.parse(video))
                                setMediaController(MediaController(viewContext))
                                setOnPreparedListener { player -> player.isLooping = true; start() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                        update = { },
                    )
                }
            }
        } else Button(onClick = { start = System.currentTimeMillis(); study.completedBreakSeconds = 0; study.breakStartedAt = 0; breakUntil = 0 }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.PlayArrow, null); Text(" Start study session") }
        if (status.isNotBlank()) Text(status, color = accent, style = MaterialTheme.typography.bodySmall)
        Text("SESSION HISTORY · ${sessions.size}", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        sessions.take(12).forEach { s ->
            Card(colors = CardDefaults.cardColors(containerColor = AppPalette.Surface), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(s.title, fontWeight = FontWeight.Bold)
                    Text("${((s.endedAt - s.startedAt).coerceAtLeast(0) / 60000)} min · ${java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(s.startedAt))} · ${s.breakSeconds / 60} min breaks", color = muted, style = MaterialTheme.typography.bodySmall)
                    if (s.videoUri != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { try { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(s.videoUri), "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) { status = "No video player available" } }) { Icon(Icons.Default.PlayArrow, null); Text("Play video") }
                        TextButton(onClick = { removeVideoSession = s }) { Icon(Icons.Default.DeleteOutline, null); Text("Delete video") }
                    }
                    TextButton(enabled = !deletingSession, onClick = { deleteSession = s }) {
                        Icon(Icons.Default.DeleteOutline, null); Text("Delete session")
                    }
                }
            }
        }
    }
    if (removeVideoSession != null) {
        val target = requireNotNull(removeVideoSession)
        AlertDialog(
            onDismissRequest = { removeVideoSession = null },
            title = { Text("Delete this study video?") },
            text = { Text("This removes the video from this study session and this phone. The session itself stays. Sync online mode to update other devices; the server may retain an unreferenced media copy.") },
            confirmButton = {
                TextButton(onClick = {
                    removeVideoSession = null
                    scope.launch {
                        try {
                            val current = dao.get(target.id)
                            check(current != null && current.videoUri == target.videoUri) { "Study session changed. Refresh and try again." }
                            val bindingKey = "study:${target.id}"
                            val binding = db.mediaBindings().get(bindingKey)
                            val bindings = db.mediaBindings().all()
                            val reused = dao.all().any { it.id != target.id && it.videoUri == target.videoUri } ||
                                bindings.any { it.key != bindingKey && (it.localUri == target.videoUri || (binding != null && it.mediaId == binding.mediaId)) }
                            db.withTransaction {
                                dao.put(current.copy(videoUri = null))
                                db.mediaBindings().delete(bindingKey)
                            }
                            val deleted = if (reused) true else deleteManagedStudyVideo(context, target.videoUri.orEmpty(), accountId)
                            status = when (deleted) {
                                false -> "Video link removed, but its local file could not be deleted."
                                null -> "Video link removed. The original external file was left untouched."
                                else -> "Video removed from this session. Sync online mode to update other devices."
                            }
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { status = "Could not remove this study video. Try again." }
                    }
                }) { Text("Delete video") }
            },
            dismissButton = { TextButton(onClick = { removeVideoSession = null }) { Text("Cancel") } },
        )
    }
    deleteSession?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!deletingSession) deleteSession = null },
            title = { Text("Delete this study session?") },
            text = { Text("Delete ‘${target.title}’ and its saved session data? An app-managed video on this phone will also be removed if no other session uses it. External files are left untouched. This cannot be undone; sync online mode to propagate the deletion. An uploaded server media copy may remain unreferenced.") },
            confirmButton = {
                TextButton(enabled = !deletingSession, onClick = {
                    if (deletingSession) return@TextButton
                    deletingSession = true
                    scope.launch {
                        try {
                            val current = dao.get(target.id)
                            check(current == target) { "Study session changed. Refresh and try again." }
                            val bindingKey = "study:${target.id}"
                            val binding = db.mediaBindings().get(bindingKey)
                            val bindings = db.mediaBindings().all()
                            val otherSessions = dao.all().filterNot { it.id == target.id }
                            val reused = !target.videoUri.isNullOrBlank() && (
                                otherSessions.any { it.videoUri == target.videoUri } ||
                                    bindings.any { it.key != bindingKey && (it.localUri == target.videoUri || (binding != null && it.mediaId == binding.mediaId)) }
                                )
                            db.withTransaction {
                                dao.delete(target.id)
                                db.mediaBindings().delete(bindingKey)
                            }
                            val deleted: Boolean? = when {
                                target.videoUri.isNullOrBlank() || reused -> true
                                else -> target.videoUri?.let { deleteManagedStudyVideo(context, it, accountId) }
                            }
                            status = when (deleted) {
                                false -> "Session deleted, but its local video file could not be removed."
                                null -> "Session deleted. Its external video file was left untouched."
                                else -> "Study session deleted. Sync online mode to propagate the deletion."
                            }
                            deleteSession = null
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { status = e.message ?: "Could not delete this study session. Try again." }
                        finally { deletingSession = false }
                    }
                }) { Text(if (deletingSession) "Deleting…" else "Delete session", color = AppPalette.Danger) }
            },
            dismissButton = { TextButton(enabled = !deletingSession, onClick = { deleteSession = null }) { Text("Cancel") } },
        )
    }
    if (showBreak) AlertDialog(onDismissRequest = { showBreak = false }, title = { Text("Take a break") }, text = { Column { Text("Choose a break duration.", color = muted); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(5, 10, 15, 30).forEach { mins -> TextButton(onClick = {
        val now = System.currentTimeMillis()
        study.completedBreakSeconds += elapsedBreakSeconds(study.breakStartedAt, breakUntil, now)
        study.breakStartedAt = now; breakUntil = now + mins * 60_000L; showBreak = false
    }) { Text("${mins}m") } } } } }, confirmButton = { TextButton(onClick = { showBreak = false }) { Text("Cancel") } })
    if (showStudyCamera) {
        val output = study.pendingVideoPath?.let(::File)
        if (output != null) InAppCameraDialog(
            mode = InAppCameraMode.VIDEO,
            outputFile = output,
            onVideoCaptured = { file ->
                if (file.isFile && file.length() > 0L) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    recordedVideo = uri.toString()
                    status = "Video captured. Preview it below before saving the session."
                } else status = "The camera did not produce a video file. Try recording again."
                study.pendingVideoPath = null; showStudyCamera = false
            },
            onDismiss = {
                output.delete()
                study.pendingVideoPath = null; showStudyCamera = false
                status = "Video recording cancelled."
            },
        )
    }
}

@Composable private fun NoteCard(note: Note, onOpen: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(25.dp),
        colors = CardDefaults.cardColors(containerColor = AppPalette.Surface.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, AppPalette.Border.copy(alpha = 0.8f)),
        modifier = Modifier.fillMaxWidth().animateContentSize(tween(240)).clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(start = 18.dp, top = 14.dp, end = 12.dp, bottom = 17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = AppPalette.AccentContainer.copy(alpha = 0.8f)) {
                    Text(if (!note.drawingData.isNullOrBlank()) "SKETCH + NOTE" else "NOTE", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onMove) { Icon(Icons.Default.Folder, "Move note", tint = muted) }
                IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, "Delete note", tint = muted) }
            }
            Text(note.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            if (!note.imageUri.isNullOrBlank()) AsyncImage(model = Uri.parse(note.imageUri), contentDescription = "Note attachment", modifier = Modifier.fillMaxWidth().height(150.dp))
            Text(note.body.ifBlank { "No content yet — tap to start writing." }, color = muted, maxLines = 3, style = MaterialTheme.typography.bodyMedium)
            if (note.tags.isNotBlank()) { Spacer(Modifier.height(12.dp)); Text(note.tags.split(",").joinToString("   ·   ") { "#${it.trim()}" }, color = accent, style = MaterialTheme.typography.labelMedium) }
            if (!note.drawingData.isNullOrBlank()) { Spacer(Modifier.height(8.dp)); Text("✎  Drawing saved", color = accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable private fun MoveNoteDialog(note: Note, library: List<LibraryItem>, busy: Boolean, status: String, onDismiss: () -> Unit, onMove: (String?) -> Unit) {
    val nodes = library.map { BookNode(it.id, it.name, it.type, it.parentId) }
    val sections = orderedBookSections(nodes)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Move ${note.title.ifBlank { "note" }}") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Choose where this note belongs. Your note is not copied or deleted.")
            TextButton(onClick = { onMove(null) }, enabled = !busy) { Text("Unfiled") }
            sections.forEach { section ->
                TextButton(onClick = { onMove(section.node.id) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(bookNodePath(section.node, nodes), modifier = Modifier.fillMaxWidth())
                }
            }
            if (sections.isEmpty()) Text("Create a book in Book view first.", color = muted)
            if (status.isNotBlank()) Text(status, color = accent)
        }
    }, confirmButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } })
}

@Composable private fun BooksScreen(
    dao: LibraryDao, libraryItems: List<LibraryItem>, allNotes: List<Note>, filtered: List<Note>,
    onOpen: (Note) -> Unit, onNew: (String?) -> Unit, onMove: (Note) -> Unit, onDelete: (Note) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var createType by remember { mutableStateOf<String?>(null) }
    var parent by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val nodes = libraryItems.map { BookNode(it.id, it.name, it.type, it.parentId) }
    val sections = orderedBookSections(nodes)
    val visibleIds = sections.map { it.node.id }.toSet()
    val bySection = filtered.filter { !noteIsUnfiled(it.libraryId, visibleIds) }.groupBy { it.libraryId }
    val unfiled = filtered.filter { noteIsUnfiled(it.libraryId, visibleIds) }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("BOOK VIEW", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold); Text("Notes by book", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = { status = ""; createType = "BOOK"; parent = null }) { Text("+ Book") }
        }
        Text("Create books, chapters and topics, then add or move your notes into them.", color = muted, style = MaterialTheme.typography.bodySmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (sections.isEmpty()) item { EmptyCard("No books yet", "Create a book or keep your notes unfiled.") }
            sections.forEach { section ->
                item(key = "section:${section.node.id}") {
                    Column(Modifier.fillMaxWidth().padding(start = (section.depth * 12).dp)) {
                        if (section.orphan) Text("Other section · parent unavailable", color = muted, style = MaterialTheme.typography.labelSmall)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            Text(section.node.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { onNew(section.node.id) }) { Text("+ Note") }
                            if (section.node.type == "BOOK" || section.node.type == "CHAPTER") TextButton(onClick = {
                                status = ""; parent = section.node.id
                                createType = if (section.node.type == "BOOK") "CHAPTER" else "SUBTOPIC"
                            }) { Text(if (section.node.type == "BOOK") "+ Chapter" else "+ Topic") }
                        }
                    }
                }
                bySection[section.node.id].orEmpty().forEach { note ->
                    item(key = "note:${note.id}") { NoteCard(note, onOpen = { onOpen(note) }, onMove = { onMove(note) }, onDelete = { onDelete(note) }) }
                }
            }
            if (unfiled.isNotEmpty()) {
                item { Text("UNFILED OR SECTION UNAVAILABLE", color = muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                unfiled.forEach { note -> item(key = "note:${note.id}") { NoteCard(note, onOpen = { onOpen(note) }, onMove = { onMove(note) }, onDelete = { onDelete(note) }) } }
            }
            if (allNotes.isNotEmpty() && filtered.isEmpty()) item { EmptyCard("No matching notes.", "Try another search.") }
        }
    }
    createType?.let { type ->
        LibraryItemDialog(type, saving, status, onDismiss = { if (!saving) createType = null }, onSave = { name ->
            val parentId = parent
            saving = true; status = ""
            scope.launch {
                try {
                    if (parentId != null) check(dao.get(parentId) != null) { "The parent section no longer exists." }
                    dao.put(LibraryItem(name = name, type = type, parentId = parentId))
                    createType = null
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { status = e.message ?: "Could not create section." }
                finally { saving = false }
            }
        })
    }
}

@Composable private fun LibraryItemDialog(type: String, busy: Boolean, status: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(type) { mutableStateOf("") }
    val label = when (type) { "BOOK" -> "Book"; "CHAPTER" -> "Chapter"; else -> "Topic" }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add $label") }, text = {
        Column { OutlinedTextField(name, { name = it }, label = { Text("$label name") }, singleLine = true, enabled = !busy); if (status.isNotBlank()) Text(status) }
    }, confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onSave(name.trim()) }, enabled = !busy && name.isNotBlank()) { Text(if (busy) "Saving…" else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } })
}
