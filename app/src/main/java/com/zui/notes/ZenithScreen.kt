package com.zui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

private val zenithPages = listOf("Dashboard", "All Topics", "Emergency", "Revision", "Settings")
private val zenithSubjects = listOf("Physics", "Chemistry", "Maths", "Other")

@Composable
internal fun ZenithScreen(dao: ZenithStateDao, ownerScope: CoroutineScope) {
    val scope = ownerScope
    val writeMutex = remember(dao) { Mutex() }
    var data by remember(dao) { mutableStateOf<ZenithData?>(null) }
    var page by remember(dao) { mutableStateOf("Dashboard") }
    var query by remember(dao) { mutableStateOf("") }
    var selectedSubject by remember(dao) { mutableStateOf("All") }
    var topicDialog by remember { mutableStateOf<ZenithTopic?>(null) }
    var addTopic by remember { mutableStateOf(false) }
    var deleteTopic by remember { mutableStateOf<ZenithTopic?>(null) }
    var status by remember(dao) { mutableStateOf("") }

    LaunchedEffect(dao) {
        try {
            val saved = dao.get(ZENITH_STATE_KEY)
            val loaded = saved?.let { decodeZenithData(it.json) } ?: defaultZenithData()
            if (saved == null) dao.put(ZenithStateEntity(json = encodeZenithData(loaded)))
            data = loaded
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            val defaults = defaultZenithData()
            data = defaults
            status = "Could not read stored Zenith progress. A fresh local starter set is shown; existing saved data was left untouched."
        }
    }

    fun save(next: ZenithData) {
        data = next
        status = "Saved on this device. Zenith progress is not uploaded or synced."
        scope.launch {
            try {
                writeMutex.withLock {
                    val latest = data ?: next
                    dao.put(ZenithStateEntity(json = encodeZenithData(latest)))
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Could not save Zenith progress. Keep the app open and try again." }
        }
    }

    fun changeTopic(updated: ZenithTopic) {
        val current = data ?: return
        val original = current.topics.firstOrNull { it.id == updated.id } ?: return
        val oldStatus = zenithTopicStatus(original, current.tracks)
        val newStatus = zenithTopicStatus(updated, current.tracks)
        val reviewed = if (oldStatus != "done" && newStatus == "done")
            firstZenithReview(updated, LocalDate.now(), current.intervalsDays, current.revisionEnabled, current.tracks)
        else updated
        save(current.copy(topics = current.topics.map { if (it.id == reviewed.id) reviewed else it }))
    }

    val current = data
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            zenithPages.forEach { label ->
                FilterChip(selected = page == label, onClick = { page = label }, label = { Text(label) },
                    leadingIcon = if (label == "Dashboard") ({ Icon(Icons.Default.School, null, Modifier.size(16.dp)) }) else null)
            }
        }
        if (current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = AppPalette.Accent) }
        } else {
            when (page) {
                "Dashboard" -> ZenithDashboard(current, onCheckIn = {
                    val today = LocalDate.now().toString()
                    if (today !in current.attendance) {
                        val attendance = (current.attendance + today).filter(::validZenithDate).sortedDescending().take(4000).toSet()
                        save(current.copy(attendance = attendance))
                    }
                }, onClassCountChange = { count ->
                    val today = LocalDate.now().toString()
                    val counts = (current.classesByDate + (today to count.coerceIn(0, 100))).toSortedMap().entries.toList().takeLast(4000).associate { it.key to it.value }
                    val attendance = if (count > (current.classesByDate[today] ?: 0)) (current.attendance + today).filter(::validZenithDate).sortedDescending().take(4000).toSet() else current.attendance
                    save(current.copy(classesByDate = counts, attendance = attendance))
                }, onOpenRevision = { page = "Revision" }, onOpenTopics = { page = "All Topics" })
                "Settings" -> ZenithSettings(current, onChange = ::save)
                else -> {
            val visibleTopics = when (page) {
                "Emergency" -> current.topics.filter { it.emergency }
                "Revision" -> if (current.revisionEnabled) current.topics.filter { it.nextReviewAt != null && zenithTopicStatus(it, current.tracks) == "done" }.sortedBy { it.nextReviewAt } else emptyList()
                else -> current.topics
            }.filter { (selectedSubject == "All" || it.subject == selectedSubject) && (query.isBlank() || (it.name + " " + it.subject).contains(query, true)) }
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(when (page) { "All Topics" -> "All topics"; "Emergency" -> "Emergency topics"; else -> "Revision queue" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${visibleTopics.size} topics · stored locally", style = MaterialTheme.typography.bodySmall, color = AppPalette.TextMuted)
                            }
                            if (page != "Revision") IconButton(enabled = current.topics.size < 500, onClick = { addTopic = true }) { Icon(Icons.Default.Add, "Add topic", tint = AppPalette.Accent) }
                        }
                        if (current.topics.size >= 500 && page != "Revision") Text("Topic limit reached (500). Delete a topic before adding another.", color = AppPalette.Warning, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search topics") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (listOf("All") + zenithSubjects.filter { subject -> current.topics.any { it.subject == subject } }).forEach { subject ->
                                FilterChip(selected = selectedSubject == subject, onClick = { selectedSubject = subject }, label = { Text(subject) })
                            }
                        }
                        if (visibleTopics.isEmpty()) {
                            ZenithEmptyState(
                                title = when (page) { "Emergency" -> "Nothing marked urgent"; "Revision" -> "Revision queue is clear"; else -> "No topics found" },
                                detail = if (page == "Revision" && !current.revisionEnabled) "Turn on spaced revision in Zenith settings to build your review queue." else if (page == "Revision") "Complete a topic to schedule your first spaced review." else "Add a topic or change the search filter.",
                            )
                        } else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                            if (selectedSubject == "All" && query.isBlank() && page == "All Topics") {
                                zenithSubjects.filter { subject -> visibleTopics.any { it.subject == subject } }.forEach { subject ->
                                    item(key = "subject-$subject") { Text(subject.uppercase(), Modifier.padding(top = 10.dp, start = 4.dp), color = AppPalette.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                                    items(visibleTopics.filter { it.subject == subject }, key = { it.id }) { topic ->
                                        ZenithTopicRow(topic, current.tracks, page, onClick = { topicDialog = topic }, onReview = { changeTopic(advanceZenithReview(topic, LocalDate.now(), current.intervalsDays)) })
                                    }
                                }
                            } else items(visibleTopics, key = { it.id }) { topic ->
                                ZenithTopicRow(topic, current.tracks, page, onClick = { topicDialog = topic }, onReview = { changeTopic(advanceZenithReview(topic, LocalDate.now(), current.intervalsDays)) })
                            }
                        }
                    }
                }
            }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.labelSmall, color = AppPalette.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

    if (addTopic) ZenithAddTopicDialog(
        subjects = (zenithSubjects.filter { it != "Other" } + "Other").distinct(),
        onDismiss = { addTopic = false },
        onAdd = { subject, name ->
            addTopic = false
            data?.let { source ->
                if (source.topics.size >= 500) {
                    status = "Topic limit reached (500). Delete a topic before adding another."
                } else {
                    val progress = source.tracks.associate { it.key to ZenithTrackProgress() }
                    save(source.copy(topics = source.topics + ZenithTopic(id = UUID.randomUUID().toString(), subject = subject, name = name, tracks = progress)))
                }
            }
        },
    )
    topicDialog?.let { topic ->
        val source = data ?: return@let
        ZenithTopicDialog(
            topic = topic,
            tracks = source.tracks,
            intervals = source.intervalsDays,
            revisionEnabled = source.revisionEnabled,
            onDismiss = { topicDialog = null },
            onSave = { updated -> topicDialog = null; changeTopic(updated) },
            onDelete = { deleteTopic = topic; topicDialog = null },
        )
    }
    deleteTopic?.let { topic ->
        AlertDialog(
            onDismissRequest = { deleteTopic = null },
            title = { Text("Delete topic?") },
            text = { Text("Delete ${topic.name} and its local progress? This cannot be undone.") },
            confirmButton = { TextButton(onClick = {
                deleteTopic = null
                data?.let { source -> save(source.copy(topics = source.topics.filterNot { it.id == topic.id })) }
            }) { Text("Delete", color = AppPalette.Danger) } },
            dismissButton = { TextButton(onClick = { deleteTopic = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ZenithDashboard(data: ZenithData, onCheckIn: () -> Unit, onClassCountChange: (Int) -> Unit, onOpenRevision: () -> Unit, onOpenTopics: () -> Unit) {
    val today = LocalDate.now()
    val streak = zenithStudyStreak(data.attendance, today)
    val points = data.topics.sumOf { zenithPoints(it, data.tracks) }
    val due = if (data.revisionEnabled) data.topics.filter { isZenithReviewDue(it, today, data.tracks) } else emptyList()
    val complete = data.topics.count { zenithTopicStatus(it, data.tracks) == "done" }
    val checkedIn = today.toString() in data.attendance
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("YOUR PREP, IN FOCUS", color = AppPalette.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text("Zenith dashboard", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("A private study tracker on this device. It uses your existing Notepad profile; no separate Zenith account or network service.", color = AppPalette.TextMuted, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ZenithStatCard("STREAK", "$streak days", Icons.Default.LocalFireDepartment, Modifier.weight(1f))
            ZenithStatCard("ZENITH POINTS", points.toString(), Icons.Default.School, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ZenithStatCard("LEVEL", zenithLevel(points), Icons.Default.CheckCircle, Modifier.weight(1f))
            ZenithStatCard("COMPLETED", "$complete / ${data.topics.size}", Icons.Default.CheckCircle, Modifier.weight(1f))
        }
        Button(onClick = onCheckIn, enabled = !checkedIn, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AppPalette.Accent, contentColor = AppPalette.OnAccent)) {
            Icon(Icons.Default.LocalFireDepartment, null); Spacer(Modifier.width(8.dp)); Text(if (checkedIn) "Study check-in complete today" else "Mark today as a study day")
        }
        val classesToday = data.classesByDate[today.toString()] ?: 0
        Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CLASSES TODAY", style = MaterialTheme.typography.labelSmall, color = AppPalette.TextMuted, fontWeight = FontWeight.Bold)
                    Text("$classesToday / ${data.dailyClasses} target", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = { onClassCountChange((classesToday - 1).coerceAtLeast(0)) }, enabled = classesToday > 0) { Text("−") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { onClassCountChange((classesToday + 1).coerceAtMost(100)) }, enabled = classesToday < 100) { Text("+") }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("REVISION DUE", style = MaterialTheme.typography.labelSmall, color = AppPalette.TextMuted, fontWeight = FontWeight.Bold)
                Text(if (due.isEmpty()) "You are up to date" else "${due.size} topic${if (due.size == 1) "" else "s"} ready to review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            TextButton(onClick = onOpenRevision) { Text("Open queue") }
        }
        val subjects = data.topics.map { it.subject }.distinct()
        subjects.forEach { subject ->
            val group = data.topics.filter { it.subject == subject }
            val percent = if (group.isEmpty()) 0 else group.map { zenithTopicPercent(it, data.tracks) }.average().toInt()
            Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(subject, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text("$percent% · ${group.size} topics", color = AppPalette.TextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth(), color = AppPalette.Accent, trackColor = AppPalette.SurfaceVariant)
                }
            }
        }
        TextButton(onClick = onOpenTopics, modifier = Modifier.align(Alignment.End)) { Text("Browse topics") }
    }
}

@Composable
private fun ZenithStatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Surface(modifier, color = AppPalette.Surface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, null, Modifier.size(16.dp), tint = AppPalette.Accent)
                Text(title, color = AppPalette.TextMuted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ZenithTopicRow(topic: ZenithTopic, tracks: List<ZenithTrackDefinition>, page: String, onClick: () -> Unit, onReview: () -> Unit) {
    val percent = zenithTopicPercent(topic, tracks)
    val status = zenithTopicStatus(topic, tracks)
    val reviewDue = isZenithReviewDue(topic, LocalDate.now(), tracks)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = AppPalette.Surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (topic.emergency) AppPalette.Warning.copy(alpha = .55f) else AppPalette.Border),
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(topic.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${topic.subject} · ${status.replace('-', ' ')}", color = AppPalette.TextMuted, style = MaterialTheme.typography.labelSmall)
                }
                if (topic.emergency) Icon(Icons.Default.LocalFireDepartment, "Emergency topic", tint = AppPalette.Warning)
                if (page == "Revision" && topic.nextReviewAt != null) {
                    TextButton(onClick = onReview, enabled = reviewDue) { Icon(Icons.Default.Refresh, null); Text(if (reviewDue) "Review" else topic.nextReviewAt) }
                } else Icon(Icons.Default.Edit, "Edit topic", tint = AppPalette.TextMuted, modifier = Modifier.size(18.dp))
            }
            LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth(), color = AppPalette.Accent, trackColor = AppPalette.SurfaceVariant)
            if (page == "Revision") Text("${topic.revisionStage + 1} / review cycle · ${topic.lastReviewedAt?.let { "Last reviewed $it" } ?: "Not reviewed yet"}", style = MaterialTheme.typography.labelSmall, color = AppPalette.TextMuted)
        }
    }
}

@Composable
private fun ZenithSettings(data: ZenithData, onChange: (ZenithData) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("SETTINGS", color = AppPalette.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text("Zenith preferences", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Spaced revision", fontWeight = FontWeight.SemiBold); Text("Queue completed topics for review.", color = AppPalette.TextMuted, style = MaterialTheme.typography.bodySmall) }
                    Switch(checked = data.revisionEnabled, onCheckedChange = { enabled ->
                        val topics = if (!enabled) data.topics else data.topics.map { topic ->
                            if (zenithTopicStatus(topic, data.tracks) == "done" && topic.nextReviewAt == null)
                                firstZenithReview(topic, LocalDate.now(), data.intervalsDays, true, data.tracks)
                            else topic
                        }
                        onChange(data.copy(revisionEnabled = enabled, topics = topics))
                    })
                }
                Text("Review intervals (days)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 7, 15, 30).forEach { interval ->
                        FilterChip(selected = interval in data.intervalsDays, onClick = {
                            val updated = if (interval in data.intervalsDays) data.intervalsDays - interval else data.intervalsDays + interval
                            if (updated.isNotEmpty()) onChange(data.copy(intervalsDays = updated.sorted()))
                        }, label = { Text("${interval}d") })
                    }
                }
                Text("The app advances each completed topic through the selected intervals after each review.", style = MaterialTheme.typography.bodySmall, color = AppPalette.TextMuted)
            }
        }
        Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Daily classes target", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { onChange(data.copy(dailyClasses = (data.dailyClasses - 1).coerceAtLeast(1))) }) { Text("−") }
                    Text(data.dailyClasses.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { onChange(data.copy(dailyClasses = (data.dailyClasses + 1).coerceAtMost(20))) }) { Text("+") }
                }
                Text("Study streak and Zenith points are calculated from your local check-ins and topic progress.", style = MaterialTheme.typography.bodySmall, color = AppPalette.TextMuted)
            }
        }
        Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Local storage", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Zenith uses the same selected Notepad profile and Room database. It has no separate login, Node server, or cloud sync. Online account databases are still stored on this device and remain separate from offline mode.", color = AppPalette.TextMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ZenithAddTopicDialog(subjects: List<String>, onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf(subjects.firstOrNull() ?: "Other") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a topic") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { if (it.length <= 120) name = it }, Modifier.fillMaxWidth(), label = { Text("Topic name") }, singleLine = true)
                Text("Subject", style = MaterialTheme.typography.labelMedium, color = AppPalette.TextMuted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subjects.forEach { option -> FilterChip(selected = subject == option, onClick = { subject = option }, label = { Text(option) }) }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onAdd(subject, name.trim()) }) { Text("Add topic") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ZenithTopicDialog(
    topic: ZenithTopic,
    tracks: List<ZenithTrackDefinition>,
    intervals: List<Int>,
    revisionEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (ZenithTopic) -> Unit,
    onDelete: () -> Unit,
) {
    var draft by remember(topic.id) { mutableStateOf(topic) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(topic.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${topic.subject} · ${zenithTopicPercent(draft, tracks)}%", color = AppPalette.TextMuted, style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Emergency priority", Modifier.weight(1f))
                    Switch(checked = draft.emergency, onCheckedChange = { draft = draft.copy(emergency = it) })
                }
                tracks.forEach { track ->
                    val progress = draft.tracks[track.key] ?: ZenithTrackProgress()
                    Text(track.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    if (track.mode == "sessions") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Classes complete: ${progress.done} / ${progress.total}", Modifier.weight(1f), color = AppPalette.TextMuted)
                            OutlinedButton(onClick = { draft = draft.copy(tracks = draft.tracks + (track.key to progress.copy(done = (progress.done - 1).coerceAtLeast(0)))) }) { Text("−") }
                            OutlinedButton(onClick = {
                                val total = if (progress.total == 0) 1 else progress.total
                                draft = draft.copy(tracks = draft.tracks + (track.key to progress.copy(done = (progress.done + 1).coerceAtMost(total), total = total)))
                            }) { Text("+") }
                        }
                        OutlinedTextField(
                            value = if (progress.total == 0) "" else progress.total.toString(),
                            onValueChange = { value ->
                                val total = value.filter(Char::isDigit).take(4).toIntOrNull()?.coerceAtLeast(progress.done) ?: 0
                                draft = draft.copy(tracks = draft.tracks + (track.key to progress.copy(total = total, done = progress.done.coerceAtMost(total))))
                            },
                            label = { Text("Total classes (optional)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = progress.value.toFloat(),
                                onValueChange = { value -> draft = draft.copy(tracks = draft.tracks + (track.key to progress.copy(value = value.toInt()))) },
                                valueRange = 0f..100f, steps = 4, modifier = Modifier.weight(1f),
                            )
                            Text("${progress.value}%", modifier = Modifier.width(42.dp), color = AppPalette.TextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                OutlinedTextField(draft.notes, { if (it.length <= 4000) draft = draft.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text("Notes / weak spots / page references") }, minLines = 2, maxLines = 5)
                if (zenithTopicStatus(draft, tracks) == "done" && revisionEnabled) {
                    val next = draft.nextReviewAt?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    Text(if (next == null) "No upcoming review scheduled" else "Next review: ${next.format(DateTimeFormatter.ISO_LOCAL_DATE)}", color = AppPalette.TextMuted, style = MaterialTheme.typography.bodySmall)
                    Text("Review intervals: ${intervals.joinToString(" → ")} days", color = AppPalette.TextMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }) { Text("Save") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, null, tint = AppPalette.Danger); Text("Delete", color = AppPalette.Danger) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun ZenithEmptyState(title: String, detail: String) {
    Surface(Modifier.fillMaxWidth(), color = AppPalette.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, AppPalette.Border)) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, color = AppPalette.TextMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
