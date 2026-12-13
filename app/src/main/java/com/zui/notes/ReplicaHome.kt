package com.zui.notes

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

private val FakeBlack = Color(0xFF0A0A0A)
private val FakeCard = Color(0xFF121212)
private val FakeText = Color(0xFFEBE6D5)
private val FakeMuted = Color(0xFF8A927F)
private val FakePaperDim = Color(0xFFC5C0A8)
private val FakeFaint = Color(0xFF5A6552)
private val FakeLine = Color(0xFF1C1C1C)
private val FakeFab = Color(0xFFC9A862)
private val FakeIcon = Color(0xFF5A6552)
private val FakeIconDim = Color(0xFF5A6552)

private val FakeScheme = darkColorScheme(
    primary = FakeFab,
    onPrimary = Color(0xFF0A0A0A),
    background = FakeBlack,
    onBackground = FakeText,
    surface = FakeCard,
    onSurface = FakeText,
    surfaceVariant = Color(0xFF222222),
    onSurfaceVariant = FakeMuted,
    outline = FakeLine,
)

private const val InitialJeeTitle = "JEE details"
private const val InitialJeeBody = """Complete JEE Main & Advanced Chapter List

1. PHYSICS

Mechanics

1. Units and Dimensions
2. Mathematical Tools
3. Vectors
4. Motion in a Straight Line
5. Motion in a Plane
6. Laws of Motion
7. Work, Energy and Power
8. Centre of Mass
9. Rotational Motion
10. Gravitation
11. Mechanical Properties of Solids
12. Mechanical Properties of Fluids
13. Thermal Properties of Matter

Heat and Thermodynamics

14. Thermodynamics
15. Kinetic Theory of Gases

Oscillations and Waves

16. Simple Harmonic Motion
17. Waves and Sound

Electricity and Magnetism

18. Electric Charges and Fields
19. Electrostatic Potential and Capacitance
20. Current Electricity
21. Moving Charges and Magnetism
22. Magnetism and Matter
23. Electromagnetic Induction
24. Alternating Current
25. Electromagnetic Waves

Optics

26. Ray Optics
27. Wave Optics

Modern Physics

28. Dual Nature of Matter and Radiation
29. Atoms
30. Nuclei
31. Semiconductor Electronics
32. Experimental Physics

2. CHEMISTRY

Physical Chemistry

1. Some Basic Concepts of Chemistry (Mole Concept)
2. Atomic Structure
3. Chemical Bonding and Molecular Structure
4. Chemical Thermodynamics
5. Solutions
6. Equilibrium
7. Redox Reactions
8. Electrochemistry
9. Chemical Kinetics
10. States of Matter (Additional Advanced preparation)

Inorganic Chemistry

11. Classification of Elements and Periodicity
12. p-Block Elements
13. d- and f-Block Elements
14. Coordination Compounds
15. Hydrogen (Additional Advanced preparation)
16. s-Block Elements (Additional Advanced preparation)
17. Metallurgy / Isolation of Metals (Additional Advanced preparation)

Organic Chemistry

18. Purification and Characterisation of Organic Compounds
19. General Organic Chemistry (GOC)
20. Isomerism
21. Hydrocarbons
22. Haloalkanes and Haloarenes
23. Alcohols, Phenols and Ethers
24. Aldehydes and Ketones
25. Carboxylic Acids
26. Amines
27. Biomolecules
28. Practical Organic Chemistry

3. MATHEMATICS

Algebra

1. Basic Mathematics
2. Sets
3. Relations and Functions
4. Trigonometric Functions
5. Inverse Trigonometric Functions
6. Quadratic Equations
7. Complex Numbers
8. Sequences and Series
9. Permutations and Combinations
10. Binomial Theorem
11. Matrices
12. Determinants
13. Probability
14. Statistics

Coordinate Geometry

15. Straight Lines
16. Circles
17. Parabola
18. Ellipse
19. Hyperbola

Calculus

20. Limits
21. Continuity
22. Differentiability
23. Differentiation
24. Applications of Derivatives
25. Indefinite Integration
26. Definite Integration
27. Area Under Curves
28. Differential Equations

Vectors and 3D Geometry

29. Vector Algebra
30. Three-Dimensional Geometry"""

