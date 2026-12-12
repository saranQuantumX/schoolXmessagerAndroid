package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-03] Student 360 (staff app). A class teacher opens the classes they are class teacher of (Standard /
// Section picker when more than one); the principal opens every class. The class screen is an analytics view:
// attendance, exam average, pass %, fee pending, subject averages (weakest highlighted), toppers, and every child
// with their flags (low attendance, fee overdue, below pass, behaviour). Tapping a child opens everything about
// them: insights, attendance month by month, every exam with rank / grade, strong and weak subjects against the
// class average, fees term by term, behaviour notes (teachers add good notes or concerns), homework, details.
// Grade-system schools see grades only. API: /erp/s360/* (backend s360.erp.ts). Same as iOS SXStudent360.swift.

import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.key
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.launch

// MARK: - API models (gson: snake_case → camelCase)

data class S360Classes(val manager: Boolean = false, val categories: List<String> = emptyList(), val sections: List<Sec> = emptyList()) {
    data class Sec(val sectionId: String = "", val standardId: String = "", val name: String = "", val standard: String = "", val section: String = "",
                   val students: Int = 0, val classTeacher: String? = null, val mine: Boolean = false)
}

data class S360Section(
    val section: Info = Info(), val resultSystem: String = "marks", val feesEnabled: Boolean = false, val stats: Stats = Stats(),
    val exam: Exam? = null, val top: List<Top> = emptyList(), val students: List<Kid> = emptyList()
) {
    data class Info(val id: String = "", val name: String = "", val standardId: String = "", val classTeacher: String? = null)
    data class Stats(val students: Int = 0, val attendancePct: Double? = null, val lowAttendance: Int = 0, val feePending: Int? = null, val feeChildren: Int = 0,
                     val examAvgPct: Int? = null, val examAvgGrade: String? = null, val passPct: Int? = null, val needsAttention: Int = 0)
    data class Exam(val id: String = "", val name: String = "", val subjectAvg: List<SubAvg> = emptyList())
    data class SubAvg(val subject: String = "", val avg: Int? = null, val grade: String? = null)
    data class Top(val id: String = "", val name: String = "", val pct: Int = 0, val grade: String? = null)
    data class Kid(
        val id: String = "", val name: String = "", val rollNo: String? = null, val admissionNo: String? = null, val gender: String? = null,
        val attendancePct: Double? = null, @SerializedName("attendance_30") val attendance30: Double? = null,
        val feePending: Int? = null, val feeOverdue: Int? = null, val feeStatus: String? = null,
        val examPct: Int? = null, val grade: String? = null, val rank: Int? = null, val failed: Int = 0,
        val goodNotes: Int = 0, val concernNotes: Int = 0, val flags: List<String> = emptyList()
    )
}

data class S360Student(
    val student: Profile = Profile(), val resultSystem: String = "marks", val categories: List<String> = emptyList(),
    val insights: List<Insight> = emptyList(), val attendance: Att = Att(), val fees: Fees? = null,
    val exams: List<Exam> = emptyList(), val subjects: List<Subj> = emptyList(), val strong: List<String> = emptyList(), val weak: List<String> = emptyList(),
    val behaviour: Behaviour = Behaviour(), val homework: Homework = Homework(), val leave: Leave = Leave(), val concerns: Int = 0
) {
    data class Profile(
        val id: String = "", val name: String = "", val className: String = "", val rollNo: String? = null, val admissionNo: String? = null,
        val dateOfBirth: String? = null, val gender: String? = null, val bloodGroup: String? = null, val fatherName: String? = null, val motherName: String? = null,
        val guardianName: String? = null, val mobile: String? = null, val whatsapp: String? = null, val address: String? = null, val joined: String? = null,
        val type: String? = null, val transport: String? = null, val hostel: String? = null, val house: String? = null, val classTeacher: String? = null
    )
    data class Insight(val tone: String = "good", val text: String = "")
    data class Att(val present: Double = 0.0, val absent: Double = 0.0, val leave: Double = 0.0, val marked: Double = 0.0, val pct: Double? = null,
                   val classPct: Double? = null, val streak: Int = 0, val months: List<Month> = emptyList(), val absences: List<Absence> = emptyList())
    data class Month(val month: String = "", val present: Double = 0.0, val absent: Double = 0.0, val leave: Double = 0.0, val marked: Double = 0.0, val pct: Double? = null)
    data class Absence(val date: String = "", val half: Boolean = false, val note: String? = null)
    data class Fees(val total: Int = 0, val scholarship: Int = 0, val paid: Int = 0, val balance: Int = 0, val overdue: Int = 0, val terms: List<Term> = emptyList(), val lastReceipt: Receipt? = null)
    data class Term(val name: String = "", val year: String = "", val dueDate: String? = null, val toPay: Int = 0, val paid: Int = 0, val balance: Int = 0, val status: String = "")
    data class Receipt(val no: String = "", val date: String? = null, val amount: Int = 0, val mode: String? = null)
    data class Exam(val id: String = "", val name: String = "", val date: String? = null, val pct: Int? = null, val grade: String? = null, val rank: Int? = null, val of: Int = 0,
                    val total: Double? = null, val max: Double? = null, val remark: String? = null, val subjects: List<ExamSub> = emptyList())
    data class ExamSub(val subject: String = "", val marks: JsonElement? = null, val max: Double? = null, val pct: Int? = null, val grade: String? = null, val passed: Boolean? = null, val classAvg: Int? = null)
    data class Subj(val subject: String = "", val avg: Int? = null, val grade: String? = null, val classAvg: Int? = null, val vsClass: Int? = null, val failed: Int = 0)
    data class Behaviour(val good: Int = 0, val concern: Int = 0, val notes: List<Note> = emptyList())
    data class Note(val id: String = "", val kind: String = "good", val category: String = "", val note: String = "", val by: String? = null, val at: String = "", val mine: Boolean = false)
    data class Homework(val given: Int = 0, val done: Int = 0, val pct: Int? = null)
    data class Leave(val requests: Int = 0, val approved: Int = 0)
}

// MARK: - small helpers

private val S360Violet = Color(0xFF6D28D9)
private fun rs(n: Int) = "₹" + java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)
private fun pctText(d: Double?): String = d?.let { if (it % 1.0 == 0.0) "${it.toInt()}%" else String.format(java.util.Locale.US, "%.1f%%", it) } ?: "—"
private fun attColor(p: Double?) = when { p == null -> SX.muted; p >= 90 -> SX.green; p >= 75 -> SX.amber; else -> SX.red }
private fun scoreColor(p: Int?) = when { p == null -> SX.muted; p >= 75 -> SX.green; p >= 50 -> SX.amber; else -> SX.red }
private fun gradeColor(g: String?) = when { g == null -> SX.muted; g.startsWith("A") -> SX.green; g.startsWith("B") -> SX.indigo; g.startsWith("C") -> SX.amber; else -> SX.red }
private fun initials(n: String) = n.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

