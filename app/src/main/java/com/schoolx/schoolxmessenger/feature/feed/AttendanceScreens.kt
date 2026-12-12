package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Student attendance, redesigned (Phase 2). Mirrors iOS AttendanceViews.swift.
//  AttendanceActivity.markIntent(ctx)          class list for a day -> mark a class (or open its report)
//  AttendanceActivity.reportIntent(ctx)        class list -> class month report
//  AttendanceActivity.childIntent(ctx, id)     parent: one child's month calendar
// Marking takes seconds: everyone starts present, tap a student to mark absent, long-press for Late / On leave,
// then Save. Parents of absent students are alerted immediately by the server.

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Call
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// MARK: - Status

// [2026-11-21] OD (on duty) added: the same four choices as the existing Take Attendance screen.
enum class AttStatus(val raw: String, val label: String, val chip: String, val icon: ImageVector, val fg: Color, val bg: Color) {
    PRESENT("present", "Present", "Present", Icons.Filled.CheckCircle, SX.green, SX.greenBg),
    ABSENT("absent", "Absent", "Absent", Icons.Filled.Cancel, SX.red, SX.redBg),
    OD("od", "On duty", "OD", Icons.Filled.Work, AttColors.violet, AttColors.violetBg),
    LATE("late", "Late", "Late", Icons.Filled.Schedule, SX.amber, SX.amberBg),
    ON_LEAVE("on_leave", "On leave", "Leave", Icons.Filled.FlightTakeoff, AttColors.blue, AttColors.blueBg);

    companion object {
        fun from(raw: String?) = entries.firstOrNull { it.raw == raw } ?: PRESENT
        /** What a teacher marks; "on leave" comes from approved leave. */
        val markable = listOf(PRESENT, ABSENT, OD, LATE)
    }
}

/** Full day writes both halves; Forenoon / Afternoon write only their half (server keeps the other). */
enum class AttSession(val raw: String, val label: String) {
    FULL_DAY("full_day", "Full day"), FORENOON("forenoon", "Forenoon"), AFTERNOON("afternoon", "Afternoon");
    companion object {
        fun from(raw: String?): AttSession = entries.firstOrNull { it.raw == raw } ?: FULL_DAY
    }
}

object AttColors {
    val blue get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF1C66D9)
    val blueBg get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFFE1EDFF)
    val violet get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF7C3AED)
    val violetBg get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFFF1E8FF)
    /** Below 75% is a concern, below 85% a watch. */
    fun forPercent(p: Double): Color = if (p < 75) SX.red else if (p < 85) SX.amber else SX.green
}

/** "yyyy-MM-dd" helpers in Indian time, matching the server's school day. */
object AttDay {
    private val ist: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private fun fmt(p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = ist }
    val today: String get() = fmt("yyyy-MM-dd").format(SXYearStore.today())   // [2026-12-13] earlier year: its last day
    val thisMonth: String get() = today.take(7)
    /** Noon of that day (Indian time) in epoch millis, for the date picker's limits. */
    fun millis(day: String): Long = (runCatching { fmt("yyyy-MM-dd").parse(day) }.getOrNull()?.time ?: System.currentTimeMillis()) + 12 * 3600 * 1000L

    fun add(day: String, n: Int): String {
        val d = runCatching { fmt("yyyy-MM-dd").parse(day) }.getOrNull() ?: return day
        val c = Calendar.getInstance(ist).apply { time = d; add(Calendar.DAY_OF_MONTH, n) }
        return fmt("yyyy-MM-dd").format(c.time)
    }
    fun label(day: String): String = when (day) {
        today -> "Today"
        add(today, -1) -> "Yesterday"
        else -> runCatching { fmt("EEE, d MMM").format(fmt("yyyy-MM-dd").parse(day)!!) }.getOrDefault(day)
    }
    fun long(day: String): String = runCatching { fmt("EEEE, d MMMM").format(fmt("yyyy-MM-dd").parse(day)!!) }.getOrDefault(day)
    fun monthLabel(month: String): String = runCatching { fmt("MMMM yyyy").format(fmt("yyyy-MM-dd").parse("$month-01")!!) }.getOrDefault(month)
    fun addMonths(month: String, n: Int): String {
        val p = month.split("-").mapNotNull { it.toIntOrNull() }
        if (p.size != 2) return month
        val total = p[0] * 12 + (p[1] - 1) + n
        return String.format(Locale.US, "%04d-%02d", total / 12, total % 12 + 1)
    }
    /** ISO timestamp -> "9:12 AM" in Indian time. */
    fun time(iso: String?): String {
        if (iso.isNullOrEmpty()) return ""
        val parsers = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSX", "yyyy-MM-dd'T'HH:mm:ssX")
        for (p in parsers) {
            val d = runCatching { SimpleDateFormat(p, Locale.US).parse(iso) }.getOrNull() ?: continue
            return fmt("h:mm a").format(d)
        }
        return ""
    }
    /** Leading blanks for the first weekday, then each day of the month. */
    fun monthCells(month: String): List<String?> {
        val p = month.split("-").mapNotNull { it.toIntOrNull() }
        if (p.size != 2) return emptyList()
        val c = Calendar.getInstance(ist).apply { clear(); set(p[0], p[1] - 1, 1) }
        val blanks = c.get(Calendar.DAY_OF_WEEK) - 1
        val days = c.getActualMaximum(Calendar.DAY_OF_MONTH)
        return List(blanks) { null } + (1..days).map { String.format(Locale.US, "%s-%02d", month, it) }
    }
}

/** [2026-11-21] Roll numbers can be codes like "ROL-012": the circle shows just the number ("12"). */
fun shortRoll(roll: String): String {
    val digits = Regex("(\\d+)\\s*$").find(roll)?.groupValues?.get(1)?.trimStart('0')
    return when {
        roll.isBlank() -> "–"
        !digits.isNullOrEmpty() -> digits.takeLast(3)
        roll.length <= 3 -> roll
        else -> roll.take(3)
    }
}

// MARK: - Activity

class AttendanceActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_MODE = "att_mode"
        private const val EXTRA_STUDENT = "att_student"
        fun markIntent(ctx: Context) = Intent(ctx, AttendanceActivity::class.java).putExtra(EXTRA_MODE, "mark")
        fun reportIntent(ctx: Context) = Intent(ctx, AttendanceActivity::class.java).putExtra(EXTRA_MODE, "report")
        fun childIntent(ctx: Context, studentId: String?) = Intent(ctx, AttendanceActivity::class.java).putExtra(EXTRA_MODE, "child").putExtra(EXTRA_STUDENT, studentId)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        // Edge-to-edge with white status-bar icons, like the other new screens
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        val mode = intent.getStringExtra(EXTRA_MODE) ?: "mark"
        val studentId = intent.getStringExtra(EXTRA_STUDENT)
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                CompositionLocalProvider(LocalTopInset provides top) {
                    if (mode == "child") ChildAttendanceScreen(studentId) { finish() }
                    else AttendanceApp(purposeIsReport = mode == "report") { finish() }
                }
            }
        }
    }
}

private sealed class AttRoute {
    data class Mark(val sectionId: String, val className: String, val day: String, val session: AttSession) : AttRoute()
    /** savedMessage: shown on top when this report opens right after saving. */
    data class DayReport(val sectionId: String, val className: String, val day: String, val session: AttSession, val savedMessage: String? = null) : AttRoute()
    data class Report(val sectionId: String, val className: String) : AttRoute()
}

// MARK: - Shared bits

@Composable
private fun AttTopBar(title: String, subtitle: String?, close: Boolean = false, onLeading: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(SX.headerBrush, SX.headerShape)
            .padding(start = 16.dp, end = 16.dp, top = LocalTopInset.current + 8.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onLeading)
                .semantics { contentDescription = if (close) "Close" else "Back" },
            contentAlignment = Alignment.Center
        ) {
            Icon(if (close) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.title(22).copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Banner(icon: ImageVector, text: String, fg: Color, bg: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = SX.caption.copy(color = SX.ink))
    }
}

@Composable
private fun ErrorBox(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().sxCard(), horizontalAlignment = Alignment.CenterHorizontally) {
        SXEmptyState(Icons.Filled.WifiOff, "Couldn't load", message)
        TextButton(onClick = retry) { Text("Try again", style = SX.captionBold.copy(color = SX.indigo)) }
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(SX.tint).clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = if (enabled) SX.indigo else SX.muted.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Switcher(title: String, subtitle: String?, canNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit, prevLabel: String, nextLabel: String) {
    Row(Modifier.fillMaxWidth().sxCard(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(Icons.Filled.ChevronLeft, prevLabel, onClick = onPrev)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = SX.headline)
            if (subtitle != null) Text(subtitle, style = SX.caption)
        }
        RoundIcon(Icons.Filled.ChevronRight, nextLabel, enabled = canNext, onClick = onNext)
    }
}

@Composable
private fun StatCard(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.sxCard(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        Text(label, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// MARK: - Staff flow
// [2026-11-21] Same format as the existing Take Attendance screen: pick Date -> Standard -> Section ->
// Session (Full day / Forenoon / Afternoon), mark Present / Absent / OD / Late, Save, and the class's day
// report opens straight away (month report one tap away).

private class HomeState(private val scope: CoroutineScope) {
    var day by mutableStateOf(AttDay.today)
    var session by mutableStateOf(AttSession.FULL_DAY)
    var standard by mutableStateOf<String?>(null)
    var sectionId by mutableStateOf<String?>(null)
    var data by mutableStateOf<AttClassList?>(null)
    var error by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)

    val classes: List<AttClassItem> get() = data?.classes.orEmpty()
    val standards: List<String> get() = classes.map { it.standardName }.distinct()
    val sections: List<AttClassItem> get() = classes.filter { it.standardName == standard }
    val selected: AttClassItem? get() = classes.firstOrNull { it.sectionId == sectionId }

    fun load() {
        val requested = day
        scope.launch {
            try {
                val d = FeedApi.attendanceClasses(requested)
                if (requested != day) return@launch
                data = d; error = null
                // Keep the teacher's choice when the date changes; otherwise start on their own class.
                if (d.classes.none { it.sectionId == sectionId }) {
                    val first = d.classes.firstOrNull { it.isMine } ?: d.classes.firstOrNull()
                    sectionId = first?.sectionId; standard = first?.standardName
                }
            } catch (e: Exception) { error = e.message ?: "Something went wrong" }
        }
    }
    fun pickDay(next: String) {
        if (next > AttDay.today || next == day) return
        day = next; data = null; load()
    }
    fun pickStandard(s: String) {
        standard = s
        if (selected?.standardName != s) sectionId = sections.firstOrNull()?.sectionId
    }
    fun showToast(text: String) {
        toast = text
        scope.launch { delay(2600); if (toast == text) toast = null }
    }
}

@Composable
private fun AttendanceApp(purposeIsReport: Boolean, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val home = remember { HomeState(scope) }
    val stack = remember { mutableStateListOf<AttRoute>() }
    val pop: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    LaunchedEffect(Unit) { home.load() }

    when (val route = stack.lastOrNull()) {
        null -> {
            BackHandler(onBack = onClose)
            AttendanceHome(home, purposeIsReport, onClose,
                openMark = { c -> stack.add(AttRoute.Mark(c.sectionId, c.className, home.day, home.session)) },
                openDayReport = { c -> stack.add(AttRoute.DayReport(c.sectionId, c.className, home.day, home.session)) },
                openMonth = { c -> stack.add(AttRoute.Report(c.sectionId, c.className)) })
        }
        is AttRoute.Mark -> MarkScreen(route, scope, onBack = pop, onSaved = { r ->
            // Saved: replace the marking screen with the class's day report.
            pop()
            if (stack.lastOrNull() is AttRoute.DayReport) pop()
            val parts = mutableListOf("Saved", "${r.absent} absent")
            if (r.od > 0) parts.add("${r.od} OD")
            if (r.parentsAlerted > 0) parts.add("${r.parentsAlerted} parent${if (r.parentsAlerted == 1) "" else "s"} alerted")
            stack.add(AttRoute.DayReport(route.sectionId, route.className, route.day, route.session, parts.joinToString(" · ")))
            home.load()
        })
        is AttRoute.DayReport -> {
            BackHandler(onBack = pop)
            DayReportScreen(route, scope, onBack = pop,
                onEdit = { s -> stack.add(AttRoute.Mark(route.sectionId, route.className, route.day, s)) },
                onMonth = { stack.add(AttRoute.Report(route.sectionId, route.className)) })
        }
        is AttRoute.Report -> ReportScreen(route, scope) { pop() }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text.uppercase(Locale.US), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = SX.muted, letterSpacing = 0.6.sp)
}

@Composable
private fun SessionPicker(selected: AttSession, onPick: (AttSession) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.canvas).padding(4.dp)) {
        AttSession.entries.forEach { s ->
            val on = s == selected
            Box(
                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (on) Color.White else Color.Transparent)
                    .clickable { onPick(s) }
                    .semantics { contentDescription = "${s.label}${if (on) ", selected" else ""}" },
                contentAlignment = Alignment.Center
            ) {
                Text(s.label, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) SX.indigo else SX.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
            }
        }
    }
}