private data class FakeStroke(val points: List<Offset>)
private data class FakeNoteSnapshot(
    val title: String,
    val body: String,
    val drawing: List<FakeStroke>,
)

private const val FakeNotePreferences = "replica_notepad_note"

private fun encodeFakeDrawing(strokes: List<FakeStroke>): String = JSONArray().apply {
    strokes.forEach { stroke ->
        put(JSONArray().apply {
            stroke.points.forEach { point ->
                put(JSONArray().put(point.x.toDouble()).put(point.y.toDouble()))
            }
        })
    }
}.toString()

private fun decodeFakeDrawing(raw: String?): List<FakeStroke> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val strokes = JSONArray(raw)
        buildList {
            for (i in 0 until strokes.length()) {
                val pointsJson = strokes.optJSONArray(i) ?: continue
                val points = buildList {
                    for (j in 0 until pointsJson.length()) {
                        val point = pointsJson.optJSONArray(j) ?: continue
                        if (point.length() >= 2) add(Offset(point.getDouble(0).toFloat(), point.getDouble(1).toFloat()))
                    }
                }
                if (points.isNotEmpty()) add(FakeStroke(points))
            }
        }
    } catch (_: Exception) {
        emptyList()
    }
}

/** Responsive dark mock based on the provided split-pane HTML, isolated from the real notes database. */
@Composable
internal fun ReplicaNotesHome(
    onBrandTap: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenBookView: () -> Unit,
    onOpenAiChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences(FakeNotePreferences, Context.MODE_PRIVATE) }
    var title by remember(preferences) { mutableStateOf(preferences.getString("title", InitialJeeTitle) ?: InitialJeeTitle) }
    var body by remember(preferences) { mutableStateOf(preferences.getString("body", InitialJeeBody) ?: InitialJeeBody) }
    var drawingStrokes by remember(preferences) { mutableStateOf(decodeFakeDrawing(preferences.getString("drawing", null))) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All notes") }
    var settingsOpen by remember { mutableStateOf(false) }
    var drawingEditorOpen by remember { mutableStateOf(false) }
    var editorExpanded by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    val undoStack = remember { mutableStateListOf<FakeNoteSnapshot>() }
    val redoStack = remember { mutableStateListOf<FakeNoteSnapshot>() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun snapshot(): FakeNoteSnapshot = FakeNoteSnapshot(title, body, drawingStrokes.toList())
    fun recordUndo() {
        undoStack += snapshot()
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }
    fun restore(snapshot: FakeNoteSnapshot) {
        title = snapshot.title
        body = snapshot.body
        drawingStrokes = snapshot.drawing
    }
    fun performUndo() {
        if (undoStack.isNotEmpty()) {
            redoStack += snapshot()
            restore(undoStack.removeAt(undoStack.lastIndex))
        }
    }
    fun performRedo() {
        if (redoStack.isNotEmpty()) {
            undoStack += snapshot()
            restore(redoStack.removeAt(redoStack.lastIndex))
        }
    }
    fun saveDemoNote() {
        val editor = preferences.edit()
            .putString("title", title)
            .putString("body", body)
            .putString("drawing", encodeFakeDrawing(drawingStrokes))
        editor.remove("imageUri")
        editor.apply()
        keyboard?.hide()
        Toast.makeText(context, "Note saved", Toast.LENGTH_SHORT).show()
    }

    val speechRecognizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val recognized = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (recognized.isNotBlank()) {
            recordUndo()
            body = if (body.isBlank()) recognized else "$body\n$recognized"
        }
    }
    fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to add text to this note")
        }
        try { speechRecognizer.launch(intent) }
        catch (_: Exception) { Toast.makeText(context, "Speech recognition is unavailable on this device.", Toast.LENGTH_LONG).show() }
    }
    fun startNewNote() {
        recordUndo()
        title = ""
        body = ""
        drawingStrokes = emptyList()
        searchQuery = ""
    }
    fun resetSampleNote() {
        recordUndo()
        title = InitialJeeTitle
        body = InitialJeeBody
        drawingStrokes = emptyList()
        preferences.edit().clear().apply()
    }
    val listTitle = title.trim().ifEmpty { "No title" }
    val listBody = body.trim()
    val searchMatches = searchQuery.isBlank() || "$listTitle $listBody".contains(searchQuery.trim(), ignoreCase = true)
    val categoryMatches = selectedCategory == "All notes" || title.contains("JEE", ignoreCase = true)

    BackHandler(enabled = editorExpanded || searchOpen || categoryMenuOpen || settingsOpen) {
        when {
            settingsOpen -> settingsOpen = false
            categoryMenuOpen -> categoryMenuOpen = false
            searchOpen -> { searchOpen = false; searchQuery = "" }
            else -> editorExpanded = false
        }
    }

    MaterialTheme(colorScheme = FakeScheme) {
        Surface(modifier.fillMaxSize(), color = FakeBlack) {
            BoxWithConstraints(Modifier.fillMaxSize().background(FakeBlack)) {
                val availableWidth = maxWidth
                val phoneSidebarHeight = maxHeight * 0.31f
                val wideLayout = availableWidth >= 720.dp
                if (wideLayout) {
                    Row(Modifier.fillMaxSize()) {
                        if (!editorExpanded) {
                            FakeNotesSidebar(
                                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.35f),
                                onOpenMusic = onOpenMusic,
                                onOpenBookView = onOpenBookView,
                                onOpenAiChat = onOpenAiChat,
                                title = listTitle,
                                body = listBody,
                                query = searchQuery,
                                searchOpen = searchOpen,
                                searchMatches = searchMatches && categoryMatches,
                                categoryMenuOpen = categoryMenuOpen,
                                onTitleTap = onBrandTap,
                                onToggleSearch = { searchOpen = !searchOpen; if (searchOpen) categoryMenuOpen = false else searchQuery = "" },
                                onQueryChange = { searchQuery = it },
                                onToggleCategories = { categoryMenuOpen = !categoryMenuOpen },
                                onSelectCategory = { selectedCategory = it; categoryMenuOpen = false },
                                onSettings = { settingsOpen = true },
                                onOpenNote = { searchOpen = false; editorExpanded = true },
                                onNewNote = ::startNewNote,
                            )
                            Box(Modifier.fillMaxHeight().width(1.dp).background(FakeLine))
                        }
                        FakeNoteEditor(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            title = title,
                            body = body,
                            drawingStrokes = drawingStrokes,
                            titleFocused = titleFocused,
                            bodyFocused = bodyFocused,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            expanded = editorExpanded,
                            onTitleChange = { value -> recordUndo(); title = value },
                            onBodyChange = { value -> recordUndo(); body = value },
                            onTitleFocus = { titleFocused = it },
                            onBodyFocus = { bodyFocused = it },
                            onExpand = { editorExpanded = !editorExpanded },
                            onUndo = ::performUndo,
                            onRedo = ::performRedo,
                            onAddChecklist = { recordUndo(); body += if (body.isBlank()) "☐ " else "\n☐ " },
                            onVoice = ::startVoiceInput,
                            onDraw = { drawingEditorOpen = true },
                            onFinish = ::saveDemoNote,
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        if (!editorExpanded) {
                            FakeNotesSidebar(
                                modifier = Modifier.fillMaxWidth().height(phoneSidebarHeight),
                                onOpenMusic = onOpenMusic,
                                onOpenBookView = onOpenBookView,
                                onOpenAiChat = onOpenAiChat,
                                title = listTitle,
                                body = listBody,
                                query = searchQuery,
                                searchOpen = searchOpen,
                                searchMatches = searchMatches && categoryMatches,
                                categoryMenuOpen = categoryMenuOpen,
                                onTitleTap = onBrandTap,
                                onToggleSearch = { searchOpen = !searchOpen; if (searchOpen) categoryMenuOpen = false else searchQuery = "" },
                                onQueryChange = { searchQuery = it },
                                onToggleCategories = { categoryMenuOpen = !categoryMenuOpen },
                                onSelectCategory = { selectedCategory = it; categoryMenuOpen = false },
                                onSettings = { settingsOpen = true },
                                onOpenNote = { searchOpen = false; editorExpanded = true },
                                onNewNote = ::startNewNote,
                            )
                            Box(Modifier.fillMaxWidth().height(1.dp).background(FakeLine))
                        }
                        FakeNoteEditor(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            title = title,
                            body = body,
                            drawingStrokes = drawingStrokes,
                            titleFocused = titleFocused,
                            bodyFocused = bodyFocused,
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty(),
                            expanded = editorExpanded,
                            onTitleChange = { value -> recordUndo(); title = value },
                            onBodyChange = { value -> recordUndo(); body = value },
                            onTitleFocus = { titleFocused = it },
                            onBodyFocus = { bodyFocused = it },
                            onExpand = { editorExpanded = !editorExpanded },
                            onUndo = ::performUndo,
                            onRedo = ::performRedo,
                            onAddChecklist = { recordUndo(); body += if (body.isBlank()) "☐ " else "\n☐ " },
                            onVoice = ::startVoiceInput,
                            onDraw = { drawingEditorOpen = true },
                            onFinish = ::saveDemoNote,
                        )
                    }
                }

                if (drawingEditorOpen) {
                    FakeDrawingDialog(
                        initialStrokes = drawingStrokes,
                        onDismiss = { drawingEditorOpen = false },
                        onSave = { strokes -> recordUndo(); drawingStrokes = strokes; drawingEditorOpen = false },
                    )
                }

                if (settingsOpen) {
                    AlertDialog(
                        onDismissRequest = { settingsOpen = false },
                        containerColor = FakeCard,
                        titleContentColor = FakeText,
                        textContentColor = FakeMuted,
                        title = {
                            Text(
                                "Notepad settings",
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = (-0.25).sp,
                            )
                        },
                        text = {
                            Text(
                                "DARK THEME · LOCAL DEMO NOTE",
                                color = FakeFaint,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 9.sp,
                                letterSpacing = 1.6.sp,
                            )
                        },
                        dismissButton = {
                            TextButton(onClick = { resetSampleNote(); settingsOpen = false }) { EditorialActionLabel("RESET JEE NOTE", FakeFab) }
                        },
                        confirmButton = { TextButton(onClick = { settingsOpen = false }) { EditorialActionLabel("DONE", FakeFab) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun FakeNotesSidebar(
    modifier: Modifier,
    onOpenMusic: () -> Unit,
    onOpenBookView: () -> Unit,
    onOpenAiChat: () -> Unit,
    title: String,
    body: String,
    query: String,
    searchOpen: Boolean,
    searchMatches: Boolean,
    categoryMenuOpen: Boolean,
    onTitleTap: () -> Unit,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleCategories: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onSettings: () -> Unit,
    onOpenNote: () -> Unit,
    onNewNote: () -> Unit,
) {
    Box(modifier.background(FakeBlack)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(68.dp).padding(start = 22.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f).clickable(onClick = onTitleTap),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        "VOLUME I · OFFLINE",
                        color = FakeFaint,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        letterSpacing = 1.9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "Notepad",
                        color = FakeText,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        fontSize = 22.sp,
                        lineHeight = 25.sp,
                        letterSpacing = (-0.4).sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleSearch, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Search, contentDescription = "Search", tint = FakeFaint, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onOpenMusic, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.MusicNote, contentDescription = "Music", tint = FakeFaint, modifier = Modifier.size(18.dp))
                    }
                    Box {
                        IconButton(onClick = onToggleCategories, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Apps, contentDescription = "Categories", tint = FakeFaint, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = onToggleCategories) {
                            listOf("JEE", "Book view", "AI Chat").forEach { category ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            category.uppercase(),
                                            color = FakeMuted,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                            fontSize = 9.sp,
                                            letterSpacing = 1.6.sp,
                                        )
                                    },
                                    onClick = {
                                        when (category) {
                                            "Book view" -> onOpenBookView()
                                            "AI Chat" -> onOpenAiChat()
                                            else -> onSelectCategory(category)
                                        }
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = onSettings, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = FakeFaint, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (searchOpen) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 10.dp)) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = FakeText,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontSize = 14.sp,
                        ),
                        cursorBrush = SolidColor(FakeFab),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        decorationBox = { inner ->
                            if (query.isBlank()) Text(
                                "SEARCH THE NOTEBOOK",
                                color = FakeFaint,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 9.sp,
                                letterSpacing = 1.8.sp,
                            )
                            inner()
                        },
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(FakeLine))
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(1.dp).background(FakeLine))
            }
            if (searchMatches) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                    Column(
                        Modifier.fillMaxWidth().clickable(onClick = onOpenNote).padding(vertical = 15.dp),
                    ) {
                        Text(
                            "TODAY · 10:52",
                            color = FakeFaint,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontSize = 9.sp,
                            letterSpacing = 1.8.sp,
                        )
                        Text(
                            title,
                            color = FakeText,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                            fontSize = 19.sp,
                            lineHeight = 23.sp,
                            letterSpacing = (-0.25).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 7.dp),
                        )
                        Text(
                            body.lineSequence().firstOrNull().orEmpty(),
                            color = FakeMuted,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(FakeLine))
                }
            }
            Spacer(Modifier.weight(1f))
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomStart)
                .padding(start = 22.dp, bottom = 16.dp)
                .height(44.dp)
                .clickable(onClick = onNewNote),
            shape = RoundedCornerShape(2.dp),
            color = FakeFab,
            contentColor = FakeBlack,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = FakeBlack, modifier = Modifier.size(13.dp))
                Text(
                    "NEW NOTE",
                    color = FakeBlack,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                )
            }
        }
    }
}