@Composable
private fun Ring(fraction: Float?, color: Color, size: Dp, stroke: Dp, track: Color = SX.hairline, center: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx(); val d = this.size.minDimension - w
            drawArc(track, -90f, 360f, false, topLeft = Offset(w / 2, w / 2), size = Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
            if (fraction != null && fraction > 0f) drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, topLeft = Offset(w / 2, w / 2), size = Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
        }
        center()
    }
}

@Composable
private fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp, marker: Float? = null) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(SX.hairline)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(height)).background(color))
        if (marker != null) Canvas(Modifier.fillMaxSize()) {
            val x = this.size.width * marker.coerceIn(0f, 1f)
            drawLine(SX.ink, Offset(x, 0f), Offset(x, this.size.height), strokeWidth = 2.dp.toPx())
        }
    }
}

@Composable
private fun Pill(text: String, fg: Color, bg: Color = fg.copy(alpha = 0.12f), icon: ImageVector? = null) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(12.dp)); Spacer(Modifier.width(3.dp)) }
        Text(text, style = SX.caption.copy(color = fg, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp), maxLines = 1)
    }
}

@Composable
private fun Avatar(name: String, color: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.14f)).border(2.dp, color.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
        Text(initials(name), style = SX.headline.copy(color = color, fontSize = (size.value * 0.36f).sp))
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, title: String? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().sxCard(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) Row(verticalAlignment = Alignment.CenterVertically) { Text(title, style = SX.headline, modifier = Modifier.weight(1f)); trailing?.invoke() }
        content()
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }

// MARK: - Root: class list ↔ one child

@Composable
fun Student360Screen(onBack: () -> Unit) {
    var classes by remember { mutableStateOf<S360Classes?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var sectionId by remember { mutableStateOf<String?>(null) }
    var openKid by remember { mutableStateOf<Pair<String, String>?>(null) }   // id + name
    LaunchedEffect(reload) {
        try { val c = FeedApi.s360Classes(FeedSession.schoolId); classes = c; error = null
            if (sectionId == null) sectionId = (c?.sections?.firstOrNull { it.mine } ?: c?.sections?.firstOrNull())?.sectionId
        } catch (e: Exception) { error = e.message }
    }
    // [2026-12-13] tablet / wide (SXSplit): the class on the left, the chosen student on the right; phone unchanged
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val kid = openKid
        if (w >= SXSplit.minWidth) {
            // another class on the left clears the student on the right
            SXSplitPane(w, list = { S360ClassColumn(classes, error, sectionId, kid?.first, onBack, { reload++ }, { sectionId = it; openKid = null }) { id, name -> openKid = id to name } }) {
                if (kid != null) key(kid.first) { S360StudentScreen(kid.first, kid.second, classes?.manager == true, classes?.categories.orEmpty(), onBack = null) }
                else SXSplitPlaceholder(Icons.Filled.Person, "Choose a student", "Tap a student on the left to see their full record here.")
            }
        } else {
            BackHandler(enabled = kid != null) { openKid = null }
            if (kid != null) S360StudentScreen(kid.first, kid.second, classes?.manager == true, classes?.categories.orEmpty()) { openKid = null }
            else S360ClassColumn(classes, error, sectionId, null, onBack, { reload++ }, { sectionId = it }) { id, name -> openKid = id to name }
        }
    }
}

