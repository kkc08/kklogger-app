package com.zui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

private val FakeBlack = Color(0xFF000000)
private val FakeCard = Color(0xFF363636)
private val FakeText = Color(0xFFF2F2F2)
private val FakeMuted = Color(0xFF8A8A8A)
private val FakeLine = Color(0xFF1F1F1F)
private val FakeFab = Color(0xFFB9CCFF)
private val FakeIcon = Color(0xFFD9D9D9)
private val FakeIconDim = Color(0xFF6F6F6F)

private val FakeScheme = darkColorScheme(
    primary = FakeFab,
    onPrimary = Color(0xFF15213A),
    background = FakeBlack,
    onBackground = FakeText,
    surface = FakeCard,
    onSurface = FakeText,
    surfaceVariant = Color(0xFF292929),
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

private data class FakeNoteSnapshot(val title: String, val body: String)

/** Responsive dark mock based on the provided split-pane HTML, isolated from the real notes database. */
@Composable
internal fun ReplicaNotesHome(
    onBrandTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by remember { mutableStateOf(InitialJeeTitle) }
    var body by remember { mutableStateOf(InitialJeeBody) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All notes") }
    var settingsOpen by remember { mutableStateOf(false) }
    var editorExpanded by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var bodyFocused by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<FakeNoteSnapshot?>(null) }
    var redo by remember { mutableStateOf<FakeNoteSnapshot?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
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
                                onNewNote = { undo = FakeNoteSnapshot(title, body); redo = null; title = ""; body = ""; searchQuery = "" },
                            )
                            Box(Modifier.fillMaxHeight().width(1.dp).background(FakeLine))
                        }
                        FakeNoteEditor(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            title = title,
                            body = body,
                            titleFocused = titleFocused,
                            bodyFocused = bodyFocused,
                            canUndo = undo != null,
                            canRedo = redo != null,
                            expanded = editorExpanded,
                            onTitleChange = { value -> undo = FakeNoteSnapshot(title, body); redo = null; title = value },
                            onBodyChange = { value -> undo = FakeNoteSnapshot(title, body); redo = null; body = value },
                            onTitleFocus = { titleFocused = it },
                            onBodyFocus = { bodyFocused = it },
                            onExpand = { editorExpanded = !editorExpanded },
                            onUndo = { undo?.let { previous -> redo = FakeNoteSnapshot(title, body); title = previous.title; body = previous.body; undo = null } },
                            onRedo = { redo?.let { next -> undo = FakeNoteSnapshot(title, body); title = next.title; body = next.body; redo = null } },
                            onAddChecklist = { body += if (body.isBlank()) "☐ " else "\n☐ " },
                            onFinish = { keyboard?.hide() },
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        if (!editorExpanded) {
                            FakeNotesSidebar(
                                modifier = Modifier.fillMaxWidth().height(phoneSidebarHeight),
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
                                onNewNote = { undo = FakeNoteSnapshot(title, body); redo = null; title = ""; body = ""; searchQuery = "" },
                            )
                            Box(Modifier.fillMaxWidth().height(1.dp).background(FakeLine))
                        }
                        FakeNoteEditor(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            title = title,
                            body = body,
                            titleFocused = titleFocused,
                            bodyFocused = bodyFocused,
                            canUndo = undo != null,
                            canRedo = redo != null,
                            expanded = editorExpanded,
                            onTitleChange = { value -> undo = FakeNoteSnapshot(title, body); redo = null; title = value },
                            onBodyChange = { value -> undo = FakeNoteSnapshot(title, body); redo = null; body = value },
                            onTitleFocus = { titleFocused = it },
                            onBodyFocus = { bodyFocused = it },
                            onExpand = { editorExpanded = !editorExpanded },
                            onUndo = { undo?.let { previous -> redo = FakeNoteSnapshot(title, body); title = previous.title; body = previous.body; undo = null } },
                            onRedo = { redo?.let { next -> undo = FakeNoteSnapshot(title, body); title = next.title; body = next.body; redo = null } },
                            onAddChecklist = { body += if (body.isBlank()) "☐ " else "\n☐ " },
                            onFinish = { keyboard?.hide() },
                        )
                    }
                }

                if (settingsOpen) {
                    AlertDialog(
                        onDismissRequest = { settingsOpen = false },
                        containerColor = FakeCard,
                        titleContentColor = FakeText,
                        textContentColor = FakeMuted,
                        title = { Text("Notepad settings") },
                        text = { Text("Dark theme · Local demo note") },
                        confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } },
                    )
                }
            }
        }
    }
}

