package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-29] Who answered the call: a voice message (or emergency voice) also rings parents' phones.
// The sender (and the principal) see, parent by parent: answered, ringing now, waiting, trying again
// (which try, and why: busy / did not pick up / cut the call), did not answer after 3 tries, not reachable.
// GET /feed/posts/:id/calls. While calls are still going it refreshes itself every 15 seconds.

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
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.delay

data class CallReport(
    val emergency: Boolean? = null, val callService: Boolean? = null, val summary: Summary = Summary(),
    val line: Line? = null, val items: List<Item> = emptyList(), val note: String? = null
) {
    data class Summary(val total: Int = 0, val answered: Int = 0, val calling: Int = 0, val waiting: Int = 0, val tryingAgain: Int = 0,
                       val notAnswered: Int = 0, val notReached: Int = 0, val cancelled: Int = 0) { val inProgress get() = calling + waiting + tryingAgain }
    data class Line(val boxes: Int? = null, val online: Boolean? = null)
    data class Item(val id: String = "", val student: String? = null, @SerializedName("class") val className: String? = null, val mobile: String = "",
                    val status: String = "", val statusLabel: String? = null, val attempts: Int = 0, val maxAttempts: Int = 3, val answeredAt: String? = null)
}

private val GROUPS = listOf(
    Triple("Not reached", "problem", listOf("not_answered", "not_reached")),
    Triple("In progress", "going", listOf("calling", "waiting", "trying_again")),
    Triple("Answered", "answered", listOf("answered")),
    Triple("All", "all", emptyList())
)
private val SHORT = mapOf("answered" to "Answered", "calling" to "Ringing", "waiting" to "Waiting", "trying_again" to "Trying again", "not_answered" to "No answer", "not_reached" to "Not reached", "cancelled" to "Cancelled")
private fun tone(s: String): Pair<Color, Color> = when (s) {
    "answered" -> SX.green to SX.greenBg
    "not_answered" -> SX.red to SX.redBg
    "calling", "waiting", "trying_again" -> SX.amber to SX.amberBg
    else -> SX.muted to SX.hairline
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallStatusSheet(post: FeedPost, onDismiss: () -> Unit) {
    var report by remember { mutableStateOf<CallReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var group by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        try { report = FeedApi.postCalls(post.id); error = null } catch (e: Exception) { if (report == null) error = e.message ?: "Could not load the calls" }
        // refresh while calls are still going
        if ((report?.summary?.inProgress ?: 0) > 0) { delay(15_000); tick++ }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SX.canvas) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Who answered", style = SX.title(18))
            Text(post.title, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            val r = report
            when {
                r == null && error != null -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!, style = SX.caption, textAlign = TextAlign.Center)
                    TextButton(onClick = { error = null; tick++ }) { Text("Try again", color = SX.indigo) }
                }
                r == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tile("${r.summary.answered}", "Answered", SX.green, Modifier.weight(1f))
                        tile("${r.summary.inProgress}", "In progress", SX.amber, Modifier.weight(1f))
                        tile("${r.summary.notAnswered}", "Didn’t answer", SX.red, Modifier.weight(1f))
                        tile("${r.summary.notReached}", "Not reached", SX.muted, Modifier.weight(1f))
                    }
                    val note = r.note ?: if ((r.line?.boxes ?: 0) > 0 && r.line?.online == false && r.summary.inProgress > 0) "The call line is offline right now. Waiting calls ring when it is back." else null
                    note?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, style = SX.caption.copy(color = SX.ink), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.tint).padding(10.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Segmented(GROUPS.map { it.first }, group) { group = it }
                    val keep = GROUPS[group].third
                    val rows = r.items.filter { keep.isEmpty() || it.status in keep }
                    LazyColumn(Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
                        if (rows.isEmpty()) item {
                            Text(when {
                                r.summary.total == 0 -> "Calls start within a minute of sending."
                                group == 0 -> "Everyone was reached or is still being called."
                                group == 1 -> "No calls waiting."
                                group == 2 -> "Nobody has answered yet."
                                else -> "No calls."
                            }, style = SX.caption, modifier = Modifier.padding(16.dp))
                        }
                        items(rows, key = { it.id }) { x ->
                            val (fg, bg) = tone(x.status)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
                                SXAvatar(x.student ?: "?", 36.dp); Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(x.student ?: "Parent", style = SX.headline)
                                    Text(listOfNotNull(x.className, x.mobile).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption)
                                    Text(x.statusLabel ?: x.status, style = SX.caption.copy(color = fg))
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    SXTag(SHORT[x.status] ?: x.status, fg, bg)
                                    if (x.attempts > 0) Text("try ${x.attempts} of ${x.maxAttempts}", style = SX.caption)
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
private fun tile(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