/** The class screen: the whole phone screen, or the left side on a tablet (selected = highlighted student). */
@Composable
private fun S360ClassColumn(c: S360Classes?, error: String?, sectionId: String?, selected: String?, onBack: () -> Unit, onRetry: () -> Unit, onPick: (String) -> Unit, onOpen: (String, String) -> Unit) {
    val sec = c?.sections?.firstOrNull { it.sectionId == sectionId }
    SAScaffold("Student 360", sec?.let { "Class ${it.name}" + (it.classTeacher?.let { t -> " · $t" } ?: "") } ?: (if (c?.manager == true) "Every class" else "My class"), onBack) {
        when {
            c == null && error != null -> SAError(error, onRetry)
            c == null -> Loading()
            c.sections.isEmpty() -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No class yet", style = SX.headline)
                Spacer(Modifier.height(6.dp))
                Text("Student 360 shows the class you are class teacher of. Ask the principal to set you as class teacher (web → Classes).", style = SX.caption, textAlign = TextAlign.Center)
            }
            else -> S360ClassView(c, sectionId, selected, onPick = onPick, onOpen = onOpen)
        }
    }
}

// MARK: - Class (analytics view)

@Composable
private fun S360ClassView(c: S360Classes, sectionId: String?, selected: String?, onPick: (String) -> Unit, onOpen: (String, String) -> Unit) {
    var data by remember(sectionId) { mutableStateOf<S360Section?>(null) }
    var error by remember(sectionId) { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf("all") }
    var sort by remember { mutableStateOf("roll") }
    var search by remember { mutableStateOf("") }
    LaunchedEffect(sectionId, reload) {
        if (sectionId == null) return@LaunchedEffect
        try { data = FeedApi.s360Section(FeedSession.schoolId, sectionId); error = null } catch (e: Exception) { error = e.message }
    }
    val cur = c.sections.firstOrNull { it.sectionId == sectionId }
    val standards = c.sections.map { it.standardId to it.standard }.distinct()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Standard / Section picker (only when there is a choice)
        if (c.sections.size > 1) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (standards.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Standard", style = SX.caption)
                    standards.forEach { (id, name) -> SXChip(name.ifEmpty { "—" }, cur?.standardId == id) { c.sections.firstOrNull { it.standardId == id }?.let { onPick(it.sectionId) } } }
                }
                val secs = c.sections.filter { it.standardId == cur?.standardId }
                if (secs.size > 1 || standards.size <= 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Section", style = SX.caption)
                    (if (standards.size > 1) secs else c.sections).forEach { s -> SXChip(if (standards.size > 1) s.section else s.name, s.sectionId == sectionId, count = s.students) { onPick(s.sectionId) } }
                }
            }
        }
        val d = data
        if (d == null) { item { if (error != null) SAError(error!!) { reload++ } else Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) } }; return@LazyColumn }
        val grades = d.resultSystem == "grades"
        // Hero: the class at a glance
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(SX.indigo, S360Violet))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Class ${d.section.name}", style = SX.title(22).copy(color = Color.White))
                        Text("${d.stats.students} students" + (d.section.classTeacher?.let { " · Class teacher $it" } ?: ""), style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)))
                    }
                    if (d.stats.needsAttention > 0) Pill("${d.stats.needsAttention} need attention", Color.White, Color.White.copy(alpha = 0.18f), Icons.Filled.Warning)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    HeroRing("Attendance", d.stats.attendancePct?.let { (it / 100).toFloat() }, pctText(d.stats.attendancePct))
                    if (grades) HeroRing("Class grade", d.stats.examAvgPct?.let { it / 100f }, d.stats.examAvgGrade ?: "—")
                    else HeroRing("Exam average", d.stats.examAvgPct?.let { it / 100f }, d.stats.examAvgPct?.let { "$it%" } ?: "—")
                    HeroRing("Passed all", d.stats.passPct?.let { it / 100f }, d.stats.passPct?.let { "$it%" } ?: "—")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroStat("Below 75% attendance", "${d.stats.lowAttendance}", Modifier.weight(1f))
                    if (d.feesEnabled) HeroStat("Fee pending · ${d.stats.feeChildren}", rs(d.stats.feePending ?: 0), Modifier.weight(1f))
                }
            }
        }
        // Subjects of the latest exam: where the class is weak
        d.exam?.takeIf { it.subjectAvg.isNotEmpty() }?.let { ex ->
            item {
                val weakest = ex.subjectAvg.filter { it.avg != null }.minByOrNull { it.avg!! }?.subject
                Card(title = "Subjects · ${ex.name}", trailing = { Text(if (grades) "class grade" else "class average", style = SX.caption) }) {
                    ex.subjectAvg.forEach { s ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(s.subject, style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                                if (!grades && s.subject == weakest && ex.subjectAvg.size > 1) { Pill("Weakest", SX.red); Spacer(Modifier.width(6.dp)) }
                                Text(if (grades) s.grade ?: "—" else s.avg?.let { "$it%" } ?: "—", style = SX.captionBold.copy(color = if (grades) gradeColor(s.grade) else scoreColor(s.avg)))
                            }
                            Bar((s.avg ?: 0) / 100f, if (grades) gradeColor(s.grade) else scoreColor(s.avg))
                        }
                    }
                }
            }
        }
        // Toppers
        if (d.top.isNotEmpty()) item {
            Card(title = "Top of the class") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.top.forEachIndexed { i, t ->
                        val medal = listOf(Color(0xFFE5A50A), Color(0xFF9CA3AF), Color(0xFFB45309))[i.coerceAtMost(2)]
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(medal.copy(alpha = 0.1f)).clickable { onOpen(t.id, t.name) }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.EmojiEvents, null, tint = medal, modifier = Modifier.size(22.dp))
                            Text(t.name, style = SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${t.pct}%", style = SX.headline.copy(color = medal))
                        }
                    }
                }
            }
        }
        // Filters + search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = SX.muted, modifier = Modifier.size(20.dp))
                    androidx.compose.foundation.text.BasicTextField(search, { search = it }, singleLine = true, textStyle = SX.body,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 12.dp),
                        decorationBox = { inner -> if (search.isEmpty()) Text("Find a student", style = SX.body.copy(color = SX.muted)); inner() })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SXChip("All", filter == "all", count = d.students.size) { filter = "all" }
                    SXChip("Needs attention", filter == "flag", count = d.stats.needsAttention) { filter = "flag" }
                    SXChip("Low attendance", filter == "att", count = d.stats.lowAttendance) { filter = "att" }
                    if (d.feesEnabled) SXChip("Fee due", filter == "fee", count = d.stats.feeChildren) { filter = "fee" }
                    if (!grades && d.exam != null) SXChip("Below pass", filter == "fail", count = d.students.count { it.failed > 0 }) { filter = "fail" }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sort", style = SX.caption)
                    SXChip("Roll no.", sort == "roll") { sort = "roll" }
                    if (!grades && d.exam != null) SXChip("Rank", sort == "rank") { sort = "rank" }
                    SXChip("Attendance", sort == "att") { sort = "att" }
                }
            }
        }
        var list = d.students.filter { k ->
            (search.isBlank() || k.name.contains(search, true) || (k.rollNo ?: "").contains(search)) && when (filter) {
                "flag" -> k.flags.isNotEmpty(); "att" -> (k.attendancePct ?: 100.0) < 75; "fee" -> (k.feePending ?: 0) > 0; "fail" -> k.failed > 0; else -> true
            }
        }
        list = when (sort) { "rank" -> list.sortedBy { it.rank ?: 9999 }; "att" -> list.sortedBy { it.attendancePct ?: 101.0 }; else -> list }
        if (list.isEmpty()) item { Text("No student here.", style = SX.caption, modifier = Modifier.padding(8.dp)) }
        items(list, key = { it.id }) { k -> KidRow(k, grades, d.feesEnabled, k.id == selected) { onOpen(k.id, k.name) } }
    }
}

