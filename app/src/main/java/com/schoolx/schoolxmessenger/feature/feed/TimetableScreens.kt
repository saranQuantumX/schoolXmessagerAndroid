package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-25] Timetable for the day (design: "SchoolX Timetable – app screens" canvas). Same screens as iOS
// TimetableViews.swift.
//
// Parent / student : StudentTimetableCard on Today -> StudentTimetablePage (Mon–Sat chips, now period, substitutes)
// Teacher          : TeacherTimetableCard on Today ("Go to III-A now" + I'm in class, swap requests to answer)
//                    -> TeacherDayPage (my periods today, Swap on future periods) -> SwapPage
// Principal        : PrincipalLiveCard on Today (in class / not in class / needs a teacher)
//                    -> PrincipalLivePage -> CoverPage (teachers on approved leave) and SchoolTimetablePage
//
// Pages open in TimetableActivity (menus and Today cards) with the same school-coloured top bar as the other menus.
// The rules (mark from 5 min before, "not in class" after 10 min, approved leave only) live on the server.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// MARK: - Models (FeedApi's Gson maps snake_case to these names; every field has a default so a missing key is safe)

data class TTPeriod(val periodNo: Int = 0, val start: String = "", val end: String = "")
data class TTBreak(val afterPeriod: Int = 0, val name: String = "", val start: String = "", val end: String = "")
// [2026-11-26] freeLeft: free periods the teacher has left this week (or month: freeLeftPer); belowRule: giving them
// this period takes them under the school's free-period rule. The server already lists them most-free first.
data class TTFree(val staffId: String = "", val name: String = "", val freeLeft: Int? = null, val freeLeftPer: String? = null, val belowRule: Boolean? = null)

data class TTItem(
    val periodNo: Int = 0, val start: String? = null, val end: String? = null,
    val sectionId: String? = null, val className: String? = null, val subject: String? = null,
    val staffId: String? = null, val teacher: String? = null, val originalTeacher: String? = null,
    val kind: String? = null, val status: String = "", val checkedInAt: String? = null, val lateMinutes: Int? = null,
    val isNow: Boolean? = null, val isPast: Boolean? = null, val givenAway: Boolean? = null,
    val freeTeachers: List<TTFree>? = null,
)

data class TTDay(
    val date: String = "", val day: String = "", val workingDay: Boolean = false, val today: String = "",
    val periods: List<TTPeriod> = emptyList(), val breaks: List<TTBreak> = emptyList(),
    val nowPeriod: Int? = null, val minutesLeft: Int? = null, val className: String? = null, val teacher: String? = null,
    val items: List<TTItem> = emptyList(),
)

data class TTSwapRef(val periodNo: Int = 0, val className: String? = null, val start: String? = null)
data class TTSwap(
    val id: String = "", val date: String = "", val fromTeacher: String? = null, val toTeacher: String? = null,
    val give: TTSwapRef = TTSwapRef(), val takeBack: TTSwapRef? = null,
)

data class TTMyDay(
    val date: String = "", val day: String = "", val workingDay: Boolean = false,
    val periods: List<TTPeriod> = emptyList(), val breaks: List<TTBreak> = emptyList(),
    val teacher: String = "", val onLeaveToday: Boolean = false,
    val goNow: TTItem? = null, val next: TTItem? = null, val items: List<TTItem> = emptyList(),
    val swapIncoming: List<TTSwap> = emptyList(), val swapOutgoing: List<TTSwap> = emptyList(),
)

data class TTCounts(val inClass: Int = 0, val notInClass: Int = 0, val waiting: Int = 0, val needsTeacher: Int = 0, val free: Int = 0)
data class TTLive(
    val date: String = "", val periodNo: Int? = null, val period: TTPeriod? = null, val counts: TTCounts = TTCounts(),
    val classes: List<TTItem> = emptyList(), val teachersOnLeave: List<String> = emptyList(),
)

data class TTCoverTeacher(val staffId: String = "", val teacher: String? = null, val leaveType: String? = null, val session: String? = null, val periods: List<TTItem> = emptyList())
data class TTCover(val date: String = "", val stillNeeded: Int = 0, val teachers: List<TTCoverTeacher> = emptyList())

data class TTBackOption(val periodNo: Int = 0, val className: String? = null, val subject: String? = null, val start: String? = null)
data class TTFreeOption(val staffId: String = "", val name: String = "", val takeBackOptions: List<TTBackOption> = emptyList())
data class TTBusy(val staffId: String = "", val name: String = "", val reason: String = "")
data class TTSwapOptions(val period: TTItem = TTItem(), val free: List<TTFreeOption> = emptyList(), val busy: List<TTBusy> = emptyList())

data class TTSection(val sectionId: String = "", val className: String = "")
data class TTSlot(val staffId: String = "", val teacher: String = "")
data class TTSchool(val sections: List<TTSection> = emptyList(), val slots: List<TTSlot> = emptyList())