@Composable
private fun FakeNoteEditor(
    modifier: Modifier,
    title: String,
    body: String,
    drawingStrokes: List<FakeStroke>,
    titleFocused: Boolean,
    bodyFocused: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    expanded: Boolean,
    onTitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onTitleFocus: (Boolean) -> Unit,
    onBodyFocus: (Boolean) -> Unit,
    onExpand: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddChecklist: () -> Unit,
    onVoice: () -> Unit,
    onDraw: () -> Unit,
    onFinish: () -> Unit,
) {
    Column(modifier.background(FakeBlack)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            IconButton(onClick = onExpand, modifier = Modifier.size(40.dp)) {
                Icon(
                    if (expanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                    contentDescription = if (expanded) "Return to notes list" else "Expand editor",
                    tint = FakeFaint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Undo, contentDescription = "Undo", tint = if (canUndo) FakePaperDim else FakeFaint, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Redo, contentDescription = "Redo", tint = if (canRedo) FakePaperDim else FakeFaint, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onAddChecklist, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.CheckBox, contentDescription = "Insert checklist item", tint = FakeFaint, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onVoice, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Dictate text", tint = FakeFaint, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDraw, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Brush, contentDescription = "Draw", tint = FakeFaint, modifier = Modifier.size(18.dp))
                }
            }
            TextButton(onClick = onFinish, modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    "FINISH",
                    color = FakeFab,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.6.sp,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(FakeLine))
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp).padding(top = 22.dp)) {
            BasicTextField(
                value = title,
                onValueChange = onTitleChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                textStyle = TextStyle(
                    color = FakeText,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 40.sp,
                    letterSpacing = (-0.65).sp,
                ),
                cursorBrush = SolidColor(FakeFab),
                modifier = Modifier.fillMaxWidth().height(40.dp).onFocusChanged { onTitleFocus(it.isFocused) },
                decorationBox = { inner ->
                    if (title.isEmpty()) Text(
                        "Untitled",
                        color = FakeFaint,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 40.sp,
                        letterSpacing = (-0.65).sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    )
                    inner()
                },
            )
            if (drawingStrokes.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                FakeDrawingPreview(drawingStrokes, Modifier.fillMaxWidth().height(96.dp))
                Spacer(Modifier.height(18.dp))
            } else {
                Spacer(Modifier.height(18.dp))
            }
            BasicTextField(
                value = body,
                onValueChange = onBodyChange,
                textStyle = TextStyle(
                    color = if (bodyFocused) FakeText else FakePaperDim,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                    fontSize = 15.sp,
                    lineHeight = 26.sp,
                ),
                cursorBrush = SolidColor(FakeFab),
                modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { onBodyFocus(it.isFocused) },
                decorationBox = { inner ->
                    if (body.isEmpty()) Text(
                        "Begin writing…",
                        color = FakeFaint,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                        fontSize = 15.sp,
                        lineHeight = 26.sp,
                    )
                    inner()
                },
            )
        }
    }
}

