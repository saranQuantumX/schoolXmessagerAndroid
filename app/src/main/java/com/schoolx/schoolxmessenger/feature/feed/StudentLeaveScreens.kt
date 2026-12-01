package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-28] Student leave (same screens as iOS StudentLeaveViews.swift)
//   Parent: "Leave Request" (apply) and "Leave History" (every request with its status and the teacher's remark)
//           GET /parent/leaves, POST /parent/leaves, POST /parent/leaves/:id/cancel
//   Staff:  "Student Leave" inbox of the classes they are class teacher of (principal / office: every class).
//           Each request opens with the child's leave this year, attendance % and exam marks %, then Accept / Reject.
//           GET /staff/leave-inbox, GET /staff/leave-inbox/:id, POST /staff/leave-inbox/:id/decision
//   Take Attendance shows a leave request for that day with Accept / Reject (AttendanceScreens.kt).

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MarkEmailUnread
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.launch
import java.util.Calendar

// MARK: - Models (snake_case from the server; FeedApi.gson maps them)

data class SLLeave(
    val id: String = "", val from: String = "", val to: String = "", val fromSession: String? = null, val toSession: String? = null,
    val days: Double = 1.0, val halfDay: String? = null, val type: String = "", val reason: String = "", val status: String = "pending",
    val decidedBy: String? = null, val remark: String? = null, val appliedAt: String? = null,
    // staff lists carry the child
    val studentId: String? = null, val name: String? = null, val roll: String? = null, @SerializedName("class") val className: String? = null,
    val canDecide: Boolean? = null
)
data class SLParentData(
    val studentId: String = "", val name: String = "", @SerializedName("class") val className: String = "", val classTeacher: String? = null,
    val types: List<String> = emptyList(), val counts: Counts = Counts(), val approvedDays: Double = 0.0, val items: List<SLLeave> = emptyList()
) { data class Counts(val pending: Int = 0, val approved: Int = 0, val rejected: Int = 0, val cancelled: Int = 0) }
data class SLInbox(val pending: Int = 0, val isManager: Boolean? = null, val classTeacherOf: List<String>? = null, val items: List<SLLeave> = emptyList())
data class SLDetail(
    val id: String = "", val from: String = "", val to: String = "", val days: Double = 1.0, val halfDay: String? = null, val type: String = "",
    val reason: String = "", val status: String = "pending", val decidedBy: String? = null, val remark: String? = null, val appliedAt: String? = null,
    val name: String? = null, val roll: String? = null, @SerializedName("class") val className: String? = null, val parent: String? = null,
    val canDecide: Boolean = false, val insights: Insights = Insights()
) {
    data class Insights(val since: String? = null, val year: String? = null, val attendance: Attendance = Attendance(), val leaves: Leaves = Leaves(), val marks: Marks = Marks())
    data class Attendance(val percent: Double = 0.0, val present: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val late: Int = 0)
    data class Leaves(val approved: Int = 0, val approvedDays: Double = 0.0, val rejected: Int = 0, val pending: Int = 0, val recent: List<SLLeave> = emptyList())
    data class Exam(val name: String = "", val percent: Double = 0.0, val absentPapers: Int = 0)
    data class Marks(val average: Double? = null, val exams: List<Exam> = emptyList())
}

// MARK: - Formatting