@Composable
private fun FakeNotesSidebar(
    modifier: Modifier,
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
    onNewNote: () -> Unit,
) {
    Box(modifier.background(FakeBlack)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(68.dp).padding(start = 14.dp, end = 7.dp, top = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    "Notepad",
                    modifier = Modifier.weight(1f).clickable(onClick = onTitleTap),
                    color = Color(0xFFE8E8E8),
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = onToggleSearch, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = FakeIcon, modifier = Modifier.size(26.dp))
                }
                Box {
                    IconButton(onClick = onToggleCategories, modifier = Modifier.size(42.dp)) {
                        Icon(Icons.Default.Apps, contentDescription = "Categories", tint = FakeIcon, modifier = Modifier.size(26.dp))
                    }
                    DropdownMenu(expanded = categoryMenuOpen, onDismissRequest = onToggleCategories) {
                        listOf("All notes", "JEE").forEach { category ->
                            DropdownMenuItem(text = { Text(category) }, onClick = { onSelectCategory(category) })
                        }
                    }
                }
                IconButton(onClick = onSettings, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = FakeIcon, modifier = Modifier.size(25.dp))
                }
            }
            if (searchOpen) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = FakeText, fontSize = 15.sp),
                    cursorBrush = SolidColor(FakeFab),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    decorationBox = { inner ->
                        if (query.isBlank()) Text("Search", color = FakeMuted, fontSize = 15.sp)
                        inner()
                    },
                )
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(FakeLine))
            }
            if (searchMatches) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp).padding(top = 8.dp)) {
                    Column(
                        Modifier.fillMaxWidth().clickable { }.background(FakeCard, RoundedCornerShape(19.dp)).padding(horizontal = 18.dp, vertical = 15.dp),
                    ) {
                        Text("10:52 AM", color = Color(0xFFA8A8A8), fontSize = 13.sp)
                        Text(title, color = FakeText, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                        Text(body.lineSequence().firstOrNull().orEmpty(), color = Color(0xFF9A9A9A), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
        }
        Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 13.dp, bottom = 14.dp).size(62.dp).clickable(onClick = onNewNote),
            shape = CircleShape,
            color = FakeFab,
            contentColor = Color.White,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, contentDescription = "New note", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun FakeNoteEditor(
    modifier: Modifier,
    title: String,
    body: String,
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
    onFinish: () -> Unit,
) {
    Column(modifier.background(FakeBlack)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(68.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExpand, modifier = Modifier.size(42.dp)) {
                Icon(if (expanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull, contentDescription = if (expanded) "Return to notes list" else "Expand editor", tint = FakeIcon, modifier = Modifier.size(27.dp))
            }
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Undo, contentDescription = "Undo", tint = if (canUndo) FakeIcon else FakeIconDim, modifier = Modifier.size(27.dp))
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Redo, contentDescription = "Redo", tint = if (canRedo) FakeIcon else FakeIconDim, modifier = Modifier.size(27.dp))
            }
            IconButton(onClick = {}, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Image, contentDescription = "Insert image", tint = FakeIcon, modifier = Modifier.size(27.dp))
            }
            IconButton(onClick = onAddChecklist, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.CheckBox, contentDescription = "Checklist", tint = FakeIconDim, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = {}, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.GraphicEq, contentDescription = "Voice", tint = FakeIcon, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = {}, modifier = Modifier.size(42.dp)) {
                Icon(Icons.Default.Brush, contentDescription = "Draw", tint = FakeIcon, modifier = Modifier.size(25.dp))
            }
            TextButton(onClick = onFinish, modifier = Modifier.padding(start = 2.dp)) {
                Icon(Icons.Default.Done, contentDescription = null, tint = FakeText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(3.dp))
                Text("Finish", color = FakeText, fontSize = 16.sp)
            }
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp).padding(top = 12.dp)) {
            BasicTextField(
                value = title,
                onValueChange = onTitleChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                textStyle = TextStyle(color = if (titleFocused) FakeText else Color(0xFFF0F0F0), fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 33.sp),
                cursorBrush = SolidColor(FakeFab),
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTitleFocus(it.isFocused) },
                decorationBox = { inner ->
                    if (title.isEmpty()) Text("Title", color = FakeMuted, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    inner()
                },
            )
            Spacer(Modifier.height(14.dp))
            BasicTextField(
                value = body,
                onValueChange = onBodyChange,
                textStyle = TextStyle(color = if (bodyFocused) Color(0xFFCFCFCF) else FakeMuted, fontSize = 22.sp, lineHeight = 30.sp),
                cursorBrush = SolidColor(FakeFab),
                modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { onBodyFocus(it.isFocused) },
                decorationBox = { inner ->
                    if (body.isEmpty()) Text("Start writing…", color = FakeMuted, fontSize = 22.sp)
                    inner()
                },
            )
        }
    }
}
