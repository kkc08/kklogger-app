package com.zui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val ReplicaBackground = Color(0xFF101112)
private val ReplicaSurface = Color(0xFF1A1C1E)
private val ReplicaSurfaceRaised = Color(0xFF222528)
private val ReplicaInk = Color(0xFFF1F2F3)
private val ReplicaMuted = Color(0xFFA1A7AC)
private val ReplicaAccent = Color(0xFFB4D7C2)
private val ReplicaOutline = Color(0xFF34383B)

private val ReplicaScheme = darkColorScheme(
    primary = ReplicaAccent,
    onPrimary = Color(0xFF102219),
    primaryContainer = Color(0xFF273A30),
    onPrimaryContainer = ReplicaInk,
    secondary = Color(0xFFC0CCD0),
    onSecondary = Color(0xFF1A2022),
    background = ReplicaBackground,
    onBackground = ReplicaInk,
    surface = ReplicaSurface,
    onSurface = ReplicaInk,
    surfaceVariant = ReplicaSurfaceRaised,
    onSurfaceVariant = ReplicaMuted,
    outline = ReplicaOutline,
)

private const val JeeDetails = """Complete JEE Main & Advanced Chapter List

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

/** Dark recreation populated only with the requested demonstration note, never notes from this app's database. */
@Composable
internal fun ReplicaNotesHome(
    onBrandTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var pinned by remember { mutableStateOf(false) }
    var pinnedOnly by remember { mutableStateOf(false) }
    var newestFirst by remember { mutableStateOf(true) }
    var showingDetails by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    BackHandler(enabled = showingDetails) { showingDetails = false }

    MaterialTheme(colorScheme = ReplicaScheme) {
        Surface(modifier.fillMaxSize(), color = ReplicaBackground) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Notepad",
                            modifier = Modifier.clickable(onClick = onBrandTap),
                            color = ReplicaInk,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Your notes", color = ReplicaMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                    Surface(shape = CircleShape, color = ReplicaSurfaceRaised, border = BorderStroke(1.dp, ReplicaOutline)) {
                        Icon(Icons.Default.EditNote, contentDescription = "Notepad", tint = ReplicaAccent, modifier = Modifier.padding(10.dp).size(25.dp))
                    }
                }

                Spacer(Modifier.height(20.dp))
                if (!showingDetails) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search notes", color = ReplicaMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = ReplicaMuted) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ReplicaInk,
                            unfocusedTextColor = ReplicaInk,
                            focusedContainerColor = ReplicaSurface,
                            unfocusedContainerColor = ReplicaSurface,
                            focusedBorderColor = ReplicaAccent,
                            unfocusedBorderColor = ReplicaOutline,
                            cursorColor = ReplicaAccent,
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !pinnedOnly,
                            onClick = { pinnedOnly = false },
                            label = { Text("All notes") },
                        )
                        FilterChip(
                            selected = pinnedOnly,
                            onClick = { pinnedOnly = true },
                            label = { Text("Pinned") },
                            leadingIcon = { Icon(Icons.Default.PushPin, null, Modifier.size(16.dp)) },
                        )
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { newestFirst = !newestFirst }) {
                            Icon(Icons.Default.Sort, contentDescription = if (newestFirst) "Sort oldest first" else "Sort newest first", tint = ReplicaMuted)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { showingDetails = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back to notes", tint = ReplicaInk)
                        }
                        Text("JEE details", color = ReplicaInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { clipboard.setText(AnnotatedString(JeeDetails)) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy note", tint = ReplicaMuted)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (showingDetails) {
                    Card(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = ReplicaSurface),
                        border = BorderStroke(1.dp, ReplicaOutline),
                    ) {
                        SelectionContainer {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                item {
                                    Text("JEE details", color = ReplicaInk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Complete Main & Advanced syllabus checklist", color = ReplicaMuted, style = MaterialTheme.typography.bodySmall)
                                }
                                item {
                                    Text(JeeDetails, color = ReplicaInk, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                } else {
                    val matches = (!pinnedOnly || pinned) &&
                        ("JEE details $JeeDetails".contains(query.trim(), ignoreCase = true))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(if (query.isBlank()) "MY NOTES" else "SEARCH RESULTS", color = ReplicaMuted, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(if (matches) "1" else "0", color = ReplicaMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (matches) {
                        val ordered = if (newestFirst) listOf("JEE details") else listOf("JEE details").reversed()
                        // One fixed demo note is intentionally the only item in this recreated home.
                        ordered.forEach {
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { showingDetails = true },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = ReplicaSurface),
                                border = BorderStroke(1.dp, ReplicaOutline),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("JEE details", modifier = Modifier.weight(1f), color = ReplicaInk, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        IconButton(onClick = { pinned = !pinned }) {
                                            Icon(Icons.Default.PushPin, contentDescription = if (pinned) "Unpin note" else "Pin note", tint = if (pinned) ReplicaAccent else ReplicaMuted)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Complete JEE Main & Advanced Chapter List\n\n1. PHYSICS\n\nMechanics\n\n1. Units and Dimensions\n2. Mathematical Tools\n3. Vectors\n…",
                                        color = ReplicaMuted,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 7,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Text("STUDY  ·  JEE", color = ReplicaAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(shape = CircleShape, color = ReplicaSurfaceRaised) {
                                    Icon(Icons.Default.Search, null, Modifier.padding(18.dp).size(30.dp), tint = ReplicaAccent)
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(if (pinnedOnly && !pinned) "No pinned notes" else "No matching notes", color = ReplicaInk, fontWeight = FontWeight.SemiBold)
                                Text("Try another search.", color = ReplicaMuted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
