package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Receiver and sender screens (SchoolX.pdf pages 14, 16, 43), same as iOS:
//  - InboxScreen: parent "From school" (per child, child switcher) and staff "From management";
//    opening a card marks it read, posts that ask for it show "Acknowledge".
//  - SentHistoryScreen: what I sent (principal: whole school too) with "182 / 232 seen", Remind, Who read it,
//    and Cancel for scheduled posts.
//  - StaffMessagesHub / ParentFromSchool: the tab content, hosted in fragments (FeedFragments.kt).

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.key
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

// MARK: - Inbox model

enum class InboxAudience { PARENT, STAFF }

class InboxModel(val audience: InboxAudience) : ViewModel() {
    val items = mutableStateListOf<FeedPost>()
    var unread by mutableIntStateOf(0)
    var ackPending by mutableIntStateOf(0)
    var filter by mutableStateOf("all")
    var nextCursor by mutableStateOf<String?>(null)
    var isLoading by mutableStateOf(false)
    // [2026-12-01] top spinner only for a pull-down (like iOS); background reloads (app resume, push, filters, next page) stay silent, and it always stops within 20 s
    var refreshing by mutableStateOf(false)
    fun refresh() { refreshing = true; if (!isLoading) load() else refreshing = false }
    var errorMessage by mutableStateOf<String?>(null)
    var studentId by mutableStateOf(FeedSession.studentId)

    private fun receiver(): Map<String, String> = when (audience) {
        InboxAudience.PARENT -> mapOf("student_id" to studentId.orEmpty())
        InboxAudience.STAFF -> mapOf("staff_id" to FeedSession.staffId, "school_id" to FeedSession.schoolId)
    }

    fun load(reset: Boolean = true) {
        if (isLoading) return
        if (audience == InboxAudience.PARENT && studentId.isNullOrEmpty()) return
        isLoading = true
        val type = if (filter in listOf("notice", "message", "voice", "homework", "files", "event")) filter else "all"
        val state = when (filter) { "unread" -> "unread"; "ack" -> "ack"; else -> "all" }
        viewModelScope.launch {
            try {
                val cursor = if (reset) null else nextCursor
                val page = kotlinx.coroutines.withTimeout(20_000) { when (audience) {
                    InboxAudience.PARENT -> FeedApi.inboxForStudent(studentId.orEmpty(), type, state, cursor)
                    InboxAudience.STAFF -> FeedApi.inboxForStaff(FeedSession.staffId, FeedSession.schoolId, type, state, cursor)
                } }
                if (reset) items.clear()
                items.addAll(page.items)
                unread = page.unreadCount ?: 0
                ackPending = page.ackPendingCount ?: 0
                nextCursor = page.nextCursor
            } catch (e: Exception) { errorMessage = e.message } finally { isLoading = false; refreshing = false }
        }
    }

    fun markRead(post: FeedPost) {
        if (post.isRead == true) return
        val i = items.indexOfFirst { it.id == post.id }
        if (i >= 0) { items[i] = items[i].copy(isRead = true); unread = maxOf(0, unread - 1) }
        viewModelScope.launch { FeedApi.markRead(post.id, receiver()) }
    }

    fun acknowledge(post: FeedPost) = viewModelScope.launch {
        try {
            FeedApi.acknowledge(post.id, receiver())
            val i = items.indexOfFirst { it.id == post.id }
            if (i >= 0) { items[i] = items[i].copy(acked = true, isRead = true); ackPending = maxOf(0, ackPending - 1) }
        } catch (e: Exception) { errorMessage = e.message }
    }
}

