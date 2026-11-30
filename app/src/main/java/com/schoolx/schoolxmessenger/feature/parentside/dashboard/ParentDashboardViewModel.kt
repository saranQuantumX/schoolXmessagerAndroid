package com.schoolx.schoolxmessenger.feature.parentside.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.schoolx.schoolxmessenger.core.repository.SchoolXRepository
import com.schoolx.schoolxmessenger.core.service.ImportantNotice
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [2026-11-27] Real values from /today/parent (it showed the same sample 95.8% / Present / 2 Due for every child). */
data class TodayAttendanceGlanceState(
    val loaded: Boolean = false,
    val isMarked: Boolean = false,
    val isPresent: Boolean = true,
    val title: String = "",
    val subtitle: String = "",
    val presenceRateText: String = "—",
    val todayStatusText: String = "…",
    val homeworkDueText: String = "—"
)

class ParentDashboardViewModel(
    private val repository: SchoolXRepository = SchoolXRepository()
) : ViewModel() {

    private val _emergencyNotices = MutableStateFlow<List<ImportantNotice>>(emptyList())
    val emergencyNotices: StateFlow<List<ImportantNotice>> = _emergencyNotices.asStateFlow()

    private val _attendanceGlance = MutableStateFlow(TodayAttendanceGlanceState())
    val attendanceGlance: StateFlow<TodayAttendanceGlanceState> = _attendanceGlance.asStateFlow()

    init {
        loadDashboardData()
    }

    fun loadDashboardData() {
        viewModelScope.launch {
            // Load emergency notices (filters by today's date and dismissed state)
            val notices = repository.getEmergencyNotices()
            _emergencyNotices.value = notices

            // [2026-11-27] Today's attendance, the term percentage and homework due, for the selected child
            try {
                val t = com.schoolx.schoolxmessenger.feature.feed.FeedApi.todayParent(SessionManager.selectedChild?.studentId)
                _attendanceGlance.value = glanceFrom(t)
            } catch (e: Exception) {
                _attendanceGlance.value = TodayAttendanceGlanceState(loaded = true, todayStatusText = "—")
            }
        }
    }

    private fun glanceFrom(t: com.schoolx.schoolxmessenger.feature.feed.ParentToday): TodayAttendanceGlanceState {
        val term = t.attendanceTerm
        val pct = if (term.present + term.absent > 0) {
            val p = term.percent; (if (p % 1.0 == 0.0) p.toLong().toString() else String.format(java.util.Locale.US, "%.1f", p)) + "%"
        } else "—"
        val a = t.attendanceToday
        fun half(s: String?) = when (s) { "absent" -> "Absent"; "od" -> "On duty"; "late" -> "Late"; "on_leave" -> "Leave"; else -> "Present" }
        fun code(s: String?) = when (s) { "absent" -> "A"; "od" -> "OD"; "late" -> "~P"; "on_leave" -> "L"; else -> "P" }
        val session = "${code(a.forenoon ?: a.status)}/${code(a.afternoon ?: a.status)}"
        val (title, status) = when (a.status) {
            "present" -> (if (session == "P/P") "Today: Present" else "Today: Present ($session)") to "🟢 Present"
            "absent" -> (when (session) { "P/A" -> "Today: Absent in the afternoon (P/A)"; "A/P" -> "Today: Absent in the forenoon (A/P)"; else -> "Today: Absent" }) to "🔴 Absent"
            "late" -> "Today: Late ($session)" to "⏱ Late"
            "od" -> "Today: On duty ($session)" to "🏆 On Duty"
            "on_leave" -> "Today: On leave" to "🟣 On leave"
            else -> "" to "⚪ Not marked"
        }
        val sub = listOfNotNull("FN: ${half(a.forenoon ?: a.status)}", "AN: ${half(a.afternoon ?: a.status)}", a.markedBy?.takeIf { it.isNotEmpty() }?.let { "Marked by $it" }).joinToString(" • ")
        return TodayAttendanceGlanceState(
            loaded = true,
            isMarked = a.status != "not_marked",
            isPresent = a.status == "present" || a.status == "late" || a.status == "od",
            title = if (title.isEmpty()) "" else "$title  $pct",
            subtitle = sub,
            presenceRateText = pct,
            todayStatusText = status,
            homeworkDueText = if (t.homeworkDueCount == 0) "None due" else "${t.homeworkDueCount} Due"
        )
    }

    fun dismissEmergencyNotice(noticeId: String) {
        SessionManager.dismissEmergencyNotice(noticeId)
        val current = _emergencyNotices.value.toMutableList()
        current.removeAll { it.id == noticeId }
        _emergencyNotices.value = current
    }
}

