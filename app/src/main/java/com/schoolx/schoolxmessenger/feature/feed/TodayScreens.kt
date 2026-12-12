package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Phase 2: "Today" home screens (SchoolX.pdf p.3 principal, p.13 teacher, p.9 parent). Same
// content and behaviour as iOS TodayViews.swift:
//   principal  "Is anything going wrong right now?"  -> /today/principal
//   teacher    "What do I have to do next?"           -> /today/teacher
//   parent     "Anything I need to know or do today?" -> /today/parent
// Fee cards are left out while the fee module is on hold. The old dashboards stay as the "Modules" tab.

import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

/** Where a tap on a Today screen should go; the hosting fragment maps it to a real screen. */
sealed class TodayDestination {
    data class Create(val kind: SXPostKind) : TodayDestination()
    object TakeAttendance : TodayDestination()
    object AttendanceReport : TodayDestination()
    object StudentLeaveApprovals : TodayDestination()
    object StaffLeaveApprovals : TodayDestination()
    object StaffAttendance : TodayDestination()
    object Punch : TodayDestination()
    object Messages : TodayDestination()
    object ChildAttendance : TodayDestination()
    object HomeworkTab : TodayDestination()
    object FromSchoolTab : TodayDestination()
    object Exams : TodayDestination()
    object Events : TodayDestination()
    object Calendar : TodayDestination()       // [2026-11-27] school calendar: holidays, events, exam days
    object Notifications : TodayDestination()   // [2026-11-21] header bell, same as Modules
    object AccountMenu : TodayDestination()     // Switch role / Log out
}

/** [2026-11-21] Bell (with a dot when something is unread) and the Switch role / Log out menu. */
@Composable
private fun HeaderButtons(unread: Boolean, onNavigate: (TodayDestination) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // [2026-11-27] School calendar
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { onNavigate(TodayDestination.Calendar) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.CalendarMonth, "School calendar", tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { onNavigate(TodayDestination.Notifications) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Notifications, if (unread) "Notifications, unread" else "Notifications", tint = Color.White, modifier = Modifier.size(20.dp))
            if (unread) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 9.dp).size(8.dp).clip(CircleShape).background(Color(0xFFF95C5C)))
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { onNavigate(TodayDestination.AccountMenu) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Menu, "Switch role or log out", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

// MARK: - Models

/** Staff side: the server decides whether this login sees the principal overview or the teacher day. */
class StaffTodayModel : ViewModel() {
    var principal by mutableStateOf<PrincipalToday?>(null)
    var teacher by mutableStateOf<TeacherToday?>(null)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    // [2026-12-01] top spinner only for a pull-down (like iOS); background reloads (app resume, push, filters, next page) stay silent, and it always stops within 20 s
    var refreshing by mutableStateOf(false)
    fun refresh() { refreshing = true; if (!loading) load() }
    private var isPrincipal: Boolean? = null

    fun load() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            // [2026-12-01] 20 s cap: the client waits up to 90 s per call, so on a bad network the
            // pull-to-refresh spinner sat at the top for minutes. Now it always stops.
            try {
                kotlinx.coroutines.withTimeout(20_000) {
                    val school = FeedSession.schoolId
                    if (isPrincipal != false) {
                        // /today/principal only answers for principal/admin (the stored role can't be trusted:
                        // a principal who picked their profile on the role screen is saved as "teaching")
                        val p = try { FeedApi.todayPrincipal(school) } catch (_: FeedApiException) { null }
                        if (p != null) { principal = p; isPrincipal = true; error = null; return@withTimeout }
                        isPrincipal = false
                    }
                    teacher = FeedApi.todayTeacher(school)
                    error = null
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                if (principal == null && teacher == null) error = "The network is slow. Pull down to try again."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (principal == null && teacher == null) error = e.message
            } finally { loading = false; refreshing = false }
        }
    }
}

class ParentTodayModel : ViewModel() {
    var data by mutableStateOf<ParentToday?>(null)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    // [2026-12-01] top spinner only for a pull-down (like iOS); background reloads (app resume, push, filters, next page) stay silent, and it always stops within 20 s
    var refreshing by mutableStateOf(false)
    fun refresh() { refreshing = true; if (!loading) load() }
    var studentId by mutableStateOf(FeedSession.studentId)