object SLFmt {
    fun days(d: Double) = "${SAFmt.num(d)} day${if (d == 1.0) "" else "s"}"
    fun range(from: String, to: String, halfDay: String?): String {
        val a = SAFmt.fmt(from, "EEE, d MMM")
        if (from == to) return halfDay?.let { "$a · ${if (it == "forenoon") "forenoon" else "afternoon"} only" } ?: a
        return "$a – ${SAFmt.fmt(to, "EEE, d MMM")}"
    }
    fun status(s: String): Triple<String, Color, Color> = when (s) {
        "approved" -> Triple("Approved", SX.green, SX.greenBg)
        "rejected" -> Triple("Rejected", SX.red, SX.redBg)
        "cancelled" -> Triple("Withdrawn", SX.muted, SX.hairline)
        else -> Triple("Waiting", SX.amber, SX.amberBg)
    }
    fun ago(iso: String?): String {
        val d = iso?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: return ""
        val mins = (System.currentTimeMillis() - d) / 60000
        return when { mins < 1 -> "just now"; mins < 60 -> "$mins min ago"; mins < 1440 -> "${mins / 60} h ago"; mins < 2880 -> "yesterday"; else -> "${mins / 1440} days ago" }
    }
}

@Composable
fun SLStatusChip(status: String) {
    val (t, fg, bg) = SLFmt.status(status)
    Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 4.dp))
}