// [2026-11-25] History: acting classes (cover), periods left free, accepted swaps
data class TTHistBack(val periodNo: Int = 0, val start: String? = null, val className: String? = null, val subject: String? = null)
data class TTHistItem(
    val type: String = "", val date: String = "", val periodNo: Int = 0, val start: String? = null,
    val sectionId: String? = null, val className: String? = null, val subject: String? = null,
    val staffId: String? = null, val teacher: String? = null,                    // who taught it (nil when left free)
    val originalStaffId: String? = null, val originalTeacher: String? = null,    // whose period it was
    val reason: String? = null, val takeBack: TTHistBack? = null,
    val role: String? = null,                                                     // one staff: acting | covered | gave | took
)
data class TTHistDay(val date: String = "", val day: String = "", val items: List<TTHistItem> = emptyList())
data class TTHistCounts(val total: Int = 0, val cover: Int = 0, val free: Int = 0, val swap: Int = 0, val acting: Int = 0, val covered: Int = 0, val gave: Int = 0, val took: Int = 0)
data class TTHistStaff(val staffId: String = "", val name: String = "")
data class TTHistory(
    val from: String = "", val to: String = "", val staffId: String? = null, val staffName: String? = null, val canPickStaff: Boolean = false,
    val counts: TTHistCounts = TTHistCounts(), val staff: List<TTHistStaff> = emptyList(), val days: List<TTHistDay> = emptyList(),
)

// MARK: - Small shared pieces

private object TT {
    val blue = Color(0xFF175CD3)
    val blueBg = Color(0xFFE0EAFF)
    val grey = Color(0xFFF2F4F7)
    val breakFg = Color(0xFF93370D)

    /** "10:47 AM" from the server's ISO time */
    fun time(iso: String?): String = SXDate.parse(iso)?.let { SimpleDateFormat("h:mm a", Locale.US).format(it) } ?: ""

    /** Mon–Sat of this week as (label, yyyy-MM-dd) */
    fun weekDays(): List<Pair<String, String>> {
        val c = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; set(Calendar.DAY_OF_WEEK, Calendar.MONDAY) }
        val f = SimpleDateFormat("EEE", Locale.US)
        return (0 until 6).map { i ->
            val d = (c.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, i) }.time
            f.format(d) to SXDate.ymd(d)
        }
    }

    fun today(): String = SXDate.ymd(java.util.Date())
}

/** A small back stack for the pages of one timetable visit */
class TTNav(first: TTPage) {
    val stack = mutableStateListOf(first)
    fun push(p: TTPage) { stack.add(p) }
    fun pop(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; return false }
}

sealed class TTPage(val title: String, val subtitle: String? = null) {
    class Student(val sectionId: String, val childName: String) : TTPage("Timetable", childName.ifEmpty { null })
    object TeacherDay : TTPage("My classes today", "I'm in class · swap a period")
    class Swap(val item: TTItem) : TTPage("Swap a period", "P${item.periodNo} · Class ${item.className.orEmpty()}")
    object Live : TTPage("Classes right now", "In class · not in class · needs a teacher")
    object Cover : TTPage("Cover for leave", "Teachers on approved leave today")
    object School : TTPage("School timetable", "By class or by teacher")
    object History : TTPage("Swap & acting history", "Date-wise · whole school or one staff")
    object MyHistory : TTPage("My history", "Your swaps and acting classes")
}

/** [2026-11-25] Opens the timetable pages from a menu or a Today card (same top bar as the other menus) */
class TimetableActivity : androidx.activity.ComponentActivity() {
    companion object {
        private const val MODE = "mode"; private const val SECTION = "section_id"; private const val CHILD = "child_name"
        fun student(ctx: android.content.Context, sectionId: String, childName: String) =
            android.content.Intent(ctx, TimetableActivity::class.java).putExtra(MODE, "student").putExtra(SECTION, sectionId).putExtra(CHILD, childName)
        fun teacher(ctx: android.content.Context) = android.content.Intent(ctx, TimetableActivity::class.java).putExtra(MODE, "teacher")
        fun principal(ctx: android.content.Context) = android.content.Intent(ctx, TimetableActivity::class.java).putExtra(MODE, "principal")
        /** Parent menu: the selected child's class */
        fun openForSelectedChild(ctx: android.content.Context) {
            val child = com.schoolx.schoolxmessenger.core.service.SessionManager.selectedChild
            val sec = child?.sectionId
            if (sec.isNullOrEmpty()) {
                android.widget.Toast.makeText(ctx, "This child is not placed in a class yet. Please contact the school.", android.widget.Toast.LENGTH_LONG).show()
                return
            }
            ctx.startActivity(student(ctx, sec, child?.name.orEmpty()))
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        val first: TTPage = when (intent.getStringExtra(MODE)) {
            "student" -> TTPage.Student(intent.getStringExtra(SECTION).orEmpty(), intent.getStringExtra(CHILD).orEmpty())
            "principal" -> TTPage.Live
            else -> TTPage.TeacherDay
        }
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                CompositionLocalProvider(LocalTopInset provides top) { TTHost(first) { finish() } }
            }
        }
    }
}

/** The pages of one visit: school-coloured top bar (close on the first page, back on inner pages) + the page */
@Composable
fun TTHost(first: TTPage, onClose: () -> Unit) {
    val nav = remember { TTNav(first) }
    val back = { if (!nav.pop()) onClose() }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        val page = nav.stack.last()
        val isRoot = nav.stack.size == 1
        TTTopBar(page.title, page.subtitle, onBack = if (isRoot) null else back, onClose = if (isRoot) onClose else null)
        Box(Modifier.weight(1f).navigationBarsPadding()) {
            when (page) {
                is TTPage.Student -> StudentTimetablePage(page.sectionId)
                TTPage.TeacherDay -> TeacherDayPage(nav)
                is TTPage.Swap -> SwapPage(page.item) { nav.pop() }
                TTPage.Live -> PrincipalLivePage(nav)
                TTPage.Cover -> CoverPage()
                TTPage.School -> SchoolTimetablePage()
                TTPage.History, TTPage.MyHistory -> TimetableHistoryPage()
            }
        }
    }
}

