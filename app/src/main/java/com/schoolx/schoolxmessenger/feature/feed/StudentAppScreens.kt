package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-27] Screens that show what the school adds on the web (schoolxmessenger.com) or in the staff app:
//   - Homework tab (parent)            GET /parent/homework, POST /parent/homework/:id/done
//   - Exam timetable (parent)          GET /parent/exams
//   - Exam results / report cards      GET /parent/results
//   - Exams (staff): list, papers, schedule a new exam (same API as the web: /erp/exams)
//   - School calendar (parent + staff) GET /calendar  -> holidays, events and exam days
// Same screens as iOS StudentAppViews.swift. They replace the sample data in ParentHomeworkFragment,
// StudentExamTimeTableActivity, StudentExamMarksActivity and EventListActivity.

import android.content.Context
import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// MARK: - Models (snake_case from the server; FeedApi.gson maps them)

data class SAFile(val url: String? = null, val name: String? = null)
data class SAHomeworkList(val counts: Counts = Counts(), val rows: List<Row> = emptyList()) {
    data class Counts(val total: Int = 0, val due: Int = 0, val overdue: Int = 0, val done: Int = 0)
    data class Row(
        val id: String = "", val postId: String? = null, val source: String = "", val subject: String = "", val title: String = "",
        val description: String? = null, val givenOn: String? = null, val dueDate: String? = null, val teacher: String? = null,
        val attachments: List<SAFile>? = null, val done: Boolean = false, val canTick: Boolean = false, val status: String = ""
    )
}
data class SAExams(val exams: List<Exam> = emptyList()) {
    data class Paper(val id: String = "", val date: String = "", val day: String = "", val subject: String = "", val startTime: String = "",
                     val endTime: String = "", val maxMarks: Double = 0.0, val passMarks: Double = 0.0, val isToday: Boolean = false, val isOver: Boolean = false,
                     val session: String = "")   // [2026-12-04] FN / AN
    data class Exam(val id: String = "", val name: String = "", val startDate: String = "", val endDate: String = "", val status: String = "",
                    val daysToGo: Int? = null, val papers: List<Paper> = emptyList())
}
// [2026-11-28] resultSystem "grades": the school shows grades only (no marks, %, rank)
data class SAResults(val results: List<Result> = emptyList(), val resultSystem: String? = null) {
    data class Subject(val subject: String = "", val marks: JsonElement? = null, val max: Double = 0.0, val grade: String? = null, val passed: Boolean? = null, val classAvg: Double? = null) {
        /** number, "AB" (absent) or missing */
        val value: Double? get() = marks?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble
        val absent: Boolean get() = marks?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString == "AB"
    }
    data class Result(val examId: String = "", val exam: String = "", val total: Double = 0.0, val max: Double = 0.0, val pct: Double = 0.0,
                      val grade: String = "", val rank: Int = 0, val of: Int = 0, val subjects: List<Subject> = emptyList(), val remark: String? = null)
}
data class SACalendar(val month: String = "", val today: String = "", val counts: Counts = Counts(), val items: List<Item> = emptyList(), val upcoming: List<Item> = emptyList()) {
    data class Item(val id: String = "", val date: String = "", val kind: String = "", val title: String = "", val category: String? = null,
                    val description: String? = null, val time: String? = null, val venue: String? = null)
    data class Counts(val holidays: Int = 0, val events: Int = 0, val examDays: Int = 0)
}
data class SAStaffExam(val id: String = "", val name: String = "", val startDate: String = "", val endDate: String = "", val classes: List<String> = emptyList(),
                       val maxMarks: Double? = null, val status: String = "", val statusLabel: String = "", val enteredPct: Int = 0, val papers: Int = 0)
data class SAStaffExamDetail(val id: String = "", val name: String = "", val papersList: List<Paper> = emptyList()) {
    data class Paper(val scheduleId: String = "", @SerializedName("class") val className: String = "", val subject: String = "", val date: String = "",
                     val startTime: String = "", val maxMarks: Double = 0.0, val entered: Int = 0, val students: Int = 0,
                     val endTime: String = "", val session: String = "")   // [2026-12-04]
}
data class SAClass(val id: String = "", val name: String = "")

// MARK: - Which side of the app is open (set by ParentMainActivity / SchoolMainActivity)

object SARole {
    @Volatile var isParent: Boolean = false
}

// MARK: - Formatting

