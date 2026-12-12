package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-13] Look at an earlier academic year. The year chip on the Today screen lists the current year and the
// earlier years (GET erp/years). Picking an earlier year:
//  - sends X-Academic-Year on every call (FeedApi and ApiService), so the server answers with that year's classes,
//    attendance, homework, marks, fees and messages, and refuses changes (earlier years are view-only);
//  - "today" in date / month pickers is the last day of that year (SXYearStore.today());
//  - the screen reopens on that year, and every screen shows a marigold bar: "Viewing 2025-26 · view-only  Back".
// Kept only while the app is open: a new launch, sign-in or role switch starts on the current year again.
// iOS has the same in Feature/Feed/SXYear.swift.

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class SXYearItem(val id: String = "", val label: String = "", val start: String? = null, val end: String? = null, val current: Boolean = false)
data class SXYears(val years: List<SXYearItem> = emptyList())

object SXYearStore {
    data class View(val id: String, val label: String, val end: String?)
    /** the earlier year being looked at (null = current year) */
    @Volatile var current: View? = null
    val headerValue: String? get() = current?.id

    /** today, or the last day of the earlier year being looked at */
    fun today(): java.util.Date {
        val now = java.util.Date()
        val e = current?.end ?: return now
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("Asia/Kolkata") }
        val end = runCatching { f.parse(e) }.getOrNull()?.let { java.util.Date(it.time + 12 * 3600_000L) } ?: return now
        return if (now.before(end)) now else end
    }
    fun todayYmd(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(today())

    /** switch year (null or the current year = back to the current year) and reopen the screen on it */
    fun choose(context: Context, y: SXYearItem?) {
        val v = if (y == null || y.current) null else View(y.id, y.label, y.end)
        if (v?.id == current?.id) return
        current = v
        context.findActivity()?.recreate()
    }
}

private fun Context.findActivity(): Activity? { var c: Context? = this; while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }; return null }

/** "Viewing 2025-26 · view-only   Back to this year" at the bottom of every screen (SchoolXApplication calls sync) */
object SXYearBar {
    private const val TAG = "sx_year_bar"
    fun sync(activity: Activity) {
        val root = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val old = root.findViewWithTag<android.view.View>(TAG)
        val v = SXYearStore.current
        if (v == null) { old?.let { root.removeView(it) }; return }
        if (old != null) return
        val dp = { n: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, n.toFloat(), activity.resources.displayMetrics).toInt() }
        val ink = 0xFF8A5A00.toInt()
        val bar = LinearLayout(activity).apply {
            tag = TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply { setColor(0xFFFFF4DC.toInt()); cornerRadius = dp(18).toFloat(); setStroke(dp(1), 0xFFF5D9A0.toInt()) }
            elevation = dp(6).toFloat()
            addView(TextView(activity).apply { text = "Viewing ${v.label} · view-only"; setTextColor(ink); textSize = 14f; typeface = Typeface.DEFAULT_BOLD })
            addView(TextView(activity).apply {
                text = "Back to this year"; setTextColor(0xFF4F46E5.toInt()); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(6), dp(8), dp(6)); contentDescription = "Back to the current academic year"
                setOnClickListener { SXYearStore.current = null; activity.recreate() }
            })
        }
        val lp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        // above the bottom tabs / navigation bar
        lp.bottomMargin = dp(84)
        root.addView(bar, lp)
    }
}

/** The year chip on the Today header: "2026-27 ⌄" (marigold when an earlier year is open) */
@Composable
fun SXYearChip(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var years by remember { mutableStateOf<List<SXYearItem>>(emptyList()) }
    var asking by remember { mutableStateOf(false) }
    val viewing = SXYearStore.current
    LaunchedEffect(Unit) { years = runCatching { FeedApi.years(FeedSession.schoolId) }.getOrDefault(emptyList()) }
    if (viewing == null && years.size < 2) return
    val ink = if (viewing != null) Color(0xFF8A5A00) else Color.White
    Row(modifier.clip(RoundedCornerShape(50)).background(if (viewing != null) SX.amberBg else Color.White.copy(alpha = 0.18f)).clickable { asking = true }
        .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.CalendarMonth, null, tint = ink, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(viewing?.let { "${it.label} · view-only" } ?: (years.firstOrNull { it.current }?.label ?: "Academic year"), color = ink, fontSize = 12.5.sp)
        Icon(Icons.Filled.KeyboardArrowDown, "Change academic year", tint = ink, modifier = Modifier.size(16.dp))
    }
    if (asking) AlertDialog(onDismissRequest = { asking = false }, title = { Text("Academic year", style = SX.headline) },
        text = {
            Column {
                Text("Pick an earlier year to see its attendance, homework, marks, fees and messages. Earlier years are view-only.", style = SX.caption)
                Spacer(Modifier.width(1.dp).padding(top = 8.dp))
                years.forEach { y ->
                    val on = if (viewing != null) viewing.id == y.id else y.current
                    Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { asking = false; SXYearStore.choose(ctx, y) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (on) Icons.Filled.Check else Icons.Filled.CalendarMonth, null, tint = SX.indigo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(y.label + if (y.current) " (current)" else " · view-only", style = SX.body)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { asking = false }) { Text("Close", color = SX.indigo) } })
}