/** Same look as SXTopBar (FeedDesign.kt) with a back arrow on inner pages */
@Composable
private fun TTTopBar(title: String, subtitle: String?, onBack: (() -> Unit)?, onClose: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().background(SX.headerBrush, SX.headerShape)
            .padding(start = 20.dp, end = 20.dp, top = LocalTopInset.current + 10.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) { RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.title(24).copy(color = Color.White))
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onClose != null) RoundIcon(Icons.Filled.Close, "Close", onClose)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Runs [action] each time the screen comes back (e.g. after the timetable pages close) */
@Composable
private fun OnResume(action: () -> Unit) {
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val latest by androidx.compose.runtime.rememberUpdatedState(action)
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) latest() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

@Composable
private fun TTStatusTag(item: TTItem) {
    when (item.status) {
        "in_class" -> SXTag("In class" + (item.checkedInAt?.let { " · ${TT.time(it)}" } ?: ""), SX.green, SX.greenBg)
        "not_in_class" -> SXTag("Not in class · ${item.lateMinutes ?: 0} min late", SX.red, SX.redBg)
        "not_marked" -> SXTag("Not marked", SX.muted, TT.grey)
        "waiting" -> SXTag("Not marked yet", SX.muted, TT.grey)
        "needs_teacher" -> SXTag("Needs a teacher", SX.amber, SX.amberBg)
        "free" -> SXTag("Free", SX.muted, TT.grey)
        else -> {}
    }
}

/** One period row: P3 / 10:45 · subject · who (+ substitute / swap / status) */
@Composable
private fun TTPeriodRow(item: TTItem, showClass: Boolean = false, trailing: (@Composable () -> Unit)? = null) {
    val second = when {
        item.givenAway == true -> "Given to ${item.teacher ?: "another teacher"}"
        else -> {
            var who = if (showClass) item.className.orEmpty() else (item.teacher ?: "No teacher")
            val o = item.originalTeacher
            if (o != null && (item.kind == "cover" || item.kind == "swap")) who += if (showClass) " · for $o" else " · instead of $o"
            who
        }
    }
    val now = item.isNow == true
    Row(
        Modifier.fillMaxWidth()
            .alpha(if (item.isPast == true && !now) 0.6f else 1f)
            .clip(RoundedCornerShape(14.dp)).background(Color.White)
            .border(if (now) 2.dp else 1.dp, if (now) SX.indigo else SX.hairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("P${item.periodNo}", style = SX.headline.copy(fontWeight = FontWeight.Bold, color = if (now) SX.indigo else SX.ink))
            Text(item.start.orEmpty(), style = SX.caption.copy(fontSize = 11.sp))
        }
        Box(Modifier.width(1.dp).height(40.dp).background(SX.hairline))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (showClass) "${item.className.orEmpty()} · ${item.subject.orEmpty()}" else item.subject.orEmpty(), style = SX.headline.copy(fontSize = 15.sp))
            Text(second, style = SX.caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.kind == "cover") SXTag(if (showClass) "Cover" else "Substitute", TT.blue, TT.blueBg)
                if (item.kind == "swap") SXTag("Swap", TT.blue, TT.blueBg)
                if (item.givenAway != true) TTStatusTag(item)
            }
        }
        if (trailing != null) { Spacer(Modifier.width(6.dp)); trailing() }
    }
}

@Composable
private fun TTBreakRow(br: TTBreak) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.amberBg).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Coffee, null, tint = TT.breakFg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(br.name, style = SX.captionBold.copy(color = TT.breakFg), modifier = Modifier.weight(1f))
        Text("${br.start} – ${br.end}", style = SX.caption.copy(color = TT.breakFg))
    }
}

/** Periods in order with the breaks between them */
@Composable
private fun TTDayList(items: List<TTItem>, breaks: List<TTBreak>, showClass: Boolean = false, trailing: ((TTItem) -> (@Composable () -> Unit)?)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { it ->
            TTPeriodRow(it, showClass, trailing?.invoke(it))
            breaks.filter { b -> b.afterPeriod == it.periodNo }.forEach { b -> TTBreakRow(b) }
        }
    }
}

@Composable
private fun TTDayChips(days: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { (label, ymd) ->
            val on = ymd == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) SX.indigo else Color.White)
                    .border(1.dp, if (on) SX.indigo else SX.hairline, RoundedCornerShape(12.dp))
                    .clickable { onPick(ymd) },
                contentAlignment = Alignment.Center,
            ) { Text(label, style = SX.captionBold.copy(fontSize = 14.sp, color = if (on) Color.White else SX.ink)) }
        }
    }
}

@Composable
private fun TTMessage(text: String) {
    Text(text, style = SX.body.copy(color = SX.muted), modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun TTLoading() {
    Box(Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
}

@Composable
private fun TTNotice(text: String?, onDone: () -> Unit) {
    if (text != null) AlertDialog(onDismissRequest = onDone, confirmButton = { TextButton(onClick = onDone) { Text("OK") } }, title = { Text("Timetable") }, text = { Text(text) })
}

@Composable
private fun PageColumn(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun SmallButton(text: String, fg: Color = SX.ink, bg: Color = Color.White, border: Color? = SX.hairline, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, RoundedCornerShape(10.dp)) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = SX.captionBold.copy(color = fg), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */) }
}

// MARK: - Parent / student

@Composable
fun StudentTimetableCard(sectionId: String, childName: String) {
    var day by remember(sectionId) { mutableStateOf<TTDay?>(null) }
    val ctx = LocalContext.current
    var reload by remember { mutableStateOf(0) }
    OnResume { reload++ }
    LaunchedEffect(sectionId, reload) { day = runCatching { FeedApi.ttClassDay(sectionId, null) }.getOrNull() ?: day }
    val line = studentCardLine(day)
    Row(Modifier.fillMaxWidth().sxCard(14.dp).clickable { ctx.startActivity(TimetableActivity.student(ctx, sectionId, childName)) }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(SX.tint), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CalendarMonth, null, tint = SX.indigo)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Timetable", style = SX.headline)
            Text(line, style = SX.caption, maxLines = 2)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
    }
}