// MARK: - Inbox UI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(model: InboxModel, showsHeader: Boolean = true, lockedTitle: String? = null, onClose: (() -> Unit)? = null) {
    // lockedTitle: [2026-11-21] one kind only (e.g. the Notice Board menu): own title, no filter chips, Close button
    val context = LocalContext.current
    val children = SessionManager.userDetails?.childDetails.orEmpty()
    val filters = when (model.audience) {
        InboxAudience.PARENT -> listOf("all" to "All", "unread" to "Unread", "notice" to "Notices", "message" to "Messages", "homework" to "Homework", "voice" to "Voice", "files" to "Files", "event" to "Events")
        InboxAudience.STAFF -> listOf("all" to "All", "unread" to "Unread", "ack" to "Need acknowledgement")
    }
    LaunchedEffect(Unit) { if (model.items.isEmpty()) model.load() }
    // [2026-12-13] Tablets (and any window 840 dp or wider): list on the left, the chosen message in full on the
    // right, like iPad. Phones and narrow windows keep the card feed as before.
    var selectedId by remember { mutableStateOf<String?>(null) }
    val current = model.items.firstOrNull { it.id == selectedId } ?: model.items.firstOrNull()
    val openFile: (String) -> Unit = { url -> if (!openAttachment(context, url)) model.errorMessage = "This file couldn't be opened." }
    val actions = remember { PostActionState() }   // [2026-12-16] edit / forward / share / delete
    val isStaff = model.audience == InboxAudience.STAFF

    BoxWithConstraints(Modifier.fillMaxSize().background(SX.canvas)) {
    val split = maxWidth >= 840.dp
    val listWidth = (maxWidth * 0.38f).coerceAtMost(420.dp)
    Column(Modifier.fillMaxSize()) {
        if (showsHeader) {
            // [2026-11-21] Common top bar (brand gradient behind the status bar)
            SXTopBar(
                title = lockedTitle ?: if (model.audience == InboxAudience.PARENT) "From school" else "From management",
                subtitle = if (model.audience == InboxAudience.PARENT) listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ")
                else if (model.ackPending > 0) "${model.ackPending} need your acknowledgement" else "Messages to staff"
            ) {
                if (onClose != null) Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
        }
        if (split) Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.width(listWidth).fillMaxHeight()) {
                InboxFilterBar(model, children, filters, lockedTitle)
                PullToRefreshBox(isRefreshing = model.refreshing, onRefresh = { model.refresh() }, modifier = Modifier.weight(1f)) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (model.items.isEmpty() && !model.isLoading) item { InboxEmpty(model, lockedTitle) }
                        items(model.items, key = { it.id }) { post ->
                            if (post.id == model.items.lastOrNull()?.id && model.nextCursor != null) LaunchedEffect("more-${post.id}") { model.load(reset = false) }
                            InboxRow(post, selected = post.id == current?.id) { selectedId = post.id }
                        }
                        if (model.isLoading && model.items.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    }
                }
            }
            VerticalDivider(color = SX.hairline)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                if (current != null) key(current.id) {
                    // a message counts as read when it is opened here (not when its row scrolls past)
                    LaunchedEffect(current.id) { model.markRead(current) }
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.widthIn(max = 760.dp)) {
                            InboxCard(current, onAcknowledge = { model.acknowledge(current) }, onOpen = openFile, fullText = true, actions = actions, isStaff = isStaff)
                        }
                    }
                } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SXEmptyState(Icons.Filled.Inbox, "Choose a message", "Tap a message on the left to read it here.")
                }
            }
        } else {
        InboxFilterBar(model, children, filters, lockedTitle)
        PullToRefreshBox(isRefreshing = model.refreshing, onRefresh = { model.refresh() }, modifier = Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (model.items.isEmpty() && !model.isLoading) item { InboxEmpty(model, lockedTitle) }
                items(model.items, key = { it.id }) { post ->
                    LaunchedEffect(post.id) { model.markRead(post) }
                    if (post.id == model.items.lastOrNull()?.id && model.nextCursor != null) LaunchedEffect("more-${post.id}") { model.load(reset = false) }
                    InboxCard(post, onAcknowledge = { model.acknowledge(post) }, onOpen = openFile, actions = actions, isStaff = isStaff)
                }
                if (model.isLoading && model.items.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            }
        }
        }
    }
    actions.toast?.let { SXToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) }
    }
    // [2026-12-16] after an edit the list is read again; a deleted message leaves the list
    PostActionsHost(actions, onEdited = { model.load() }, onDeleted = { id -> model.items.removeAll { it.id == id } })
    model.errorMessage?.let { ErrorDialog(it) { model.errorMessage = null } }
}

@Composable
private fun InboxEmpty(model: InboxModel, lockedTitle: String?) {
    SXEmptyState(Icons.Filled.Inbox, lockedTitle?.let { "No ${it.lowercase(Locale.US)} yet" } ?: if (model.filter == "all") "Nothing yet" else "Nothing here",
        if (model.audience == InboxAudience.PARENT) "Messages, notices, homework and files from school will appear here." else "Messages from the principal and office will appear here.")
}