object SAFmt {
    private fun iso() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun date(s: String?): java.util.Date? = s?.takeIf { it.length >= 10 }?.let { runCatching { iso().parse(it.substring(0, 10)) }.getOrNull() }
    fun str(d: java.util.Date): String = iso().format(d)
    fun today(): String = str(SXYearStore.today())   // [2026-12-13] earlier year: its last day
    fun fmt(s: String?, pattern: String): String = date(s)?.let { SimpleDateFormat(pattern, Locale("en", "IN")).format(it) } ?: ""
    fun friendly(s: String?): String {
        val d = date(s) ?: return ""
        val day = str(d)
        val c = Calendar.getInstance()
        val t = str(c.time); c.add(Calendar.DAY_OF_YEAR, 1); val tm = str(c.time); c.add(Calendar.DAY_OF_YEAR, -2); val y = str(c.time)
        return when (day) { t -> "Today"; tm -> "Tomorrow"; y -> "Yesterday"; else -> fmt(s, "EEE, d MMM") }
    }
    fun num(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else String.format(Locale.US, "%.1f", d)
    fun monthTitle(m: String) = fmt("$m-01", "MMMM yyyy")
    fun addMonths(m: String, n: Int): String {
        val d = date("$m-01") ?: return m
        val c = Calendar.getInstance().apply { time = d; add(Calendar.MONTH, n) }
        return str(c.time).substring(0, 7)
    }
}

private fun kindStyle(kind: String): Triple<Color, Color, ImageVector> = when (kind) {
    "holiday" -> Triple(SX.red, SX.redBg, Icons.Filled.WbSunny)
    "exam" -> Triple(SX.amber, SX.amberBg, Icons.Filled.EventNote)
    else -> Triple(SX.violet, SX.tint, Icons.Filled.Star)
}

// MARK: - Shared pieces

/** School-coloured top bar with back (pushed screens) or none (tabs). */
@Composable
private fun SATopBar(title: String, subtitle: String?, onBack: (() -> Unit)?) {
    val top = LocalTopInset.current
    Row(
        Modifier.fillMaxWidth().clip(SX.headerShape).background(SX.headerBrush).padding(top = top + 10.dp, bottom = 18.dp, start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.85f))
        }
    }
}