private fun studentCardLine(d: TTDay?): String {
    if (d == null) return "Today's periods and teachers"
    if (!d.workingDay) return "No school today"
    val now = d.items.firstOrNull { it.isNow == true }
    if (now != null) return "Now: P${now.periodNo} ${now.subject.orEmpty()} · ${now.teacher.orEmpty()}"
    val next = d.items.firstOrNull { it.isPast != true }
    if (next != null) return "Next: P${next.periodNo} ${next.subject.orEmpty()} · ${next.start.orEmpty()}"
    return "Classes are over for today"
}

@Composable
private fun StudentTimetablePage(sectionId: String) {
    val days = remember { TT.weekDays() }
    var date by remember { mutableStateOf(TT.today()) }
    var day by remember { mutableStateOf<TTDay?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(date) {
        runCatching { FeedApi.ttClassDay(sectionId, date) }.onSuccess { day = it; error = null }.onFailure { error = it.message }
    }
    PageColumn {
        day?.className?.let { Text("Class $it", style = SX.captionBold) }
        TTDayChips(days, date) { date = it }
        val d = day
        when {
            d != null && (!d.workingDay || d.items.isEmpty()) -> TTMessage(if (d.workingDay) "No timetable for this day yet" else "No school on ${d.day}")
            d != null -> {
                d.items.firstOrNull { it.isNow == true }?.let { now -> StudentNowCard(now, d.minutesLeft, d.items.firstOrNull { it.periodNo == now.periodNo + 1 }) }
                TTDayList(d.items, d.breaks)
            }
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
    }
}

@Composable
private fun StudentNowCard(item: TTItem, minutesLeft: Int?, next: TTItem?) {
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SXTag("Now · P${item.periodNo}", Color.White, SX.indigo)
            Spacer(Modifier.width(8.dp))
            Text("${item.start.orEmpty()} – ${item.end.orEmpty()}" + (minutesLeft?.let { " · $it min left" } ?: ""), style = SX.caption)
        }
        Text(item.subject.orEmpty(), style = SX.title(22))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(item.teacher ?: "No teacher", style = SX.body.copy(color = SX.muted))
            Spacer(Modifier.width(6.dp))
            TTStatusTag(item)
        }
        if (next != null) Text("Next: P${next.periodNo} ${next.subject.orEmpty()} · ${next.teacher.orEmpty()} · ${next.start.orEmpty()}", style = SX.caption)
    }
}

// MARK: - Teacher

/** On the teacher's Today: where to go now + "I'm in class", and swap requests to answer */
@Composable
fun TeacherTimetableCard() {
    val scope = rememberCoroutineScope()
    var day by remember { mutableStateOf<TTMyDay?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    var reload by remember { mutableStateOf(0) }
    OnResume { reload++ }   // back from the timetable pages: show the new state

    suspend fun load() { runCatching { FeedApi.ttMyDay() }.onSuccess { day = it; failed = false }.onFailure { failed = true } }
    LaunchedEffect(reload) { load(); while (true) { delay(60_000); load() } }   // refresh each minute: the "now" period moves

    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val d = day
        when {
            d != null -> {
                GoNowBlock(d, busy) { p -> scope.launch { busy = true; runCatching { FeedApi.ttCheckin(p) }.onFailure { notice = it.message }; load(); busy = false } }
                d.swapIncoming.forEach { s ->
                    SwapRequestBox(s) { ok -> scope.launch {
                        runCatching { FeedApi.ttRespond(s.id, ok) }.onSuccess { notice = if (ok) "Accepted. Your timetable is updated." else "Declined" }.onFailure { notice = it.message }
                        load()
                    } }
                }
            }
            failed -> Text("Timetable is not available yet", style = SX.caption)
            else -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo, modifier = Modifier.size(24.dp)) }
        }
        Row(Modifier.fillMaxWidth().clickable { ctx.startActivity(TimetableActivity.teacher(ctx)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("My timetable today", style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ChevronRight, null, tint = SX.indigo)
        }
    }
    TTNotice(notice) { notice = null }
}

/** "Go to III-A now" + the big green button (or "Marked at 10:47 AM") */
@Composable
private fun GoNowBlock(day: TTMyDay, busy: Boolean, onMark: (Int) -> Unit) {
    val g = day.goNow
    val n = day.next
    when {
        day.onLeaveToday -> Text("You are on leave today", style = SX.headline)
        g != null -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SXTag(if (g.isNow == true) "Now · P${g.periodNo}" else "Next · P${g.periodNo}", Color.White, SX.indigo)
                Text("${g.start.orEmpty()} – ${g.end.orEmpty()}", style = SX.caption)
                if (g.kind == "cover") SXTag("Cover", TT.blue, TT.blueBg)
            }
            Text("Class ${g.className.orEmpty()} · ${g.subject.orEmpty()}", style = SX.title(22))
            if (g.status == "in_class") {
                Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(SX.greenBg), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CheckCircle, null, tint = SX.green)
                    Spacer(Modifier.width(8.dp))
                    Text("Marked at ${TT.time(g.checkedInAt)}", style = SX.headline.copy(color = SX.green))
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(14.dp)).background(SX.green)
                        .clickable(enabled = !busy) { onMark(g.periodNo) }
                        .semantics { contentDescription = "I'm in class, period ${g.periodNo}" },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else Icon(Icons.Filled.Check, null, tint = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text("I'm in class", style = SX.headline.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White))
                }
                Text("Tap when you reach the class. The principal sees it.", style = SX.caption)
            }
        }
        n != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SXTag("Next · P${n.periodNo} · ${n.start.orEmpty()}")
            Text("Class ${n.className.orEmpty()} · ${n.subject.orEmpty()}", style = SX.headline)
            Text("“I'm in class” opens 5 minutes before the period.", style = SX.caption)
        }
        else -> Text(if (day.items.isEmpty()) "No classes on your timetable today" else "No more classes today", style = SX.headline)
    }
}