@Composable
private fun FakeDrawingPreview(strokes: List<FakeStroke>, modifier: Modifier = Modifier) {
    Canvas(
        modifier.clip(RoundedCornerShape(2.dp)).background(Color(0xFF0E0E0E))
            .border(1.dp, FakeLine, RoundedCornerShape(2.dp)),
    ) {
        val strokeWidth = 2.dp.toPx()
        strokes.forEach { stroke ->
            val points = stroke.points.map { Offset(it.x * size.width, it.y * size.height) }
            if (points.size == 1) drawCircle(FakeText, 3.dp.toPx(), points.first())
            else points.zipWithNext().forEach { (start, end) ->
                drawLine(FakeText, start, end, strokeWidth = strokeWidth, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun EditorialActionLabel(text: String, color: Color = FakeMuted) {
    Text(
        text,
        color = color,
        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.5.sp,
    )
}

@Composable
private fun FakeDrawingDialog(
    initialStrokes: List<FakeStroke>,
    onDismiss: () -> Unit,
    onSave: (List<FakeStroke>) -> Unit,
) {
    var strokes by remember { mutableStateOf(initialStrokes) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().heightIn(min = 330.dp, max = 560.dp),
            shape = RoundedCornerShape(2.dp),
            color = FakeCard,
            border = androidx.compose.foundation.BorderStroke(1.dp, FakeLine),
        ) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Drawing",
                        modifier = Modifier.weight(1f),
                        color = FakeText,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                        fontSize = 21.sp,
                        letterSpacing = (-0.25).sp,
                    )
                    TextButton(onClick = { if (strokes.isNotEmpty()) strokes = strokes.dropLast(1) }) { EditorialActionLabel("UNDO") }
                    TextButton(onClick = { strokes = emptyList() }) { EditorialActionLabel("CLEAR") }
                }
                Canvas(
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF0B0B0B))
                        .border(1.dp, FakeLine, RoundedCornerShape(2.dp))
                        .pointerInput(Unit) {
                            fun normalized(point: Offset) = Offset(
                                if (size.width == 0) 0f else (point.x / size.width).coerceIn(0f, 1f),
                                if (size.height == 0) 0f else (point.y / size.height).coerceIn(0f, 1f),
                            )
                            detectDragGestures(
                                onDragStart = { point -> strokes = strokes + FakeStroke(listOf(normalized(point))) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val previous = strokes.lastOrNull() ?: return@detectDragGestures
                                    strokes = strokes.dropLast(1) + previous.copy(points = previous.points + normalized(change.position))
                                },
                            )
                        },
                ) {
                    val strokeWidth = 3.dp.toPx()
                    strokes.forEach { stroke ->
                        val points = stroke.points.map { Offset(it.x * size.width, it.y * size.height) }
                        if (points.size == 1) drawCircle(FakeText, 4.dp.toPx(), points.first())
                        else points.zipWithNext().forEach { (start, end) ->
                            drawLine(FakeText, start, end, strokeWidth = strokeWidth, cap = StrokeCap.Round)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.End)) {
                    TextButton(onClick = onDismiss) { EditorialActionLabel("CANCEL", FakeFab) }
                    TextButton(onClick = { onSave(strokes) }) { EditorialActionLabel("SAVE DRAWING", FakeFab) }
                }
            }
        }
    }
}