    fun load() {
        if (loading) return
        loading = true
        viewModelScope.launch {
            // [2026-12-01] 20 s cap so the refresh spinner always stops
            try { data = kotlinx.coroutines.withTimeout(20_000) { FeedApi.todayParent(studentId) }; error = null }
            catch (e: kotlinx.coroutines.TimeoutCancellationException) { if (data == null) error = "The network is slow. Pull down to try again." }
            catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; if (data == null) error = e.message }
            finally { loading = false; refreshing = false }
        }
    }

    /** Switching child here switches it for the whole app, like the old dashboard does. */
    fun select(id: String) {
        SessionManager.userDetails?.childDetails?.firstOrNull { it.studentId == id }?.let { SessionManager.selectChild(it) }
        studentId = id
        load()
    }
}

// MARK: - Shared pieces

/** Name for the greeting: the first word that isn't a title or an initial.
 *  "Dr. K. S. Ramanathan" -> "Ramanathan", "Mrs. Meenakshi Sundaram" -> "Meenakshi". */
private val TITLES = setOf("dr", "mr", "mrs", "ms", "miss", "prof", "sir", "smt", "shri", "sri", "thiru", "tmt")
fun greetingName(name: String): String {
    val words = name.split(" ").filter { it.isNotBlank() }
    return words.map { it.trim('.', ',') }.firstOrNull { it.length > 1 && it.lowercase() !in TITLES }
        ?: words.firstOrNull().orEmpty()
}

@Composable
private fun TodayHeader(date: String, greeting: String, name: String, subtitle: String, trailing: @Composable () -> Unit = {}) {
    val first = greetingName(name)
    Row(
        // [2026-11-21] Common top bar: Modules' brand gradient, drawn up behind the status bar
        Modifier.fillMaxWidth().background(SX.headerBrush, SX.headerShape)
            .padding(start = 20.dp, end = 20.dp, top = LocalTopInset.current + 12.dp, bottom = 60.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f)) {
            Text(SXDate.day(date).uppercase(), style = SX.captionBold.copy(color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp))
            Spacer(Modifier.height(4.dp))
            Text(if (first.isEmpty()) greeting else "$greeting, $first", style = SX.title(26).copy(color = Color.White), maxLines = 2)
            if (subtitle.isNotEmpty()) Text(subtitle, style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
            SXYearChip(Modifier.padding(top = 6.dp))   // [2026-12-13] academic year switch
        }
        trailing()
    }
}

@Composable
private fun SectionTitle(text: String, badge: Int? = null, action: Pair<String, () -> Unit>? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = SX.title(19))
        if (badge != null && badge > 0) {
            Spacer(Modifier.width(8.dp))
            Text("$badge", style = SX.captionBold.copy(color = Color.White), modifier = Modifier.clip(CircleShape).background(SX.red).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Spacer(Modifier.weight(1f))
        if (action != null) Text(action.first, style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.clickable(onClick = action.second).padding(4.dp))
    }
}

@Composable
private fun ActionRow(icon: ImageVector, tint: Color, bg: Color, title: String, subtitle: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.headline)
            if (subtitle.isNotEmpty()) Text(subtitle, style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onClick != null) Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
    }
}

@Composable
private fun QuickTile(title: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(SX.tint), contentAlignment = Alignment.Center) { Icon(icon, null, tint = SX.indigo) }
        Spacer(Modifier.height(6.dp))
        Text(title, style = SX.caption.copy(color = SX.ink, fontSize = 12.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
    }
}