@Composable
private fun SwapRequestBox(swap: TTSwap, onAnswer: (Boolean) -> Unit) {
    var detail = "${SXDate.day(swap.date)} · P${swap.give.periodNo} ${swap.give.start.orEmpty()} · Class ${swap.give.className.orEmpty()}"
    swap.takeBack?.let { detail += ". They take your P${it.periodNo} ${it.className.orEmpty()}." }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(TT.blueBg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
            Icon(Icons.Filled.SwapHoriz, null, tint = TT.blue)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("${swap.fromTeacher ?: "A teacher"} asks you to take a period", style = SX.captionBold)
                Text(detail, style = SX.caption.copy(color = SX.ink.copy(alpha = 0.75f)))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Decline", border = null, modifier = Modifier.weight(1f).height(44.dp)) { onAnswer(false) }
            SmallButton("Accept", fg = Color.White, bg = TT.blue, border = null, modifier = Modifier.weight(1f).height(44.dp)) { onAnswer(true) }
        }
    }
}

/** All my periods today; future periods have a Swap button */
@Composable
private fun TeacherDayPage(nav: TTNav) {
    val scope = rememberCoroutineScope()
    var day by remember { mutableStateOf<TTMyDay?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { FeedApi.ttMyDay() }.onSuccess { day = it; error = null }.onFailure { error = it.message } }
    // reloads each time this page comes back to the top (after a swap request is sent)
    LaunchedEffect(nav.stack.size) { if (nav.stack.last() is TTPage.TeacherDay) load() }

    PageColumn {
        val d = day
        when {
            d != null -> {
                Column(Modifier.fillMaxWidth().sxCard()) {
                    GoNowBlock(d, busy) { p -> scope.launch { busy = true; runCatching { FeedApi.ttCheckin(p) }.onFailure { notice = it.message }; load(); busy = false } }
                }
                d.swapIncoming.forEach { s ->
                    SwapRequestBox(s) { ok -> scope.launch {
                        runCatching { FeedApi.ttRespond(s.id, ok) }.onSuccess { notice = if (ok) "Accepted. Your timetable is updated." else "Declined" }.onFailure { notice = it.message }
                        load()
                    } }
                }
                d.swapOutgoing.forEach { s ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Schedule, null, tint = SX.muted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Waiting for ${s.toTeacher.orEmpty()} · P${s.give.periodNo} ${s.give.className.orEmpty()}", style = SX.caption.copy(color = SX.ink), modifier = Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { runCatching { FeedApi.ttCancelSwap(s.id) }.onFailure { notice = it.message }; load() } }) { Text("Cancel") }
                    }
                }
                // [2026-11-25] my own swaps and acting classes
                LinkRow("My history: swaps & acting classes", Icons.Filled.History) { nav.push(TTPage.MyHistory) }
                Text("Today · ${d.day}", style = SX.headline, modifier = Modifier.padding(top = 4.dp))
                if (d.items.isEmpty()) TTMessage("No classes today")
                TTDayList(d.items, d.breaks, showClass = true) { it ->
                    val started = it.isPast == true || it.isNow == true
                    val asked = d.swapOutgoing.any { s -> s.give.periodNo == it.periodNo }
                    if (started || it.givenAway == true || asked) null
                    else ({
                        Row(
                            Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, SX.hairline, RoundedCornerShape(10.dp))
                                .clickable { nav.push(TTPage.Swap(it)) }.padding(horizontal = 10.dp)
                                .semantics { contentDescription = "Swap period ${it.periodNo}" },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.SwapHoriz, null, tint = SX.ink, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Swap", style = SX.captionBold)
                        }
                    })
                }
            }
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
    }
    TTNotice(notice) { notice = null }
}