@Composable
private fun AttendanceHome(
    home: HomeState, purposeIsReport: Boolean, onClose: () -> Unit,
    openMark: (AttClassItem) -> Unit, openDayReport: (AttClassItem) -> Unit, openMonth: (AttClassItem) -> Unit
) {
    Box(Modifier.fillMaxSize().background(SX.canvas)) {
        Column(Modifier.fillMaxSize()) {
            AttTopBar(if (purposeIsReport) "Attendance report" else "Take attendance",
                "Choose date, standard and section", close = true, onLeading = onClose)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val d = home.data
                when {
                    d != null -> {
                        if (!purposeIsReport) item { TrialBanner(TrialPlace.ATTENDANCE) }   // [2026-12-03] absent calls on 3 days in the trial
                        d.holiday?.let { h -> item { Banner(Icons.Filled.WbSunny, "$h. You can still mark if school is open.", SX.amber, SX.amberBg) } }
                        if (d.classes.isEmpty()) {
                            item { Box(Modifier.fillMaxWidth().sxCard()) { SXEmptyState(Icons.Filled.Groups, "No classes yet", "You have no classes assigned. Ask the school office to assign your classes.") } }
                        } else {
                            item { SelectCard(home, d, purposeIsReport, openMark, openDayReport, openMonth) }
                            if (d.classes.size > 1) item { SummaryCard(d.summary) }
                            val pending = d.classes.filter { !it.marked }
                            if (pending.isNotEmpty() && pending.size < d.classes.size) item {
                                Text("Not marked yet: ${pending.take(8).joinToString(", ") { it.className }}${if (pending.size > 8) " +${pending.size - 8}" else ""}",
                                    style = SX.caption, modifier = Modifier.padding(horizontal = 4.dp))
                            }
                        }
                    }
                    home.error != null -> item { ErrorBox(home.error!!) { home.load() } }
                    else -> item { Loading() }
                }
            }
        }
        home.toast?.let { SXToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp)) }
    }
}

@Composable
private fun SelectCard(
    home: HomeState, d: AttClassList, purposeIsReport: Boolean,
    openMark: (AttClassItem) -> Unit, openDayReport: (AttClassItem) -> Unit, openMonth: (AttClassItem) -> Unit
) {
    val ctx = LocalContext.current
    val openPicker = {
        val p = home.day.split("-").mapNotNull { it.toIntOrNull() }
        if (p.size == 3) {
            val dlg = android.app.DatePickerDialog(ctx, { _, y, m, dd -> home.pickDay(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, dd)) }, p[0], p[1] - 1, p[2])
            dlg.datePicker.maxDate = AttDay.millis(AttDay.today)
            // Teachers can mark only the last few days; the office can open any date.
            if (!purposeIsReport && !d.canEditAllDates) dlg.datePicker.minDate = AttDay.millis(AttDay.add(AttDay.today, -d.teacherEditDays))
            dlg.show()
        }
    }
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FieldLabel("Date")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, SX.hairline, RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Change date") { openPicker() }.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.CalendarMonth, null, tint = SX.indigo, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(AttDay.long(home.day), style = SX.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (home.day == AttDay.today) SXTag("Today", SX.green, SX.greenBg)
            Icon(Icons.Filled.ExpandMore, null, tint = SX.muted)
        }

        FieldLabel("Standard")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(home.standards, key = { "std_$it" }) { s -> SXChip(s, selected = s == home.standard) { home.pickStandard(s) } }
        }

        FieldLabel("Section")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(home.sections, key = { it.sectionId }) { c ->
                SXChip(c.sectionName.ifEmpty { c.className }, selected = c.sectionId == home.sectionId, icon = if (c.marked) Icons.Filled.CheckCircle else null) { home.sectionId = c.sectionId }
            }
        }

        if (!purposeIsReport) {
            FieldLabel("Session")
            SessionPicker(home.session) { home.session = it }
        }

        val c = home.selected
        if (c != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (c.marked) SX.greenBg else SX.amberBg).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (c.marked) Icons.Filled.Verified else Icons.Filled.Schedule, null, tint = if (c.marked) SX.green else SX.amber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (c.marked) "${c.className}: ${c.present}/${c.strength} present, ${c.absent} absent${if (c.od > 0) ", ${c.od} OD" else ""}. ${markedLine(c)}" +
                        // [2026-11-21] half-day: say which half is still pending
                        when {
                            c.forenoonTaken == false -> "\nForenoon not taken yet."
                            c.afternoonTaken == false -> "\nAfternoon not taken yet."
                            else -> ""
                        }
                    else "${c.className}: not marked yet · ${c.strength} students",
                    style = SX.caption.copy(color = SX.ink)
                )
            }
            if (purposeIsReport) {
                SXPrimaryButton("View day report", Modifier.fillMaxWidth(), icon = Icons.Filled.BarChart) { openDayReport(c) }
                SXSecondaryButton("Month report", Modifier.fillMaxWidth(), icon = Icons.Filled.CalendarMonth) { openMonth(c) }
            } else {
                SXPrimaryButton(if (c.marked) "Edit attendance" else "Take attendance", Modifier.fillMaxWidth(), icon = Icons.Filled.CheckCircle) { openMark(c) }
                SXSecondaryButton("View report", Modifier.fillMaxWidth(), icon = Icons.Filled.BarChart) { openDayReport(c) }
            }
        }
    }
}