@Composable
private fun HeroRing(label: String, fraction: Float?, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(fraction, Color.White, 74.dp, 7.dp, track = Color.White.copy(alpha = 0.22f)) { Text(value, style = SX.headline.copy(color = Color.White, fontSize = 15.sp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = SX.caption.copy(color = Color.White.copy(alpha = 0.9f)))
    }
}

@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, style = SX.headline.copy(color = Color.White))
        Text(label, style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KidRow(k: S360Section.Kid, grades: Boolean, fees: Boolean, on: Boolean, onClick: () -> Unit) {
    val tone = when { k.flags.size >= 2 -> SX.red; k.flags.isNotEmpty() -> SX.amber; else -> SX.green }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) SX.tint else Color.White)
        .border(1.5.dp, if (on) SX.indigo.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(18.dp))
        .clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(k.name, tone)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(k.name, style = SX.headline.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(k.rollNo?.let { "Roll $it" }, k.admissionNo?.let { "Adm $it" }).joinToString(" · ").ifEmpty { " " }, style = SX.caption)
            if (k.flags.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                k.flags.forEach { Pill(it, if (it.startsWith("Fee") || it.startsWith("Below")) SX.red else SX.amber) }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (k.grade != null) Pill(k.grade, gradeColor(k.grade))
                if (!grades && k.rank != null) Text("#${k.rank}", style = SX.captionBold)
            }
            Text(pctText(k.attendancePct), style = SX.captionBold.copy(color = attColor(k.attendancePct)))
            if (fees && k.feeStatus != null) Text(when (k.feeStatus) { "paid" -> "Fee paid"; "overdue" -> "Overdue"; else -> rs(k.feePending ?: 0) },
                style = SX.caption.copy(fontSize = 11.sp, color = when (k.feeStatus) { "paid" -> SX.green; "overdue" -> SX.red; else -> SX.amber }))
        }
    }
}

// MARK: - One child

