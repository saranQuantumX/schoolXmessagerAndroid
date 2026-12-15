package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-16] Who answered the app call of a voice message (phones ring like a WhatsApp call, see SXVoiceCalls):
// answered (and how long they listened), declined, missed. Same as the iPhone's AppCallsView.
// From GET feed/posts/<id>/recipients (app_calls + each row's call). Refreshes while phones are still ringing.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val APP_GROUPS = listOf(
    Triple("Answered", "answered", listOf("completed", "answered")),
    Triple("Declined", "declined", listOf("declined", "busy")),
    Triple("Missed", "missed", listOf("missed", "no_answer")),
    Triple("All", "all", emptyList())
)

private fun appCallLabel(c: AppCall) = when (c.status) {
    "completed", "answered" -> "Answered"
    "declined" -> "Declined"
    "busy" -> "Busy"
    "missed" -> if (c.reason == "do_not_disturb") "Missed (Do Not Disturb)" else "Missed"
    "no_answer" -> "No answer"
    "ringing", "sent" -> "Ringing"
    "failed" -> "Could not ring"
    else -> c.status.replaceFirstChar { it.uppercase() }
}
private fun appCallTone(s: String): Pair<Color, Color> = when (s) {
    "completed", "answered" -> SX.green to SX.greenBg
    "declined", "busy" -> SX.amber to SX.amberBg
    "missed", "no_answer", "failed" -> SX.red to SX.redBg
    else -> SX.muted to SX.hairline
}
private fun secs(s: Int) = if (s < 60) "${s}s" else "${s / 60}m ${s % 60}s"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCallsSheet(post: FeedPost, onDismiss: () -> Unit) {
    var report by remember { mutableStateOf<RecipientReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var group by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        try { report = FeedApi.recipients(post.id, "all"); error = null } catch (e: Exception) { if (report == null) error = e.message ?: "Could not load" }
        if ((report?.appCalls?.ringing ?: 0) > 0) { delay(10_000); tick++ }   // refresh while phones are still ringing
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SX.canvas) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("App call", style = SX.title(18))
            Text(post.title, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            val r = report
            val s = r?.appCalls
            when {
                r == null && error != null -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, style = SX.caption, textAlign = TextAlign.Center)
                    TextButton(onClick = { error = null; tick++ }) { Text("Try again", color = SX.indigo) }
                }
                r == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    if (s != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            appTile("${s.answered}", "Answered", SX.green, Modifier.weight(1f))
                            appTile("${s.declined}", "Declined", SX.amber, Modifier.weight(1f))
                            appTile("${s.missed}", "Missed", SX.red, Modifier.weight(1f))
                        }
                        val parts = mutableListOf("Rang ${s.rung} phone${if (s.rung == 1) "" else "s"}")
                        if (s.answered > 0) parts.add("${s.heardFull} heard it to the end")
                        if (s.avgListenedSec > 0) parts.add("average ${secs(s.avgListenedSec)} listened")
                        if (s.ringing > 0) parts.add("${s.ringing} still ringing")
                        if (s.quietHours > 0) parts.add("${s.quietHours} not rung at night (normal message)")
                        Text(parts.joinToString(" · "), style = SX.caption, modifier = Modifier.padding(top = 8.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Segmented(APP_GROUPS.map { it.first }, group) { group = it }
                    val keep = APP_GROUPS[group].third
                    val rows = r.items.filter { it.call != null && it.call.status != "skipped" && (keep.isEmpty() || it.call.status in keep) }
                    LazyColumn(Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
                        if (rows.isEmpty()) item {
                            Text(when (group) { 0 -> "No one has answered yet."; 1 -> "No one declined."; 2 -> "No missed calls."; else -> "No app calls for this message." },
                                style = SX.caption, modifier = Modifier.padding(16.dp))
                        }
                        items(rows, key = { it.kind + it.id }) { x ->
                            val c = x.call!!
                            val (fg, bg) = appCallTone(c.status)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                                SXAvatar(x.name, 36.dp); Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(x.name, style = SX.headline)
                                    Text(listOfNotNull(x.className, x.parent).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SXTag(appCallLabel(c), fg, bg)
                                    if (c.status == "completed" || c.status == "answered")
                                        Text("Heard ${secs(c.listenedSec ?: 0)}" + if ((c.voiceSec ?: 0) > 0) " of ${secs(c.voiceSec ?: 0)}" else "", style = SX.caption)
                                    else c.at?.let { Text(SXDate.short(it), style = SX.caption) }
                                }
                            }
                            HorizontalDivider(color = SX.hairline, modifier = Modifier.padding(start = 62.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun appTile(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
