package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-03] Parent-teacher meetings in the app.
// Parent: the meetings of the child's class, each teacher's slots: tap a free slot to book it; the family's own slot
// is green ("Your time", can cancel); a slot another family booked shows "Not available". One slot per teacher.
// Staff: my meetings; open one to see each of my slots with the child, class and parent (tap to call), and close a slot.
// The principal creates meetings on the web. API: /erp/ptm/* (backend ptm.erp.ts). Same as iOS SXMeetings.swift.

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// MARK: - models
data class PtmChild(val meetings: List<Meeting> = emptyList()) {
    data class Meeting(val id: String = "", val name: String = "", val date: String = "", val from: String = "", val to: String = "", val minutes: Int = 10,
                       val mode: String = "offline", val link: String? = null, val note: String? = null, val teachers: List<Teacher> = emptyList())
    data class Teacher(val staffId: String = "", val name: String = "", val role: String = "", val subjects: List<String> = emptyList(), val mySlot: Slot? = null, val slots: List<Slot> = emptyList())
    data class Slot(val id: String = "", val from: String = "", val to: String = "", val state: String = "free")
}
data class PtmMine(val manager: Boolean = false, val meetings: List<M> = emptyList()) {
    data class M(val id: String = "", val name: String = "", val date: String = "", val from: String = "", val to: String = "", val mode: String = "offline", val link: String? = null,
                 val note: String? = null, val status: String = "open", val booked: Int = 0, val free: Int = 0)
}
data class PtmDetail(val id: String = "", val name: String = "", val date: String = "", val from: String = "", val to: String = "", val minutes: Int = 10, val note: String? = null,
                     val status: String = "open", val classes: List<String> = emptyList(), val teachers: List<T> = emptyList(), val notBooked: Int? = null, val children: Int = 0) {
    data class T(val staffId: String = "", val name: String = "", val role: String = "", val booked: Int = 0, val free: Int = 0, val slots: List<S> = emptyList())
    data class S(val id: String = "", val from: String = "", val to: String = "", val state: String = "free", val reason: String? = null, val student: String? = null,
                 val className: String? = null, val parent: String? = null, val mobile: String? = null)
}

/** "09:15" → "9:15 am" */
internal fun ptmTime(t: String): String = runCatching { val (h, m) = t.split(":").map { it.toInt() }; "${(h + 11) % 12 + 1}:${"%02d".format(m)} ${if (h < 12) "am" else "pm"}" }.getOrDefault(t)