@Composable
private fun S360StudentScreen(id: String, name: String, manager: Boolean, categories: List<String>, onBack: (() -> Unit)?) {
    var data by remember { mutableStateOf<S360Student?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var tab by remember { mutableStateOf("exams") }
    var adding by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(id, reload) { try { data = FeedApi.s360Student(FeedSession.schoolId, id); error = null } catch (e: Exception) { error = e.message } }
    SAScaffold(name, data?.student?.className?.let { "Class $it" }, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> Loading()
            else -> {
                val grades = d.resultSystem == "grades"
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { ProfileHeader(d) }
                    item { KpiGrid(d, grades) }
                    if (d.insights.isNotEmpty()) item {
                        Card(title = "What stands out") {
                            d.insights.forEach { i ->
                                val (ic, col) = when (i.tone) { "bad" -> Icons.Filled.Warning to SX.red; "warn" -> Icons.Filled.TrendingDown to SX.amber; else -> Icons.Filled.TrendingUp to SX.green }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(col.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(ic, null, tint = col, modifier = Modifier.size(17.dp)) }
                                    Spacer(Modifier.width(10.dp))
                                    Text(i.text, style = SX.body.copy(fontSize = 14.sp))
                                }
                            }
                        }
                    }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("exams" to "Exams", "attendance" to "Attendance", "fees" to "Fees", "behaviour" to "Behaviour", "details" to "Details").forEach { (k, t) -> SXChip(t, tab == k) { tab = k } }
                        }
                    }
                    when (tab) {
                        "exams" -> examsTab(d, grades)
                        "attendance" -> attendanceTab(d)
                        "fees" -> feesTab(d)
                        "behaviour" -> behaviourTab(d, manager, onAdd = { adding = true }, onDelete = { nid ->
                            scope.launch { try { FeedApi.s360DeleteNote(FeedSession.schoolId, nid); reload++ } catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() } }
                        })
                        else -> detailsTab(d)
                    }
                }
                if (adding) NoteDialog(d.categories.ifEmpty { categories }, onDismiss = { adding = false }) { kind, cat, text ->
                    try { FeedApi.s360AddNote(FeedSession.schoolId, id, kind, cat, text); adding = false; tab = "behaviour"; reload++
                        android.widget.Toast.makeText(ctx, if (kind == "good") "Good note added" else "Concern noted", android.widget.Toast.LENGTH_SHORT).show(); null
                    } catch (e: Exception) { e.message }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeader(d: S360Student) {
    val s = d.student
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(SX.indigo, S360Violet))).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Text(initials(s.name), style = SX.title(22).copy(color = Color.White))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(s.name, style = SX.title(20).copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull("Class ${s.className}", s.rollNo?.let { "Roll $it" }, s.admissionNo?.let { "Adm $it" }).joinToString(" · "), style = SX.caption.copy(color = Color.White.copy(alpha = 0.9f)))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                s.type?.let { Pill(it, Color.White, Color.White.copy(alpha = 0.18f)) }
                s.transport?.let { Pill(it, Color.White, Color.White.copy(alpha = 0.18f)) }
                s.house?.takeIf { it.isNotBlank() }?.let { Pill("$it house", Color.White, Color.White.copy(alpha = 0.18f)) }
            }
        }
    }
}

@Composable
private fun KpiGrid(d: S360Student, grades: Boolean) {
    val last = d.exams.lastOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi("Attendance", Modifier.weight(1f)) {
                Ring(d.attendance.pct?.let { (it / 100).toFloat() }, attColor(d.attendance.pct), 58.dp, 6.dp) { Text(pctText(d.attendance.pct), style = SX.captionBold.copy(fontSize = 12.sp)) }
                Spacer(Modifier.width(10.dp))
                Column { Text(d.attendance.classPct?.let { "Class ${pctText(it)}" } ?: "", style = SX.caption); Text("${fmtDays(d.attendance.absent)} absent", style = SX.caption) }
            }
            Kpi(last?.name ?: "Exams", Modifier.weight(1f)) {
                if (last == null) Text("No marks yet", style = SX.caption)
                else Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(last.grade ?: "—", style = SX.title(26).copy(color = gradeColor(last.grade)))
                        if (!grades && last.pct != null) Text("  ${last.pct}%", style = SX.captionBold)
                    }
                    Text(if (!grades && last.rank != null) "Rank ${last.rank} of ${last.of}" else "${last.subjects.size} subjects", style = SX.caption)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi("Fees", Modifier.weight(1f)) {
                val f = d.fees
                if (f == null) Text("Not used", style = SX.caption)
                else Column(Modifier.fillMaxWidth()) {
                    Text(if (f.balance <= 0) "Paid" else rs(f.balance), style = SX.title(20).copy(color = if (f.balance <= 0) SX.green else if (f.overdue > 0) SX.red else SX.amber))
                    Text(if (f.balance <= 0) "Nothing due" else if (f.overdue > 0) "${rs(f.overdue)} overdue" else "still to pay", style = SX.caption)
                    Spacer(Modifier.height(4.dp))
                    val toPay = f.total - f.scholarship
                    Bar(if (toPay > 0) f.paid.toFloat() / toPay else 1f, SX.green, height = 6.dp)
                }
            }
            Kpi("Behaviour", Modifier.weight(1f)) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("👍 ${d.behaviour.good}", style = SX.title(18).copy(color = SX.green))
                        Text("⚠️ ${d.behaviour.concern}", style = SX.title(18).copy(color = if (d.behaviour.concern > 0) SX.red else SX.muted))
                    }
                    Text(d.homework.pct?.let { "Homework done $it%" } ?: "Good notes · concerns", style = SX.caption)
                }
            }
        }
    }
}
private fun fmtDays(d: Double) = if (d % 1.0 == 0.0) "${d.toInt()} day${if (d == 1.0) "" else "s"}" else "$d days"