@Composable
private fun LoadingOrError(error: String?, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (error != null) {
            SXEmptyState(Icons.Filled.WifiOff, "Couldn't load today", error)
            SXSecondaryButton("Try again", icon = Icons.Filled.Refresh, onClick = retry)
        } else CircularProgressIndicator(Modifier.padding(top = 40.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayScaffold(loading: Boolean, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    PullToRefreshBox(isRefreshing = loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize().background(SX.canvas)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }
    }
}

// MARK: - Staff root

@Composable
fun StaffTodayScreen(model: StaffTodayModel, onNavigate: (TodayDestination) -> Unit) {
    LaunchedEffect(Unit) { if (model.principal == null && model.teacher == null) model.load() }
    val p = model.principal
    val t = model.teacher
    when {
        p != null -> PrincipalTodayContent(p, model.refreshing, { model.refresh() }, onNavigate)
        t != null -> TeacherTodayContent(t, model.refreshing, { model.refresh() }, onNavigate)
        else -> TodayScaffold(false, { model.load() }) {
            TodayHeader(SXDate.ymd(SXYearStore.today()), "Hello", "", "")
            LoadingOrError(model.error) { model.load() }
        }
    }
}

// MARK: - Principal (p.3)

@Composable
private fun PrincipalTodayContent(d: PrincipalToday, loading: Boolean, refresh: () -> Unit, onNavigate: (TodayDestination) -> Unit) {
    TodayScaffold(loading, refresh) {
        TodayHeader(d.date, d.greeting, d.name.orEmpty(), listOfNotNull(d.roleLabel, d.school.name, d.school.academicYear?.let { "AY $it" }).joinToString(" · ")) {
            HeaderButtons(unread = false, onNavigate = onNavigate)
        }
        SXCardColumns(Modifier.offset(y = (-40).dp).padding(horizontal = 16.dp)) {   // [2026-12-13] tablet / wide: the same cards in the same order, two side by side; phone = one column as before
            Box(Modifier.sxFullWidth()) { EmergencyCards(d.emergencies, role = "staff") }
            Box(Modifier.sxFullWidth()) { TrialBanner(TrialPlace.HOME) }   // [2026-12-03] "You are using the 7-day trial" + calls left
            // [2026-11-22] Emergency / needs-attention staff leave: first thing on the principal's Today
            if (d.urgentStaffLeaves.isNotEmpty()) Box(Modifier.sxFullWidth()) { UrgentStaffLeaveCard(d.urgentStaffLeaves) { onNavigate(TodayDestination.StaffLeaveApprovals) } }
            // [2026-11-25] Timetable: who is in class now, who is late, classes that need a teacher
            Box { PrincipalLiveCard() }
            Box { FeeTodayCard() }   // [2026-12-03] fees collected / pending / today (only when the school uses the fee module)
            // Today at school
            Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Today at school", style = SX.headline, modifier = Modifier.weight(1f))
                    SXTag("Live", SX.green, SX.greenBg)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val s = d.students
                    var foot = String.format(Locale.US, "%.1f%%", s.percent)
                    s.changeVsLast?.let { foot += String.format(Locale.US, " · %s%.1f%% vs last", if (it >= 0) "+" else "", it) }
                    StatTile("Students present", "${s.present}", "/${s.total}", if (s.total > 0) s.present.toFloat() / s.total else 0f, foot, Modifier.weight(1f)) { onNavigate(TodayDestination.AttendanceReport) }
                    val st = d.staff
                    StatTile("Staff present", "${st.present}", "/${st.total}", if (st.total > 0) st.present.toFloat() / st.total else 0f,
                        "${st.onLeave} on leave · ${st.notPunched} not punched", Modifier.weight(1f)) { onNavigate(TodayDestination.StaffAttendance) }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SX.amberBg)
                        .clickable { onNavigate(approvalsTarget(d)) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Waiting for you", style = SX.caption.copy(color = SX.amber))
                        Text("${d.approvals.total} approval${if (d.approvals.total == 1) "" else "s"}", style = SX.title(22))
                        Text("${d.approvals.studentLeave} student · ${d.approvals.staffLeave} staff leave", style = SX.caption.copy(color = SX.amber))
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = SX.amber)
                }
                // [2026-11-22] Staff Attendance Report on Today (present / late / OD / leave / absent)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SX.canvas)
                        .clickable { onNavigate(TodayDestination.StaffAttendance) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE0F7F2)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.CalendarMonth, null, tint = Color(0xFF0F766E), modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        val st = d.staff
                        Text("Staff Attendance Report", style = SX.captionBold)
                        Text("Today: ${maxOf(0, st.present - st.late - st.od)} present · ${st.late} late · ${st.od} OD · ${st.onLeave} leave · ${st.notPunched} absent", style = SX.caption, maxLines = 2)
                    }
                    Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
                }
            }

            // Needs your attention
            val att = d.attention.filter { it.kind != "urgent_staff_leave" } // urgent leave has its own card on top
            if (att.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Needs your attention", badge = att.size)
                Column(Modifier.fillMaxWidth().sxCard(12.dp)) {
                    att.forEachIndexed { i, a ->
                        val (fg, bg) = attentionTint(a.kind)
                        val sub = if (a.kind == "attendance_not_marked" && d.sectionsNotMarked.isNotEmpty()) {
                            val names = d.sectionsNotMarked.take(5).joinToString(", ") { it.label }
                            if (d.sectionsNotMarked.size > 5) "$names +${d.sectionsNotMarked.size - 5}" else names
                        } else a.subtitle
                        val target = attentionTarget(a.kind, d)
                        ActionRow(attentionIcon(a.kind), fg, bg, a.title, sub, target?.let { dest -> { onNavigate(dest) } })
                        if (i < att.size - 1) HorizontalDivider(color = SX.hairline)
                    }
                }
            }

            // Insight
            d.insight?.let { ins ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(SX.tint, Color.White)))
                        .border(1.dp, SX.indigo.copy(alpha = 0.15f), RoundedCornerShape(18.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = SX.violet, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp))
                        Text("SCHOOLX INSIGHT", style = SX.captionBold.copy(color = SX.violet, fontSize = 11.sp))
                    }
                    Text(ins.text, style = SX.headline)
                    Text(ins.students.take(4).joinToString(", ") { "${it.name} (${it.className})" } + if (ins.students.size > 4) "…" else "", style = SX.caption)
                    SXPrimaryButton("Message their parents", icon = Icons.AutoMirrored.Filled.Send) { onNavigate(TodayDestination.Create(SXPostKind.MESSAGE)) }
                }
            }

            // Quick create
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle("Quick create")
                Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row {
                        QuickTile("Message", Icons.Filled.ChatBubbleOutline, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.MESSAGE)) }
                        QuickTile("Voice", Icons.Filled.Mic, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.VOICE)) }
                        QuickTile("Notice", Icons.Filled.Campaign, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.NOTICE)) }
                        QuickTile("Homework", Icons.AutoMirrored.Filled.MenuBook, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.HOMEWORK)) }
                    }
                    Row {
                        QuickTile("Files", Icons.Filled.AttachFile, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.FILES)) }
                        QuickTile("Event", Icons.Filled.Star, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.EVENT)) }
                        QuickTile("Attendance", Icons.Filled.TaskAlt, Modifier.weight(1f)) { onNavigate(TodayDestination.AttendanceReport) }
                        QuickTile("Leave", Icons.Filled.EventAvailable, Modifier.weight(1f)) { onNavigate(approvalsTarget(d)) }
                    }
                }
            }

            // Recently sent
            if (d.recentPosts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Recently sent", action = "See all" to { onNavigate(TodayDestination.Messages) })
                d.recentPosts.forEach { p ->
                    val total = maxOf(p.recipientCount ?: 0, 0)
                    val seen = p.readCount ?: 0
                    Column(Modifier.fillMaxWidth().sxCard().clickable { onNavigate(TodayDestination.Messages) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SXTag(p.kind.label, p.kind.fg, p.kind.bg)
                            Text(p.audienceSummary.orEmpty(), style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(SXDate.short(p.sentAt), style = SX.caption)
                        }
                        Text(p.title, style = SX.headline)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SXProgressBar(if (total > 0) seen.toFloat() / total else 0f, Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            Text("$seen / $total seen", style = SX.captionBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(title: String, value: String, total: String, progress: Float, foot: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(SX.canvas).clickable(onClick = onClick).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = SX.caption)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = SX.title(24)); Text(total, style = SX.caption, modifier = Modifier.padding(bottom = 4.dp))
        }
        SXProgressBar(progress)
        Text(foot, style = SX.caption.copy(fontSize = 11.sp), maxLines = 2)
    }
}

private fun approvalsTarget(d: PrincipalToday): TodayDestination =
    if (d.approvals.studentLeave == 0 && d.approvals.staffLeave > 0) TodayDestination.StaffLeaveApprovals else TodayDestination.StudentLeaveApprovals

private fun attentionIcon(kind: String): ImageVector = when (kind) {
    "attendance_not_marked" -> Icons.Filled.TaskAlt
    "approvals" -> Icons.Filled.EventAvailable
    "concerns" -> Icons.Filled.ReportProblem
    "staff_not_punched" -> Icons.Filled.PersonOff
    else -> Icons.Filled.Inbox
}

private fun attentionTint(kind: String): Pair<Color, Color> = when (kind) {
    "attendance_not_marked" -> SX.amber to SX.amberBg
    "approvals" -> SX.indigo to SX.tint
    "concerns" -> SX.red to SX.redBg
    else -> SX.violet to SX.tint
}

private fun attentionTarget(kind: String, d: PrincipalToday): TodayDestination? = when (kind) {
    "attendance_not_marked" -> TodayDestination.AttendanceReport
    "approvals" -> approvalsTarget(d)
    "staff_not_punched" -> TodayDestination.StaffAttendance
    "urgent_staff_leave" -> TodayDestination.StaffLeaveApprovals
    else -> null
}

/** [2026-11-22] Red card on top of the principal's Today: staff leave marked Emergency / Needs attention. */
@Composable
private fun UrgentStaffLeaveCard(items: List<PrincipalToday.UrgentStaffLeave>, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SX.redBg)
            .border(1.dp, SX.red.copy(alpha = 0.35f), RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(SX.red), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Warning, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Text(
                if (items.size == 1) "Urgent staff leave" else "${items.size} urgent staff leaves",
                style = SX.headline.copy(color = SX.red), modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
            SXTag("Waiting for you", SX.red, Color.White)
        }
        items.take(3).forEach { l ->
            val days = if (l.days % 1.0 == 0.0) "${l.days.toInt()}" else String.format(Locale.US, "%.1f", l.days)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(10.dp)) {
                Row {
                    Text(l.staffName, style = SX.captionBold, modifier = Modifier.weight(1f))
                    Text(l.datesText, style = SX.caption.copy(color = SX.ink))
                }
                Text("${l.leaveType} · $days day${if (l.days == 1.0) "" else "s"} · ${l.reason}", style = SX.caption, maxLines = 2)
            }
        }
        if (items.size > 3) Text("+${items.size - 3} more", style = SX.caption.copy(color = SX.red))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.red).clickable { onOpen() }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) { Text("Review now", style = SX.headline.copy(color = Color.White, fontSize = 15.sp)) }
    }
}

