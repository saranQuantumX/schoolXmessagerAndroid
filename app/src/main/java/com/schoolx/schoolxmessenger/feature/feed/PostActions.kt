package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-16] What can be done with a sent / received message (the "⋮" button on a message):
//  - Edit    only the person who sent it: the words, and per type its dates / place. A voice recording stays as it
//            is (to change it, delete and send a new one). Everyone sees the new text with "Edited"; no notification.
//  - Forward staff who sent or received it: the same content goes to other classes / people as a new message from
//            them (the usual "Choose recipients" step). Shown "Forwarded".
//  - Share   anyone: Android's share sheet (WhatsApp …): the words with links to the recording and files.
//  - Delete  only the sender: gone from everyone's app and the website; waiting notifications / calls stop.
// Server: POST feed/posts/<id>/edit | delete | forward. iPhone has the same in Feature/Feed/SXPostActions.swift.

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Which message the edit / forward / delete screens are open for (one per list). */
class PostActionState {
    var editing by mutableStateOf<FeedPost?>(null)
    var forwarding by mutableStateOf<FeedPost?>(null)
    var deleting by mutableStateOf<FeedPost?>(null)
    var toast by mutableStateOf<String?>(null)
}

/** The "⋮" button of a message. isStaff: staff can forward inside the school; parents only share. */
@Composable
fun PostMenu(post: FeedPost, isStaff: Boolean, state: PostActionState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val mine = post.mine == true
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.MoreVert, "More: ${if (mine) "edit, " else ""}${if (isStaff) "forward, " else ""}share${if (mine) ", delete" else ""}", tint = SX.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (mine) DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { open = false; state.editing = post })
            if (isStaff) DropdownMenuItem(text = { Text("Forward") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, null) }, onClick = { open = false; state.forwarding = post })
            DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Filled.Share, null) }, onClick = { open = false; scope.launch { sharePost(context, post) { state.toast = it } } })
            if (mine) DropdownMenuItem(text = { Text("Delete", color = SX.red) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = SX.red) }, onClick = { open = false; state.deleting = post })
        }
    }
}

/** [2026-12-16] A message's title and text: each shows at most [lines] lines; when either is longer, one
 *  "Show more" opens both and "Show less" folds them again. [full] (tablet reading pane) shows everything. */
@Composable
fun FoldingTitleBody(title: String, body: String?, bodyColor: Color = SX.ink.copy(alpha = 0.85f), lines: Int = 2, full: Boolean = false) {
    var expanded by remember(title, body) { mutableStateOf(false) }
    // found while folded: the text did not fit (kept while open, when nothing is cut)
    var titleLong by remember(title) { mutableStateOf(false) }
    var bodyLong by remember(body) { mutableStateOf(false) }
    val max = if (full || expanded) Int.MAX_VALUE else lines
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = SX.headline, maxLines = max, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded && !full) titleLong = it.hasVisualOverflow })
        if (!body.isNullOrEmpty()) Text(body, style = SX.body.copy(color = bodyColor), maxLines = max, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded && !full) bodyLong = it.hasVisualOverflow })
        if (!full && (titleLong || bodyLong)) Text(if (expanded) "Show less" else "Show more", style = SX.captionBold.copy(color = SX.indigo),
            modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 4.dp))
    }
}

/** "Forwarded" / "Edited" next to the date */
@Composable
fun PostMarks(post: FeedPost) {
    val marks = listOfNotNull(if (post.forwarded == true) "Forwarded" else null, if (post.editedAt != null) "Edited" else null)
    if (marks.isNotEmpty()) Text(marks.joinToString(" · "), style = SX.caption)
}

/** What goes to WhatsApp etc.: the words and the details. [2026-12-16] No links: the recording and the files go as
 *  files (sharePost), so where the school's files are kept is never shown. */
fun shareText(p: FeedPost): String {
    val lines = mutableListOf(p.title)
    if (!p.body.isNullOrEmpty()) lines.add(p.body)
    val pl = p.payload
    when (p.kind) {
        SXPostKind.EVENT -> pl?.eventDate?.let { d -> lines.add("📅 " + listOfNotNull(SXDate.day(d), pl?.eventTime, pl?.venue).filter { it.isNotEmpty() }.joinToString(" · ")) }
        SXPostKind.HOMEWORK -> pl?.dueDate?.let { d -> lines.add("Due ${SXDate.day(d)}" + (pl?.subjectName?.let { " · $it" } ?: "")) }
        else -> {}
    }
    if (!p.senderName.isNullOrEmpty()) lines.add("— ${p.senderName}, via SchoolX Messenger")
    return lines.joinToString("\n\n")
}

/** [2026-12-16] Downloads the recording and the files (only from the school's own server; at most 10, 25 MB each)
 *  into the app's cache and opens Android's share sheet with the text + those files. Video (Vimeo) is not shared. */