@Composable
internal fun SAScaffold(title: String, subtitle: String?, onBack: (() -> Unit)?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        SATopBar(title, subtitle, onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
private fun SALoading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }

@Composable
internal fun SAError(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Could not load", style = SX.headline)
        Spacer(Modifier.height(6.dp))
        Text(message, style = SX.caption, textAlign = TextAlign.Center)
        TextButton(onClick = retry) { Text("Try again", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
    }
}

private val childSubtitle: String get() = listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ")

// MARK: - Homework (parent tab)

@Composable
fun ParentHomeworkScreen(onBack: (() -> Unit)? = null, refreshKey: Int = 0) {
    var data by remember { mutableStateOf<SAHomeworkList?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("due") }
    var open by remember { mutableStateOf<SAHomeworkList.Row?>(null) }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val hwCtx = LocalContext.current
    var loadedFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload, refreshKey) {
        // [2026-12-01] another child picked since the last load: don't show the old child's list meanwhile
        val sid = FeedSession.studentId
        if (loadedFor != null && loadedFor != sid) data = null
        try { data = FeedApi.parentHomework(sid); loadedFor = sid; error = null } catch (e: Exception) { if (data == null) error = e.message }
    }
    fun toggle(r: SAHomeworkList.Row) {
        if (!r.canTick) return
        val done = !r.done
        val newStatus = if (done) "done" else when { r.dueDate == null -> "no_date"; r.dueDate >= SAFmt.today() -> "due"; else -> "overdue" }
        data = data?.copy(rows = data!!.rows.map { if (it.id == r.id) it.copy(done = done, status = newStatus) else it })
        // [2026-12-01] say so when the tick can't be saved (it used to flip back with no message)
        scope.launch { try { FeedApi.parentHomeworkDone(r.id, FeedSession.studentId, done) } catch (e: Exception) { reload++; android.widget.Toast.makeText(hwCtx, "Couldn't save. Check your internet and try again.", android.widget.Toast.LENGTH_SHORT).show() } }
    }
    SAScaffold("Homework", childSubtitle, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> SALoading()
            else -> {
                val toDo = d.rows.filter { it.status == "due" || it.status == "no_date" }
                val rows = when (filter) { "due" -> toDo; "overdue" -> d.rows.filter { it.status == "overdue" }; "done" -> d.rows.filter { it.status == "done" }; else -> d.rows }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SXChip("To do", filter == "due", toDo.size) { filter = "due" }
                            SXChip("Late", filter == "overdue", d.rows.count { it.status == "overdue" }) { filter = "overdue" }
                            SXChip("Done", filter == "done", d.rows.count { it.status == "done" }) { filter = "done" }
                            SXChip("All", filter == "all", d.rows.size) { filter = "all" }
                        }
                    }
                    if (rows.isEmpty()) item {
                        SXEmptyState(Icons.Filled.MenuBook, if (filter == "done") "Nothing ticked yet" else "No homework here",
                            if (filter == "due") "When a teacher gives homework it appears here and in the daily diary." else "Homework from the last 60 days is shown.")
                    }
                    items(rows, key = { it.id }) { r -> HomeworkCard(r, onToggle = { toggle(r) }, onOpen = { open = r }) }
                }
            }
        }
    }
    open?.let { r ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(r.title, style = SX.headline) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (r.subject.isNotEmpty()) SXTag(r.subject)
                    if (!r.description.isNullOrEmpty()) Text(r.description, style = SX.body)
                    Text(listOfNotNull(r.teacher?.takeIf { it.isNotEmpty() }, r.givenOn?.let { "Given ${SAFmt.fmt(it, "EEE, d MMM")}" }, r.dueDate?.let { "Due ${SAFmt.fmt(it, "EEE, d MMM")}" }).joinToString(" · "), style = SX.caption)
                    val ctx = LocalContext.current
                    r.attachments.orEmpty().forEach { f ->
                        f.url?.let { u -> Text("📎 ${f.name ?: "Attachment"}", color = SX.indigo, style = SX.captionBold, modifier = Modifier.clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))) } }) }
                    }
                }
            },
            confirmButton = { if (r.canTick) TextButton(onClick = { toggle(r); open = null }) { Text(if (r.done) "Mark as not done" else "Mark as done") } },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun HomeworkCard(r: SAHomeworkList.Row, onToggle: () -> Unit, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().sxCard(14.dp).clickable(onClick = onOpen), verticalAlignment = Alignment.Top) {
        Icon(
            if (r.done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
            if (r.done) "Done. Tap to mark not done" else "Mark as done",
            tint = if (r.done) SX.green else if (r.canTick) SX.muted else SX.hairline,
            // [2026-12-01] 40dp tap area around the 26dp circle (it was hard to hit with a finger)
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(enabled = r.canTick, onClick = onToggle).padding(7.dp)
        )
        Spacer(Modifier.width(5.dp))  // + the 7dp tap padding = the old 12dp gap
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.subject.isNotEmpty()) SXTag(r.subject)
                if (r.status == "overdue") SXTag("Late", fg = SX.red, bg = SX.redBg)
                Spacer(Modifier.weight(1f))
                r.dueDate?.let { Text("Due ${SAFmt.friendly(it)}", style = SX.captionBold.copy(color = if (r.status == "overdue") SX.red else SX.ink)) }
            }
            Text(r.title, style = SX.headline.copy(textDecoration = if (r.done) TextDecoration.LineThrough else null))
            if (!r.description.isNullOrEmpty()) Text(r.description, style = SX.caption, maxLines = 2)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(r.teacher?.takeIf { it.isNotEmpty() }, r.givenOn?.let { "given ${SAFmt.friendly(it).lowercase()}" }).joinToString(" · "), style = SX.caption)
                if (!r.attachments.isNullOrEmpty()) Icon(Icons.Filled.AttachFile, "Has attachment", tint = SX.muted, modifier = Modifier.size(14.dp))
            }
        }
    }
}

// MARK: - Exam timetable (parent)