@Composable
private fun SummaryCard(s: AttSummary) {
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${s.marked} of ${s.classes} classes marked", style = SX.headline, modifier = Modifier.weight(1f))
            if (s.notMarked > 0) SXTag("${s.notMarked} pending", SX.amber, SX.amberBg) else SXTag("All done", SX.green, SX.greenBg)
        }
        SXProgressBar(if (s.classes > 0) s.marked.toFloat() / s.classes else 0f, Modifier.fillMaxWidth())
        if (s.marked > 0) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MiniStat("${s.percent.toInt()}%", "present", AttColors.forPercent(s.percent))
            MiniStat("${s.absent}", "absent", SX.red)
            if (s.onLeave > 0) MiniStat("${s.onLeave}", "on leave", AttColors.blue)
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String, color: Color) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color)
        Spacer(Modifier.width(4.dp))
        Text(label, style = SX.caption, modifier = Modifier.padding(bottom = 1.dp))
    }
}

private fun markedLine(c: AttClassItem): String {
    var s = "Marked"
    if (!c.markedBy.isNullOrEmpty()) s += " by ${c.markedBy}"
    val t = AttDay.time(c.markedAt)
    if (t.isNotEmpty()) s += " · $t"
    return s
}

// MARK: - Mark a class

private class MarkState(private val scope: CoroutineScope, val sectionId: String, val day: String, val session: AttSession) {
    var roster by mutableStateOf<AttRoster?>(null)
    val statuses = mutableStateMapOf<String, AttStatus>()
    var original by mutableStateOf<Map<String, AttStatus>>(emptyMap())
    var error by mutableStateOf<String?>(null)
    var saveError by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    var query by mutableStateOf("")

    val students: List<AttRosterStudent> get() = roster?.students.orEmpty()
    val filtered: List<AttRosterStudent>
        get() {
            val q = query.trim().lowercase()
            return if (q.isEmpty()) students else students.filter { it.name.lowercase().contains(q) || it.roll.lowercase() == q }
        }
    fun status(id: String) = statuses[id] ?: AttStatus.PRESENT
    fun count(s: AttStatus) = students.count { status(it.id) == s }
    val hasChanges: Boolean get() = students.any { status(it.id) != (original[it.id] ?: AttStatus.PRESENT) }
    val absentNames: List<String> get() = students.filter { status(it.id) == AttStatus.ABSENT }.map { it.name }

    fun load() {
        scope.launch {
            try {
                val r = FeedApi.attendanceRoster(sectionId, day, session.raw)
                roster = r
                statuses.clear()
                r.students.forEach { statuses[it.id] = AttStatus.from(it.status) }
                original = statuses.toMap()
                error = null
            } catch (e: Exception) { error = e.message ?: "Something went wrong" }
        }
    }
    fun set(id: String, s: AttStatus) { statuses[id] = s }

    // [2026-11-28] leave requests answered from this screen (student id → approved / rejected)
    val leaveAnswered = mutableStateMapOf<String, String>()
    var leaveBusy by mutableStateOf<String?>(null)
    fun markLeaveAnswered(id: String, approved: Boolean) {
        leaveAnswered[id] = if (approved) "approved" else "rejected"
        if (approved) statuses[id] = AttStatus.ON_LEAVE   // accepted leave = On leave for this day
    }
    fun acceptLeave(s: AttRosterStudent) {
        val l = s.leaveRequest ?: return
        leaveBusy = s.id
        scope.launch {
            try { FeedApi.decideLeave(l.id, true, ""); markLeaveAnswered(s.id, true) }
            catch (e: Exception) { saveError = e.message ?: "Something went wrong" }
            finally { leaveBusy = null }
        }
    }
    fun allPresent() { students.forEach { statuses[it.id] = AttStatus.PRESENT } }

    fun save(onDone: (AttSaveResult) -> Unit) {
        if (saving) return
        saving = true
        // Students not listed are present (for this session) on the server.
        val entries = students.mapNotNull { s -> status(s.id).takeIf { it != AttStatus.PRESENT }?.let { mapOf("student_id" to s.id, "status" to it.raw) } }
        scope.launch {
            try {
                val r = FeedApi.saveAttendance(sectionId, day, session.raw, entries)
                original = statuses.toMap()
                saveError = null
                onDone(r)
            } catch (e: Exception) { saveError = e.message ?: "Something went wrong" }
            finally { saving = false }
        }
    }
}