// MARK: - Teacher (p.13)

@Composable
private fun TeacherTodayContent(d: TeacherToday, loading: Boolean, refresh: () -> Unit, onNavigate: (TodayDestination) -> Unit) {
    TodayScaffold(loading, refresh) {
        TodayHeader(d.date, d.greeting, d.name, d.roleLabel.orEmpty()) {
            HeaderButtons(unread = d.unreadFromManagement > 0, onNavigate = onNavigate)
        }
        SXCardColumns(Modifier.offset(y = (-40).dp).padding(horizontal = 16.dp)) {   // [2026-12-13] tablet / wide: the same cards in the same order, two side by side; phone = one column as before
            Box(Modifier.sxFullWidth()) { EmergencyCards(d.emergencies, role = "staff") }
            Box(Modifier.sxFullWidth()) { TrialBanner(TrialPlace.HOME) }   // [2026-12-03] "You are using the 7-day trial" + calls left
            // [2026-11-25] Class to go to now + "I'm in class" + swap requests (replaces the old now / next text)
            Box { TeacherTimetableCard() }
            Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row {
                    QuickTile("Attendance", Icons.Filled.TaskAlt, Modifier.weight(1f)) { onNavigate(TodayDestination.TakeAttendance) }
                    QuickTile("Homework", Icons.AutoMirrored.Filled.MenuBook, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.HOMEWORK)) }
                    QuickTile("Message", Icons.Filled.ChatBubbleOutline, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.MESSAGE)) }
                    QuickTile("Voice", Icons.Filled.Mic, Modifier.weight(1f)) { onNavigate(TodayDestination.Create(SXPostKind.VOICE)) }
                }
            }

            // Biometric attendance (punch) [2026-11-21: labelled, shows punch-out too]
            val punchedIn = d.punch?.punchedInAt
            Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {   // title + card stay together in one column
            SectionTitle("Biometric attendance")
            Row(Modifier.fillMaxWidth().sxCard(12.dp).clickable { onNavigate(TodayDestination.Punch) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(if (punchedIn != null) SX.greenBg else SX.amberBg), contentAlignment = Alignment.Center) {
                    Icon(if (punchedIn != null) Icons.Filled.CheckCircle else Icons.Filled.TouchApp, null, tint = if (punchedIn != null) SX.green else SX.amber)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (punchedIn != null) {
                        Text("Punched in at ${SXDate.short(punchedIn)}", style = SX.headline)
                        Text(listOfNotNull(
                            if (d.punch?.late == true) "Late" else "On time",
                            if (d.punch?.insideCampus == true) "inside campus" else null,
                            d.punch?.punchedOutAt?.let { "out at ${SXDate.short(it)}" }
                        ).joinToString(" · "), style = SX.caption)
                    } else {
                        Text("You haven't punched in", style = SX.headline)
                        Text("Tap to punch in", style = SX.caption)
                    }
                }
                if (punchedIn != null) SXTag("Present", SX.green, SX.greenBg) else Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
            }
            }

            // Timeline
            if (d.timeline.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Today")
                Column(Modifier.fillMaxWidth().sxCard(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    d.timeline.forEach { p ->
                        val isNow = p.id == d.now?.id
                        val isNext = p.id == d.next?.id
                        Row(verticalAlignment = Alignment.Top) {
                            Text(shortTime(p.time), style = SX.captionBold.copy(color = SX.muted), modifier = Modifier.width(52.dp).padding(top = 10.dp))
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (isNow || isNext) SX.tint else if (p.attendanceTaken) SX.greenBg.copy(alpha = 0.6f) else Color.Transparent)
                                    .padding(10.dp)
                            ) {
                                Text("${p.className} · ${p.subject}", style = SX.headline)
                                val note = if (p.attendanceTaken) "Attendance taken" else if (isNow) "Now" else if (isNext) "Next" else ""
                                if (note.isNotEmpty()) Text(note, style = SX.caption.copy(color = if (p.attendanceTaken) SX.green else SX.indigo))
                            }
                        }
                    }
                }
            }

            // To do
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("To do", badge = d.todo.size)
                if (d.todo.isEmpty()) Text("You're all caught up.", style = SX.body.copy(color = SX.muted), modifier = Modifier.fillMaxWidth().sxCard())
                else Column(Modifier.fillMaxWidth().sxCard(12.dp)) {
                    d.todo.forEachIndexed { i, t ->
                        val target = when (t.kind) {
                            "attendance" -> TodayDestination.TakeAttendance
                            "leave_requests" -> TodayDestination.StudentLeaveApprovals
                            "from_management" -> TodayDestination.Messages
                            else -> null
                        }
                        val icon = when (t.kind) {
                            "attendance" -> Icons.Filled.TaskAlt
                            "leave_requests" -> Icons.Filled.EventAvailable
                            else -> Icons.Filled.Inbox
                        }
                        ActionRow(icon, SX.indigo, SX.tint, t.title, t.subtitle, target?.let { dest -> { onNavigate(dest) } })
                        if (i < d.todo.size - 1) HorizontalDivider(color = SX.hairline)
                    }
                }
            }

            if (d.homeworkPostedToday > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Check, null, tint = SX.green, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                Text("${d.homeworkPostedToday} homework posted today", style = SX.captionBold.copy(color = SX.green))
            }
        }
    }
}