@Composable
fun ParentExamTimetableScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<List<SAExams.Exam>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var showPast by remember { mutableStateOf(false) }
    LaunchedEffect(reload) { try { data = FeedApi.parentExams(FeedSession.studentId); error = null } catch (e: Exception) { error = e.message } }
    SAScaffold("Exam timetable", childSubtitle, onBack) {
        val all = data
        when {
            all == null && error != null -> SAError(error!!) { reload++ }
            all == null -> SALoading()
            else -> {
                val current = all.filter { it.status == "upcoming" || it.status == "ongoing" }
                val past = all.filter { it.status == "done" || it.status == "results" }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (all.isEmpty()) item { SXEmptyState(Icons.Filled.EventNote, "No exams yet", "When the school schedules an exam for this class, the dates and subjects appear here.") }
                    items(current, key = { it.id }) { ExamCard(it) }
                    if (past.isNotEmpty()) {
                        item { Text(if (showPast || current.isEmpty()) "Earlier exams" else "Show earlier exams (${past.size})", style = SX.captionBold.copy(color = SX.muted), modifier = Modifier.clickable { showPast = !showPast }.padding(vertical = 4.dp)) }
                        if (showPast || current.isEmpty()) items(past, key = { it.id }) { ExamCard(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamCard(e: SAExams.Exam) {
    val (label, fg, bg) = when (e.status) {
        "ongoing" -> Triple("Going on", SX.amber, SX.amberBg)
        "upcoming" -> Triple(e.daysToGo?.let { if (it <= 1) "Starts tomorrow" else "In $it days" } ?: "Upcoming", SX.indigo, SX.tint)
        "results" -> Triple("Results out", SX.green, SX.greenBg)
        else -> Triple("Finished", SX.muted, SX.hairline)
    }
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.name, style = SX.headline)
                Text("${SAFmt.fmt(e.startDate, "d MMM")} – ${SAFmt.fmt(e.endDate, "d MMM yyyy")} · ${e.papers.size} papers", style = SX.caption)
            }
            SXTag(label, fg = fg, bg = bg)
        }
        // [2026-12-04] date by date: each day's FN (forenoon) and AN (afternoon) papers with start – end time
        e.papers.groupBy { it.date }.forEach { (date, ps) ->
            val today = ps.any { it.isToday }
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(
                    Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(if (today) SX.indigo else SX.canvas),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Text(SAFmt.fmt(date, "d"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (today) Color.White else SX.ink)
                    Text(SAFmt.fmt(date, "MMM").uppercase(), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (today) Color.White else SX.muted)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(SAFmt.fmt(date, "EEEE") + if (today) " · Today" else "", style = SX.captionBold.copy(color = if (today) SX.indigo else SX.muted))
                    ps.sortedBy { it.startTime }.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExamSessionTag(p.session, p.startTime)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.subject, style = SX.headline.copy(fontSize = 15.sp, color = if (p.isOver) SX.muted else SX.ink))
                                Text("${ptmTime(p.startTime)} – ${ptmTime(p.endTime)}", style = SX.caption)
                            }
                            Text("Out of ${SAFmt.num(p.maxMarks)}", style = SX.caption)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Results (parent)

@Composable
fun ParentResultsScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<SAResults?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) { try { data = FeedApi.parentResults(FeedSession.studentId); error = null } catch (e: Exception) { error = e.message } }
    SAScaffold("Exam results", childSubtitle, onBack) {
        val list = data?.results
        val gradesOnly = data?.resultSystem == "grades"
        when {
            list == null && error != null -> SAError(error!!) { reload++ }
            list == null -> SALoading()
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (list.isEmpty()) item { SXEmptyState(Icons.Filled.EventNote, "No results yet", "Report cards appear here when the school sends the results.") }
                if (gradesOnly) items(list, key = { it.examId }) { r -> GradeCard(r) }
                else items(list, key = { it.examId }) { r ->
                    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(r.exam, style = SX.headline)
                                Text("Rank ${r.rank} of ${r.of} · ${SAFmt.num(r.total)} / ${SAFmt.num(r.max)}", style = SX.caption)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${SAFmt.num(r.pct)}%", style = SX.title(24))
                                Text("Grade ${r.grade}", style = SX.captionBold.copy(color = SX.indigo))
                            }
                        }
                        r.subjects.forEach { s ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.subject, style = SX.headline.copy(fontSize = 14.5.sp), modifier = Modifier.weight(1f))
                                    val v = s.value
                                    if (v != null) Text("${SAFmt.num(v)} / ${SAFmt.num(s.max)}", style = SX.headline.copy(fontSize = 14.5.sp, color = if (s.passed == false) SX.red else SX.ink))
                                    else Text(if (s.absent) "Absent" else "Not entered", style = SX.caption)
                                    s.grade?.let { Spacer(Modifier.width(6.dp)); SXTag(it, fg = if (s.passed == false) SX.red else SX.green, bg = if (s.passed == false) SX.redBg else SX.greenBg) }
                                }
                                s.value?.let { v ->
                                    SXProgressBar(if (s.max > 0) (v / s.max).toFloat() else 0f)
                                    s.classAvg?.let { Text("Class average ${SAFmt.num(it)}%", fontSize = 11.sp, color = SX.muted) }
                                }
                            }
                        }
                        if (!r.remark.isNullOrEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.tint).padding(12.dp)) {
                            Text("Class teacher’s remark", style = SX.captionBold.copy(color = SX.muted))
                            Text(r.remark, style = SX.body)
                        }
                    }
                }
            }
        }
    }
}