@Composable
private fun MarkScreen(route: AttRoute.Mark, scope: CoroutineScope, onBack: () -> Unit, onSaved: (AttSaveResult) -> Unit) {
    val m = remember(route) { MarkState(scope, route.sectionId, route.day, route.session) }
    var confirmSave by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var leaveFor by remember { mutableStateOf<AttRosterStudent?>(null) }   // [2026-11-28] leave request opened with the child's record
    LaunchedEffect(route) { m.load() }
    val back: () -> Unit = { if (m.hasChanges) confirmDiscard = true else onBack() }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        AttTopBar("Std ${route.className}", "${route.session.label} · ${AttDay.label(route.day)} · ${m.students.size} students", onLeading = back)
        val r = m.roster
        when {
            r != null -> {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    r.holiday?.let { h -> item { Banner(Icons.Filled.WbSunny, "$h. Mark only if the school is open.", SX.amber, SX.amberBg) } }
                    if (!r.canEdit) item {
                        Banner(Icons.Filled.Lock, "View only. Teachers can change the last 7 days; please ask the school office.", SX.muted, SX.hairline)
                    } else if (r.marked) item {
                        val t = AttDay.time(r.markedAt)
                        Banner(Icons.Filled.Verified, "Already marked${r.markedBy?.let { " by $it" } ?: ""}${if (t.isEmpty()) "" else " at $t"}. Parents are alerted again only if a student's status changes.", SX.green, SX.greenBg)
                    }
                    item { CountsRow(m) }
                    if (r.canEdit && m.count(AttStatus.PRESENT) != m.students.size) item {
                        TextButton(onClick = { m.allPresent() }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                            Text("Mark everyone present", style = SX.captionBold.copy(color = SX.indigo))
                        }
                    }
                    if (m.students.size > 12) item {
                        OutlinedTextField(
                            value = m.query, onValueChange = { m.query = it }, singleLine = true,
                            placeholder = { Text("Search name or roll no.", style = SX.body.copy(color = SX.muted)) },
                            leadingIcon = { Icon(Icons.Filled.Search, null, tint = SX.muted) },
                            trailingIcon = if (m.query.isNotEmpty()) ({ Icon(Icons.Filled.Close, "Clear", tint = SX.muted, modifier = Modifier.clickable { m.query = "" }) }) else null,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, unfocusedBorderColor = SX.hairline, focusedBorderColor = SX.indigo),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    items(m.filtered, key = { it.id }) { s -> StudentRow(s, m, r.canEdit) { leaveFor = it } }
                    if (m.filtered.isEmpty() && m.query.isNotEmpty()) item {
                        Text("No student matches \"${m.query}\"", style = SX.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 20.dp))
                    }
                }
                if (r.canEdit) BottomBar(m) { confirmSave = true }
            }
            m.error != null -> Column(Modifier.padding(16.dp)) { ErrorBox(m.error!!) { m.load() } }
            else -> Loading()
        }
    }

    if (confirmSave) {
        val absent = m.absentNames
        val od = m.count(AttStatus.OD)
        val leave = m.count(AttStatus.ON_LEAVE)
        val inSchool = m.count(AttStatus.PRESENT) + m.count(AttStatus.LATE) + od
        AlertDialog(
            onDismissRequest = { confirmSave = false },
            title = { Text("Save ${route.session.label.lowercase(Locale.US)} attendance for ${route.className}?") },
            // [2026-11-21] Present / absent counts shown big and clear before saving
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CountPill(AttStatus.PRESENT, inSchool, "Present", Modifier.weight(1f))
                        CountPill(AttStatus.ABSENT, absent.size, "Absent", Modifier.weight(1f))
                    }
                    val extra = listOfNotNull(
                        if (m.count(AttStatus.LATE) > 0) "${m.count(AttStatus.LATE)} late (counted present)" else null,
                        if (od > 0) "$od on duty (counted present)" else null,
                        if (leave > 0) "$leave on leave" else null
                    )
                    if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = SX.caption)
                    if (absent.isNotEmpty()) {
                        Text("Absent: ${absent.take(6).joinToString(", ")}${if (absent.size > 6) " and ${absent.size - 6} more" else ""}", style = SX.body)
                        Text("Their parents will get an alert now.", style = SX.caption)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { confirmSave = false; m.save(onSaved) }) { Text("Save", fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { confirmSave = false }) { Text("Cancel") } },
            containerColor = Color.White
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your changes to this class have not been saved.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onBack() }) { Text("Discard", color = SX.red) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
            containerColor = Color.White
        )
    }
    leaveFor?.let { st ->
        st.leaveRequest?.let { l -> LeaveDetailDialog(l.id, onClose = { leaveFor = null }) { approved, _ -> m.markLeaveAnswered(st.id, approved); leaveFor = null } }
    }
    m.saveError?.let { err ->
        AlertDialog(
            onDismissRequest = { m.saveError = null },
            title = { Text("Couldn't save") },
            text = { Text(err) },
            confirmButton = { TextButton(onClick = { m.saveError = null }) { Text("OK") } },
            containerColor = Color.White
        )
    }
}

@Composable
private fun CountsRow(m: MarkState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CountPill(AttStatus.PRESENT, m.count(AttStatus.PRESENT), "Present", Modifier.weight(1f))
        CountPill(AttStatus.ABSENT, m.count(AttStatus.ABSENT), "Absent", Modifier.weight(1f))
        CountPill(AttStatus.OD, m.count(AttStatus.OD), "OD", Modifier.weight(1f))
        CountPill(AttStatus.LATE, m.count(AttStatus.LATE), "Late", Modifier.weight(1f))
        if (m.count(AttStatus.ON_LEAVE) > 0) CountPill(AttStatus.ON_LEAVE, m.count(AttStatus.ON_LEAVE), "Leave", Modifier.weight(1f))
    }
}

@Composable
private fun CountPill(s: AttStatus, n: Int, label: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(s.bg).padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("$n", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = s.fg)
        Text(label, style = SX.caption.copy(color = SX.ink.copy(alpha = 0.75f)), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
    }
}

/** One student: name on top, the four choices (Present / Absent / OD / Late) underneath. */
@Composable
private fun StudentRow(s: AttRosterStudent, m: MarkState, editable: Boolean, onLeaveDetails: (AttRosterStudent) -> Unit = {}) {
    val st = m.status(s.id)
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color.White)
            .border(if (st == AttStatus.PRESENT) 1.dp else 1.5.dp, if (st == AttStatus.PRESENT) SX.hairline else st.fg.copy(alpha = 0.5f), shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(if (st == AttStatus.PRESENT) SX.tint else st.fg), contentAlignment = Alignment.Center) {
                Text(shortRoll(s.roll), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (st == AttStatus.PRESENT) SX.indigo else Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = SX.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // [2026-11-21] Roll no. and admission no., as on the existing Take Attendance screen
                val ids = listOfNotNull(s.roll.takeIf { it.isNotBlank() }?.let { "Roll $it" }, s.admissionNo.takeIf { it.isNotBlank() }?.let { "Adm $it" })
                if (ids.isNotEmpty()) Text(ids.joinToString(" · "), fontSize = 12.sp, color = SX.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val leaveOk = s.hasApprovedLeave || m.leaveAnswered[s.id] == "approved"
            if (st == AttStatus.ON_LEAVE || leaveOk) SXTag(if (leaveOk) "Approved leave" else "On leave", AttColors.blue, AttColors.blueBg)
        }
        // [2026-11-28] the parent asked for leave on this day
        s.leaveRequest?.takeIf { it.status == "pending" }?.let { l ->
            AttendanceLeaveBox(l, m.leaveAnswered[s.id], m.leaveBusy == s.id, onDetails = { onLeaveDetails(s) }, onAccept = { m.acceptLeave(s) })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AttStatus.markable.forEach { option ->
                val on = st == option
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) option.fg else option.bg.copy(alpha = 0.55f))
                        .clickable(enabled = editable) {
                            m.set(s.id, option); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .semantics { contentDescription = "${s.name}: ${option.label}${if (on) ", selected" else ""}" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(option.chip, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else option.fg, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                }
            }
        }
    }
}

@Composable
private fun BottomBar(m: MarkState, onSave: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(SX.canvas).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(SX.hairline))
        Spacer(Modifier.height(10.dp))
        val a = m.count(AttStatus.ABSENT)
        val verb = if (m.roster?.marked == true) "Update" else "Save"
        SXPrimaryButton(if (a == 0) "$verb · all present" else "$verb · $a absent", Modifier.fillMaxWidth(), icon = Icons.Filled.CheckCircle, isLoading = m.saving, enabled = m.students.isNotEmpty(), onClick = onSave)
    }
}