// MARK: - parent
@Composable
fun ParentMeetingsScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<PtmChild?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var ask by remember { mutableStateOf<Triple<PtmChild.Meeting, PtmChild.Teacher, PtmChild.Slot>?>(null) }
    var cancel by remember { mutableStateOf<Pair<PtmChild.Teacher, PtmChild.Slot>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = { m: String? -> android.widget.Toast.makeText(ctx, m ?: "", android.widget.Toast.LENGTH_LONG).show() }
    LaunchedEffect(reload) { try { data = FeedApi.ptmChild(FeedSession.studentId); error = null } catch (e: Exception) { error = e.message } }
    val sub = listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ")
    SAScaffold("Meetings", sub, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            d.meetings.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp)) { SXEmptyState(Icons.Filled.Groups, "No meeting now", "When the school opens a parent-teacher meeting for your child's class, you book your time here.") }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(d.meetings, key = { it.id }) { m ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // meeting header
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(SX.gradient).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(m.name, style = SX.title(19).copy(color = Color.White))
                            Text("${SAFmt.fmt(m.date, "EEE, d MMM")} · ${ptmTime(m.from)} – ${ptmTime(m.to)} · ${m.minutes} min each", style = SX.caption.copy(color = Color.White.copy(alpha = 0.92f)))
                            Text(if (m.mode == "online") "Online meeting" else "At school", style = SX.captionBold.copy(color = Color.White))
                            m.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = SX.caption.copy(color = Color.White.copy(alpha = 0.92f))) }
                            if (m.mode == "online" && !m.link.isNullOrBlank()) TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(m.link))) }, contentPadding = PaddingValues(0.dp)) { Text("Open meeting link", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        }
                        m.teachers.forEach { t ->
                            Column(Modifier.fillMaxWidth().sxCard(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) {
                                        Text(t.name.split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString(""), style = SX.headline.copy(color = SX.indigo, fontSize = 14.sp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.name, style = SX.headline)
                                        Text(t.role + if (t.subjects.isNotEmpty()) " · ${t.subjects.joinToString(", ")}" else "", style = SX.caption)
                                    }
                                }
                                val my = t.mySlot
                                if (my != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.greenBg).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CheckCircle, null, tint = SX.green, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
                                    Text("Your time: ${ptmTime(my.from)} – ${ptmTime(my.to)}", style = SX.captionBold.copy(color = SX.green, fontSize = 14.sp), modifier = Modifier.weight(1f))
                                    TextButton(onClick = { cancel = t to my }) { Text("Cancel", color = SX.red) }
                                } else Text("Tap a free time to book", style = SX.caption)
                                // slot grid, 3 per row
                                t.slots.filter { it.state != "closed" }.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { s ->
                                            val (bg, fg, label) = when (s.state) {
                                                "mine" -> Triple(SX.green, Color.White, "Your time")
                                                "taken" -> Triple(SX.canvas, SX.muted, "Not available")
                                                "past" -> Triple(SX.canvas, SX.muted, "Over")
                                                else -> Triple(Color.White, SX.indigo, if (my != null) "Change to" else "Free")
                                            }
                                            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(bg)
                                                .border(1.5.dp, if (s.state == "free") SX.indigo.copy(alpha = 0.35f) else Color.Transparent, RoundedCornerShape(12.dp))
                                                .clickable(enabled = s.state == "free" && !busy) { ask = Triple(m, t, s) }.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(ptmTime(s.from), style = SX.headline.copy(color = if (s.state == "mine") Color.White else if (s.state == "free") SX.ink else SX.muted, fontSize = 15.sp))
                                                Text(label, style = SX.caption.copy(color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
                                            }
                                        }
                                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    ask?.let { (m, t, s) ->
        AlertDialog(onDismissRequest = { ask = null },
            title = { Text(if (t.mySlot != null) "Change your time?" else "Book this time?", style = SX.headline) },
            text = { Text("${t.name}\n${SAFmt.fmt(m.date, "EEE, d MMM")} · ${ptmTime(s.from)} – ${ptmTime(s.to)}" + if (t.mySlot != null) "\n\nYour ${ptmTime(t.mySlot.from)} time will be freed for other families." else "", style = SX.body) },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch { try { toast(FeedApi.ptmBook(FeedSession.studentId, s.id)) } catch (e: Exception) { toast(e.message) }; busy = false; ask = null; reload++ }
            }) { Text(if (busy) "Booking…" else "Book", color = SX.indigo, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Not now") } })
    }
    cancel?.let { (t, s) ->
        AlertDialog(onDismissRequest = { cancel = null },
            title = { Text("Cancel your time?", style = SX.headline) },
            text = { Text("${t.name} · ${ptmTime(s.from)}. Another family can then book it.", style = SX.body) },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch { try { FeedApi.ptmUnbook(FeedSession.studentId, s.id); toast("Booking cancelled") } catch (e: Exception) { toast(e.message) }; busy = false; cancel = null; reload++ }
            }) { Text("Cancel booking", color = SX.red, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { cancel = null }) { Text("Keep") } })
    }
}

// MARK: - staff
@Composable
fun StaffMeetingsScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<PtmMine?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(reload) { try { data = FeedApi.ptmMine(); error = null } catch (e: Exception) { error = e.message } }
    BackHandler(enabled = open != null) { open = null }
    val o = open
    if (o != null) { StaffMeetingDetail(o, data?.manager == true) { open = null; reload++ }; return }
    SAScaffold("Parent meetings", if (data?.manager == true) "Every meeting" else "Who booked your time", onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            d.meetings.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp)) { SXEmptyState(Icons.Filled.Groups, "No meeting now", "When the school opens a parent-teacher meeting with you, parents' bookings show here.") }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(d.meetings, key = { it.id }) { m ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { open = m.id }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(54.dp).clip(RoundedCornerShape(12.dp)).background(SX.tint).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(SAFmt.fmt(m.date, "d"), style = SX.title(20).copy(color = SX.indigo)); Text(SAFmt.fmt(m.date, "MMM"), style = SX.caption.copy(color = SX.indigo))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = SX.headline)
                            Text("${ptmTime(m.from)} – ${ptmTime(m.to)}" + if (m.mode == "online") " · online" else "", style = SX.caption)
                            if (m.status == "cancelled") Text("Cancelled", style = SX.captionBold.copy(color = SX.red))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${m.booked} booked", style = SX.captionBold.copy(color = SX.green, fontSize = 14.sp))
                            Text("${m.free} free", style = SX.caption)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffMeetingDetail(id: String, manager: Boolean, onBack: () -> Unit) {
    var d by remember { mutableStateOf<PtmDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var closing by remember { mutableStateOf<PtmDetail.S?>(null) }
    var reason by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) { try { d = FeedApi.ptmDetail(id); error = null } catch (e: Exception) { error = e.message } }
    SAScaffold(d?.name ?: "Meeting", d?.let { "${SAFmt.fmt(it.date, "EEE, d MMM")} · ${ptmTime(it.from)} – ${ptmTime(it.to)}" }, onBack) {
        val x = d
        when {
            x == null && error != null -> SAError(error!!) { reload++ }
            x == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Triple("Booked", "${x.teachers.sumOf { it.booked }}", SX.green), Triple("Free", "${x.teachers.sumOf { it.free }}", SX.indigo), Triple("Not booked", x.notBooked?.let { "$it families" } ?: x.classes.joinToString(", "), SX.amber))
                            .forEach { (l, v, c) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(12.dp)) { Text(l, style = SX.caption); Text(v, style = SX.headline.copy(color = c), maxLines = 1) } }
                    }
                }
                x.note?.takeIf { it.isNotBlank() }?.let { n -> item { Text("Note to parents: $n", style = SX.caption) } }
                x.teachers.forEach { t ->
                    if (manager) item { Text("${t.name} · ${t.booked} booked", style = SX.headline, modifier = Modifier.padding(top = 6.dp)) }
                    items(t.slots, key = { it.id }) { s ->
                        val booked = s.state == "booked"
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.width(74.dp)) { Text(ptmTime(s.from), style = SX.headline.copy(fontSize = 15.sp)); Text(ptmTime(s.to), style = SX.caption) }
                            Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(if (booked) SX.green else if (s.state == "closed") SX.hairline else SX.indigo.copy(alpha = 0.3f)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                when {
                                    booked -> { Text("${s.student} · ${s.className}", style = SX.headline.copy(fontSize = 15.sp)); s.parent?.let { Text("Parent: $it", style = SX.caption) } }
                                    s.state == "closed" -> Text("Closed" + (s.reason?.let { " · $it" } ?: ""), style = SX.caption)
                                    else -> Text("Free", style = SX.body.copy(color = SX.muted))
                                }
                            }
                            if (booked && !s.mobile.isNullOrBlank()) Box(Modifier.size(40.dp).clip(CircleShape).background(SX.greenBg).clickable { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${s.mobile}"))) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Call, "Call parent", tint = SX.green, modifier = Modifier.size(20.dp))
                            }
                            if (s.state != "closed" && x.status != "cancelled") TextButton(onClick = { reason = ""; closing = s }) { Text(if (booked) "Cancel" else "Close", color = SX.muted, fontSize = 13.sp) }
                        }
                    }
                }
            }
        }
    }
    closing?.let { s ->
        AlertDialog(onDismissRequest = { closing = null },
            title = { Text(if (s.state == "booked") "Cancel ${s.student}'s time?" else "Close this slot?", style = SX.headline) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (s.state == "booked") "The family is told in the app and can book another time." else "Parents will not see ${ptmTime(s.from)}.", style = SX.body)
                OutlinedTextField(reason, { if (it.length <= 200) reason = it }, label = { Text("Reason (optional)") }, modifier = Modifier.fillMaxWidth())
            } },
            confirmButton = { TextButton(onClick = {
                scope.launch { try { FeedApi.ptmCloseSlot(s.id, reason.trim()) } catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() }; closing = null; reload++ }
            }) { Text(if (s.state == "booked") "Cancel time" else "Close slot", color = SX.red, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Keep") } })
    }
}
