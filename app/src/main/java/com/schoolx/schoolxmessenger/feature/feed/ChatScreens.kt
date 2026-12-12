package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-06] Class group chat in the app (same API as the web Chat page, backend comms.erp.ts):
// - Groups: staff see the groups of the classes they teach (principal: all) and can make one for a class;
//   parents / students see their child's class group.
// - In a group, teachers and students both post. A blocked student (or every student when the group is
//   "only teachers post") reads but cannot post, and sees why.
// - Long-press a message to delete it: your own always; teachers of the group can delete any message.
// - Teachers of the group: "Students" to block / unblock a student, "Settings" to rename or make it teachers-only.
// - Chat with one family is off for now. The open group refreshes every 8 seconds. Same as iOS SXChat.swift.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// MARK: - models (snake_case from the server)
data class ChatGroups(val officeHours: Hours? = null, val rows: List<Group> = emptyList()) {
    data class Hours(val from: String = "", val to: String = "", val openNow: Boolean = true)
    data class Group(val id: String = "", val title: String? = null, val sectionId: String? = null, val staffOnly: Boolean = false, val lastText: String? = null,
                     val lastAt: String? = null, val unread: Int = 0, val canManage: Boolean = false, val canPost: Boolean = false, val blocked: Boolean = false, val members: Int = 0)
}
data class ChatThreadData(val id: String = "", val title: String? = null, val staffOnly: Boolean = false, val canManage: Boolean = false, val canPost: Boolean = false,
                          val blocked: Boolean = false, val cannotPostReason: String? = null, val rows: List<Msg> = emptyList()) {
    data class Msg(val id: String = "", val side: String = "", val name: String? = null, val studentId: String? = null, val text: String = "", val deleted: Boolean = false,
                   val at: String = "", val mine: Boolean = false, val canDelete: Boolean = false)
}
data class ChatMembers(val students: List<S> = emptyList(), val staff: List<T> = emptyList()) {
    data class S(val id: String = "", val name: String = "", val rollNumber: String? = null, val blocked: Boolean = false)
    data class T(val id: String = "", val name: String = "", val role: String = "")
}
data class ChatClass(val id: String = "", val name: String = "", val sections: List<Sec> = emptyList()) { data class Sec(val id: String = "", val name: String = "") }

/** server time → "4:05 pm" today, else "6 Dec, 4:05 pm" */
internal fun chatTime(iso: String?): String = runCatching {
    val p = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val d = p.parse(iso!!.take(19))!!
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    val today = day.format(java.util.Date()) == day.format(d)
    SimpleDateFormat(if (today) "h:mm a" else "d MMM, h:mm a", Locale("en", "IN")).format(d).replace("AM", "am").replace("PM", "pm")
}.getOrDefault("")

private fun initialsOf(s: String?) = (s ?: "").split(" ").mapNotNull { it.firstOrNull()?.uppercase() }.take(2).joinToString("")