suspend fun sharePost(context: Context, p: FeedPost, onStatus: (String?) -> Unit) {
    val wanted = mutableListOf<Pair<String, String>>()
    p.voiceUrl?.takeIf { it.isNotEmpty() }?.let { u -> wanted.add(u to "Voice message - ${cleanName(p.title)}.${ext(u) ?: "m4a"}") }
    p.attachments.orEmpty().forEach { a -> val n = cleanName(a.name ?: "File"); wanted.add(a.url to if (n.contains('.') || ext(a.url) == null) n else "$n.${ext(a.url)}") }
    val list = wanted.filter { ownServer(it.first) }.take(10)
    if (list.isNotEmpty()) onStatus("Preparing to share…")
    val files = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dir = java.io.File(context.cacheDir, "shared/${p.id}").apply { deleteRecursively(); mkdirs() }
        val http = okhttp3.OkHttpClient()
        list.mapIndexedNotNull { i, (url, name) ->
            runCatching {
                http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
                    val body = r.body
                    if (!r.isSuccessful || body == null || body.contentLength() > 25L * 1024 * 1024) return@use null
                    val f = java.io.File(dir, if (list.take(i).any { it.second == name }) "${i + 1}-$name" else name)
                    body.byteStream().use { input -> f.outputStream().use { input.copyTo(it) } }
                    if (f.length() in 1..(25L * 1024 * 1024)) f else { f.delete(); null }
                }
            }.getOrNull()
        }
    }
    onStatus(if (list.isNotEmpty() && files.size < list.size) (if (files.isEmpty()) "Could not get the files. Sharing the text." else "Some files could not be added.") else null)
    val auth = context.packageName + ".share"
    val uris = ArrayList(files.map { androidx.core.content.FileProvider.getUriForFile(context, auth, it) })
    val send = (if (uris.size > 1) Intent(Intent.ACTION_SEND_MULTIPLE) else Intent(Intent.ACTION_SEND)).apply {
        type = when {
            uris.isEmpty() -> "text/plain"
            files.all { it.extension.lowercase() in listOf("m4a", "mp3", "aac", "wav", "ogg") } -> "audio/*"
            files.all { it.extension.lowercase() in listOf("jpg", "jpeg", "png", "webp", "heic") } -> "image/*"
            else -> "*/*"
        }
        putExtra(Intent.EXTRA_SUBJECT, p.title)
        putExtra(Intent.EXTRA_TEXT, shareText(p))
        if (uris.size > 1) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris) else uris.firstOrNull()?.let { putExtra(Intent.EXTRA_STREAM, it) }
        if (uris.isNotEmpty()) {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        }
    }
    context.startActivity(Intent.createChooser(send, "Share message"))
}

/** files kept by SchoolX itself (the same server as the app's API) */
private fun ownServer(url: String): Boolean = try {
    val u = java.net.URI(url); val host = u.host?.lowercase().orEmpty()
    val api = java.net.URI(com.schoolx.schoolxmessenger.core.service.ApiConstants.baseUrl).host?.lowercase().orEmpty()
    (u.path ?: "").startsWith("/uploads/") && (host == api || host.endsWith("schoolqx.com"))
} catch (_: Exception) { false }

private fun ext(url: String): String? = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 }
private fun cleanName(s: String): String = s.replace(Regex("[/\\\\:?%*|\"<>]"), " ").trim().ifEmpty { "File" }.take(60)

/** Edit / Forward / Delete screens for a list. onEdited: read the list again; onDeleted: the message's id. */
@Composable
fun PostActionsHost(state: PostActionState, onEdited: () -> Unit, onDeleted: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.toast) { if (state.toast != null) { delay(2200); state.toast = null } }

    state.editing?.let { p -> EditPostDialog(p, onDismiss = { state.editing = null }) { state.editing = null; onEdited(); state.toast = "Message updated" } }
    state.forwarding?.let { p -> ForwardDialog(p, onDismiss = { state.forwarding = null }) { r -> state.forwarding = null; state.toast = "Forwarded to ${r.recipientCount}" } }
    state.deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { state.deleting = null },
            title = { Text("Delete this message?") },
            text = { Text("It disappears from every parent's and staff member's app and the website. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    state.deleting = null
                    scope.launch {
                        try { FeedApi.deletePost(p.id); onDeleted(p.id); state.toast = "Message deleted" } catch (e: Exception) { error = e.message ?: "Could not delete" }
                    }
                }) { Text("Delete for everyone", color = SX.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { state.deleting = null }) { Text("Keep it") } },
            containerColor = Color.White
        )
    }
    error?.let { ErrorDialog(it) { error = null } }
}

// MARK: - Edit

private val ymdFmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

