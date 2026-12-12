package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-22] Principal "Staff Attendance Report" (backend: staff-attendance/staff-attendance-report.routes.ts,
// rules in staff-day-status.ts). Mirrors iOS StaffAttendanceReport.swift.
//  - Today / Yesterday / any date: Present · Late · OD · Leave · Absent counts (tap a count to filter)
//  - Every staff member: punch-in time, "Late by 12 min" (first punch vs the school's shift start), leave type,
//    OD, or Absent (no punch and no approved leave) with a call button
//  - Tap a staff member -> their month: totals + day by day
//    startActivity(StaffAttendanceReportActivity.intent(ctx))

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class StaffAttendanceReportModel : ViewModel() {
    var overview by mutableStateOf<StaffAttendanceOverview?>(null)
    var custom by mutableStateOf<StaffDayReport?>(null)
    var which by mutableStateOf("today")        // today | yesterday | custom
    var filter by mutableStateOf<String?>(null) // null = all, else a status
    var search by mutableStateOf("")
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var openStaff by mutableStateOf<StaffDayStaff?>(null)

    val report: StaffDayReport?
        get() = when (which) { "yesterday" -> overview?.yesterday; "custom" -> custom; else -> overview?.today }

    fun load() {
        loading = true; error = null
        viewModelScope.launch {
            try { overview = FeedApi.staffAttendanceOverview() } catch (e: Exception) { error = e.message ?: "Could not load" }
            loading = false
        }
    }

    fun loadDay(ymd: String) {
        loading = true; error = null
        viewModelScope.launch {
            try { custom = FeedApi.staffAttendanceDay(ymd); which = "custom"; filter = null } catch (e: Exception) { error = e.message ?: "Could not load" }
            loading = false
        }
    }
}

class StaffAttendanceReportActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, StaffAttendanceReportActivity::class.java)
    }

    private val model: StaffAttendanceReportModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        if (model.overview == null) model.load()
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                CompositionLocalProvider(LocalTopInset provides top) {
                    val staff = model.openStaff
                    if (staff != null) {
                        BackHandler { model.openStaff = null }
                        StaffMonthScreen(staff) { model.openStaff = null }
                    } else {
                        StaffAttendanceReportScreen(model) { finish() }
                    }
                }
            }
        }
    }
}

// MARK: - Status style

data class StaffStatusStyle(val title: String, val fg: Color, val bg: Color) {
    companion object {
        fun of(status: String): StaffStatusStyle = when (status) {
            "present" -> StaffStatusStyle("Present", SX.green, SX.greenBg)
            "late" -> StaffStatusStyle("Late", SX.amber, SX.amberBg)
            "od" -> StaffStatusStyle("OD", Color(0xFF0891B2), Color(0xFFE0F7FB))
            "on_leave" -> StaffStatusStyle("Leave", SX.violet, com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFFF2EBFF))
            "absent" -> StaffStatusStyle("Absent", SX.red, SX.redBg)
            "holiday" -> StaffStatusStyle("Holiday", SX.muted, SX.hairline)
            else -> StaffStatusStyle("Off", SX.muted, SX.hairline)
        }
    }
}

private fun dayText(ymd: String): String = runCatching {
    SimpleDateFormat("EEE, d MMM", Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd)!!)
}.getOrDefault(ymd)

@Composable
private fun CloseButton(onClose: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { onClose() },
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Filled.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
}

// MARK: - Report screen

@Composable
fun StaffAttendanceReportScreen(model: StaffAttendanceReportModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val r = model.report
    val q = model.search.trim().lowercase()
    val rows = r?.items.orEmpty().filter {
        (model.filter == null || it.status == model.filter) &&
            (q.isEmpty() || it.staff?.name?.lowercase()?.contains(q) == true || it.staff?.staffIdNumber?.lowercase()?.contains(q) == true)
    }
    val shiftLine = r?.items?.firstOrNull()?.let { "Shift ${it.shiftStart} – ${it.shiftEnd} · late after shift start" } ?: "Present · Late · OD · Leave · Absent"

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        SXTopBar("Staff Attendance", shiftLine) { CloseButton(onClose) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SXChip("Today", selected = model.which == "today") { model.which = "today"; model.filter = null }
                    SXChip("Yesterday", selected = model.which == "yesterday") { model.which = "yesterday"; model.filter = null }
                    SXChip(if (model.which == "custom") model.custom?.label ?: "Pick date" else "Pick date", selected = model.which == "custom", icon = Icons.Filled.DateRange) {
                        val c = Calendar.getInstance().apply { time = SXYearStore.today() }
                        DatePickerDialog(ctx, { _, y, m, d ->
                            model.loadDay(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.maxDate = SXYearStore.today().time
                        }.show()
                    }
                }
            }
            when {
                model.loading && r == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) } }
                model.error != null && r == null -> item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        SXEmptyState(Icons.Filled.Warning, "Couldn't load", model.error.orEmpty())
                        TextButton(onClick = { model.load() }) { Text("Try again", color = SX.indigo) }
                    }
                }
                r != null -> {
                    item { SummaryCard(r, model) }
                    val y = model.overview?.yesterday
                    if (model.which != "yesterday" && y != null && !y.dayOff) item {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(SX.tint)
                                .clickable { model.which = "yesterday"; model.filter = null }.padding(10.dp)
                        ) {
                            Text(
                                "Yesterday: ${y.summary.present} present · ${y.summary.late} late · ${y.summary.od} OD · ${y.summary.onLeave} leave · ${y.summary.absent} absent",
                                style = SX.caption.copy(color = SX.ink)
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            model.search, { model.search = it }, singleLine = true,
                            placeholder = { Text("Search staff") }, modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (r.dayOff) item { SXEmptyState(Icons.Filled.DateRange, r.dayOffReason ?: "Holiday", "No attendance on this day.") }
                    else if (rows.isEmpty()) item { SXEmptyState(Icons.Filled.Person, "No staff", if (model.filter == null) "No staff found." else "Nobody in this group.") }
                    else items(rows, key = { (it.staff?.id ?: "") + it.date }) { row ->
                        StaffDayRowView(row, showName = true) { model.openStaff = row.staff }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(r: StaffDayReport, model: StaffAttendanceReportModel) {
    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${r.label} · ${dayText(r.date)}", style = SX.headline, modifier = Modifier.weight(1f))
            Text("${r.summary.attended}/${r.summary.total} in school", style = SX.caption)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("present" to r.summary.present, "late" to r.summary.late, "od" to r.summary.od, "on_leave" to r.summary.onLeave, "absent" to r.summary.absent).forEach { (st, n) ->
                val s = StaffStatusStyle.of(st)
                val on = model.filter == st
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) s.fg else s.bg)
                        .clickable { model.filter = if (on) null else st }.padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("$n", style = SX.headline.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else s.fg))
                    Text(s.title, style = SX.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else SX.ink), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                }
            }
        }
        if (model.filter != null) Text("Show all staff", style = SX.captionBold.copy(color = SX.indigo), modifier = Modifier.clickable { model.filter = null })
    }
}