@Composable
private fun SLSegment(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(13.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) SX.indigo else Color.Transparent).clickable { onSelect(key) }
                .semantics { contentDescription = label + if (on) ", selected" else "" }, contentAlignment = Alignment.Center) {
                Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else SX.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SLCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun SLButton(text: String, color: Color, modifier: Modifier = Modifier, busy: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(13.dp)).background(if (enabled) color else color.copy(alpha = 0.4f)).clickable(enabled = enabled && !busy, onClick = onClick), contentAlignment = Alignment.Center) {
        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

// MARK: - Parent: apply + history

@Composable
fun ParentLeaveScreen(startOnHistory: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(if (startOnHistory) "history" else "apply") }
    var data by remember { mutableStateOf<SLParentData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var type by remember { mutableStateOf("Sick leave") }
    var span by remember { mutableStateOf("one") }
    var half by remember { mutableStateOf("forenoon") }
    var from by remember { mutableStateOf(SAFmt.today()) }
    var to by remember { mutableStateOf(SAFmt.today()) }
    var reason by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var sentTo by remember { mutableStateOf<String?>(null) }
    var withdraw by remember { mutableStateOf<SLLeave?>(null) }

    fun load() = scope.launch {
        try { val d = FeedApi.parentLeaves(FeedSession.studentId); data = d; error = null; if (type !in d.types && d.types.isNotEmpty()) type = d.types.first() }
        catch (e: Exception) { error = e.message }
    }
    LaunchedEffect(Unit) { load() }

    fun pickDate(current: String, minDays: Int, onPick: (String) -> Unit) {
        val c = Calendar.getInstance().apply { time = SAFmt.date(current) ?: time }
        val d = DatePickerDialog(ctx, { _, y, m, day -> onPick(String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, day)) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
        d.datePicker.minDate = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, minDays) }.timeInMillis
        d.datePicker.maxDate = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 90) }.timeInMillis
        d.show()
    }
    val endDate = if (span == "many") maxOf(to, from) else from
    val nDays: Double = when (span) {
        "half" -> 0.5
        "many" -> ((SAFmt.date(endDate)!!.time - SAFmt.date(from)!!.time) / 86_400_000L + 1).toDouble()
        else -> 1.0
    }

    SAScaffold(if (tab == "apply") "Leave request" else "Leave history",
        listOfNotNull(FeedSession.childName.ifEmpty { null }, FeedSession.childClass.ifEmpty { null }, data?.classTeacher?.let { "Class teacher: $it" }).joinToString(" · "), onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SLSegment(listOf("apply" to "Apply", "history" to "History${data?.items?.takeIf { it.isNotEmpty() }?.let { " (${it.size})" } ?: ""}"), tab) { tab = it }
            if (tab == "apply") {
                SLCard {
                    Text("Type of leave", style = SX.headline)
                    val types = data?.types?.takeIf { it.isNotEmpty() } ?: listOf("Sick leave", "Family function", "Personal", "Travel", "Medical appointment", "Other")
                    types.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { t ->
                                val on = t == type
                                Box(Modifier.weight(1f).heightIn(min = 38.dp).clip(CircleShape).background(if (on) SX.indigo else SX.canvas).clickable { type = t }
                                    .semantics { contentDescription = t + if (on) ", selected" else "" }, contentAlignment = Alignment.Center) {
                                    Text(t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else SX.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 8.dp))
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                SLCard {
                    Text("How long", style = SX.headline)
                    SLSegment(listOf("one" to "One day", "half" to "Half day", "many" to "Several days"), span) { span = it }
                    DateRow(if (span == "many") "From" else "Date", from) { pickDate(from, -7) { from = it; if (to < it) to = it } }
                    if (span == "many") DateRow("To", endDate) { pickDate(endDate, -7) { to = maxOf(it, from) } }
                    if (span == "half") SLSegment(listOf("forenoon" to "Forenoon (morning)", "afternoon" to "Afternoon"), half) { half = it }
                }
                SLCard {
                    Text("Reason", style = SX.headline)
                    OutlinedTextField(reason, { reason = it.take(500) }, Modifier.fillMaxWidth().heightIn(min = 100.dp), placeholder = { Text("e.g. Fever, the doctor advised two days’ rest") })
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.tint).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CalendarMonth, null, tint = SX.indigo); Spacer(Modifier.width(8.dp))
                    Text("${SLFmt.days(nDays)} · ${SLFmt.range(from, endDate, if (span == "half") half else null)}", style = SX.captionBold)
                }
                formError?.let { Text(it, style = SX.caption.copy(color = SX.red)) }
                SLButton("Send to class teacher", SX.indigo, Modifier.fillMaxWidth(), busy = sending, enabled = reason.trim().length >= 3) {
                    sending = true; formError = null
                    scope.launch {
                        try {
                            FeedApi.applyLeave(mapOf("student_id" to FeedSession.studentId, "from" to from, "to" to endDate,
                                "from_session" to if (span == "half" && half == "afternoon") "afternoon" else "full",
                                "to_session" to if (span == "half" && half == "forenoon") "forenoon" else "full",
                                "type" to type, "reason" to reason.trim()))
                            reason = ""; sentTo = data?.classTeacher ?: "The class teacher"; load()
                        } catch (e: Exception) { formError = e.message }
                        finally { sending = false }
                    }
                }
            } else {
                val d = data
                when {
                    d == null && error != null -> SAError(error!!) { load() }
                    d == null -> Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("${d.counts.approved}", "Approved", SLFmt.days(d.approvedDays), SX.green, SX.greenBg, Modifier.weight(1f))
                            StatTile("${d.counts.pending}", "Waiting", null, SX.amber, SX.amberBg, Modifier.weight(1f))
                            StatTile("${d.counts.rejected}", "Rejected", null, SX.red, SX.redBg, Modifier.weight(1f))
                        }
                        if (d.items.isEmpty()) {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("No leave yet", style = SX.headline)
                                Text("Leave you apply for appears here with the class teacher’s answer.", style = SX.caption, textAlign = TextAlign.Center)
                                TextButton(onClick = { tab = "apply" }) { Text("Apply for leave", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
                            }
                        } else d.items.forEach { l -> HistoryCard(l) { withdraw = l } }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    sentTo?.let { who ->
        AlertDialog(onDismissRequest = { sentTo = null; tab = "history" }, title = { Text("Leave request sent") },
            text = { Text("$who will accept or reject it. You will get a notification.") },
            confirmButton = { TextButton(onClick = { sentTo = null; tab = "history" }) { Text("OK") } }, containerColor = Color.White)
    }
    withdraw?.let { l ->
        AlertDialog(onDismissRequest = { withdraw = null }, title = { Text("Withdraw this leave request?") },
            text = { Text(SLFmt.range(l.from, l.to, l.halfDay)) },
            confirmButton = { TextButton(onClick = { withdraw = null; scope.launch { try { FeedApi.cancelLeave(l.id); load() } catch (e: Exception) { error = e.message } } }) { Text("Withdraw", color = SX.red) } },
            dismissButton = { TextButton(onClick = { withdraw = null }) { Text("Keep") } }, containerColor = Color.White)
    }
}

@Composable
private fun DateRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.canvas).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = SX.body, modifier = Modifier.weight(1f))
        Text(SAFmt.fmt(value, "EEE, d MMM yyyy"), fontWeight = FontWeight.SemiBold, color = SX.indigo)
    }
}