/** Child switcher (parents with more than one child) and the filter chips, above the feed or the tablet list. */
@Composable
private fun InboxFilterBar(model: InboxModel, children: List<com.schoolx.schoolxmessenger.core.service.ChildDetail>, filters: List<Pair<String, String>>, lockedTitle: String?) {
        if (model.audience == InboxAudience.PARENT && children.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(children, key = { it.studentId ?: it.name.orEmpty() }) { child ->
                    val selected = child.studentId == model.studentId
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (selected) SX.gradient else Brush.horizontalGradient(listOf(Color.White, Color.White)))
                            .clickable {
                                SessionManager.selectChild(child)
                                model.studentId = child.studentId
                                model.load()
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SXAvatar(child.name.orEmpty(), 32.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(child.name.orEmpty(), style = SX.captionBold.copy(color = if (selected) Color.White else SX.ink))
                            Text(listOfNotNull(child.standardName, child.sectionName).joinToString("-"), style = SX.caption.copy(fontSize = 11.sp, color = if (selected) Color.White.copy(alpha = 0.85f) else SX.muted))
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
            }
        }
        if (lockedTitle == null) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filters) { (key, label) ->
                val count = when { key == "unread" && model.unread > 0 -> model.unread; key == "ack" && model.ackPending > 0 -> model.ackPending; else -> null }
                SXChip(label, selected = model.filter == key, count = count) { model.filter = key; model.load() }
            }
        }
}

@Composable
fun InboxCard(post: FeedPost, onAcknowledge: () -> Unit, onOpen: (String) -> Unit, fullText: Boolean = false,
              actions: PostActionState? = null, isStaff: Boolean = false) {
    // actions: [2026-12-16] the "⋮" menu (edit / forward / share / delete); null = no menu
    // fullText: [2026-12-13] true in the tablet detail pane (the whole message, not 4 lines)
    val emergency = post.isEmergency == true
    Column(
        Modifier.fillMaxWidth()
            .border(if (emergency) 1.5.dp else 0.dp, if (emergency) SX.red.copy(alpha = 0.5f) else Color.Transparent, RoundedCornerShape(18.dp))
            .sxCard(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(post.kind.bg), contentAlignment = Alignment.Center) {
                Icon(post.kind.icon, null, tint = post.kind.fg, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(post.senderName, post.senderRole).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text(SXDate.short(post.sentAt), style = SX.caption); PostMarks(post) }
            }
            if (post.isRead != true) { Box(Modifier.size(8.dp).clip(CircleShape).background(SX.indigo)); Spacer(Modifier.width(8.dp)) }
            if (emergency) SXTag("Emergency", SX.red, SX.redBg) else SXTag(post.kind.label, post.kind.fg, post.kind.bg)
            actions?.let { PostMenu(post, isStaff, it) }
        }
        // [2026-12-16] title and text fold to 2 lines each; "Show more / Show less" when longer
        FoldingTitleBody(post.title, post.body, full = fullText)
        KindDetails(post)
        post.voiceUrl?.takeIf { it.isNotEmpty() }?.let { VoicePlayer(it, post.voiceDuration ?: 0) }
        SXAttachments(post.attachments.orEmpty(), onOpen = onOpen)
        if (post.requiresAck == true) {
            if (post.acked == true) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Verified, null, tint = SX.green, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text("Acknowledged", style = SX.captionBold.copy(color = SX.green))
            } else SXPrimaryButton("Acknowledge · school asked for it", icon = Icons.Filled.Check, onClick = onAcknowledge)
        }
    }
}