/** Pick a free teacher for one of my periods (optionally take one of theirs back) */
@Composable
private fun SwapPage(item: TTItem, onSent: () -> Unit) {
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf<TTSwapOptions?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<TTFreeOption?>(null) }
    var takeBack by remember { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    LaunchedEffect(item.periodNo) { runCatching { FeedApi.ttSwapOptions(item.periodNo) }.onSuccess { options = it }.onFailure { error = it.message } }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TTPeriodRow(item, showClass = true)
            val o = options
            when {
                o != null -> {
                    Text("Who is free at ${item.start.orEmpty()}?", style = SX.headline)
                    if (o.free.isEmpty()) TTMessage("No teacher is free in this period")
                    o.free.forEach { f ->
                        val on = picked?.staffId == f.staffId
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White)
                                .border(if (on) 2.dp else 1.dp, if (on) SX.indigo else SX.hairline, RoundedCornerShape(14.dp))
                                .clickable { picked = f; takeBack = null }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SXAvatar(f.name, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(f.name, style = SX.headline.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                            SXTag("Free", SX.green, SX.greenBg)
                        }
                    }
                    o.busy.forEach { b ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.6f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(b.name, style = SX.body.copy(color = SX.muted), modifier = Modifier.weight(1f))
                            SXTag(b.reason, SX.muted, TT.grey)
                        }
                    }
                    val p = picked
                    if (p != null && p.takeBackOptions.isNotEmpty()) {
                        Text("Take one of ${p.name}'s periods back? (optional)", style = SX.captionBold, modifier = Modifier.padding(top = 6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("No, just help me", takeBack == null) { takeBack = null }
                            p.takeBackOptions.forEach { b -> Chip("P${b.periodNo} · ${b.className.orEmpty()}", takeBack == b.periodNo) { takeBack = b.periodNo } }
                        }
                    }
                    Text("They get a request. When they accept, both timetables change for that day only.", style = SX.caption)
                }
                error != null -> TTMessage(error!!)
                else -> TTLoading()
            }
        }
        val p = picked
        if (p != null) {
            Box(Modifier.fillMaxWidth().background(SX.canvas).padding(16.dp)) {
                SXPrimaryButton(if (sending) "Sending…" else "Send request to ${p.name}", Modifier.fillMaxWidth(), isLoading = sending) {
                    scope.launch {
                        sending = true
                        runCatching { FeedApi.ttRequestSwap(item.periodNo, p.staffId, takeBack) }.onSuccess { onSent() }.onFailure { notice = it.message }
                        sending = false
                    }
                }
            }
        }
    }
    TTNotice(notice) { notice = null }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) SX.tint else Color.White)
            .border(if (on) 2.dp else 1.dp, if (on) SX.indigo else SX.hairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = SX.captionBold.copy(color = if (on) SX.indigo else SX.ink)) }
}

// MARK: - Principal

@Composable
private fun LiveTile(n: Int, label: String, fg: Color, bg: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp)) {
        Text("$n", style = SX.title(24).copy(color = fg))
        Text(label, style = SX.captionBold.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LiveTiles(c: TTCounts) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LiveTile(c.inClass, "In class", SX.green, SX.greenBg, Modifier.weight(1f))
        LiveTile(c.notInClass, "Not in class", SX.red, SX.redBg, Modifier.weight(1f))
        LiveTile(c.needsTeacher, "Needs teacher", SX.amber, SX.amberBg, Modifier.weight(1f))
    }
}

/** On the principal's Today: this period's counts */
@Composable
fun PrincipalLiveCard() {
    var live by remember { mutableStateOf<TTLive?>(null) }
    val ctx = LocalContext.current
    var reload by remember { mutableStateOf(0) }
    OnResume { reload++ }
    LaunchedEffect(reload) { while (true) { live = runCatching { FeedApi.ttLive() }.getOrNull() ?: live; delay(60_000) } }

    Column(Modifier.fillMaxWidth().sxCard().clickable { ctx.startActivity(TimetableActivity.principal(ctx)) }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val l = live
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Classes right now", style = SX.headline, modifier = Modifier.weight(1f))
            if (l?.period != null) Text("P${l.periodNo} · ${l.period.start}", style = SX.caption)
            Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
        }
        if (l != null && l.periodNo != null) LiveTiles(l.counts)
        else Text(if (l == null) "Timetable" else "No more periods today", style = SX.caption)
    }
}

@Composable
private fun PrincipalLivePage(nav: TTNav) {
    var live by remember { mutableStateOf<TTLive?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(nav.stack.size) {
        while (nav.stack.last() is TTPage.Live) {
            runCatching { FeedApi.ttLive() }.onSuccess { live = it; error = null }.onFailure { error = it.message }
            delay(60_000)
        }
    }
    PageColumn {
        val l = live
        when {
            l != null && l.period != null && l.periodNo != null -> {
                Text("P${l.periodNo} · ${l.period.start} – ${l.period.end}", style = SX.caption)
                LiveTiles(l.counts)
                l.classes.filter { it.status != "no_period" }.forEach { c -> LiveRow(c) { nav.push(TTPage.Cover) } }
                if (l.teachersOnLeave.isNotEmpty()) Text("On leave today: ${l.teachersOnLeave.joinToString(", ")}", style = SX.caption)
            }
            l != null -> TTMessage("No more periods today")
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
        LinkRow("Cover for teachers on leave", Icons.Filled.PersonSearch) { nav.push(TTPage.Cover) }
        LinkRow("Full timetable", Icons.Filled.CalendarMonth) { nav.push(TTPage.School) }
        // [2026-11-25] date-wise swaps and acting classes, whole school or one staff
        LinkRow("Swap & acting history", Icons.Filled.History) { nav.push(TTPage.History) }
    }
}

@Composable
private fun LiveRow(c: TTItem, onAssign: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 52.dp, height = 48.dp).clip(RoundedCornerShape(12.dp)).background(SX.tint), contentAlignment = Alignment.Center) {
            Text(c.className.orEmpty(), style = SX.captionBold.copy(fontSize = 14.sp, color = SX.indigo))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${c.subject.orEmpty()} · ${c.teacher ?: "No teacher"}", style = SX.headline.copy(fontSize = 15.sp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (c.kind == "cover") SXTag("Cover", TT.blue, TT.blueBg)
                TTStatusTag(c)
            }
        }
        if (c.status == "needs_teacher") SmallButton("Assign", fg = Color.White, bg = SX.indigo, border = null, onClick = onAssign)
    }
}

@Composable
private fun LinkRow(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = SX.indigo)
        Spacer(Modifier.width(10.dp))
        Text(text, style = SX.captionBold, modifier = Modifier.weight(1f))
        Icon(Icons.Filled.ChevronRight, null, tint = SX.muted)
    }
}