/** "10:20 AM - 11:00 AM" -> "10:20" */
private fun shortTime(s: String): String =
    s.split("-", "–").first().replace(" AM", "").replace(" PM", "").trim()

// MARK: - Parent (p.9)

@Composable
fun ParentTodayScreen(model: ParentTodayModel, onNavigate: (TodayDestination) -> Unit) {
    LaunchedEffect(Unit) { if (model.data == null) model.load() }
    val d = model.data
    if (d == null) {
        TodayScaffold(false, { model.load() }) {
            TodayHeader(SXDate.ymd(SXYearStore.today()), "Hello", "", "")
            LoadingOrError(model.error) { model.load() }
        }
        return
    }
    val context = LocalContext.current
    TodayScaffold(model.refreshing, { model.refresh() }) {
        TodayHeader(d.date, d.greeting, "", "") {
            HeaderButtons(unread = d.fromSchool.unread > 0, onNavigate = onNavigate)
        }
        SXCardColumns(Modifier.offset(y = (-48).dp).padding(horizontal = 16.dp)) {   // [2026-12-13] tablet / wide: the same cards in the same order, two side by side; phone = one column as before
            // Child chips
            if (d.children.size > 1) LazyRow(Modifier.sxFullWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {   // the child switcher goes across both columns
                items(d.children, key = { it.id }) { c ->
                    val on = c.id == d.child.id
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Color.White else Color.White.copy(alpha = 0.18f))
                            .clickable { model.select(c.id) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SXAvatar(c.name, 32.dp); Spacer(Modifier.width(8.dp))
                        Column {
                            Text(c.name, style = SX.captionBold.copy(color = if (on) SX.ink else Color.White))
                            Text(c.className, style = SX.caption.copy(fontSize = 11.sp, color = if (on) SX.muted else Color.White.copy(alpha = 0.85f)))
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }
            }

            Box(Modifier.sxFullWidth()) { EmergencyCards(d.emergencies, role = "parent") }

            // [2026-11-25] Timetable of the child's class (now / next, substitutes)
            val ttSection = com.schoolx.schoolxmessenger.core.service.SessionManager.userDetails?.childDetails
                ?.firstOrNull { it.studentId == d.child.id }?.sectionId
            if (!ttSection.isNullOrEmpty()) Box { StudentTimetableCard(ttSection, d.child.name) }

            // Attendance today
            val a = d.attendanceToday
            val (aIcon, aFg, aBg) = when (a.status) {
                "present" -> Triple(Icons.Filled.Check, SX.green, SX.greenBg)
                "absent" -> Triple(Icons.Filled.Close, SX.red, SX.redBg)
                "on_leave" -> Triple(Icons.Filled.CalendarMonth, SX.amber, SX.amberBg)
                "od" -> Triple(Icons.Filled.Check, SX.indigo, SX.tint)
                else -> Triple(Icons.Filled.Schedule, SX.amber, SX.amberBg)
            }
            Row(Modifier.fillMaxWidth().sxCard().clickable { onNavigate(TodayDestination.ChildAttendance) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(aBg), contentAlignment = Alignment.Center) { Icon(aIcon, null, tint = aFg) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val first = d.child.name.split(" ").firstOrNull().orEmpty()
                    // [2026-11-21] Half-day marking: say which half (forenoon / afternoon) the child missed.
                    val halfAbsent = when {
                        a.forenoon == "absent" && a.afternoon != "absent" -> " in the forenoon"
                        a.afternoon == "absent" && a.forenoon != "absent" -> " in the afternoon"
                        else -> " today"
                    }
                    Text(when (a.status) {
                        "present" -> "$first reached school"
                        "late" -> "$first reached school late"
                        "od" -> "$first is on duty (OD) today"
                        "absent" -> "$first is marked absent$halfAbsent"
                        "on_leave" -> "$first is on leave today"
                        else -> "Attendance not marked yet"
                    }, style = SX.headline)
                    Text(
                        if (a.status == "not_marked") "${d.child.className} · you'll see it here once the teacher marks it"
                        else listOfNotNull(a.markedAt?.let { SXDate.short(it) }, a.markedBy?.let { "marked by $it" }).joinToString(" · "),
                        style = SX.caption
                    )
                }
                Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
            }

            // Three numbers
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberTile("${d.attendanceTerm.percent.toInt()}%", "Attendance this term", Icons.Filled.TaskAlt, SX.indigo, Modifier.weight(1f)) { onNavigate(TodayDestination.ChildAttendance) }
                NumberTile("${d.homeworkDueCount}", "Homework due", Icons.AutoMirrored.Filled.MenuBook, SX.green, Modifier.weight(1f)) { onNavigate(TodayDestination.HomeworkTab) }
                val exam = d.upcoming.firstOrNull { it.kind == "exam" }
                if (exam != null) NumberTile(daysUntil(exam.date), "to ${exam.title.split(" · ").last()}", Icons.Filled.Assignment, SX.red, Modifier.weight(1f)) { onNavigate(TodayDestination.Exams) }
                else NumberTile("${d.fromSchool.unread}", "Unread from school", Icons.Filled.Inbox, SX.amber, Modifier.weight(1f)) { onNavigate(TodayDestination.FromSchoolTab) }
            }

            // Homework
            if (d.homeworkDue.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Homework", action = "See all" to { onNavigate(TodayDestination.HomeworkTab) })
                Column(Modifier.fillMaxWidth().sxCard(12.dp)) {
                    d.homeworkDue.forEachIndexed { i, h ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(4.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(if (i == 0) SX.green else SX.indigo))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(listOf(h.subject, h.title).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.headline, maxLines = 2)
                                Text(listOfNotNull(h.dueDate?.let { "Due ${SXDate.day(it)}" }, h.teacher).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption)
                            }
                            if (h.dueDate != null && isSoon(h.dueDate)) SXTag("Due soon", SX.amber, SX.amberBg)
                        }
                        if (i < d.homeworkDue.size - 1) HorizontalDivider(color = SX.hairline)
                    }
                }
            }

            // From school
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("From school", action = "See all" to { onNavigate(TodayDestination.FromSchoolTab) })
                if (d.fromSchool.latest.isEmpty()) Text("Nothing new from school.", style = SX.body.copy(color = SX.muted), modifier = Modifier.fillMaxWidth().sxCard())
                else d.fromSchool.latest.forEach { p ->
                    InboxCard(p, onAcknowledge = { onNavigate(TodayDestination.FromSchoolTab) }, onOpen = { url ->
                        openAttachment(context, url) // [2026-11-22] in-app preview (WebView), not Chrome
                    })
                }
            }

            // Coming up
            if (d.upcoming.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Coming up")
                Column(Modifier.fillMaxWidth().sxCard(12.dp)) {
                    d.upcoming.forEachIndexed { i, u ->
                        val exam = u.kind == "exam"
                        ActionRow(
                            if (exam) Icons.Filled.Assignment else if (u.isHoliday == true) Icons.Filled.WbSunny else Icons.Filled.Star,
                            if (exam) SX.red else SX.violet, if (exam) SX.redBg else SX.tint,
                            u.title, listOfNotNull(SXDate.day(u.date), u.time, u.venue).filter { it.isNotEmpty() }.joinToString(" · ")
                        ) { onNavigate(if (exam) TodayDestination.Exams else TodayDestination.Events) }
                        if (i < d.upcoming.size - 1) HorizontalDivider(color = SX.hairline)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumberTile(value: String, label: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.heightIn(min = 110.dp).sxCard(12.dp).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp)) }
        Text(value, style = SX.title(22), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        Text(label, style = SX.caption.copy(fontSize = 11.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun daysUntil(ymd: String): String {
    val d = try { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd.take(10)) } catch (_: Exception) { null } ?: return "–"
    val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val days = ((d.time - today.timeInMillis) / 86_400_000L).toInt()
    return if (days <= 0) "Today" else if (days == 1) "1 day" else "$days days"
}

private fun isSoon(ymd: String): Boolean {
    val d = try { java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd.take(10)) } catch (_: Exception) { null } ?: return false
    return d.time - System.currentTimeMillis() < 2 * 86_400_000L
}


// MARK: - Emergency cards (top of Today)
// [2026-11-21] Emergency voice / text messages this login received in the last 24 hours, above everything
// else on Today. The ✕ hides a card on this phone ("<role>:<post id>" in shared preferences); the sender
// never gets their own emergency here (server side), it stays in their Sent history.

private const val EMERGENCY_PREFS = "sx_emergency_dismissed"

@Composable
fun EmergencyCards(list: List<FeedPost>, role: String) {
    if (list.isEmpty()) return
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(EMERGENCY_PREFS, android.content.Context.MODE_PRIVATE) }
    var dismissed by remember { mutableStateOf(prefs.getStringSet("keys", emptySet()).orEmpty()) }
    val visible = list.filter { "$role:${it.id}" !in dismissed }
    if (visible.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        visible.forEach { post ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SX.redBg)
                    .border(1.5.dp, SX.red.copy(alpha = 0.55f), RoundedCornerShape(18.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = SX.red, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (post.voiceUrl.isNullOrEmpty()) "EMERGENCY MESSAGE" else "EMERGENCY VOICE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SX.red, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color.White).clickable {
                            val next = dismissed + "$role:${post.id}"
                            prefs.edit().putStringSet("keys", next.toSet()).apply()
                            dismissed = next
                        }.semantics { contentDescription = "Close emergency message" },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Close, null, tint = SX.red, modifier = Modifier.size(16.dp)) }
                }
                Text(post.title, style = SX.headline.copy(color = SX.ink))
                if (!post.body.isNullOrEmpty()) Text(post.body, style = SX.body.copy(color = SX.ink.copy(alpha = 0.85f)))
                post.voiceUrl?.takeIf { it.isNotEmpty() }?.let { VoicePlayer(it, post.voiceDuration ?: 0) }
                Text(listOfNotNull(post.senderName?.takeIf { it.isNotEmpty() }, post.senderRole?.takeIf { it.isNotEmpty() }, SXDate.short(post.sentAt)).joinToString(" · "), style = SX.caption)
            }
        }
    }
}