@Composable
private fun StatTile(n: String, label: String, sub: String?, fg: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(n, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = fg)
        Text(label, style = SX.caption.copy(color = SX.ink.copy(alpha = 0.75f)))
        if (sub != null) Text(sub, fontSize = 11.sp, color = SX.muted)
    }
}

@Composable
private fun HistoryCard(l: SLLeave, onWithdraw: () -> Unit) {
    SLCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(SLFmt.range(l.from, l.to, l.halfDay), style = SX.headline)
                Text("${SLFmt.days(l.days)} · ${l.type}", style = SX.caption)
            }
            SLStatusChip(l.status)
        }
        Text(l.reason, style = SX.body)
        if (l.status == "approved" || l.status == "rejected") {
            val (_, fg, bg) = SLFmt.status(l.status)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg.copy(alpha = 0.6f)).padding(10.dp)) {
                Text("${if (l.status == "approved") "Approved" else "Rejected"} by ${l.decidedBy ?: "the school"}", style = SX.captionBold.copy(color = fg))
                if (!l.remark.isNullOrBlank()) Text("“${l.remark}”", style = SX.caption)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Applied ${SLFmt.ago(l.appliedAt)}", fontSize = 11.5.sp, color = SX.muted, modifier = Modifier.weight(1f))
            if (l.status == "pending") TextButton(onClick = onWithdraw) { Text("Withdraw", color = SX.red, fontWeight = FontWeight.SemiBold) }
        }
    }
}

// MARK: - Staff: inbox

@Composable
fun StaffStudentLeaveScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("pending") }
    var data by remember { mutableStateOf<SLInbox?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<SLLeave?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    fun load() = scope.launch { try { data = FeedApi.leaveInbox(FeedSession.schoolId, tab == "decided"); error = null } catch (e: Exception) { error = e.message; data = null } }
    LaunchedEffect(tab) { data = null; load() }

    val subtitle = data?.let { d -> if (d.isManager == true) "Every class" else d.classTeacherOf.orEmpty().let { if (it.isEmpty()) "You are not a class teacher" else "Class teacher of ${it.joinToString(", ")}" } } ?: "Leave requests from parents"
    SAScaffold("Student leave", subtitle, onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SLSegment(listOf("pending" to "Waiting${if (tab == "pending") data?.let { " (${it.pending})" } ?: "" else ""}", "decided" to "Answered"), tab) { tab = it } }
            toast?.let { t -> item { Text(t, style = SX.captionBold.copy(color = SX.green), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.greenBg).padding(10.dp)) } }
            val d = data
            when {
                d == null && error != null -> item { SAError(error!!) { load() } }
                d == null -> item { Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) } }
                d.items.isEmpty() -> item {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (tab == "pending") "No leave waiting" else "Nothing answered yet", style = SX.headline)
                        Text(if (tab == "pending") "Leave requests from parents of your class appear here." else "Leave you accept or reject appears here.", style = SX.caption, textAlign = TextAlign.Center)
                    }
                }
                else -> items(d.items, key = { it.id }) { l -> InboxRow(l) { open = l } }
            }
        }
    }
    open?.let { l ->
        LeaveDetailDialog(l.id, onClose = { open = null }) { _, msg -> open = null; toast = msg; load() }
    }
}