/** [2026-11-28] Grade-system school: overall grade and a grade per subject, no marks / % / rank. */
@Composable
private fun GradeCard(r: SAResults.Result) {
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(r.exam, style = SX.headline, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(r.grade, style = SX.title(26))
                Text("Overall grade", style = SX.caption)
            }
        }
        r.subjects.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.subject, style = SX.headline.copy(fontSize = 14.5.sp), modifier = Modifier.weight(1f))
                when {
                    s.absent -> Text("Absent", style = SX.caption)
                    s.grade != null -> SXTag(s.grade, fg = if (s.passed == false) SX.red else SX.green, bg = if (s.passed == false) SX.redBg else SX.greenBg)
                    else -> Text("Not entered", style = SX.caption)
                }
            }
        }
        if (!r.remark.isNullOrEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.tint).padding(12.dp)) {
            Text("Class teacher’s remark", style = SX.captionBold.copy(color = SX.muted))
            Text(r.remark, style = SX.body)
        }
    }
}

// MARK: - Exams (staff)

@Composable
fun StaffExamsScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<List<SAStaffExam>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<SAStaffExam?>(null) }
    var showNew by remember { mutableStateOf(false) }
    LaunchedEffect(reload) { try { data = FeedApi.staffExams(FeedSession.schoolId); error = null } catch (e: Exception) { error = e.message } }
    SAScaffold("Exams", "Parents see the timetable in their app", onBack) {
        val list = data
        when {
            list == null && error != null -> SAError(error!!) { reload++ }
            list == null -> SALoading()
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { SXPrimaryButton("Schedule an exam", Modifier.fillMaxWidth(), icon = Icons.Filled.Add) { showNew = true } }
                if (list.isEmpty()) item { SXEmptyState(Icons.Filled.EventNote, "No exams yet", "Schedule an exam here or on schoolxmessenger.com. One paper per subject is made for each class.") }
                items(list, key = { it.id }) { e ->
                    Column(Modifier.fillMaxWidth().sxCard().clickable { open = e }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.name, style = SX.headline, modifier = Modifier.weight(1f))
                            SXTag(e.statusLabel, fg = when (e.status) { "published" -> SX.green; "marks" -> SX.amber; else -> SX.indigo }, bg = when (e.status) { "published" -> SX.greenBg; "marks" -> SX.amberBg; else -> SX.tint })
                        }
                        Text("${e.classes.joinToString(", ")} · ${SAFmt.fmt(e.startDate, "d MMM")} – ${SAFmt.fmt(e.endDate, "d MMM")} · ${e.papers} papers", style = SX.caption)
                        Row { Text("Marks entered", style = SX.caption, modifier = Modifier.weight(1f)); Text("${e.enteredPct}%", style = SX.captionBold) }
                        SXProgressBar(e.enteredPct / 100f)
                    }
                }
            }
        }
    }
    open?.let { e -> StaffExamDialog(e) { open = null } }
    if (showNew) ScheduleExamDialog(onClose = { showNew = false }, onDone = { showNew = false; reload++ })
}