/** Teachers on approved leave today: give each of their periods to a free teacher, or leave it free */
@Composable
private fun CoverPage() {
    val scope = rememberCoroutineScope()
    var cover by remember { mutableStateOf<TTCover?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    suspend fun load() { runCatching { FeedApi.ttCover() }.onSuccess { cover = it; error = null }.onFailure { error = it.message } }
    LaunchedEffect(Unit) { load() }
    fun act(p: TTItem, action: String, staffId: String? = null) {
        val date = cover?.date ?: return
        if (working) return
        scope.launch {
            working = true
            runCatching { FeedApi.ttAssign(date, p.sectionId.orEmpty(), p.periodNo, action, staffId) }.onFailure { notice = it.message }
            load(); working = false
        }
    }

    PageColumn {
        val c = cover
        when {
            c != null && c.teachers.isEmpty() -> TTMessage("No teacher is on approved leave today")
            c != null -> {
                if (c.stillNeeded > 0) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SX.amberBg).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = SX.amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${c.stillNeeded} period${if (c.stillNeeded == 1) "" else "s"} still need a teacher", style = SX.captionBold.copy(color = SX.amber))
                    }
                }
                c.teachers.forEach { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SXAvatar(t.teacher ?: "?", 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(t.teacher.orEmpty(), style = SX.headline)
                                Text(listOfNotNull(t.leaveType, t.session).joinToString(" · "), style = SX.caption)
                            }
                        }
                        t.periods.forEach { p -> CoverPeriodBox(p, working, ::act) }
                    }
                }
                Text("The teacher you pick gets a notification and sees “Cover” on their Today. Parents see the substitute.", style = SX.caption)
            }
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
    }
    TTNotice(notice) { notice = null }
}

@Composable
private fun CoverPeriodBox(p: TTItem, working: Boolean, act: (TTItem, String, String?) -> Unit) {
    Column(
        Modifier.fillMaxWidth().alpha(if (working) 0.6f else 1f).clip(RoundedCornerShape(14.dp)).background(Color.White)
            .border(1.dp, SX.hairline, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("P${p.periodNo}", style = SX.headline.copy(fontWeight = FontWeight.Bold, color = SX.indigo))
            Spacer(Modifier.width(6.dp))
            Text(p.start.orEmpty(), style = SX.caption, modifier = Modifier.weight(1f))
            Text("${p.className.orEmpty()} · ${p.subject.orEmpty()}", style = SX.headline.copy(fontSize = 15.sp))
        }
        val free = p.freeTeachers.orEmpty()
        when {
            p.kind == "cover" || p.status == "free" -> Row(verticalAlignment = Alignment.CenterVertically) {
                if (p.kind == "cover") SXTag("Assigned · ${p.teacher.orEmpty()}", SX.green, SX.greenBg) else SXTag("Left free", SX.muted, TT.grey)
                Spacer(Modifier.weight(1f))
                if (p.isPast != true) TextButton(onClick = { act(p, "clear", null) }, enabled = !working) { Text("Change") }
            }
            p.isPast == true -> SXTag("Period is over", SX.muted, TT.grey)
            free.isNotEmpty() -> {
                Text("Free at this time · tap to assign", style = SX.caption)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    free.forEach { f ->
                        val left = f.freeLeft?.let { " · $it free" } ?: ""
                        SmallButton(f.name + left + if (f.belowRule == true) " ⚠" else "") { if (!working) act(p, "assign", f.staffId) }
                    }
                    TextButton(onClick = { act(p, "free", null) }, enabled = !working) { Text("Leave free", color = SX.muted) }
                }
                if (free.any { it.belowRule == true }) Text("⚠ = would go below the school's free periods per ${free.first().freeLeftPer ?: "week"}", style = SX.caption.copy(color = SX.amber))
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                SXTag("No teacher is free", SX.amber, SX.amberBg)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { act(p, "free", null) }, enabled = !working) { Text("Leave free") }
            }
        }
    }
}

/** Principal: any class's or teacher's day, Mon–Sat */
@Composable
private fun SchoolTimetablePage() {
    val days = remember { TT.weekDays() }
    var byTeacher by remember { mutableStateOf(false) }
    var school by remember { mutableStateOf<TTSchool?>(null) }
    var sectionId by remember { mutableStateOf("") }
    var staffId by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(TT.today()) }
    var day by remember { mutableStateOf<TTDay?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val teachers = remember(school) { school?.slots.orEmpty().distinctBy { it.staffId }.sortedBy { it.teacher } }

    LaunchedEffect(Unit) {
        runCatching { FeedApi.ttSchool() }.onSuccess { s ->
            school = s
            sectionId = s.sections.firstOrNull()?.sectionId.orEmpty()
            staffId = s.slots.distinctBy { it.staffId }.minByOrNull { it.teacher }?.staffId.orEmpty()
        }.onFailure { error = it.message }
    }
    LaunchedEffect(byTeacher, sectionId, staffId, date) {
        runCatching {
            when {
                byTeacher && staffId.isNotEmpty() -> day = FeedApi.ttTeacherDay(staffId, date)
                !byTeacher && sectionId.isNotEmpty() -> day = FeedApi.ttClassDay(sectionId, date)
            }
        }.onSuccess { error = null }.onFailure { error = it.message }
    }

    PageColumn {
        // By class / By teacher
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).padding(4.dp)) {
            listOf(false to "By class", true to "By teacher").forEach { (v, label) ->
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp)).background(if (byTeacher == v) SX.indigo else Color.Transparent).clickable { byTeacher = v },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = SX.captionBold.copy(color = if (byTeacher == v) Color.White else SX.ink)) }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (byTeacher) teachers.forEach { t -> Pill(t.teacher, t.staffId == staffId) { staffId = t.staffId } }
            else school?.sections.orEmpty().forEach { s -> Pill(s.className, s.sectionId == sectionId) { sectionId = s.sectionId } }
        }
        TTDayChips(days, date) { date = it }
        val d = day
        when {
            d != null -> {
                val empty = if (d.workingDay) "No periods" else "No school on ${d.day}"
                if (d.items.isEmpty()) TTMessage(empty)
                TTDayList(d.items, d.breaks, showClass = byTeacher)
            }
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).widthIn(min = 48.dp).clip(CircleShape).background(if (on) SX.indigo else Color.White)
            .border(1.dp, if (on) SX.indigo else SX.hairline, CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = SX.captionBold.copy(fontSize = 14.sp, color = if (on) Color.White else SX.ink)) }
}