@Composable
private fun InboxRow(l: SLLeave, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) {
            Text((l.name ?: "?").split(" ").take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString(""), fontWeight = FontWeight.Bold, color = SX.indigo)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.name ?: "Student", style = SX.headline, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (l.status != "pending") SLStatusChip(l.status) else Text(SLFmt.ago(l.appliedAt), fontSize = 11.5.sp, color = SX.muted)
            }
            Text(listOfNotNull(l.className, l.roll?.takeIf { it.isNotBlank() }?.let { "Roll $it" }).joinToString(" · "), style = SX.caption)
            Text("${SLFmt.range(l.from, l.to, l.halfDay)} · ${SLFmt.days(l.days)}", style = SX.captionBold)
            Text("${l.type}: ${l.reason}", style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// MARK: - Staff: one request with the child's record, Accept / Reject

/** onDecided(accepted, message) */
@Composable
fun LeaveDetailDialog(leaveId: String, onClose: () -> Unit, onDecided: (Boolean, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<SLDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var remark by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<Boolean?>(null) }
    var decideError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(leaveId) { try { d = FeedApi.leaveDetail(leaveId) } catch (e: Exception) { error = e.message } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(SX.canvas).padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
            Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("Close", color = SX.indigo) }
                Text("Leave request", style = SX.headline, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Spacer(Modifier.width(64.dp))
            }
            val x = d
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when {
                    x == null && error != null -> SAError(error!!) { scope.launch { try { d = FeedApi.leaveDetail(leaveId); error = null } catch (e: Exception) { error = e.message } } }
                    x == null -> Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
                    else -> DetailBody(x)
                }
            }
            if (x != null && x.canDecide) {
                Column(Modifier.fillMaxWidth().background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(remark, { remark = it.take(300) }, Modifier.fillMaxWidth(), placeholder = { Text("Remark for the parent (needed to reject)") }, maxLines = 3)
                    decideError?.let { Text(it, style = SX.caption.copy(color = SX.red)) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(false, true).forEach { approve ->
                            SLButton(if (approve) "Accept" else "Reject", if (approve) SX.green else SX.red, Modifier.weight(1f), busy = busy == approve, enabled = busy == null) {
                                val r = remark.trim()
                                if (!approve && r.length < 2) { decideError = "Write a remark telling the parent why the leave is rejected."; return@SLButton }
                                busy = approve; decideError = null
                                scope.launch {
                                    try {
                                        FeedApi.decideLeave(leaveId, approve, r)
                                        val who = x.name ?: "the student"
                                        onDecided(approve, if (approve) "Leave accepted for $who. The parent has been told." else "Leave rejected for $who. The parent has been told.")
                                    } catch (e: Exception) { decideError = e.message }
                                    finally { busy = null }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBody(d: SLDetail) {
    SLCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(d.name ?: "Student", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SX.ink)
                Text(listOfNotNull(d.className, d.roll?.takeIf { it.isNotBlank() }?.let { "Roll $it" }, d.parent?.let { "Parent: $it" }).joinToString(" · "), style = SX.caption)
            }
            SLStatusChip(d.status)
        }
        Text("${SLFmt.range(d.from, d.to, d.halfDay)} · ${SLFmt.days(d.days)}", style = SX.headline)
        Text(d.type, style = SX.captionBold.copy(color = SX.indigo))
        Text(d.reason, style = SX.body)
        Text("Applied ${SLFmt.ago(d.appliedAt)}", fontSize = 11.5.sp, color = SX.muted)
        if (d.status == "approved" || d.status == "rejected") Text("${if (d.status == "approved") "Approved" else "Rejected"} by ${d.decidedBy ?: "the school"}${d.remark?.let { ": $it" } ?: ""}", style = SX.captionBold.copy(color = SLFmt.status(d.status).second))
    }
    val i = d.insights
    Text("${d.name?.split(" ")?.firstOrNull() ?: "Student"}’s record${i.year?.let { " · $it" } ?: ""}", style = SX.headline)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val att = i.attendance.percent
        InsightTile("${SAFmt.num(att)}%", "Attendance", "${i.attendance.absent} absent · ${i.attendance.onLeave} leave", if (att >= 85) SX.green else if (att >= 75) SX.amber else SX.red, Modifier.weight(1f))
        val avg = i.marks.average
        InsightTile(avg?.let { "${SAFmt.num(it)}%" } ?: "—", "Exam marks", if (i.marks.exams.isEmpty()) "No marks yet" else "avg of ${i.marks.exams.size} exam${if (i.marks.exams.size == 1) "" else "s"}",
            if ((avg ?: 100.0) >= 60) SX.green else if ((avg ?: 0.0) >= 35) SX.amber else SX.red, Modifier.weight(1f))
        InsightTile(SAFmt.num(i.leaves.approvedDays), "Leave days", "${i.leaves.approved} approved · ${i.leaves.rejected} rejected", SX.indigo, Modifier.weight(1f))
    }
    if (i.marks.exams.isNotEmpty()) SLCard {
        i.marks.exams.forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.name, style = SX.body, modifier = Modifier.weight(1f))
                if (e.absentPapers > 0) Text("absent for ${e.absentPapers}  ", style = SX.caption.copy(color = SX.red))
                Text("${SAFmt.num(e.percent)}%", fontWeight = FontWeight.Bold, color = if (e.percent >= 60) SX.green else if (e.percent >= 35) SX.amber else SX.red)
            }
        }
    }
    val earlier = i.leaves.recent.filter { it.id != d.id }
    if (earlier.isNotEmpty()) {
        Text("Earlier leave", style = SX.headline)
        SLCard {
            earlier.forEach { l ->
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text("${SLFmt.range(l.from, l.to, l.halfDay)} · ${SLFmt.days(l.days)}", style = SX.captionBold)
                        Text("${l.type}: ${l.reason}", style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    SLStatusChip(l.status)
                }
            }
        }
    } else Text("No other leave this year.", style = SX.caption)
}