@Composable
private fun Kpi(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.height(118.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

// MARK: tabs (LazyListScope extensions)

private fun androidx.compose.foundation.lazy.LazyListScope.examsTab(d: S360Student, grades: Boolean) {
    if (d.exams.isEmpty()) { item { Card { Text("No exam marks yet this year.", style = SX.caption) } }; return }
    // trend across exams
    if (d.exams.size >= 2) item {
        Card(title = if (grades) "Progress" else "Progress (% in each exam)") {
            val pts = d.exams.map { (it.pct ?: gradeMid(it.grade)) / 100f }
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                val w = size.width; val h = size.height; val step = if (pts.size > 1) w / (pts.size - 1) else w
                listOf(0.25f, 0.5f, 0.75f).forEach { g -> drawLine(SX.hairline, Offset(0f, h * (1 - g)), Offset(w, h * (1 - g)), strokeWidth = 1.dp.toPx()) }
                val p = pts.mapIndexed { i, v -> Offset(step * i, h - v.coerceIn(0f, 1f) * (h - 12.dp.toPx()) - 6.dp.toPx()) }
                for (i in 0 until p.size - 1) drawLine(SX.indigo, p[i], p[i + 1], strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                p.forEach { drawCircle(Color.White, 6.dp.toPx(), it); drawCircle(SX.indigo, 4.dp.toPx(), it) }
            }
            Row(Modifier.fillMaxWidth()) {
                d.exams.forEachIndexed { i, e ->
                    Column(Modifier.weight(1f), horizontalAlignment = when (i) { 0 -> Alignment.Start; d.exams.size - 1 -> Alignment.End; else -> Alignment.CenterHorizontally }) {
                        Text(if (grades) e.grade ?: "—" else "${e.pct ?: 0}%", style = SX.captionBold.copy(color = if (grades) gradeColor(e.grade) else scoreColor(e.pct)))
                        Text(e.name, style = SX.caption.copy(fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    // strengths and weak spots
    if (d.strong.isNotEmpty() || d.weak.isNotEmpty()) item {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(SX.greenBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.TrendingUp, null, tint = SX.green, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Strong in", style = SX.captionBold.copy(color = SX.green)) }
                Text(d.strong.joinToString(", ").ifEmpty { "—" }, style = SX.headline.copy(fontSize = 15.sp))
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(SX.redBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.TrendingDown, null, tint = SX.red, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Needs help in", style = SX.captionBold.copy(color = SX.red)) }
                Text(d.weak.joinToString(", ").ifEmpty { "—" }, style = SX.headline.copy(fontSize = 15.sp))
            }
        }
    }
    // each subject against the class
    if (d.subjects.isNotEmpty()) item {
        Card(title = "Subjects this year", trailing = { if (!grades) Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(2.dp).height(12.dp).background(SX.ink)); Text(" class avg", style = SX.caption) } }) {
            d.subjects.forEach { s ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.subject, style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                        if (!grades && s.vsClass != null) Text((if (s.vsClass >= 0) "+" else "") + "${s.vsClass} vs class  ", style = SX.caption.copy(color = if (s.vsClass >= 0) SX.green else SX.red))
                        Text(if (grades) s.grade ?: "—" else s.avg?.let { "$it%" } ?: "—", style = SX.captionBold.copy(color = if (grades) gradeColor(s.grade) else scoreColor(s.avg)))
                    }
                    if (!grades) Bar((s.avg ?: 0) / 100f, scoreColor(s.avg), height = 10.dp, marker = s.classAvg?.let { it / 100f })
                }
            }
        }
    }
    // every exam, newest first
    items(d.exams.reversed(), key = { "ex_" + it.id }) { e ->
        Card(title = e.name, trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!grades && e.rank != null) Pill("Rank ${e.rank}/${e.of}", SX.indigo)
                Pill(e.grade ?: "—", gradeColor(e.grade))
            }
        }) {
            if (!grades && e.total != null && e.max != null) Text("${fmtNum(e.total)} / ${fmtNum(e.max)} · ${e.pct ?: 0}%", style = SX.caption)
            e.subjects.forEach { s ->
                val marks = s.marks?.let { if (it.isJsonPrimitive && it.asJsonPrimitive.isNumber) fmtNum(it.asDouble) else it.asString } ?: "—"
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.subject, style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                    if (!grades) Text(if (s.max != null) "$marks / ${fmtNum(s.max)}" else marks, style = SX.captionBold.copy(color = if (s.passed == false) SX.red else SX.ink))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterEnd) { Text(s.grade ?: "—", style = SX.captionBold.copy(color = gradeColor(s.grade))) }
                }
            }
            e.remark?.takeIf { it.isNotBlank() }?.let { Text("“$it”", style = SX.caption) }
        }
    }
}
private fun gradeMid(g: String?) = when (g) { "A1" -> 95; "A2" -> 85; "B1" -> 75; "B2" -> 65; "C1" -> 55; "C2" -> 45; "D" -> 37; "E" -> 25; else -> 0 }
private fun fmtNum(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else d.toString()

private fun androidx.compose.foundation.lazy.LazyListScope.attendanceTab(d: S360Student) {
    val a = d.attendance
    item {
        Card(title = "This year") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(a.pct?.let { (it / 100).toFloat() }, attColor(a.pct), 96.dp, 10.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(pctText(a.pct), style = SX.title(18).copy(color = attColor(a.pct))); Text("present", style = SX.caption.copy(fontSize = 10.sp)) }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AttLine("Present", fmtDays(a.present), SX.green)
                    AttLine("Absent", fmtDays(a.absent), SX.red)
                    AttLine("Leave", fmtDays(a.leave), SX.amber)
                    a.classPct?.let { Text("Class average ${pctText(it)}", style = SX.caption) }
                    if (a.streak >= 3) Pill("Present ${a.streak} days in a row", SX.green, icon = Icons.Filled.CheckCircle)
                }
            }
        }
    }
    if (a.months.isNotEmpty()) item {
        Card(title = "Month by month") {
            Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                a.months.forEach { m ->
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Text(m.pct?.let { "${it.toInt()}" } ?: "", style = SX.caption.copy(fontSize = 10.sp, color = attColor(m.pct)))
                        Spacer(Modifier.height(2.dp))
                        val f = ((m.pct ?: 0.0) / 100).toFloat().coerceIn(0.04f, 1f)
                        Box(Modifier.fillMaxWidth().fillMaxHeight(f * 0.78f).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(attColor(m.pct)))
                        Spacer(Modifier.height(4.dp))
                        Text(SAFmt.fmt(m.month + "-01", "MMM"), style = SX.caption.copy(fontSize = 10.sp))
                    }
                }
            }
        }
    }
    item {
        Card(title = "Recent absences") {
            if (a.absences.isEmpty()) Text("No absence this year.", style = SX.caption)
            a.absences.forEach { x ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SX.red)); Spacer(Modifier.width(10.dp))
                    Text(SAFmt.fmt(x.date, "EEE, d MMM"), style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                    Text(listOfNotNull(if (x.half) "Half day" else null, x.note).joinToString(" · "), style = SX.caption)
                }
            }
        }
    }
}
@Composable
private fun AttLine(label: String, value: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(8.dp))
    Text(label, style = SX.caption, modifier = Modifier.width(60.dp)); Text(value, style = SX.captionBold)
}