@Composable
// [2026-12-13] onBack null = no back button (the right side of the tablet split has nowhere to go back to)
private fun ChatTopBar(title: String, subtitle: String?, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    val top = LocalTopInset.current
    Row(Modifier.fillMaxWidth().clip(SX.headerShape).background(SX.headerBrush).padding(top = top + 10.dp, bottom = 16.dp, start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
private fun BarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.padding(start = 6.dp).size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
    }

// MARK: - groups list
@Composable
fun ChatGroupsScreen(onBack: () -> Unit, parent: Boolean) {
    var data by remember { mutableStateOf<ChatGroups?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf(false) }
    LaunchedEffect(reload) { try { data = FeedApi.chatGroups(); error = null } catch (e: Exception) { error = e.message } }
    // [2026-12-13] tablet / wide (SXSplit): groups on the left, the open group on the right; phone unchanged
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        if (w >= SXSplit.minWidth) {
            val shown = open ?: data?.rows?.firstOrNull()?.id
            // unread counts on the left follow the group that was read on the right
            LaunchedEffect(open) { if (open != null) reload++ }
            SXSplitPane(w, list = { ChatGroupsList(data, error, parent, shown, onBack, { reload++ }, { making = true }) { open = it } }) {
                if (shown != null) key(shown) { ChatThreadScreen(shown, onBack = null) }
                else SXSplitPlaceholder(Icons.Filled.Forum, "Choose a group", "Tap a group on the left to open it here.")
            }
        } else {
            BackHandler(enabled = open != null) { open = null; reload++ }
            val o = open
            if (o != null) ChatThreadScreen(o) { open = null; reload++ }
            else ChatGroupsList(data, error, parent, null, onBack, { reload++ }, { making = true }) { open = it }
        }
    }
    if (making) NewGroupDialog({ making = false }) { id -> making = false; reload++; open = id }
}

/** The groups column: the whole phone screen, or the left side on a tablet (selected = highlighted row). */
@Composable
private fun ChatGroupsList(data: ChatGroups?, error: String?, parent: Boolean, selected: String?, onBack: () -> Unit, onRetry: () -> Unit, onNew: () -> Unit, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        ChatTopBar("Class group", if (parent) listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ") else "Talk with your classes", onBack) {
            if (!parent) BarIcon(Icons.Filled.Add, "New group", onNew)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val d = data
            when {
                d == null && error != null -> SAError(error, onRetry)
                d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
                d.rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp)) {
                    SXEmptyState(Icons.Filled.Forum, "No group yet", if (parent) "When the school opens a group for your child's class, you can talk with the teachers and the class here." else "Tap + to make a group for a class you teach. All its students and teachers are in it.")
                }
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(d.rows, key = { it.id }) { g ->
                        val on = g.id == selected
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) SX.tint else Color.White)
                            .border(1.5.dp, if (on) SX.indigo.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(18.dp))
                            .clickable { onOpen(g.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(46.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Groups, null, tint = SX.indigo) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(g.title ?: "Class group", style = SX.headline, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text(chatTime(g.lastAt), style = SX.caption)
                                }
                                Text(g.lastText ?: "${g.members} students · no messages yet", style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (g.blocked) Text("You cannot post in this group", style = SX.caption.copy(color = SX.red))
                                else if (g.staffOnly) Text("Only teachers post", style = SX.caption.copy(color = SX.amber))
                            }
                            if (g.unread > 0) Box(Modifier.padding(start = 8.dp).clip(CircleShape).background(SX.indigo).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("${g.unread}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewGroupDialog(onClose: () -> Unit, onMade: (String) -> Unit) {
    var classes by remember { mutableStateOf<List<ChatClass>?>(null) }
    var pick by remember { mutableStateOf<Pair<String, String>?>(null) }
    var name by remember { mutableStateOf("") }
    var only by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { classes = runCatching { FeedApi.chatClasses() }.getOrDefault(emptyList()) }
    AlertDialog(onDismissRequest = onClose, title = { Text("New group", style = SX.headline) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("All students of the class (their parents' app) and its teachers are in the group.", style = SX.caption)
                val cs = classes
                if (cs == null) CircularProgressIndicator(color = SX.indigo, modifier = Modifier.size(24.dp))
                else {
                    val opts = cs.flatMap { c -> c.sections.map { s -> s.id to "${c.name}-${s.name}" } }
                    // section chips, wrap 4 a row
                    opts.chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { o ->
                                val on = pick?.first == o.first
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) SX.indigo else SX.tint).clickable { pick = o; name = "Class ${o.second}" }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(o.second, color = if (on) Color.White else SX.indigo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Group name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Only teachers post", style = SX.body, modifier = Modifier.weight(1f))
                    Switch(only, { only = it }, colors = SwitchDefaults.colors(checkedTrackColor = SX.indigo))
                }
            }
        },
        confirmButton = { TextButton(enabled = pick != null && !busy, onClick = {
            busy = true
            scope.launch {
                try { onMade(FeedApi.chatMakeGroup(pick!!.first, name, only)) } catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() }
                busy = false
            }
        }) { Text(if (busy) "Making…" else "Make group", color = SX.indigo, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } })
}

// MARK: - one group
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(id: String, onBack: (() -> Unit)?) {
    var data by remember { mutableStateOf<ChatThreadData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<ChatThreadData.Msg?>(null) }
    var members by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val toast = { m: String? -> android.widget.Toast.makeText(ctx, m ?: "", android.widget.Toast.LENGTH_LONG).show() }
    suspend fun load() { try { val n = FeedApi.chatMessages(id); val grew = n.rows.size != data?.rows?.size; data = n; error = null; if (grew && n.rows.isNotEmpty()) list.animateScrollToItem(n.rows.size - 1) } catch (e: Exception) { if (data == null) error = e.message } }
    LaunchedEffect(id, tick) { load() }
    // new messages show up while the group is open
    LaunchedEffect(id) { while (true) { delay(8000); load() } }
    // on the tablet split the system back closes the whole Chat screen (handled by the list), not this group
    if (onBack != null) BackHandler(onBack = onBack)
    val d = data
    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        ChatTopBar(d?.title ?: "Class group", if (d?.staffOnly == true) "Only teachers post" else "Teachers and students", onBack) {
            if (d?.canManage == true) { BarIcon(Icons.Filled.Block, "Students") { members = true }; BarIcon(Icons.Filled.Settings, "Settings") { settings = true } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                d == null && error != null -> SAError(error!!) { tick++ }
                d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
                d.rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp)) { SXEmptyState(Icons.Filled.Forum, "No messages yet", "Say hello to the class.") }
                else -> LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(d.rows, key = { it.id }) { m ->
                        Box(Modifier.fillMaxWidth(), contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart) {
                            Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (m.deleted) Color.Transparent else if (m.mine) SX.indigo else Color.White)
                                .border(1.dp, if (m.deleted) SX.hairline else Color.Transparent, RoundedCornerShape(16.dp))
                                .combinedClickable(onClick = {}, onLongClick = { if (m.canDelete) toDelete = m })
                                .padding(horizontal = 12.dp, vertical = 8.dp)) {
                                if (!m.mine) Text((m.name ?: "") + if (m.side == "staff") " · teacher" else "", style = SX.captionBold.copy(color = if (m.side == "staff") SX.indigo else SX.ink))
                                if (m.deleted) Text("This message was deleted", style = SX.body.copy(color = SX.muted, fontStyle = FontStyle.Italic))
                                else Text(m.text, style = SX.body.copy(color = if (m.mine) Color.White else SX.ink))
                                Text(chatTime(m.at), style = SX.caption.copy(color = if (m.mine && !m.deleted) Color.White.copy(alpha = 0.8f) else SX.muted, fontSize = 11.sp))
                            }
                        }
                    }
                }
            }
        }
        if (d != null) {
            if (d.canPost) Row(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().imePadding().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(text, { text = it.take(2000) }, placeholder = { Text("Message to ${d.title ?: "the class"}") }, modifier = Modifier.weight(1f).heightIn(max = 140.dp), shape = RoundedCornerShape(22.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(48.dp).clip(CircleShape).background(if (text.isBlank() || sending) SX.hairline else SX.indigo).clickable(enabled = text.isNotBlank() && !sending) {
                    val v = text.trim(); sending = true
                    scope.launch { try { FeedApi.chatSend(id, v); text = ""; load() } catch (e: Exception) { toast(e.message) }; sending = false }
                }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White) }
            } else Text(d.cannotPostReason?.ifBlank { null } ?: "You cannot post in this group", style = SX.caption.copy(color = if (d.blocked) SX.red else SX.muted),
                modifier = Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().padding(16.dp))
        }
    }
    toDelete?.let { m ->
        AlertDialog(onDismissRequest = { toDelete = null }, title = { Text("Delete this message?", style = SX.headline) },
            text = { Text(if (m.mine) "It will be deleted for everyone in the group." else "${m.name}'s message will be deleted for everyone in the group.", style = SX.body) },
            confirmButton = { TextButton(onClick = { toDelete = null; scope.launch { try { FeedApi.chatDelete(m.id); load() } catch (e: Exception) { toast(e.message) } } }) { Text("Delete", color = SX.red, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } })
    }
    if (members) ChatMembersDialog(id) { members = false; tick++ }
    if (settings && d != null) ChatSettingsDialog(id, d) { changed -> settings = false; if (changed) tick++ }
}

