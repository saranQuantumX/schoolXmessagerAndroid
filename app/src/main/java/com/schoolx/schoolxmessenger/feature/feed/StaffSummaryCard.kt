package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Staff Modules: one summary card on top of the menus.
//  - My attendance so far (present / absent / late) + leave balance
//  - Late days -> "Apply regularization" (goes to the principal's staff leave approvals)
//  - Student leave requests waiting (my classes; principal: whole school)
//  - Students below 75 % attendance (my classes)
// Every part hides itself when there is nothing to show; the whole card hides if there is no data.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private fun dayLabel(ymd: String): String = runCatching {
    SimpleDateFormat("EEE, d MMM", Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd)!!)
}.getOrDefault(ymd)

/** [2026-11-22] A late or absent day in the regularization dialog. request: null | pending | approved | rejected | leave */
private data class RegDay(val date: String, val detail: String, val request: String?)

private fun num(d: Double): String = if (d % 1.0 == 0.0) d.toInt().toString() else String.format(Locale.US, "%.1f", d)

@Composable
fun StaffSummaryCard(onStudentLeaves: () -> Unit, onLowAttendance: () -> Unit, onLeave: () -> Unit) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<StaffSummary?>(null) }
    var regularizeOpen by remember { mutableStateOf<String?>(null) } // [2026-11-22] "late" | "absent"
    var reasonFor by remember { mutableStateOf<RegDay?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var regs by remember { mutableStateOf<MyRegularizations?>(null) } // [2026-11-22]
    var regHistoryOpen by remember { mutableStateOf(false) }
    val load: () -> Unit = { scope.launch {
        data = runCatching { FeedApi.staffSummary() }.getOrNull()
        regs = runCatching { FeedApi.myRegularizations() }.getOrNull()
    } }
    LaunchedEffect(Unit) { load() }
    val d = data ?: return // nothing to show (no data / no network): the card stays hidden

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).sxCard(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My summary", style = SX.headline, modifier = Modifier.weight(1f))
            Text("since ${dayLabel(d.since)}", style = SX.caption)
        }
        val a = d.myAttendance
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${a.present}", "Present", SX.green, SX.greenBg, Modifier.weight(1f))
            Stat("${a.absent}", "Absent", SX.red, SX.redBg, Modifier.weight(1f))
            Stat("${a.late}", "Late", SX.amber, SX.amberBg, Modifier.weight(1f))
            Stat(num(d.leave.balance), "Leave left", SX.indigo, SX.tint, Modifier.weight(1f).clickable(onClick = onLeave))
        }
        if (a.markedDays > 0) Text("Attendance ${num(a.percent)}%" + (if (a.od > 0) " · OD ${a.od} day(s)" else "") + if (d.leave.pendingDays > 0) " · ${num(d.leave.pendingDays)} leave day(s) waiting for approval" else "", style = SX.caption)

        if (d.lateDaysToRegularize > 0) InfoRow(Icons.Filled.Schedule, SX.amber, SX.amberBg,
            "You were late on ${d.lateDaysToRegularize} day${if (d.lateDaysToRegularize == 1) "" else "s"}",
            "Apply regularization so it isn't counted as late") { regularizeOpen = "late" }

        // [2026-11-22] No punch and no approved leave = absent -> raise regularization (missed punch) or apply leave
        if (d.absentDaysToRegularize > 0) InfoRow(Icons.Filled.EventBusy, SX.red, SX.redBg,
            "Absent on ${d.absentDaysToRegularize} day${if (d.absentDaysToRegularize == 1) "" else "s"} without leave",
            "No biometric punch — raise regularization or apply leave") { regularizeOpen = "absent" }

        // [2026-11-22] My regularization history (status + principal's remarks)
        regs?.takeIf { it.items.isNotEmpty() }?.let { r ->
            InfoRow(Icons.Filled.Schedule, SX.violet, SX.tint, "My regularizations",
                listOfNotNull(if (r.pending > 0) "${r.pending} waiting" else null, if (r.approved > 0) "${r.approved} approved" else null, if (r.rejected > 0) "${r.rejected} rejected" else null)
                    .joinToString(" · ")) { regHistoryOpen = true }
        }

        if (d.studentLeaves.count > 0) InfoRow(Icons.Filled.EventBusy, SX.indigo, SX.tint,
            "${d.studentLeaves.count} student leave request${if (d.studentLeaves.count == 1) "" else "s"} waiting",
            d.studentLeaves.items.joinToString(", ") { "${it.name} (${it.className})" }, onClick = onStudentLeaves)

        if (d.lowAttendance.count > 0) InfoRow(Icons.Filled.TrendingDown, SX.red, SX.redBg,
            "${d.lowAttendance.count} student${if (d.lowAttendance.count == 1) "" else "s"} below ${d.lowAttendanceBelow}% attendance",
            d.lowAttendance.items.joinToString(", ") { "${it.name} ${num(it.percent)}%" }, onClick = onLowAttendance)
        toast?.let { Text(it, style = SX.captionBold.copy(color = SX.green)) }
    }

    // Late / absent days -> pick one -> reason -> send
    if (regHistoryOpen) AlertDialog(
        onDismissRequest = { regHistoryOpen = false },
        title = { Text("My regularizations") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                regs?.items.orEmpty().forEach { i ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.canvas).padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dayLabel(i.date), style = SX.captionBold, modifier = Modifier.weight(1f))
                            when (i.status) {
                                "approved", "accepted" -> SXTag("Approved", SX.green, SX.greenBg)
                                "rejected" -> SXTag("Rejected", SX.red, SX.redBg)
                                else -> SXTag("Waiting", SX.amber, SX.amberBg)
                            }
                        }
                        Text(i.title, style = SX.caption.copy(color = if (i.kind == "absent") SX.red else SX.amber))
                        Text(i.reason, style = SX.caption)
                        if (!i.remarks.isNullOrBlank() && i.status != "pending") Text("Principal: ${i.remarks}", style = SX.caption.copy(color = SX.ink))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { regHistoryOpen = false }) { Text("Close") } },
        containerColor = Color.White
    )

    regularizeOpen?.let { kind ->
    val days = if (kind == "late") d.lateDays.map { RegDay(it.date, if (it.lateByMinutes > 0) "Late by ${it.lateByMinutes} min" else "Late", it.request) }
        else d.absentDays.map { RegDay(it.date, if (it.leavePending) "No punch · leave waiting for approval" else "No punch recorded", if (it.leavePending) "leave" else it.request) }
    AlertDialog(
        onDismissRequest = { regularizeOpen = null },
        title = { Text(if (kind == "late") "Late regularization" else "Absent days") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (kind == "late") "Pick the day. The principal approves it in Staff Leave Approval."
                    else "No punch and no approved leave counts as absent. Forgot to punch? Pick the day and explain — the principal approves it. Otherwise apply leave.",
                    style = SX.caption
                )
                days.forEach { day ->
                    val open = day.request == null || day.request == "rejected"
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.canvas)
                            .clickable(enabled = open) { reasonFor = day; regularizeOpen = null }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(dayLabel(day.date), style = SX.captionBold)
                            Text(day.detail, style = SX.caption)
                        }
                        when (day.request) {
                            null -> Text("Apply", style = SX.captionBold.copy(color = SX.indigo))
                            "approved" -> SXTag("Regularized", SX.green, SX.greenBg)
                            "rejected" -> Text("Rejected · apply again", style = SX.captionBold.copy(color = SX.red))
                            "leave" -> SXTag("Leave waiting", SX.indigo, SX.tint)
                            else -> SXTag("Waiting", SX.amber, SX.amberBg)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { regularizeOpen = null }) { Text("Close") } },
        containerColor = Color.White
    )
    }
    reasonFor?.let { day ->
        var reason by remember(day.date) { mutableStateOf("") }
        var sending by remember(day.date) { mutableStateOf(false) }
        var error by remember(day.date) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!sending) reasonFor = null },
            title = { Text("${day.detail.substringBefore(" ·")} — ${dayLabel(day.date)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(reason, { reason = it.take(300) }, placeholder = { Text("Reason (e.g. forgot to punch / bus breakdown)") }, modifier = Modifier.fillMaxWidth())
                    error?.let { Text(it, style = SX.caption.copy(color = SX.red)) }
                }
            },
            confirmButton = {
                TextButton(enabled = reason.trim().length >= 3 && !sending, onClick = {
                    sending = true
                    scope.launch {
                        try {
                            FeedApi.applyRegularization(day.date, reason.trim())
                            reasonFor = null; toast = "Regularization sent to the principal"; load()
                        } catch (e: Exception) { error = e.message ?: "Couldn't send. Try again." } finally { sending = false }
                    }
                }) { Text(if (sending) "Sending…" else "Send", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { reasonFor = null }, enabled = !sending) { Text("Cancel") } },
            containerColor = Color.White
        )
    }
}

@Composable
private fun Stat(value: String, label: String, fg: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        Text(label, fontSize = 11.5.sp, color = SX.ink.copy(alpha = 0.75f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, fg: Color, bg: Color, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg.copy(alpha = 0.6f)).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.captionBold.copy(color = SX.ink))
            if (subtitle.isNotEmpty()) Text(subtitle, style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
    }
}