/** [2026-12-13] Tablet list row: who and when, the title, the start of the text. Unread is bold with a dot. */
@Composable
private fun InboxRow(post: FeedPost, selected: Boolean, onClick: () -> Unit) {
    val emergency = post.isEmergency == true
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (selected) SX.tint else Color.White)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) SX.indigo.copy(alpha = 0.45f) else SX.hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(12.dp)
    ) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(if (emergency) SX.redBg else post.kind.bg), contentAlignment = Alignment.Center) {
            Icon(post.kind.icon, null, tint = if (emergency) SX.red else post.kind.fg, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOfNotNull(post.senderName, post.senderRole).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.captionBold.copy(color = SX.muted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                Text(SXDate.short(post.sentAt), style = SX.caption, maxLines = 1)
            }
            Spacer(Modifier.height(3.dp))
            Text(post.title, style = SX.body.copy(fontWeight = if (post.isRead == true) FontWeight.Normal else FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            when {
                !post.body.isNullOrEmpty() -> Text(post.body, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                !post.voiceUrl.isNullOrEmpty() -> Text("Voice message", style = SX.caption)
            }
        }
        if (post.isRead != true) { Spacer(Modifier.width(8.dp)); Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(SX.indigo)) }
    }
}

@Composable
private fun KindDetails(post: FeedPost) {
    val p = post.payload ?: return
    when (post.kind) {
        SXPostKind.HOMEWORK -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            p.subjectName?.takeIf { it.isNotEmpty() }?.let { SXTag(it, SX.green, SX.greenBg) }
            p.dueDate?.let { Text("Due ${SXDate.day(it)}", style = SX.caption.copy(color = SX.amber)) }
            if (p.requiresSubmission == true) Text("Submission needed", style = SX.caption)
        }
        SXPostKind.EVENT -> p.eventDate?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CalendarMonth, null, tint = SX.amber, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                Text(listOfNotNull(SXDate.day(it), p.eventTime, p.venue).filter { s -> s.isNotEmpty() }.joinToString(" · "), style = SX.caption.copy(color = SX.amber))
            }
        }
        SXPostKind.NOTICE -> if (p.visibleFrom != null && p.visibleTo != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.pinned == true) SXTag("Pinned", SX.amber, SX.amberBg)
            Text("${SXDate.day(p.visibleFrom)} – ${SXDate.day(p.visibleTo)}", style = SX.caption)
        }
        else -> {}
    }
}

// [2026-11-29] Rewritten:
//  - one voice at a time in the app (SXAudio): starting one pauses the other
//  - pause keeps the place; play continues from there. A finished voice stops at 0:00 and never replays itself
//  - tapping twice while it loads no longer crashes (start() before prepare finished)
//  - the app going to the background / leaving the screen pauses it
//  - tap or drag the bar to jump; shows 0:12 / 1:05 while playing
@Composable
fun VoicePlayer(url: String, duration: Int) {
    val owner = remember(url) { Any() }
    var player by remember(url) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(url) { mutableStateOf(false) }
    var wantPlay by remember(url) { mutableStateOf(false) }
    var playing by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    var posMs by remember(url) { mutableIntStateOf(0) }
    var totalMs by remember(url) { mutableIntStateOf(duration * 1000) }

    fun pause() {
        wantPlay = false
        player?.let { if (prepared && it.isPlaying) it.pause() }
        playing = false
    }
    fun play() {
        SXAudio.willPlay(owner) { pause() }
        val p = player
        if (p == null || failed) {
            p?.release(); failed = false; prepared = false
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            try {
                mp.setDataSource(url)
                mp.setOnPreparedListener {
                    prepared = true
                    if (it.duration > 0) totalMs = it.duration
                    if (wantPlay) { it.start(); playing = true }
                }
                // finished: back to 0:00, stopped (MediaPlayer does not loop)
                mp.setOnCompletionListener { playing = false; wantPlay = false; posMs = 0; it.seekTo(0) }
                mp.setOnErrorListener { _, _, _ -> failed = true; prepared = false; playing = false; wantPlay = false; true }
                wantPlay = true
                mp.prepareAsync()
                player = mp
            } catch (_: Exception) { mp.release(); failed = true; wantPlay = false }
        } else if (!prepared) {
            wantPlay = true                     // still loading: starts when ready
        } else {
            wantPlay = true; p.start(); playing = true   // continues from where it was paused
        }
    }
    fun seek(fraction: Float) {
        val p = player ?: return
        if (!prepared || totalMs <= 0) return
        val t = (fraction.coerceIn(0f, 1f) * totalMs).toInt()
        p.seekTo(t); posMs = t
    }

    DisposableEffect(url) { onDispose { SXAudio.released(owner); player?.release(); player = null; prepared = false; playing = false } }
    // the app goes to the background or another screen opens on top: pause (the place is kept)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) pause() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(playing) {
        while (playing && isActive) {
            player?.let { if (prepared) posMs = it.currentPosition }
            delay(200)
        }
    }
    val loading = wantPlay && !prepared && !failed
    fun clock(ms: Int) = String.format(Locale.US, "%d:%02d", ms / 60000, (ms / 1000) % 60)

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SX.canvas).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(SX.gradient).clickable { if (playing || loading) pause() else play() }, contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            else Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause voice message" else "Play voice message", tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).height(28.dp)
            .pointerInput(url) { detectTapGestures { o -> seek(o.x / size.width) } }
            .pointerInput(url) { detectHorizontalDragGestures { change, _ -> seek(change.position.x / size.width) } },
            contentAlignment = Alignment.Center) {
            SXProgressBar(if (totalMs > 0) posMs.toFloat() / totalMs else 0f, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(12.dp))
        Text(when { failed -> "Can’t play"; posMs > 0 -> "${clock(posMs)} / ${clock(totalMs)}"; else -> clock(totalMs) },
            style = SX.captionBold.copy(color = if (failed) SX.red else SX.ink))
    }
}