// MARK: - History (principal: whole school or one staff; teacher: own) [2026-11-25]

@Composable
private fun TimetableHistoryPage() {
    var data by remember { mutableStateOf<TTHistory?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var staffId by remember { mutableStateOf<String?>(null) }     // principal's pick; null = whole school
    var days by remember { mutableStateOf(30) }
    var type by remember { mutableStateOf("all") }
    var staffList by remember { mutableStateOf<List<TTHistStaff>>(emptyList()) }

    LaunchedEffect(staffId, days, type) {
        runCatching { FeedApi.ttHistory(staffId, days, type) }
            .onSuccess { h -> data = h; error = null; if (h.canPickStaff && h.staff.isNotEmpty()) staffList = h.staff }
            .onFailure { error = it.message }
    }

    PageColumn {
        val h = data
        val who = when {
            h == null -> ""
            !h.canPickStaff -> "Only your periods"
            else -> h.staffName ?: "Whole school"
        }
        if (who.isNotEmpty()) Text("$who · last $days days", style = SX.captionBold)
        if (staffList.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("All staff", staffId == null) { staffId = null }
                staffList.forEach { s -> Pill(s.name, staffId == s.staffId) { staffId = s.staffId } }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90).forEach { n -> Chip("Last $n days", days == n) { days = n } }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("all" to "All", "cover" to "Acting", "free" to "Left free", "swap" to "Swap").forEach { (v, label) -> Chip(label, type == v) { type = v } }
        }
        when {
            h != null -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (h.staffId != null) {
                        LiveTile(h.counts.acting, "Acting", TT.blue, TT.blueBg, Modifier.weight(1f))
                        LiveTile(h.counts.covered, "Covered", SX.amber, SX.amberBg, Modifier.weight(1f))
                        LiveTile(h.counts.gave + h.counts.took, "Swaps", SX.indigo, SX.tint, Modifier.weight(1f))
                    } else {
                        LiveTile(h.counts.cover, "Acting", TT.blue, TT.blueBg, Modifier.weight(1f))
                        LiveTile(h.counts.free, "Left free", SX.muted, TT.grey, Modifier.weight(1f))
                        LiveTile(h.counts.swap, "Swaps", SX.indigo, SX.tint, Modifier.weight(1f))
                    }
                }
                if (h.days.isEmpty()) TTMessage("No swaps or acting classes in this time")
                h.days.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(SXDate.day(d.date), style = SX.headline, modifier = Modifier.weight(1f))
                        Text("${d.items.size} change${if (d.items.size == 1) "" else "s"}", style = SX.caption)
                    }
                    d.items.forEach { HistoryRow(it) }
                }
            }
            error != null -> TTMessage(error!!)
            else -> TTLoading()
        }
    }
}

private fun historyTag(it: TTHistItem): Triple<String, Color, Color> = when (it.role) {
    "acting" -> Triple("Acting class", TT.blue, TT.blueBg)
    "covered" -> Triple(if (it.type == "free") "Left free" else "Period covered", SX.amber, SX.amberBg)
    "gave" -> Triple("Gave away", SX.indigo, SX.tint)
    "took" -> Triple("Took", SX.indigo, SX.tint)
    else -> when (it.type) {
        "cover" -> Triple("Acting class", TT.blue, TT.blueBg)
        "free" -> Triple("Left free", SX.muted, TT.grey)
        else -> Triple("Swap", SX.indigo, SX.tint)
    }
}

private fun historyLine(it: TTHistItem): String {
    val orig = it.originalTeacher ?: "a teacher"
    return when (it.type) {
        "cover" -> "${it.teacher.orEmpty()} took it for $orig"
        "free" -> "$orig's period · no teacher"
        else -> "${it.teacher.orEmpty()} took it from $orig"
    }
}

@Composable
private fun HistoryRow(item: TTHistItem) {
    val (tag, fg, bg) = historyTag(item)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).border(1.dp, SX.hairline, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.width(54.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("P${item.periodNo}", style = SX.headline.copy(fontWeight = FontWeight.Bold, color = SX.indigo))
            Text(item.start.orEmpty(), style = SX.caption.copy(fontSize = 11.sp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${item.className.orEmpty()} · ${item.subject.orEmpty()}", style = SX.headline.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                SXTag(tag, fg, bg)
            }
            Text(historyLine(item), style = SX.caption.copy(color = SX.ink.copy(alpha = 0.8f)))
            item.reason?.let { Text(it, style = SX.caption) }
            item.takeBack?.let { b -> Text("Gave back P${b.periodNo} · ${b.className.orEmpty()} ${b.subject.orEmpty()}", style = SX.caption) }
        }
    }
}