@Composable
private fun StaffExamDialog(e: SAStaffExam, onClose: () -> Unit) {
    var d by remember { mutableStateOf<SAStaffExamDetail?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(e.id) { try { d = FeedApi.staffExam(FeedSession.schoolId, e.id) } catch (x: Exception) { err = x.message } }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(e.name, style = SX.headline) },
        text = {
            val det = d
            when {
                det != null -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    // [2026-12-04] date by date, FN before AN, with each paper's class and start – end time
                    det.papersList.groupBy { it.date }.toSortedMap().forEach { (date, papers) ->
                        item { Text(SAFmt.fmt(date, "EEEE, d MMM"), style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                        items(papers.sortedWith(compareBy({ it.startTime }, { it.className })), key = { it.scheduleId }) { p ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                ExamSessionTag(p.session, p.startTime)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("${p.className} · ${p.subject}", style = SX.headline.copy(fontSize = 15.sp))
                                    Text("${ptmTime(p.startTime)}" + (if (p.endTime.isNotEmpty()) " – ${ptmTime(p.endTime)}" else "") + " · out of ${SAFmt.num(p.maxMarks)}", style = SX.caption)
                                }
                                Text("${p.entered}/${p.students}", style = SX.caption)
                            }
                        }
                    }
                    item { Text("Change dates and enter marks on schoolxmessenger.com → Exams & marks.", style = SX.caption, modifier = Modifier.padding(top = 10.dp)) }
                }
                err != null -> Text(err!!, style = SX.caption)
                else -> CircularProgressIndicator(color = SX.indigo)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}

@Composable
private fun ScheduleExamDialog(onClose: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var classes by remember { mutableStateOf<List<SAClass>>(emptyList()) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    val cal = Calendar.getInstance()
    var from by remember { mutableStateOf(SAFmt.str(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7) }.time)) }
    var to by remember { mutableStateOf(SAFmt.str(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 14) }.time)) }
    var maxMarks by remember { mutableStateOf("100") }
    var passMarks by remember { mutableStateOf("35") }
    var notify by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // [2026-12-04] papers in FN, AN or both (2 a day), and each session's start and end time
    var session by remember { mutableStateOf("FN") }
    var fnFrom by remember { mutableStateOf("10:00") }; var fnTo by remember { mutableStateOf("12:30") }
    var anFrom by remember { mutableStateOf("14:00") }; var anTo by remember { mutableStateOf("16:30") }
    fun pickTime(cur: String, set: (String) -> Unit) {
        val (h, m) = cur.split(":").map { it.toIntOrNull() ?: 0 }
        android.app.TimePickerDialog(ctx, { _, hh, mm -> set(String.format(Locale.US, "%02d:%02d", hh, mm)) }, h, m, false).show()
    }
    LaunchedEffect(Unit) { classes = runCatching { FeedApi.erpClasses(FeedSession.schoolId) }.getOrDefault(emptyList()) }
    fun pickDate(cur: String, set: (String) -> Unit) {
        val d = SAFmt.date(cur) ?: cal.time
        val c = Calendar.getInstance().apply { time = d }
        android.app.DatePickerDialog(ctx, { _, y, m, day -> set(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day)) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text("Schedule an exam", style = SX.headline) },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { OutlinedTextField(name, { name = it }, label = { Text("Exam name") }, placeholder = { Text("e.g. Half-yearly exam") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SXSecondaryButton("From ${SAFmt.fmt(from, "d MMM")}", Modifier.weight(1f)) { pickDate(from) { from = it; if (to < it) to = it } }
                        SXSecondaryButton("To ${SAFmt.fmt(to, "d MMM")}", Modifier.weight(1f)) { pickDate(to) { if (it >= from) to = it } }
                    }
                }
                item { Text("Classes · one paper per subject, Sundays and holidays skipped", style = SX.caption) }
                if (classes.isEmpty()) item { CircularProgressIndicator(color = SX.indigo, modifier = Modifier.size(24.dp)) }
                items(classes, key = { it.id }) { c ->
                    Row(Modifier.fillMaxWidth().clickable { picked = if (c.name in picked) picked - c.name else picked + c.name }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(c.name in picked, { picked = if (it) picked + c.name else picked - c.name })
                        Text("Class ${c.name}", style = SX.body)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(maxMarks, { maxMarks = it.filter(Char::isDigit) }, label = { Text("Maximum") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(passMarks, { passMarks = it.filter(Char::isDigit) }, label = { Text("Pass") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                }
                item { Text("Papers in", style = SX.caption) }
                item {
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("FN" to "FN only", "AN" to "AN only", "both" to "FN + AN (2 a day)").forEach { (k, l) -> SXChip(l, session == k) { session = k } }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("FN", style = SX.captionBold, modifier = Modifier.width(26.dp))
                        SXSecondaryButton(ptmTime(fnFrom), Modifier.weight(1f)) { pickTime(fnFrom) { fnFrom = it } }
                        SXSecondaryButton(ptmTime(fnTo), Modifier.weight(1f)) { pickTime(fnTo) { fnTo = it } }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("AN", style = SX.captionBold, modifier = Modifier.width(26.dp))
                        SXSecondaryButton(ptmTime(anFrom), Modifier.weight(1f)) { pickTime(anFrom) { anFrom = it } }
                        SXSecondaryButton(ptmTime(anTo), Modifier.weight(1f)) { pickTime(anTo) { anTo = it } }
                    }
                }
                item { Row(verticalAlignment = Alignment.CenterVertically) { Text("Tell parents the timetable", style = SX.body, modifier = Modifier.weight(1f)); Switch(notify, { notify = it }) } }
                error?.let { item { Text(it, style = SX.caption.copy(color = SX.red)) } }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && name.isNotBlank() && picked.isNotEmpty(), onClick = {
                saving = true; error = null
                scope.launch {
                    try {
                        FeedApi.scheduleExam(FeedSession.schoolId, name.trim(), classes.map { it.name }.filter { it in picked }, from, to, maxMarks.toIntOrNull() ?: 100, passMarks.toIntOrNull() ?: 35, notify,
                            session, fnFrom, fnTo, anFrom, anTo)
                        android.widget.Toast.makeText(ctx, "Exam scheduled", android.widget.Toast.LENGTH_SHORT).show()
                        onDone()
                    } catch (e: Exception) { error = e.message }
                    saving = false
                }
            }) { Text(if (saving) "Scheduling…" else "Schedule") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onClose) { Text("Cancel") } }
    )
}

/** [2026-12-04] FN (forenoon, blue) or AN (afternoon, amber); from the start time when the server did not say */
@Composable
private fun ExamSessionTag(session: String, start: String) {
    val fn = session.ifEmpty { if (start < "12:00") "FN" else "AN" } == "FN"
    SXTag(if (fn) "FN" else "AN", fg = if (fn) SX.indigo else SX.amber, bg = if (fn) SX.tint else SX.amberBg)
}

// MARK: - School calendar (parent and staff)

@Composable
fun SchoolCalendarScreen(parent: Boolean, onBack: () -> Unit) {
    var month by remember { mutableStateOf(SAFmt.today().substring(0, 7)) }
    var data by remember { mutableStateOf<SACalendar?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(month, reload) {
        try { data = FeedApi.schoolCalendar(month, if (parent) FeedSession.studentId else null, if (parent) null else FeedSession.schoolId); error = null }
        catch (e: Exception) { error = e.message; data = null }
    }
    SAScaffold("School calendar", if (parent) "Holidays, events and exams" else "Holidays, events and exam days", onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { MonthCard(month, data, selected, onSelect = { selected = if (selected == it) null else it }, onMonth = { selected = null; month = SAFmt.addMonths(month, it) }) }
            if (error != null && data == null) item { SAError(error!!) { reload++ } }
            data?.let { d ->
                val list = selected?.let { s -> d.items.filter { it.date == s } } ?: d.items
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selected?.let { SAFmt.fmt(it, "EEEE, d MMMM") } ?: "This month", style = SX.headline, modifier = Modifier.weight(1f))
                        if (selected != null) Text("Whole month", style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.clickable { selected = null })
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().sxCard(6.dp)) {
                        if (list.isEmpty()) Text(if (selected == null) "No holidays, events or exams this month." else "Nothing on this day. A normal school day.", style = SX.caption, modifier = Modifier.padding(10.dp))
                        list.forEach { CalendarRow(it, showDate = selected == null) }
                    }
                }
                if (d.upcoming.isNotEmpty()) {
                    item { Text("Coming up", style = SX.headline) }
                    item { Column(Modifier.fillMaxWidth().sxCard(6.dp)) { d.upcoming.forEach { CalendarRow(it, showDate = true) } } }
                }
            }
        }
    }
}