// MARK: - Attachments (compose, inbox and sent history)
// [2026-11-21] Photos show as thumbnails, documents as a row with their type (PDF / DOC / XLS ...).
// Tap opens the file in the phone's viewer.

fun FeedAttachment.isImage(): Boolean =
    mime.orEmpty().startsWith("image") || Regex("\\.(jpe?g|png|webp|gif|heic)$", RegexOption.IGNORE_CASE).containsMatchIn(url)

/** [2026-11-25] Vimeo video (plays inside the app's preview screen) */
fun FeedAttachment.isVideo(): Boolean = (mime ?: "").startsWith("video") || url.startsWith("https://player.vimeo.com/")

fun FeedAttachment.typeLabel(): String {
    if (isVideo()) return "VIDEO"
    val ext = (name ?: url).substringAfterLast('.', "").lowercase(Locale.US)
    return when {
        mime.orEmpty().contains("pdf") || ext == "pdf" -> "PDF"
        ext in listOf("doc", "docx") -> "DOC"
        ext in listOf("xls", "xlsx") -> "XLS"
        ext in listOf("ppt", "pptx") -> "PPT"
        mime.orEmpty().startsWith("audio") -> "AUDIO"
        else -> "FILE"
    }
}

@Composable
fun SXRemoteImage(url: String, modifier: Modifier = Modifier) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx -> android.widget.ImageView(ctx).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0xFFEEF0FF.toInt()) } },
        update = { iv -> com.bumptech.glide.Glide.with(iv).load(url).into(iv) },
        modifier = modifier
    )
}