@Composable
private fun ChatMembersDialog(id: String, onClose: () -> Unit) {
    var m by remember { mutableStateOf<ChatMembers?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) { m = runCatching { FeedApi.chatMembers(id) }.getOrElse { android.widget.Toast.makeText(ctx, it.message, android.widget.Toast.LENGTH_LONG).show(); ChatMembers() } }
    AlertDialog(onDismissRequest = onClose, title = { Text("Students", style = SX.headline) },
        text = {
            val x = m
            if (x == null) CircularProgressIndicator(color = SX.indigo)
            else LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text("A blocked student can still read the group but cannot post.", style = SX.caption) }
                items(x.students, key = { it.id }) { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) { Text(initialsOf(s.name), color = SX.indigo, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = SX.headline.copy(fontSize = 14.sp))
                            if (s.blocked) Text("Blocked", style = SX.caption.copy(color = SX.red)) else if (!s.rollNumber.isNullOrBlank()) Text("Roll ${s.rollNumber}", style = SX.caption)
                        }
                        TextButton(enabled = busy == null, onClick = {
                            busy = s.id
                            scope.launch {
                                try { val msg = "${s.name}: " + FeedApi.chatBlock(id, s.id, !s.blocked).lowercase(); m = x.copy(students = x.students.map { if (it.id == s.id) it.copy(blocked = !s.blocked) else it }); android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show() }
                                catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() }
                                busy = null
                            }
                        }) { Text(if (s.blocked) "Unblock" else "Block", color = if (s.blocked) SX.indigo else SX.red, fontWeight = FontWeight.SemiBold) }
                    }
                }
                if (x.staff.isNotEmpty()) {
                    item { Text("Teachers", style = SX.headline, modifier = Modifier.padding(top = 8.dp)) }
                    items(x.staff, key = { "t" + it.id }) { t -> Text("${t.name} · ${t.role}", style = SX.body) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done", color = SX.indigo, fontWeight = FontWeight.SemiBold) } })
}

@Composable
private fun ChatSettingsDialog(id: String, d: ChatThreadData, onClose: (Boolean) -> Unit) {
    var name by remember { mutableStateOf(d.title ?: "") }
    var only by remember { mutableStateOf(d.staffOnly) }
    var busy by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = { onClose(false) }, title = { Text("Group settings", style = SX.headline) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Group name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Only teachers post", style = SX.body); Text("Students can only read", style = SX.caption) }
                    Switch(only, { only = it }, colors = SwitchDefaults.colors(checkedTrackColor = SX.indigo))
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy && name.isNotBlank(), onClick = {
            busy = true
            scope.launch { try { FeedApi.chatSaveGroup(id, name.trim(), only); onClose(true) } catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() }; busy = false }
        }) { Text("Save", color = SX.indigo, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = { onClose(false) }) { Text("Cancel") } })
}