// MARK: - Day report (opens after saving, or from "View report")

private class DayState(private val scope: CoroutineScope, val sectionId: String, val day: String) {
    var roster by mutableStateOf<AttRoster?>(null)
    var error by mutableStateOf<String?>(null)
    fun load() {
        scope.launch {
            try { roster = FeedApi.attendanceRoster(sectionId, day, AttSession.FULL_DAY.raw); error = null }
            catch (e: Exception) { error = e.message ?: "Something went wrong" }
        }
    }
}

private fun AttRosterStudent.statusFor(view: AttSession): AttStatus = AttStatus.from(
    when (view) {
        AttSession.FULL_DAY -> dayStatus ?: status
        AttSession.FORENOON -> forenoon ?: status
        AttSession.AFTERNOON -> afternoon ?: status
    }
)

@Composable
private fun DayReportScreen(route: AttRoute.DayReport, scope: CoroutineScope, onBack: () -> Unit, onEdit: (AttSession) -> Unit, onMonth: () -> Unit) {
    val st = remember(route) { DayState(scope, route.sectionId, route.day) }
    var view by remember(route) { mutableStateOf(route.session) }
    var filter by remember(route) { mutableStateOf<AttStatus?>(null) }
    LaunchedEffect(route) { st.load() }

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        AttTopBar("Report · ${route.className}", AttDay.long(route.day), onLeading = onBack)
        val r = st.roster
        when {
            r != null -> {
                val list = r.students
                // [2026-11-21] A half that wasn't taken shows "Not taken" instead of looking present.
                val fnTaken = r.forenoonTaken ?: r.marked
                val anTaken = r.afternoonTaken ?: r.marked
                val viewTaken = when (view) { AttSession.FULL_DAY -> r.marked; AttSession.FORENOON -> fnTaken; AttSession.AFTERNOON -> anTaken }
                fun n(s: AttStatus) = list.count { it.statusFor(view) == s }
                val inSchool = n(AttStatus.PRESENT) + n(AttStatus.LATE) + n(AttStatus.OD)
                val counted = inSchool + n(AttStatus.ABSENT)
                val pct = if (counted > 0) inSchool * 100.0 / counted else 0.0
                val shown = list.filter { filter == null || it.statusFor(view) == filter }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    route.savedMessage?.let { msg -> item { Banner(Icons.Filled.Verified, msg, SX.green, SX.greenBg) } }
                    if (!r.marked) item {
                        Box(Modifier.fillMaxWidth().sxCard()) { SXEmptyState(Icons.Filled.Schedule, "Not marked yet", "Attendance for ${route.className} on ${AttDay.label(route.day)} hasn't been taken.") }
                    } else {
                        item { SessionPicker(view) { view = it; filter = null } }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SXTag(if (fnTaken) "Forenoon: taken" else "Forenoon: not taken", if (fnTaken) SX.green else SX.muted, if (fnTaken) SX.greenBg else SX.hairline)
                                SXTag(if (anTaken) "Afternoon: taken" else "Afternoon: not taken", if (anTaken) SX.green else SX.muted, if (anTaken) SX.greenBg else SX.hairline)
                            }
                        }
                        if (!viewTaken) item {
                            Box(Modifier.fillMaxWidth().sxCard()) { SXEmptyState(Icons.Filled.Schedule, "${view.label} not taken yet", "Attendance for the ${view.label.lowercase(Locale.US)} hasn't been marked for ${route.className}.") }
                        } else {
                        item {
                            Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text("${pct.toInt()}%", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = AttColors.forPercent(pct))
                                    Spacer(Modifier.width(8.dp))
                                    Text("$inSchool of ${list.size} in school", style = SX.caption, modifier = Modifier.padding(bottom = 5.dp))
                                }
                                SXProgressBar((pct / 100).toFloat(), Modifier.fillMaxWidth())
                                val t = AttDay.time(r.markedAt)
                                Text("Marked${r.markedBy?.let { " by $it" } ?: ""}${if (t.isEmpty()) "" else " · $t"}", style = SX.caption)
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(AttStatus.PRESENT to "Present", AttStatus.ABSENT to "Absent", AttStatus.OD to "OD", AttStatus.LATE to "Late", AttStatus.ON_LEAVE to "Leave").forEach { (s, label) ->
                                    val on = filter == s
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) s.fg else s.bg)
                                            .clickable { filter = if (on) null else s }.padding(vertical = 10.dp)
                                            .semantics(mergeDescendants = true) { contentDescription = "$label ${n(s)}${if (on) ", filtered" else ""}" },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("${n(s)}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else s.fg)
                                        Text(label, fontSize = 11.5.sp, color = if (on) Color.White else SX.ink.copy(alpha = 0.75f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                                    }
                                }
                            }
                        }
                        item {
                            Text(if (filter == null) "All students (${list.size})" else "${filter!!.label} (${shown.size}) · tap again to show all",
                                style = SX.captionBold.copy(color = SX.muted), modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                        }
                        items(shown, key = { it.id }) { s -> DayStudentRow(s, view, fnTaken, anTaken) }
                        if (shown.isEmpty()) item { Text("No students", style = SX.caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().background(SX.canvas).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SXSecondaryButton("Month report", Modifier.weight(1f), icon = Icons.Filled.CalendarMonth, onClick = onMonth)
                    if (r.canEdit) SXPrimaryButton(if (viewTaken) "Edit" else "Take ${if (view == AttSession.FULL_DAY) "attendance" else view.label.lowercase(Locale.US)}", Modifier.weight(1f), icon = Icons.Filled.Edit) { onEdit(view) }
                }
            }
            st.error != null -> Column(Modifier.padding(16.dp)) { ErrorBox(st.error!!) { st.load() } }
            else -> Loading()
        }
    }
}

/** "FN Present" / "AN Not taken" */
@Composable
private fun HalfPill(label: String, s: AttStatus, taken: Boolean = true) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (taken) s.bg else SX.hairline).padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 10.5.sp, color = SX.ink.copy(alpha = 0.6f))
        Spacer(Modifier.width(4.dp))
        Text(if (taken) s.chip else "Not taken", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (taken) s.fg else SX.muted)
    }
}