@Composable
fun SXAttachments(list: List<FeedAttachment>, onOpen: (String) -> Unit, onRemove: ((FeedAttachment) -> Unit)? = null) {
    if (list.isEmpty()) return
    val images = list.filter { it.isImage() }
    val files = list.filter { !it.isImage() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (images.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(images, key = { it.url }) { a ->
                Box(Modifier.size(if (images.size == 1) 180.dp else 110.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpen(a.url) }) {
                    SXRemoteImage(a.url, Modifier.fillMaxSize())
                    if (onRemove != null) Box(
                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).clickable { onRemove(a) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }
        }
        files.forEach { a ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.canvas).clickable { onOpen(a.url) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(if (a.isVideo()) SX.tint else SX.redBg), contentAlignment = Alignment.Center) {
                    // [2026-11-25] videos get a play badge
                    if (a.isVideo()) Icon(Icons.Filled.PlayArrow, "Video", tint = SX.indigo, modifier = Modifier.size(20.dp))
                    else Text(a.typeLabel(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SX.red, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name ?: "Attachment", style = SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val size = a.size ?: 0L
                    Text(if (size > 0) "${android.text.format.Formatter.formatShortFileSize(LocalContext.current, size)} · tap to open" else "Tap to open", style = SX.caption)
                }
                if (onRemove != null) Icon(Icons.Filled.Close, "Remove", tint = SX.muted, modifier = Modifier.size(20.dp).clickable { onRemove(a) })
                else Icon(Icons.Filled.Download, "Open", tint = SX.indigo, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * [2026-11-21] Opens a photo / PDF / document inside the app (ParentAttachmentPreviewActivity: WebView,
 * PDFs and Office files through the embedded document viewer, with Download and Share).
 * Falls back to the phone's own viewer if that screen can't open.
 */
fun openAttachment(context: android.content.Context, url: String, name: String? = null): Boolean {
    val fileName = name ?: Uri.decode(url.substringAfterLast('/')).replace(Regex("^[0-9a-f]{8}-"), "")
    return try {
        com.schoolx.schoolxmessenger.feature.parentside.preview.ParentAttachmentPreviewActivity.start(context, url, title = fileName, fileName = fileName, menuName = "Attachment")
        true
    } catch (_: Exception) {
        false // [2026-11-22] never hand attachments to Chrome / another app; the caller shows an error
    }
}

// MARK: - Sent history

class SentHistoryModel : ViewModel() {
    val items = mutableStateListOf<FeedPost>()
    var filter by mutableStateOf("all")
    var wholeSchool by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    // [2026-12-01] top spinner only for a pull-down (like iOS); background reloads (app resume, push, filters, next page) stay silent, and it always stops within 20 s
    var refreshing by mutableStateOf(false)
    fun refresh() { refreshing = true; if (!isLoading) load() else refreshing = false }
    var nextCursor by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)
    var errorMessage by mutableStateOf<String?>(null)

    fun load(reset: Boolean = true) {
        if (isLoading) return
        isLoading = true
        viewModelScope.launch {
            try {
                val page = kotlinx.coroutines.withTimeout(20_000) { FeedApi.sent(
                    FeedSession.schoolId,
                    type = if (filter == "scheduled") "all" else filter,
                    status = if (filter == "scheduled") "scheduled" else "",
                    scope = if (wholeSchool) "school" else "mine",
                    cursor = if (reset) null else nextCursor
                ) }
                if (reset) items.clear()
                items.addAll(page.items)
                nextCursor = page.nextCursor
            } catch (e: Exception) { errorMessage = e.message } finally { isLoading = false; refreshing = false }
        }
    }

    fun remind(post: FeedPost) = viewModelScope.launch {
        try {
            val n = FeedApi.remind(post.id)
            toast = if (n == 0) "Everyone has already seen it" else "Reminder sent to $n"
        } catch (e: Exception) { errorMessage = e.message }
    }

    fun cancel(post: FeedPost) = viewModelScope.launch {
        try { FeedApi.cancel(post.id); toast = "Scheduled post cancelled"; load() } catch (e: Exception) { errorMessage = e.message }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentHistoryScreen(model: SentHistoryModel, canSeeWholeSchool: Boolean, lockedType: Boolean = false) {
    // lockedType: [2026-11-21] one kind only (school-side menu, e.g. Notice Board): no type chips
    var report by remember { mutableStateOf<FeedPost?>(null) }
    var calls by remember { mutableStateOf<FeedPost?>(null) }   // [2026-11-29] Who answered the call
    var appCalls by remember { mutableStateOf<FeedPost?>(null) }   // [2026-12-16] the app call (ringing phones)
    var confirmCancel by remember { mutableStateOf<FeedPost?>(null) }
    val actions = remember { PostActionState() }   // [2026-12-16] edit / forward / share / delete
    val filters = listOf("all" to "All", "message" to "Text", "voice" to "Voice", "notice" to "Notice", "homework" to "Homework", "files" to "Files", "event" to "Event", "scheduled" to "Scheduled")
    LaunchedEffect(Unit) { if (model.items.isEmpty()) model.load() }
    LaunchedEffect(model.toast) { if (model.toast != null) { delay(2200); model.toast = null } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (!lockedType) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { (k, label) -> SXChip(label, selected = model.filter == k) { model.filter = k; model.load() } }
            }
            // [2026-11-22] No "Whole school" switch: everyone (principal too) sees only what THEY sent.
            // The receivers see a post in their inbox; the principal does not see staff messages here.
            PullToRefreshBox(isRefreshing = model.refreshing, onRefresh = { model.refresh() }, modifier = Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (model.items.isEmpty() && !model.isLoading) item {
                        SXEmptyState(Icons.AutoMirrored.Filled.Send, "Nothing sent yet", if (lockedType) "Tap the button below to create the first one. It will appear here with how many have seen it." else "Messages, voice notes and notices you send will appear here with how many have seen them.")
                    }
                    items(model.items, key = { it.id }) { post ->
                        if (post.id == model.items.lastOrNull()?.id && model.nextCursor != null) LaunchedEffect("more-${post.id}") { model.load(reset = false) }
                        SentCard(post, showSender = model.wholeSchool, onRemind = { model.remind(post) }, onWhoRead = { report = post }, onCancel = { confirmCancel = post }, onCalls = { calls = post }, actions = actions, onAppCalls = { appCalls = post })
                    }
                    if (model.isLoading && model.items.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                }
            }
        }
        (actions.toast ?: model.toast)?.let { SXToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp)) }
    }
    // [2026-12-16] after an edit the list is read again (counts stay right); a deleted message leaves the list
    PostActionsHost(actions, onEdited = { model.load() }, onDeleted = { id -> model.items.removeAll { it.id == id } })

    report?.let { WhoReadSheet(it) { report = null } }
    calls?.let { CallStatusSheet(it) { calls = null } }
    appCalls?.let { AppCallsSheet(it) { appCalls = null } }
    confirmCancel?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmCancel = null },
            title = { Text("Cancel this scheduled post?") },
            text = { Text("Nobody will receive it.") },
            confirmButton = { TextButton(onClick = { confirmCancel = null; model.cancel(p) }) { Text("Cancel post", color = SX.red) } },
            dismissButton = { TextButton(onClick = { confirmCancel = null }) { Text("Keep it") } }
        )
    }
    model.errorMessage?.let { ErrorDialog(it) { model.errorMessage = null } }
}

@Composable
private fun SentCard(post: FeedPost, showSender: Boolean, onRemind: () -> Unit, onWhoRead: () -> Unit, onCancel: () -> Unit, onCalls: () -> Unit = {}, actions: PostActionState? = null, onAppCalls: () -> Unit = {}) {
    val total = maxOf(post.recipientCount ?: 0, 0)
    val seen = post.readCount ?: 0
    val scheduled = post.status == "scheduled"
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SXTag(post.kind.label, post.kind.fg, post.kind.bg)
            if (post.isEmergency == true) SXTag("Emergency", SX.red, SX.redBg)
            if (scheduled) SXTag("Scheduled", SX.amber, SX.amberBg)
            Text(post.audienceSummary.orEmpty(), style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(SXDate.short(post.sentAt), style = SX.caption)
            actions?.let { PostMenu(post, isStaff = true, state = it) }
        }
        // [2026-12-16] title and text fold to 2 lines each; "Show more / Show less" when longer
        FoldingTitleBody(post.title, post.body, bodyColor = SX.ink.copy(alpha = 0.8f))
        PostMarks(post)
        if (showSender && !post.senderName.isNullOrEmpty()) Text("by ${post.senderName}", style = SX.caption)
        // [2026-11-21] Show what was sent: message text, voice note and attachments
        post.voiceUrl?.takeIf { it.isNotEmpty() }?.let { VoicePlayer(it, post.voiceDuration ?: 0) }
        val ctx = LocalContext.current
        SXAttachments(post.attachments.orEmpty(), onOpen = { openAttachment(ctx, it) })
        if (scheduled) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null, tint = SX.amber, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text("Goes out ${SXDate.short(post.scheduledAt)} to $total", style = SX.caption.copy(color = SX.ink), modifier = Modifier.weight(1f))
                if (post.mine == true) TextButton(onClick = onCancel) { Text("Cancel", color = SX.red, fontWeight = FontWeight.SemiBold) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SXProgressBar(if (total > 0) seen.toFloat() / total else 0f, Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text("$seen / $total seen", style = SX.captionBold)
            }
            if (post.requiresAck == true) Text("${post.ackCount ?: 0} acknowledged", style = SX.caption)
            // [2026-11-21] Remind button removed; Who read it stays
            SXSecondaryButton("Who read it", Modifier.fillMaxWidth(), icon = Icons.Filled.Visibility, filled = true, onClick = onWhoRead)
            // [2026-11-29] a voice message also rings parents' phones
            if (post.kind == SXPostKind.VOICE) SXSecondaryButton("Who answered the call", Modifier.fillMaxWidth(), icon = Icons.Filled.Phone, filled = false, onClick = onCalls)
            // [2026-12-16] the app call (phones that ring like a WhatsApp call): how many answered
            val rung = post.callRung ?: 0
            if (post.kind == SXPostKind.VOICE && rung > 0) SXSecondaryButton("App call: ${post.callAnswered ?: 0} of $rung answered", Modifier.fillMaxWidth(), icon = Icons.Filled.Phone, filled = false, onClick = onAppCalls)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhoReadSheet(post: FeedPost, onDismiss: () -> Unit) {
    var status by remember { mutableStateOf("unread") }
    var group by remember { mutableStateOf("all") } // [2026-11-21] principal: All / Students / Staff
    var report by remember { mutableStateOf<RecipientReport?>(null) }
    var loading by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    LaunchedEffect(status, group) {
        loading = true
        report = try { FeedApi.recipients(post.id, status, group) } catch (_: Exception) { null }
        loading = false
    }
    val tabs = buildList { add("unread" to "Not seen"); add("read" to "Seen"); if (post.requiresAck == true) add("acked" to "Acknowledged") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SX.canvas) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(post.title, style = SX.title(18), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            report?.let { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    stat("${r.read}", "Seen", SX.green, Modifier.weight(1f))
                    stat("${r.unread}", "Not seen", SX.amber, Modifier.weight(1f))
                    if (post.requiresAck == true) stat("${r.acked}", "Acknowledged", SX.indigo, Modifier.weight(1f))
                }
                // Principal / office: how many students and how many staff have seen it
                val b = r.breakdown
                if (r.canSeeStaff && b != null && b.staff.total > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("Students ${b.students.read}/${b.students.total} seen  ·  Staff ${b.staff.read}/${b.staff.total} seen", style = SX.captionBold)
                    Spacer(Modifier.height(8.dp))
                    Segmented(listOf("All", "Students", "Staff"), listOf("all", "students", "staff").indexOf(group).coerceAtLeast(0)) { group = listOf("all", "students", "staff")[it] }
                }
                Spacer(Modifier.height(12.dp))
            }
            Segmented(tabs.map { it.second }, tabs.indexOfFirst { it.first == status }.coerceAtLeast(0)) { status = tabs[it].first }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(search, { search = it }, singleLine = true, textStyle = SX.body, modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner -> if (search.isEmpty()) Text("Search name or class", style = SX.body.copy(color = SX.muted)); inner() })
            }
            val rows = report?.items.orEmpty().filter { search.isBlank() || it.name.contains(search, true) || it.className.orEmpty().contains(search, true) }
            LazyColumn(Modifier.fillMaxWidth().padding(vertical = 12.dp).clip(RoundedCornerShape(16.dp)).background(Color.White)) {
                if (loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                else if (rows.isEmpty()) item { Text(if (status == "unread") "Everyone has seen it." else "No one here yet.", style = SX.caption, modifier = Modifier.padding(16.dp)) }
                items(rows, key = { it.kind + it.id }) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        SXAvatar(row.name, 36.dp); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(row.name, style = SX.headline)
                            Text(listOfNotNull(row.className, row.roll?.let { "Roll $it" }, row.parent).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text((row.ackedAt ?: row.readAt)?.let { SXDate.short(it) } ?: row.phone.orEmpty(), style = SX.caption)
                    }
                    HorizontalDivider(color = SX.hairline, modifier = Modifier.padding(start = 62.dp))
                }
            }
        }
    }
}