private fun androidx.compose.foundation.lazy.LazyListScope.feesTab(d: S360Student) {
    val f = d.fees
    if (f == null) { item { Card { Text("Your school does not use the fee module.", style = SX.caption) } }; return }
    item {
        Card(title = "Fees") {
            val toPay = f.total - f.scholarship
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeeBox("To pay", rs(toPay), SX.ink, Modifier.weight(1f)); FeeBox("Paid", rs(f.paid), SX.green, Modifier.weight(1f))
                FeeBox("Balance", rs(f.balance.coerceAtLeast(0)), if (f.balance > 0) SX.red else SX.green, Modifier.weight(1f))
            }
            Bar(if (toPay > 0) f.paid.toFloat() / toPay else 1f, SX.green, height = 10.dp)
            if (f.scholarship > 0) Text("Scholarship ${rs(f.scholarship)} (paid by the sponsor)", style = SX.caption)
            if (f.overdue > 0) Pill("${rs(f.overdue)} is past its due date", SX.red, icon = Icons.Filled.Warning)
        }
    }
    if (f.terms.isNotEmpty()) item {
        Card(title = "Term by term") {
            f.terms.forEach { t ->
                val (label, col) = when (t.status) { "paid" -> "Paid" to SX.green; "carried" -> "Carried" to SX.muted; "overdue" -> "Overdue" to SX.red; "partial" -> "Part paid" to SX.amber; else -> "Due" to SX.indigo }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.name + if (t.year.isNotEmpty()) " · ${t.year}" else "", style = SX.body.copy(fontSize = 14.sp))
                        Text(listOfNotNull(t.dueDate?.let { "Due ${SAFmt.fmt(it, "d MMM")}" }, "${rs(t.paid)} of ${rs(t.toPay)}").joinToString(" · "), style = SX.caption)
                    }
                    Pill(if (t.balance > 0 && t.status != "carried") "$label · ${rs(t.balance)}" else label, col)
                }
            }
        }
    }
    f.lastReceipt?.let { r -> item { Card(title = "Last receipt") { Text("${r.no} · ${rs(r.amount)}" + (r.mode?.let { " · $it" } ?: "") + (r.date?.let { " · ${SAFmt.fmt(it, "d MMM yyyy")}" } ?: ""), style = SX.body.copy(fontSize = 14.sp)) } } }
}
@Composable
private fun FeeBox(label: String, value: String, color: Color, modifier: Modifier) =
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(SX.canvas).padding(10.dp)) { Text(label, style = SX.caption); Text(value, style = SX.headline.copy(color = color, fontSize = 15.sp), maxLines = 1) }