@Composable
private fun DayStudentRow(s: AttRosterStudent, view: AttSession, fnTaken: Boolean, anTaken: Boolean) {
    val st = s.statusFor(view)
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().sxCard(10.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (st == AttStatus.PRESENT) SX.tint else st.bg), contentAlignment = Alignment.Center) {
            Text(shortRoll(s.roll), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (st == AttStatus.PRESENT) SX.indigo else st.fg, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = SX.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val ids = listOfNotNull(s.roll.takeIf { it.isNotBlank() }?.let { "Roll $it" }, s.admissionNo.takeIf { it.isNotBlank() }?.let { "Adm $it" })
            if (ids.isNotEmpty()) Text(ids.joinToString(" · "), style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.note.isNotEmpty()) Text(s.note, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        // Management: call the parent of an absent student (opens the phone dialer; nothing is dialled automatically).
        val absentToday = st == AttStatus.ABSENT || AttStatus.from(s.dayStatus) == AttStatus.ABSENT
        val mobile = s.parentMobile
        if (absentToday && !mobile.isNullOrBlank()) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(SX.greenBg)
                    .clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$mobile"))) } }
                    .semantics { contentDescription = "Call ${s.parentName ?: "parent"} of ${s.name}" },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Call, null, tint = SX.green, modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(6.dp))
        }
        if (view == AttSession.FULL_DAY) {
            // Both halves, like the existing report's "P/A" codes; a half not marked yet says "Not taken".
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HalfPill("FN", AttStatus.from(s.forenoon ?: s.status), fnTaken)
                HalfPill("AN", AttStatus.from(s.afternoon ?: s.status), anTaken)
            }
        } else {
            SXTag(st.label, st.fg, st.bg)
        }
    }
}

// MARK: - Class report

private class ReportState(private val scope: CoroutineScope, val sectionId: String) {
    var month by mutableStateOf(AttDay.thisMonth)
    var data by mutableStateOf<AttReport?>(null)
    var error by mutableStateOf<String?>(null)
    fun load() {
        val requested = month
        scope.launch {
            try {
                val r = FeedApi.attendanceReport(sectionId, requested)
                if (requested == month) { data = r; error = null }
            } catch (e: Exception) { error = e.message ?: "Something went wrong" }
        }
    }
    fun shift(n: Int) {
        val next = AttDay.addMonths(month, n)
        if (next > AttDay.thisMonth) return
        month = next; data = null; load()
    }
}

@Composable
private fun ReportScreen(route: AttRoute.Report, scope: CoroutineScope, onBack: () -> Unit) {
    val st = remember(route) { ReportState(scope, route.sectionId) }
    var tab by remember { mutableStateOf(0) }
    var lowestFirst by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(route) { st.load() }
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        AttTopBar("Class ${route.className} report", AttDay.monthLabel(st.month), onLeading = onBack)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Switcher(AttDay.monthLabel(st.month), null, canNext = st.month < AttDay.thisMonth,
                    onPrev = { st.shift(-1) }, onNext = { st.shift(1) }, prevLabel = "Previous month", nextLabel = "Next month")
            }
            val r = st.data
            when {
                r != null && r.workingDays == 0 -> item {
                    Box(Modifier.fillMaxWidth().sxCard()) { SXEmptyState(Icons.Filled.EventBusy, "No attendance this month", "Nothing has been marked for this class in ${AttDay.monthLabel(r.month)}.") }
                }
                r != null -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard("${r.averagePercent.toInt()}%", "Average", AttColors.forPercent(r.averagePercent), Modifier.weight(1f))
                            StatCard("${r.workingDays}", "Days marked", SX.indigo, Modifier.weight(1f))
                            StatCard("${r.lowAttendance}", "Below 75%", if (r.lowAttendance > 0) SX.red else SX.green, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SXChip("Students", selected = tab == 0) { tab = 0 }
                            SXChip("Days", selected = tab == 1) { tab = 1 }
                            Spacer(Modifier.weight(1f))
                            if (tab == 0) SXChip("Lowest first", selected = lowestFirst) { lowestFirst = !lowestFirst }
                        }
                    }
                    if (tab == 0) {
                        val list = if (lowestFirst) r.students.sortedBy { it.percent } else r.students
                        items(list, key = { it.id }) { s -> ReportStudentRow(s, expanded == s.id) { expanded = if (expanded == s.id) null else s.id } }
                    } else {
                        items(r.days.reversed(), key = { it.date }) { d -> ReportDayRow(d) }
                    }
                }
                st.error != null -> item { ErrorBox(st.error!!) { st.load() } }
                else -> item { Loading() }
            }
        }
    }
}

@Composable
private fun ReportStudentRow(s: AttReportStudent, expanded: Boolean, onClick: () -> Unit) {
    val color = AttColors.forPercent(s.percent)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).sxCard(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(SX.tint), contentAlignment = Alignment.Center) {
                Text(shortRoll(s.roll), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SX.indigo, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SX.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val parts = mutableListOf("${s.absent} absent")
                if (s.late > 0) parts.add("${s.late} late")
                if (s.onLeave > 0) parts.add("${s.onLeave} leave")
                Text(parts.joinToString(" · "), style = SX.caption)
            }
            Text(if (s.present + s.absent == 0) "–" else "${s.percent.toInt()}%", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color)
        }
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(SX.hairline)) {
            Box(Modifier.fillMaxWidth((s.percent / 100).toFloat().coerceIn(0.02f, 1f)).height(5.dp).clip(RoundedCornerShape(50)).background(color))
        }
        if (expanded && s.absentDates.isNotEmpty()) {
            Text("Absent on", style = SX.captionBold.copy(color = SX.muted))
            s.absentDates.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { SXTag(AttDay.label(it), SX.red, SX.redBg) } }
            }
        }
    }
}

@Composable
private fun ReportDayRow(d: AttReportDay) {
    val total = maxOf(1, d.present + d.absent)
    val p = d.present * 100.0 / total
    Row(Modifier.fillMaxWidth().sxCard(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(AttDay.label(d.date), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SX.ink)
            Text("${d.present} present · ${d.absent} absent${if (d.onLeave > 0) " · ${d.onLeave} leave" else ""}", style = SX.caption)
        }
        Text("${p.toInt()}%", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AttColors.forPercent(p))
    }
}