@Composable
private fun stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.sxCard(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = SX.title(20).copy(color = color)); Text(label, style = SX.caption)
    }
}

// MARK: - Shared bits

@Composable
fun Segmented(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.hairline.copy(alpha = 0.7f)).padding(3.dp)) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (i == selected) Color.White else Color.Transparent).clickable { onSelect(i) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = SX.captionBold.copy(color = if (i == selected) SX.ink else SX.muted, fontSize = 13.sp)) }
        }
    }
}

@Composable
fun ErrorDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } }, title = { Text("Something went wrong") }, text = { Text(message) })
}

@Composable
fun LegacyLink(title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.History, null, tint = SX.indigo, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
        Text(title, style = SX.captionBold.copy(color = SX.indigo))
    }
}

// MARK: - Tab content

@Composable
fun StaffMessagesHub(sent: SentHistoryModel, inbox: InboxModel, onCreate: () -> Unit, onOpenLegacy: () -> Unit, toast: String?) {
    var tab by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(SX.canvas)) {
        Column(Modifier.fillMaxSize()) {
            // [2026-11-21] Common top bar (brand gradient behind the status bar, same as Today and Modules)
            SXTopBar("Messages", "Send, see who read it, and read what management sent you") {
                Row(
                    Modifier.height(40.dp).clip(CircleShape).background(Color.White).clickable(onClick = onCreate).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, "Create a message", tint = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF153EBC), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text("Create", style = SX.captionBold.copy(color = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF153EBC), fontSize = 14.sp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("Sent", "From management"), tab, Modifier.padding(horizontal = 16.dp)) { tab = it }
            Box(Modifier.weight(1f)) {
                if (tab == 0) SentHistoryScreen(sent, canSeeWholeSchool = FeedSession.isManager) else InboxScreen(inbox, showsHeader = false)
            }
            LegacyLink("Earlier messages", onOpenLegacy)
        }
        toast?.let { SXToast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)) }
    }
}