@Composable
private fun EditPostDialog(post: FeedPost, onDismiss: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pl = post.payload
    var title by remember { mutableStateOf(post.title) }
    var body by remember { mutableStateOf(post.body.orEmpty()) }
    var date1 by remember { mutableStateOf(when (post.kind) { SXPostKind.EVENT -> pl?.eventDate; SXPostKind.HOMEWORK -> pl?.dueDate; else -> pl?.visibleFrom } ?: ymdFmt.format(java.util.Date())) }
    var date2 by remember { mutableStateOf(pl?.visibleTo ?: date1) }
    var time by remember { mutableStateOf(pl?.eventTime.orEmpty()) }
    var venue by remember { mutableStateOf(pl?.venue.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun pick(current: String, minToday: Boolean, onPicked: (String) -> Unit) {
        val c = Calendar.getInstance().apply { runCatching { ymdFmt.parse(current) }.getOrNull()?.let { this.time = it } }
        DatePickerDialog(context, { _, y, m, d -> onPicked(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)) }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
            if (minToday) datePicker.minDate = System.currentTimeMillis() - 1000
        }.show()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(SX.canvas).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Text("Edit message", style = SX.headline, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(enabled = !saving && title.isNotBlank(), onClick = {   // [2026-12-16] voice needs a title too
                    saving = true
                    val b = mutableMapOf<String, Any?>("title" to title.trim(), "body" to body.trim())
                    when (post.kind) {
                        SXPostKind.EVENT -> { b["event_date"] = date1; b["event_time"] = time; b["venue"] = venue.trim() }
                        SXPostKind.HOMEWORK -> b["due_date"] = date1
                        SXPostKind.NOTICE -> { b["visible_from"] = date1; b["visible_to"] = date2 }
                        else -> {}
                    }
                    scope.launch {
                        try { FeedApi.editPost(post.id, b); onSaved() } catch (e: Exception) { error = e.message ?: "Could not save" } finally { saving = false }
                    }
                }) { Text(if (saving) "Saving…" else "Save", fontWeight = FontWeight.SemiBold) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text(if (post.kind == SXPostKind.VOICE) "Note with the recording" else "Message") }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp))
                when (post.kind) {
                    SXPostKind.EVENT -> {
                        pickRow(Icons.Filled.CalendarMonth, "Date", SXDate.day(date1)) { pick(date1, false) { date1 = it } }
                        pickRow(Icons.Filled.Schedule, "Time", time.ifEmpty { "Not set" }) {
                            TimePickerDialog(context, { _, h, m ->
                                val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
                                time = SimpleDateFormat("h:mm a", Locale.US).format(c.time)
                            }, 10, 0, false).show()
                        }
                        OutlinedTextField(venue, { venue = it }, label = { Text("Place") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    SXPostKind.HOMEWORK -> pickRow(Icons.Filled.CalendarMonth, "Due date", SXDate.day(date1)) { pick(date1, true) { date1 = it } }
                    SXPostKind.NOTICE -> {
                        pickRow(Icons.Filled.CalendarMonth, "Show from", SXDate.day(date1)) { pick(date1, false) { date1 = it; if (date2 < it) date2 = it } }
                        pickRow(Icons.Filled.CalendarMonth, "Show until", SXDate.day(date2)) { pick(date2, false) { if (it >= date1) date2 = it } }
                    }
                    SXPostKind.VOICE -> Text("The recording stays as it is. To change it, delete this message and send a new one.", style = SX.caption)
                    else -> {}
                }
                Text("Everyone who got it sees the new version marked “Edited”. No new notification goes out.", style = SX.caption)
            }
        }
    }
    error?.let { ErrorDialog(it) { error = null } }
}

@Composable
private fun pickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().sxCard().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = SX.indigo, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
        Text(label, style = SX.body, modifier = Modifier.weight(1f))
        Text(value, style = SX.captionBold.copy(color = SX.indigo))
    }
}

// MARK: - Forward (the usual "Choose recipients" step with the message's content)

@Composable
private fun ForwardDialog(post: FeedPost, onDismiss: () -> Unit, onSent: (PublishResult) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val model: ComposeModel = viewModel(key = "forward-${post.id}")
        val context = LocalContext.current
        LaunchedEffect(post.id) { model.initForward(context, post) }
        var sent by remember { mutableStateOf<PublishResult?>(null) }
        BackHandler { onDismiss() }
        Box(Modifier.fillMaxSize().background(SX.canvas).statusBarsPadding().navigationBarsPadding().imePadding()) {
            RecipientStep(model, onBack = onDismiss, onSent = { sent = it })
        }
        sent?.let { r ->
            AlertDialog(
                onDismissRequest = { sent = null; onSent(r) },
                icon = { Icon(Icons.Filled.CheckCircle, null, tint = SX.green, modifier = Modifier.size(40.dp)) },
                title = { Text("Forwarded", fontWeight = FontWeight.Bold) },
                text = { Text("${post.kind.label} forwarded to ${r.recipientCount} ${if (r.recipientCount == 1) "person" else "people"}.") },
                confirmButton = { TextButton(onClick = { sent = null; onSent(r) }) { Text("OK", fontWeight = FontWeight.SemiBold) } },
                containerColor = Color.White
            )
        }
        model.sendError?.let { msg ->
            AlertDialog(
                onDismissRequest = { model.sendError = null },
                title = { Text("Couldn't forward", fontWeight = FontWeight.Bold) },
                text = { Text(msg) },
                confirmButton = { TextButton(onClick = { model.sendError = null }) { Text("OK") } },
                containerColor = Color.White
            )
        }
        model.errorMessage?.let { msg -> ErrorDialog(msg) { model.errorMessage = null } }
    }
}