private fun androidx.compose.foundation.lazy.LazyListScope.behaviourTab(d: S360Student, manager: Boolean, onAdd: () -> Unit, onDelete: (String) -> Unit) {
    item {
        Card(title = "Behaviour", trailing = {
            Row(Modifier.clip(RoundedCornerShape(50)).background(SX.indigo).clickable(onClick = onAdd).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(16.dp)); Text(" Add note", style = SX.captionBold.copy(color = Color.White))
            }
        }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeeBox("Good notes", "${d.behaviour.good}", SX.green, Modifier.weight(1f))
                FeeBox("Concerns", "${d.behaviour.concern}", if (d.behaviour.concern > 0) SX.red else SX.muted, Modifier.weight(1f))
                FeeBox("Leave", "${d.leave.approved}/${d.leave.requests}", SX.ink, Modifier.weight(1f))
            }
            if (d.homework.given > 0) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row { Text("Homework ticked done", style = SX.caption, modifier = Modifier.weight(1f)); Text("${d.homework.done} of ${d.homework.given}", style = SX.captionBold) }
                Bar(d.homework.done.toFloat() / d.homework.given, scoreColor(d.homework.pct))
            }
            if (d.concerns > 0) Text("Parents raised ${d.concerns} concern${if (d.concerns == 1) "" else "s"} this year.", style = SX.caption)
        }
    }
    if (d.behaviour.notes.isEmpty()) item { Card { Text("No notes yet. Add a good note when the child does well, or a concern to keep track.", style = SX.caption) } }
    items(d.behaviour.notes, key = { "n_" + it.id }) { n ->
        val good = n.kind == "good"; val col = if (good) SX.green else SX.red
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
            Box(Modifier.width(4.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(col)); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Pill(if (good) "Good" else "Concern", col); Text(n.category, style = SX.captionBold) }
                Text(n.note, style = SX.body.copy(fontSize = 14.sp))
                Text(listOfNotNull(n.by, SAFmt.fmt(n.at.take(10), "d MMM yyyy")).joinToString(" · "), style = SX.caption)
            }
            if (n.mine || manager) Icon(Icons.Filled.Delete, "Remove", tint = SX.muted, modifier = Modifier.size(20.dp).clickable { onDelete(n.id) })
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.detailsTab(d: S360Student) {
    val s = d.student
    item {
        Card(title = "Details") {
            listOf("Date of birth" to s.dateOfBirth?.let { SAFmt.fmt(it, "d MMM yyyy") }, "Gender" to s.gender, "Blood group" to s.bloodGroup, "Father" to s.fatherName, "Mother" to s.motherName,
                "Guardian" to s.guardianName, "Mobile" to s.mobile, "WhatsApp" to s.whatsapp, "Address" to s.address, "Joined" to s.joined?.let { SAFmt.fmt(it, "d MMM yyyy") },
                "Type" to s.type, "Transport" to s.transport, "Hostel" to s.hostel, "House" to s.house, "Class teacher" to s.classTeacher)
                .filter { !it.second.isNullOrBlank() }.forEach { (k, v) ->
                    Row { Text(k, style = SX.caption, modifier = Modifier.width(110.dp)); Text(v!!, style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f)) }
                }
        }
    }
}

// MARK: - add a behaviour note

@Composable
private fun NoteDialog(categories: List<String>, onDismiss: () -> Unit, onSave: suspend (String, String, String) -> String?) {
    var kind by remember { mutableStateOf("good") }
    var cat by remember { mutableStateOf(categories.firstOrNull() ?: "General") }
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Behaviour note", style = SX.headline) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.canvas).padding(4.dp)) {
                    listOf("good" to "👍 Good", "concern" to "⚠️ Concern").forEach { (k, t) ->
                        val on = kind == k; val col = if (k == "good") SX.green else SX.red
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Color.White else Color.Transparent).clickable { kind = k }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                            Text(t, style = SX.captionBold.copy(color = if (on) col else SX.muted, fontSize = 14.sp))
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { categories.forEach { c -> SXChip(c, cat == c) { cat = c } } }
                OutlinedTextField(text, { if (it.length <= 500) text = it }, placeholder = { Text(if (kind == "good") "e.g. Helped a classmate with maths" else "e.g. Late to class three times this week") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                err?.let { Text(it, style = SX.caption.copy(color = SX.red)) }
            }
        },
        confirmButton = { TextButton(enabled = text.trim().length >= 3 && !saving, onClick = { saving = true; scope.launch { err = onSave(kind, cat, text.trim()); saving = false } }) { Text(if (saving) "Saving…" else "Save", color = SX.indigo, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