// MARK: - Parent: one child's month

/** [2026-12-10] A day absent in only one half (marked forenoon / afternoon absent, in the app or on the web):
 *  "Forenoon absent" / "Afternoon absent" instead of a full absent day. null = not a half day. */
private fun halfAbsent(d: AttStudentDay): String? {
    val fn = d.forenoon ?: return null; val an = d.afternoon ?: return null
    return when {
        fn == "absent" && an != "absent" -> "Forenoon absent"
        an == "absent" && fn != "absent" -> "Afternoon absent"
        else -> null
    }
}

private class ChildState(private val scope: CoroutineScope, val studentId: String?) {
    var month by mutableStateOf(AttDay.thisMonth)
    var data by mutableStateOf<AttStudentMonth?>(null)
    var error by mutableStateOf<String?>(null)
    fun load() {
        val requested = month
        scope.launch {
            try {
                val r = FeedApi.studentAttendance(studentId, requested)
                if (requested == month) { data = r; error = null }
            } catch (e: Exception) { error = e.message ?: "Something went wrong" }
        }
    }
    fun shift(n: Int) {
        val next = AttDay.addMonths(month, n)
        if (next > AttDay.thisMonth) return
        month = next; data = null; load()
    }
}

@Composable
private fun ChildAttendanceScreen(studentId: String?, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val st = remember { ChildState(scope, studentId) }
    LaunchedEffect(Unit) { st.load() }
    // Refresh when an attendance alert arrives while this screen is open
    LaunchedEffect(Unit) { FeedEvents.pushReceived.collect { st.load() } }
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        val d = st.data
        AttTopBar(d?.let { "${it.student.name}'s attendance" } ?: "Attendance", d?.let { "Class ${it.student.className}" }, close = true, onLeading = onClose)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                d != null -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val mEmpty = d.monthSummary.present + d.monthSummary.absent == 0
                            val tEmpty = d.termSummary.present + d.termSummary.absent == 0
                            StatCard(if (mEmpty) "–" else "${d.monthSummary.percent.toInt()}%", "This month", if (mEmpty) SX.muted else AttColors.forPercent(d.monthSummary.percent), Modifier.weight(1f))
                            StatCard(if (tEmpty) "–" else "${d.termSummary.percent.toInt()}%", "This term", if (tEmpty) SX.muted else AttColors.forPercent(d.termSummary.percent), Modifier.weight(1f))
                            StatCard("${d.termSummary.absent}", "Days absent", if (d.termSummary.absent > 0) SX.red else SX.green, Modifier.weight(1f))
                        }
                    }
                    item { MonthCalendar(st, d) }
                    val notable = d.days.filter { it.status != "present" }.reversed()
                    if (notable.isNotEmpty()) {
                        item { Text("Absent, half day, late and leave days", style = SX.captionBold.copy(color = SX.muted), modifier = Modifier.padding(start = 4.dp)) }
                        items(notable, key = { it.date }) { day ->
                            val s = AttStatus.from(day.status)
                            val half = halfAbsent(day)
                            Row(Modifier.fillMaxWidth().sxCard(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(s.icon, null, tint = s.fg, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(AttDay.long(day.date), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = SX.ink)
                                    if (half != null) Text(if (half.startsWith("Forenoon")) "Present in the afternoon" else "Present in the forenoon", style = SX.caption)
                                    if (day.note.isNotEmpty()) Text(day.note, style = SX.caption)
                                }
                                if (half != null) SXTag(half, SX.amber, SX.amberBg) else SXTag(s.label, s.fg, s.bg)
                            }
                        }
                    }
                }
                st.error != null -> item { ErrorBox(st.error!!) { st.load() } }
                else -> item { Loading() }
            }
        }
    }
}

@Composable
private fun MonthCalendar(st: ChildState, d: AttStudentMonth) {
    val byDay = d.days.associate { it.date to AttStatus.from(it.status) }
    val halfDay = d.days.mapNotNull { day -> halfAbsent(day)?.let { day.date to it.startsWith("Forenoon") } }.toMap()   // date -> forenoon absent?
    val cells = AttDay.monthCells(st.month)
    val today = AttDay.today
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.ChevronLeft, "Previous month") { st.shift(-1) }
            Text(AttDay.monthLabel(st.month), style = SX.headline, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            RoundIcon(Icons.Filled.ChevronRight, "Next month", enabled = st.month < AttDay.thisMonth) { st.shift(1) }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { Text(it, style = SX.captionBold.copy(color = SX.muted), textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val day = week.getOrNull(i)
                    Box(Modifier.weight(1f).height(38.dp), contentAlignment = Alignment.Center) {
                        if (day != null) {
                            val s = byDay[day]
                            val fnAbsent = halfDay[day]   // half day: the absent half red, the other half green
                            val bg = when (s) { null -> Color.Transparent; AttStatus.PRESENT -> SX.greenBg; else -> s.fg }
                            val fg = when { fnAbsent != null -> SX.ink; s == null -> if (day > today) SX.muted.copy(alpha = 0.4f) else SX.ink; s == AttStatus.PRESENT -> SX.green; else -> Color.White }
                            val fill = if (fnAbsent != null) {
                                val l = if (fnAbsent) SX.redBg else SX.greenBg; val r = if (fnAbsent) SX.greenBg else SX.redBg
                                Brush.horizontalGradient(0f to l, 0.5f to l, 0.5f to r, 1f to r)
                            } else Brush.linearGradient(listOf(bg, bg))
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(fill)
                                    .border(1.5.dp, if (day == today) SX.indigo else if (fnAbsent != null) SX.red else Color.Transparent, CircleShape)
                                    .semantics { contentDescription = "${AttDay.long(day)}: ${if (fnAbsent != null) (if (fnAbsent) "forenoon absent" else "afternoon absent") else s?.label ?: "not marked"}" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${day.takeLast(2).toIntOrNull() ?: 0}", fontSize = 14.sp, fontWeight = if (s == null) FontWeight.Normal else FontWeight.Bold, color = fg)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
            Legend(SX.greenBg, "Present"); Legend(SX.red, "Absent"); Legend(SX.redBg, "Half day"); Legend(SX.amber, "Late"); Legend(AttColors.blue, "Leave")
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(4.dp))
        Text(t, fontSize = 11.5.sp, color = SX.muted)
    }
}