@Composable
fun StaffDayRowView(row: StaffDayRow, showName: Boolean, onClick: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val st = StaffStatusStyle.of(row.status)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showName && row.staff != null) {
            SXAvatar(row.staff.name, 40.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(if (showName) row.staff?.name.orEmpty() else dayText(row.date), style = if (showName) SX.headline else SX.captionBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(row.label, style = SX.caption.copy(color = if (row.status == "absent") SX.red else SX.muted), maxLines = 2)
            row.regularization?.let { Text("Regularization $it", style = SX.caption.copy(fontSize = 11.sp, color = SX.indigo)) }
        }
        val mobile = row.staff?.mobile
        if (showName && row.status == "absent" && !mobile.isNullOrBlank()) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(SX.greenBg).clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${mobile.filter { it.isDigit() || it == '+' }}"))) }
                },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Call, "Call ${row.staff?.name}", tint = SX.green, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(8.dp))
        }
        SXTag(if (row.status == "late") "Late ${row.lateByMinutes}m" else st.title, st.fg, st.bg)
    }
}

// MARK: - One staff member's month

@Composable
fun StaffMonthScreen(staff: StaffDayStaff, onClose: () -> Unit) {
    val ymFmt = remember { SimpleDateFormat("yyyy-MM", Locale.US) }
    val thisMonth = remember { ymFmt.format(SXYearStore.today()) }
    var month by remember { mutableStateOf(thisMonth) }
    var data by remember { mutableStateOf<StaffMonthReport?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(month) {
        loading = true; error = null
        try { data = FeedApi.staffAttendanceMonth(staff.id, month) } catch (e: Exception) { error = e.message ?: "Could not load" }
        loading = false
    }
    fun shift(by: Int) {
        val c = Calendar.getInstance().apply { time = ymFmt.parse(month)!!; add(Calendar.MONTH, by) }
        month = ymFmt.format(c.time); data = null
    }

    Column(Modifier.fillMaxSize().background(SX.canvas)) {
        SXTopBar(staff.name, staff.role?.replaceFirstChar { it.uppercase() } ?: "Staff attendance") { CloseButton(onClose) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White).clickable { shift(-1) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month", tint = SX.indigo)
                    }
                    Text(data?.monthLabel ?: month, style = SX.headline, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                    val canNext = month < thisMonth
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color.White).clickable(enabled = canNext) { shift(1) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month", tint = if (canNext) SX.indigo else SX.hairline) }
                }
            }
            val d = data
            when {
                loading && d == null -> item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) } }
                error != null && d == null -> item { SXEmptyState(Icons.Filled.Warning, "Couldn't load", error.orEmpty()) }
                d != null -> {
                    item {
                        Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row {
                                Text("Attendance ${String.format(Locale.US, "%.1f", d.totals.percent)}%", style = SX.headline, modifier = Modifier.weight(1f))
                                d.shift?.let { Text("Shift ${it.start}", style = SX.caption) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("present" to d.totals.present, "late" to d.totals.late, "od" to d.totals.od, "on_leave" to d.totals.onLeave, "absent" to d.totals.absent).forEach { (st, n) ->
                                    val s = StaffStatusStyle.of(st)
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(s.bg).padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("$n", style = SX.headline.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = s.fg))
                                        Text(s.title, style = SX.caption.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = SX.ink), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis /* [2026-12-01] no half-cut letters on small phones / big fonts */)
                                    }
                                }
                            }
                        }
                    }
                    if (d.days.isEmpty()) item { SXEmptyState(Icons.Filled.DateRange, "No days", "Nothing recorded this month.") }
                    else items(d.days, key = { it.date }) { StaffDayRowView(it, showName = false) }
                }
            }
        }
    }
}