@Composable
private fun MonthCard(month: String, data: SACalendar?, selected: String?, onSelect: (String) -> Unit, onMonth: (Int) -> Unit) {
    val first = SAFmt.date("$month-01")
    val cal = Calendar.getInstance().apply { if (first != null) time = first }
    val lead = cal.get(Calendar.DAY_OF_WEEK) - 1
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val cells = List(lead) { "" } + (1..days).map { String.format(Locale.US, "%s-%02d", month, it) }
    val today = SAFmt.today()
    Column(Modifier.fillMaxWidth().sxCard(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ChevronLeft, "Previous month", tint = SX.indigo, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onMonth(-1) }.padding(6.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(SAFmt.monthTitle(month), style = SX.headline)
                data?.counts?.let { c ->
                    val parts = listOfNotNull(
                        c.holidays.takeIf { it > 0 }?.let { "$it holiday${if (it == 1) "" else "s"}" },
                        c.examDays.takeIf { it > 0 }?.let { "$it exam day${if (it == 1) "" else "s"}" },
                        c.events.takeIf { it > 0 }?.let { "$it event${if (it == 1) "" else "s"}" })
                    if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = SX.caption)
                }
            }
            Icon(Icons.Filled.ChevronRight, "Next month", tint = SX.indigo, modifier = Modifier.size(36.dp).clip(CircleShape).clickable { onMonth(1) }.padding(6.dp))
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEachIndexed { i, d ->
                Text(d, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (i == 0) SX.red else SX.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val day = week.getOrNull(i).orEmpty()
                    Box(Modifier.weight(1f).height(42.dp)) {
                        if (day.isNotEmpty()) {
                            val items = data?.items?.filter { it.date == day }.orEmpty()
                            val holiday = items.any { it.kind == "holiday" }
                            val isSel = day == selected
                            val sunday = i == 0
                            Column(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) SX.indigo else if (holiday) SX.redBg else Color.Transparent)
                                    .border(1.5.dp, if (day == today && !isSel) SX.indigo else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { onSelect(day) },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                            ) {
                                Text(day.takeLast(2).trimStart('0'), fontSize = 14.sp, fontWeight = if (day == today || isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color.White else if (holiday || sunday) SX.red else SX.ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(6.dp)) {
                                    items.map { it.kind }.distinct().sorted().forEach { k -> Box(Modifier.size(5.dp).clip(CircleShape).background(if (isSel) Color.White else kindStyle(k).first)) }
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf(SX.red to "Holiday", SX.amber to "Exam", SX.violet to "Event").forEach { (c, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(7.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(4.dp)); Text(t, fontSize = 11.sp, color = SX.muted) }
            }
        }
        if (data == null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun CalendarRow(item: SACalendar.Item, showDate: Boolean) {
    val (fg, bg, icon) = kindStyle(item.kind)
    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.title, style = SX.headline.copy(fontSize = 15.sp))
            val sub = listOfNotNull(if (showDate) SAFmt.fmt(item.date, "EEE, d MMM") else null, if (item.kind == "holiday") "School closed" else null, item.time, item.venue).filter { it.isNotEmpty() }
            if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = SX.caption)
            if (!item.description.isNullOrEmpty()) Text(item.description, style = SX.caption, maxLines = 3)
        }
    }
}

// MARK: - Host activity

/** [2026-11-27] One activity for these screens: StudentAppActivity.intent(ctx, "calendar" | "exams" | "results" | "homework") */
class StudentAppActivity : androidx.activity.ComponentActivity() {
    companion object {
        private const val SCREEN = "screen"
        fun intent(ctx: Context, screen: String): Intent = Intent(ctx, StudentAppActivity::class.java).putExtra(SCREEN, screen)
    }
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        val screen = intent.getStringExtra(SCREEN) ?: "calendar"
        setContent { StudentAppContent(screen, SARole.isParent) { finish() } }
    }
}

/** The screen for an activity; the old activities (exam timetable, exam marks, events) call this too. */
@Composable
fun StudentAppContent(screen: String, parent: Boolean, onBack: () -> Unit) {
    SXTheme {
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        CompositionLocalProvider(LocalTopInset provides top) {
            Box(Modifier.fillMaxSize().background(SX.canvas).padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
                when (screen) {
                    "exams" -> if (parent) ParentExamTimetableScreen(onBack) else StaffExamsScreen(onBack)
                    "results" -> if (parent) ParentResultsScreen(onBack) else StaffExamsScreen(onBack)
                    "homework" -> ParentHomeworkScreen(onBack)
                    // [2026-11-28] student leave
                    "leave_apply" -> ParentLeaveScreen(startOnHistory = false, onBack = onBack)
                    "leave_history" -> ParentLeaveScreen(startOnHistory = true, onBack = onBack)
                    "leave_staff" -> StaffStudentLeaveScreen(onBack)
                    "fees" -> ParentFeesScreen(onBack)   // [2026-12-03]
                    "fee_report" -> FeeReportScreen(onBack)   // [2026-12-03] principal
                    "student360" -> Student360Screen(onBack)   // [2026-12-03] class teacher / principal
                    "certificates" -> ParentCertificatesScreen(onBack)   // [2026-12-03] parent: request + fee status
                    "meetings" -> if (parent) ParentMeetingsScreen(onBack) else StaffMeetingsScreen(onBack)   // [2026-12-03] parent-teacher meetings
                    "chat" -> ChatGroupsScreen(onBack, parent)   // [2026-12-06] class group chat (ChatScreens.kt)
                    else -> SchoolCalendarScreen(parent, onBack)
                }
            }
        }
    }
}