@Composable
private fun InsightTile(value: String, label: String, sub: String, tone: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(14.dp)).padding(vertical = 10.dp, horizontal = 4.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tone, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        Text(label, style = SX.captionBold)
        Text(sub, fontSize = 10.5.sp, color = SX.muted, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** [2026-11-28] Take Attendance: the parent asked for leave on this day. Accept / Reject here, or open it with the child's record. */
@Composable
fun AttendanceLeaveBox(l: SLLeave, answered: String?, busy: Boolean, onDetails: () -> Unit, onAccept: () -> Unit) {
    val bg = when (answered) { null -> SX.amberBg; "approved" -> SX.greenBg; else -> SX.redBg }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.MarkEmailUnread, null, tint = SX.amber, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(when (answered) { null -> "Leave requested · ${SLFmt.days(l.days)}"; "approved" -> "Leave accepted"; else -> "Leave rejected" },
                    style = SX.captionBold.copy(color = when (answered) { "approved" -> SX.green; "rejected" -> SX.red; else -> SX.ink }))
                Text("${SLFmt.range(l.from, l.to, l.halfDay)} · ${l.type}: ${l.reason}", style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (answered == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).clickable(onClick = onDetails), contentAlignment = Alignment.Center) {
                Text("Details", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SX.indigo)
            }
            if (l.canDecide == true) {
                // rejecting needs a remark: the details dialog asks for it
                Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(SX.red).clickable(onClick = onDetails).semantics { contentDescription = "Reject leave" }, contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)); Text(" Reject", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                }
                Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp)).background(SX.green).clickable(enabled = !busy, onClick = onAccept).semantics { contentDescription = "Accept leave" }, contentAlignment = Alignment.Center) {
                    if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)); Text(" Accept", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White) }
                }
            } else Text("Waiting for the class teacher", style = SX.caption, modifier = Modifier.weight(2f), textAlign = TextAlign.Center)
        }
    }
}
