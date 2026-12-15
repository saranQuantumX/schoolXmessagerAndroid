package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Client for the feed engine (/feed/*): audience options and live preview, publish, inbox
// (parent per child / staff), sent history with read counts, read, acknowledge, who read it, remind, cancel.
// Mirrors iOS FeedAPI.swift. JSON is snake_case on the wire; Gson maps it to camelCase fields.

import com.google.gson.FieldNamingPolicy
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import com.schoolx.schoolxmessenger.BuildConfig
import com.schoolx.schoolxmessenger.core.service.ApiConstants
import com.schoolx.schoolxmessenger.core.service.NetworkMonitor
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

// MARK: - Models (all fields have defaults so Gson can build them even when a key is missing)

data class FeedAttachment(val url: String = "", val name: String? = null, val mime: String? = null, val size: Long? = null)

data class FeedPayload(
    val subjectId: String? = null, val subjectName: String? = null, val dueDate: String? = null, val requiresSubmission: Boolean? = null,
    val visibleFrom: String? = null, val visibleTo: String? = null, val pinned: Boolean? = null,
    val eventDate: String? = null, val eventTime: String? = null, val venue: String? = null, val category: String? = null
)

data class FeedPost(
    val id: String = "", val type: String = "message", val title: String = "", val body: String? = null,
    val attachments: List<FeedAttachment>? = null, val voiceUrl: String? = null, val voiceDuration: Int? = null,
    val payload: FeedPayload? = null, val audienceSummary: String? = null, val requiresAck: Boolean? = null,
    val isEmergency: Boolean? = null, val senderName: String? = null, val senderRole: String? = null,
    val status: String? = null, val sentAt: String? = null, val scheduledAt: String? = null,
    val isRead: Boolean? = null, val acked: Boolean? = null,
    val recipientCount: Int? = null, val readCount: Int? = null, val ackCount: Int? = null, val mine: Boolean? = null,
    // [2026-12-16] changed by the sender after it went out / a forward of another message
    val editedAt: String? = null, val forwarded: Boolean? = null,
    // [2026-12-16] voice message rung as an app call (iPhone and Android): how many rang / answered
    val callRung: Int? = null, val callAnswered: Int? = null
) {
    val kind: SXPostKind get() = SXPostKind.from(type)
}

data class FeedPage(val items: List<FeedPost> = emptyList(), val unreadCount: Int? = null, val ackPendingCount: Int? = null, val nextCursor: String? = null)

// [2026-11-22] subjects: homework subjects the sender handles in this section (teachers: only their own)
data class AudienceSection(val id: String = "", val name: String = "", val label: String = "", val students: Int = 0, val subjects: List<AudienceSubject>? = null)
data class AudienceSubject(val id: String = "", val name: String = "")
data class AudienceClass(val id: String = "", val name: String = "", val students: Int = 0, val sections: List<AudienceSection> = emptyList(), val subjects: List<AudienceSubject>? = null)
data class AudienceGroup(val id: String = "", val name: String = "", val members: Int = 0)

data class AudienceOptions(
    val school: School? = null, val academicYear: Year? = null, val sender: Sender? = null,
    val allowedTypes: List<String> = emptyList(), val allowedAudiences: List<String> = emptyList(),
    val totalStudents: Int = 0, val classes: List<AudienceClass> = emptyList(), val groups: List<AudienceGroup> = emptyList(), val staffCount: Int = 0,
    // [2026-11-29] emergency voice: principal, or staff the principal allowed on the website (any class or the whole school)
    val canEmergency: Boolean? = null, val emergencyAudiences: List<String>? = null, val voiceMaxSeconds: Int? = null, val voiceCall: Boolean? = null
) {
    data class School(val id: String? = null, val name: String? = null)
    data class Year(val id: String? = null, val label: String? = null, val current: Boolean? = null)
    data class Sender(val role: String = "", val name: String? = null, val roleLabel: String? = null)
}

data class AudiencePerson(val id: String = "", val name: String = "", val roll: String? = null, val role: String? = null)
data class AudiencePreview(val students: Int = 0, val parents: Int = 0, val parentsWithoutApp: Int = 0, val staff: Int = 0, val recipients: Int = 0, val summary: String = "")
data class PublishResult(val id: String = "", val status: String = "", val recipientCount: Int = 0, val audienceSummary: String? = null)
data class FeedTemplate(val id: String = "", val type: String = "", val label: String = "", val title: String = "", val body: String = "")

data class RecipientRow(
    val kind: String = "", val id: String = "", val name: String = "",
    @SerializedName("class") val className: String? = null,
    val roll: String? = null, val parent: String? = null, val phone: String? = null, val readAt: String? = null, val ackedAt: String? = null,
    val call: AppCall? = null   // [2026-12-16] the parent's / staff member's app call for a voice message
)
/** [2026-12-16] one app call (same as iPhone): completed, answered, declined, busy, missed, no_answer, ringing, sent, failed, skipped */
data class AppCall(val status: String = "", val listenedSec: Int? = null, val voiceSec: Int? = null, val at: String? = null, val reason: String? = null)
data class AppCallSummary(val rung: Int = 0, val answered: Int = 0, val heardFull: Int = 0, val declined: Int = 0, val missed: Int = 0,
                          val failed: Int = 0, val quietHours: Int = 0, val avgListenedSec: Int = 0, val ringing: Int = 0)
data class RecipientReport(
    val total: Int = 0, val read: Int = 0, val unread: Int = 0, val acked: Int = 0, val items: List<RecipientRow> = emptyList(),
    // [2026-11-21] principal / office only: staff are listed too, with a students / staff split
    val canSeeStaff: Boolean = false, val breakdown: Breakdown? = null,
    val appCalls: AppCallSummary? = null   // [2026-12-16] voice messages only
) {
    data class Group(val total: Int = 0, val read: Int = 0)
    data class Breakdown(val students: Group = Group(), val staff: Group = Group())
}

// [2026-11-21] Staff Modules card (GET staff/me/summary)
data class StaffSummary(
    val since: String = "", val isManager: Boolean = false, val lowAttendanceBelow: Int = 75,
    val myAttendance: MyAttendance = MyAttendance(), val lateDays: List<LateDay> = emptyList(), val lateDaysToRegularize: Int = 0,
    val absentDays: List<AbsentDay> = emptyList(), val absentDaysToRegularize: Int = 0, // [2026-11-22] no punch + no leave
    val leave: Leave = Leave(), val studentLeaves: StudentLeaves = StudentLeaves(), val lowAttendance: LowAttendance = LowAttendance()
) {
    data class MyAttendance(val present: Int = 0, val late: Int = 0, val od: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val markedDays: Int = 0, val percent: Double = 0.0)
    data class AbsentDay(val date: String = "", val label: String? = null, val request: String? = null, val leavePending: Boolean = false, val canRegularize: Boolean = false)
    data class LateDay(val date: String = "", val punchIn: String? = null, val lateByMinutes: Int = 0, val request: String? = null)
    data class Leave(val balance: Double = 0.0, val used: Double = 0.0, val pendingDays: Double = 0.0)
    data class StudentLeave(val id: String = "", val name: String = "", @SerializedName("class") val className: String = "", val from: String = "", val to: String = "", val type: String = "", val reason: String = "")
    data class StudentLeaves(val count: Int = 0, val items: List<StudentLeave> = emptyList())
    data class LowStudent(val id: String = "", val name: String = "", @SerializedName("class") val className: String = "", val percent: Double = 0.0, val absent: Int = 0)
    data class LowAttendance(val count: Int = 0, val items: List<LowStudent> = emptyList())
}

// [2026-11-21] Phase 2: Today home screens (/today/principal, /today/teacher, /today/parent)
data class PrincipalToday(
    val date: String = "", val greeting: String = "", val name: String? = null, val roleLabel: String? = null,
    val school: School = School(), val students: Students = Students(), val sectionsNotMarked: List<Section> = emptyList(),
    val staff: Staff = Staff(), val approvals: Approvals = Approvals(), val concernsOpen: Int = 0,
    val attention: List<Attention> = emptyList(), val insight: Insight? = null, val recentPosts: List<FeedPost> = emptyList(),
    val emergencies: List<FeedPost> = emptyList(), // [2026-11-21] received emergency voice / text, last 24 h
    val urgentStaffLeaves: List<UrgentStaffLeave> = emptyList() // [2026-11-22] emergency / needs-attention staff leave
) {
    data class UrgentStaffLeave(
        val id: String = "", val staffId: String = "", val staffName: String = "", val role: String? = null, val leaveType: String = "",
        val from: String = "", val to: String = "", val datesText: String = "", val days: Double = 0.0, val reason: String = "", val urgentAt: String = ""
    )
    data class School(val id: String? = null, val name: String? = null, val academicYear: String? = null)
    data class Students(val present: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val total: Int = 0, val percent: Double = 0.0, val changeVsLast: Double? = null, val lastDay: String? = null)
    data class Section(val id: String = "", val label: String = "")
    data class Staff(val present: Int = 0, val total: Int = 0, val late: Int = 0, val onLeave: Int = 0, val notPunched: Int = 0, val od: Int = 0)
    data class Approvals(val total: Int = 0, val studentLeave: Int = 0, val staffLeave: Int = 0)
    data class Attention(val kind: String = "", val title: String = "", val subtitle: String = "", val count: Int = 0)
    data class Insight(val kind: String = "", val text: String = "", val students: List<InsightStudent> = emptyList())
    data class InsightStudent(val id: String = "", val name: String = "", @SerializedName("class") val className: String = "")
}

data class TeacherToday(
    val date: String = "", val greeting: String = "", val name: String = "", val staffId: String = "", val roleLabel: String? = null,
    val now: Period? = null, val next: Period? = null, val timeline: List<Period> = emptyList(), val punch: Punch? = null,
    val homeworkPostedToday: Int = 0, val unreadFromManagement: Int = 0, val todo: List<Todo> = emptyList(),
    val emergencies: List<FeedPost> = emptyList()
) {
    data class Period(val id: String = "", val time: String = "", val startMinutes: Int? = null, @SerializedName("class") val className: String = "", val sectionId: String = "", val subject: String = "", val attendanceTaken: Boolean = false)
    data class Punch(val punchedInAt: String? = null, val punchedOutAt: String? = null, val late: Boolean? = null, val insideCampus: Boolean? = null, val status: String? = null)
    data class Todo(val kind: String = "", val title: String = "", val subtitle: String = "")
}

data class ParentToday(
    val date: String = "", val greeting: String = "", val children: List<Child> = emptyList(), val child: Child = Child(),
    val attendanceToday: AttendanceToday = AttendanceToday(), val attendanceTerm: Term = Term(),
    val homeworkDue: List<Homework> = emptyList(), val homeworkDueCount: Int = 0, val fromSchool: FromSchool = FromSchool(),
    val upcoming: List<Upcoming> = emptyList(),
    val emergencies: List<FeedPost> = emptyList()
) {
    data class Child(val id: String = "", val name: String = "", @SerializedName("class") val className: String = "", val selected: Boolean? = null)
    data class AttendanceToday(val status: String = "not_marked", val markedAt: String? = null, val markedBy: String? = null, val session: String? = null, val forenoon: String? = null, val afternoon: String? = null)
    data class Term(val present: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val late: Int = 0, val od: Int = 0, val percent: Double = 0.0)
    data class Homework(val id: String = "", val source: String = "", val subject: String = "", val title: String = "", val dueDate: String? = null, val teacher: String? = null, val isRead: Boolean? = null)
    data class FromSchool(val unread: Int = 0, val latest: List<FeedPost> = emptyList())
    data class Upcoming(val kind: String = "", val title: String = "", val date: String = "", val time: String? = null, val venue: String? = null, val isHoliday: Boolean? = null)
}

// [2026-11-21] Phase 2: student attendance (backend: src/modules/feed/attendance.routes.ts)
data class AttSummary(val classes: Int = 0, val marked: Int = 0, val notMarked: Int = 0, val present: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val percent: Double = 0.0)
data class AttClassItem(
    val sectionId: String = "", val standardId: String = "", @SerializedName("class") val className: String = "", val strength: Int = 0, val marked: Boolean = false,
    val present: Int = 0, val absent: Int = 0, val late: Int = 0, val od: Int = 0, val onLeave: Int = 0, val markedBy: String? = null, val markedAt: String? = null, val isMine: Boolean = false,
    // [2026-11-21] for the Standard / Section pickers (older servers: split "IX-A")
    val standard: String? = null, val section: String? = null,
    val forenoonTaken: Boolean? = null, val afternoonTaken: Boolean? = null
) {
    val standardName: String get() = standard ?: className.substringBeforeLast('-', className)
    val sectionName: String get() = section ?: className.substringAfterLast('-', "")
}
data class AttClassList(
    val date: String = "", val today: String = "", val holiday: String? = null, val canEditAllDates: Boolean = false, val teacherEditDays: Int = 7,
    val summary: AttSummary = AttSummary(), val classes: List<AttClassItem> = emptyList()
)
// [2026-11-21] status = this session's status; forenoon / afternoon = each half; dayStatus = whole day
data class AttRosterStudent(
    val id: String = "", val name: String = "", val roll: String = "", val photo: String? = null, val status: String = "present", val note: String = "", val hasApprovedLeave: Boolean = false,
    val forenoon: String? = null, val afternoon: String? = null, val dayStatus: String? = null,
    val admissionNo: String = "",
    /** Only sent to the principal / office, to call the parents of absent students. */
    val parentMobile: String? = null, val parentName: String? = null,
    /** [2026-11-28] a leave request (waiting or approved) covering this day; canDecide = this teacher may answer it */
    val leaveRequest: SLLeave? = null
)
data class AttTally(val present: Int = 0, val absent: Int = 0, val od: Int = 0, val late: Int = 0, val onLeave: Int = 0, val inSchool: Int = 0, val percent: Double = 0.0)
data class AttDayCounts(val day: AttTally = AttTally(), val forenoon: AttTally = AttTally(), val afternoon: AttTally = AttTally())
data class AttRoster(
    val date: String = "", val sectionId: String = "", @SerializedName("class") val className: String = "", val holiday: String? = null, val marked: Boolean = false,
    val markedBy: String? = null, val markedAt: String? = null, val canEdit: Boolean = false, val students: List<AttRosterStudent> = emptyList(),
    val session: String = "full_day", val strength: Int = 0, val counts: AttDayCounts? = null,
    // [2026-11-21] Which halves were taken (FN marked, AN "Not taken" yet). Null on older servers = both.
    val forenoonTaken: Boolean? = null, val afternoonTaken: Boolean? = null
)
data class AttSaveResult(
    @SerializedName("class") val className: String = "", val strength: Int = 0, val present: Int = 0, val absent: Int = 0, val late: Int = 0, val onLeave: Int = 0, val od: Int = 0,
    val changed: Int = 0, val parentsAlerted: Int = 0, val correctionsSent: Int = 0
)
data class AttReportDay(val date: String = "", val present: Int = 0, val absent: Int = 0, val onLeave: Int = 0, val od: Int = 0)
data class AttReportStudent(
    val id: String = "", val name: String = "", val roll: String = "", val present: Int = 0, val absent: Int = 0, val late: Int = 0, val onLeave: Int = 0,
    val percent: Double = 0.0, val absentDates: List<String> = emptyList()
)
data class AttReport(
    val month: String = "", @SerializedName("class") val className: String = "", val workingDays: Int = 0, val strength: Int = 0, val averagePercent: Double = 0.0,
    val lowAttendance: Int = 0, val days: List<AttReportDay> = emptyList(), val students: List<AttReportStudent> = emptyList()
)
data class AttStudentInfo(val id: String = "", val name: String = "", @SerializedName("class") val className: String = "", val roll: String = "")
data class AttMonthSummary(val present: Int = 0, val absent: Int = 0, val late: Int = 0, val onLeave: Int = 0, val od: Int = 0, val percent: Double = 0.0)
data class AttStudentDay(val date: String = "", val status: String = "present", val note: String = "", val forenoon: String? = null, val afternoon: String? = null)
data class AttStudentMonth(
    val month: String = "", val student: AttStudentInfo = AttStudentInfo(), val monthSummary: AttMonthSummary = AttMonthSummary(),
    val termSummary: AttMonthSummary = AttMonthSummary(), val days: List<AttStudentDay> = emptyList()
)

// [2026-11-22] Staff attendance report (principal): present / late (vs shift start) / OD / leave / absent.
data class StaffDayStaff(val id: String = "", val name: String = "", val staffIdNumber: String? = null, val role: String? = null, val staffType: String? = null, val mobile: String? = null)
data class StaffDayRow(
    val staff: StaffDayStaff? = null, val date: String = "", val status: String = "", val label: String = "",
    val firstPunchText: String? = null, val lastPunchText: String? = null, val lateByMinutes: Int = 0,
    val shiftStart: String = "", val shiftEnd: String = "", val leaveType: String? = null, val half: String? = null,
    val regularization: String? = null, val leavePending: Boolean = false
)
data class StaffDaySummary(val total: Int = 0, val present: Int = 0, val late: Int = 0, val od: Int = 0, val onLeave: Int = 0, val absent: Int = 0, val attended: Int = 0)
data class StaffDayReport(val date: String = "", val label: String = "", val dayOff: Boolean = false, val dayOffReason: String? = null, val summary: StaffDaySummary = StaffDaySummary(), val items: List<StaffDayRow> = emptyList())
data class StaffAttendanceOverview(val today: StaffDayReport = StaffDayReport(), val yesterday: StaffDayReport = StaffDayReport())
data class StaffMonthTotals(val present: Int = 0, val late: Int = 0, val od: Int = 0, val onLeave: Int = 0, val absent: Int = 0, val workingDays: Int = 0, val percent: Double = 0.0)
data class StaffMonthShift(val start: String = "", val end: String = "")
data class StaffMonthReport(val staff: StaffDayStaff = StaffDayStaff(), val month: String = "", val monthLabel: String = "", val shift: StaffMonthShift? = null, val totals: StaffMonthTotals = StaffMonthTotals(), val days: List<StaffDayRow> = emptyList())

// [2026-11-22] Staff leave approval (principal): each request with the staff member's leave year.
data class LeaveTypeBalance(
    val code: String = "", val name: String = "", val color: String? = null, val allotted: Double = 0.0, val carried: Double = 0.0,
    val total: Double = 0.0, val used: Double = 0.0, val pending: Double = 0.0, val balance: Double = 0.0
)
data class LeaveYearTotals(val allotted: Double = 0.0, val carried: Double = 0.0, val total: Double = 0.0, val used: Double = 0.0, val pending: Double = 0.0, val balance: Double = 0.0)
data class LeaveYearSummary(val label: String = "", val start: String = "", val end: String = "", val totals: LeaveYearTotals = LeaveYearTotals(), val types: List<LeaveTypeBalance> = emptyList())
data class LeaveEntry(
    val id: String = "", val leaveType: String = "", val code: String = "", val color: String? = null, val isRegularization: Boolean = false,
    val fromText: String = "", val toText: String = "", val fSession: String? = null, val tSession: String? = null,
    val days: Double = 0.0, val daysText: String = "", val reason: String = "", val status: String = "", val remarks: String? = null, val appliedText: String = ""
)
data class LeaveApprovalStaff(val id: String = "", val name: String = "", val staffIdNumber: String? = null, val role: String? = null, val mobile: String? = null)
data class LeaveApprovalItem(
    val id: String = "", val leaveType: String = "", val code: String = "", val color: String? = null, val isRegularization: Boolean = false,
    val fromText: String = "", val toText: String = "", val fSession: String? = null, val tSession: String? = null,
    val days: Double = 0.0, val daysText: String = "", val reason: String = "", val status: String = "pending", val remarks: String? = null, val appliedText: String = "",
    val staff: LeaveApprovalStaff = LeaveApprovalStaff(), val isUrgent: Boolean = false, val regKind: String? = null, val isOwn: Boolean = false, val balanceAfter: Double? = null, val exceedsBalance: Boolean = false,
    val year: LeaveYearSummary = LeaveYearSummary(), val previousLeaves: List<LeaveEntry> = emptyList(), val previousCount: Int = 0
)
data class LeaveApprovalYear(val label: String = "", val start: String = "", val end: String = "")
data class LeaveApprovalPage(
    val year: LeaveApprovalYear = LeaveApprovalYear(), val pendingCount: Int = 0, val items: List<LeaveApprovalItem> = emptyList(),
    val pendingLeaveCount: Int = 0, val pendingRegularizationCount: Int = 0 // [2026-11-22] counts for the two tabs
)
data class MyRegularizations(val pending: Int = 0, val approved: Int = 0, val rejected: Int = 0, val items: List<Item> = emptyList()) {
    data class Item(val id: String = "", val date: String = "", val kind: String = "", val title: String = "", val reason: String = "", val status: String = "", val remarks: String? = null, val appliedAt: String = "")
}

class FeedApiException(message: String) : Exception(message)

// MARK: - Client

object FeedApi {
    val gson: Gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            })
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            // [2026-11-21] 15-minute access tokens: on 401 renew silently and retry once; a 401 that still
            // reaches execute() below means renewal failed, and only then is the user signed out.
            .authenticator(com.schoolx.schoolxmessenger.core.service.TokenAuthenticator())
            .build()
    }

    /** Selected profile token first (it carries the school), else the login token. Same as the existing ApiClient. */
    private fun authHeader(): String? {
        val t = SessionManager.effectiveToken
        if (t.isEmpty()) return null
        return if (t.startsWith("Bearer ")) t else "Bearer $t"
    }

    private suspend fun execute(request: Request): List<com.google.gson.JsonElement> = withContext(Dispatchers.IO) {
        // [2026-12-03] ask Android again before giving up (the remembered state could be stale)
        if (!NetworkMonitor.isConnected && !NetworkMonitor.checkNow()) throw FeedApiException("No internet connection. Please check your network.")
        val call = try { client.newCall(request).execute() } catch (e: java.io.IOException) {
            // a real network failure: say it plainly (the raw text was technical)
            throw FeedApiException(if (NetworkMonitor.checkNow()) "Could not reach the SchoolX server. Please try again." else "No internet connection. Please check your network.")
        }
        call.use { res ->
            val text = res.body?.string().orEmpty()
            val json = try { JsonParser.parseString(text).asJsonObject } catch (_: Exception) { JsonObject() }
            val ok = json.get("status")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            if (ok) {
                val data = json.get("data")
                return@withContext if (data != null && data.isJsonArray) data.asJsonArray.toList() else emptyList()
            }
            // [2026-11-27] The server answers an empty list as status:false + "no … found" with HTTP 200.
            // That is "nothing yet", not an error (it made empty screens show an error).
            val emptyMsg = json.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val emptyData = json.get("data")?.let { it.isJsonArray && it.asJsonArray.size() == 0 } ?: true
            if (res.code == 200 && emptyData && emptyMsg.lowercase().startsWith("no ")) return@withContext emptyList()
            if (res.code == 401) {
                // [2026-11-21] Login no longer valid (expired, or the server's signing key changed on deploy):
                // sign out and show the login screen instead of an error.
                FeedSessionExpiry.signOut()
                throw FeedApiException("Your session has expired. Please sign in again.")
            }
            // [2026-11-21] A missing route means the server hasn't been updated for this app version yet;
            // never show the raw "Route GET:/api/... not found" text to users.
            val msg = json.get("message")?.takeIf { it.isJsonPrimitive }?.asString
            if (res.code == 404 && (msg == null || msg.startsWith("Route "))) throw FeedApiException("This feature isn't available yet. Please try again later.")
            if (res.code >= 500) throw FeedApiException("The server is busy. Please try again.")
            throw FeedApiException(msg ?: "Something went wrong. Please try again.")
        }
    }

    private fun url(path: String, query: Map<String, String?> = emptyMap()): okhttp3.HttpUrl {
        val base = (ApiConstants.baseUrl + path).toHttpUrlOrNull() ?: throw FeedApiException("Invalid address")
        val b = base.newBuilder()
        query.forEach { (k, v) -> if (!v.isNullOrEmpty()) b.addQueryParameter(k, v) }
        return b.build()
    }

    private fun builder(u: okhttp3.HttpUrl) = Request.Builder().url(u).header("Accept", "application/json").apply { authHeader()?.let { header("Authorization", it) } }
        .apply { SXYearStore.headerValue?.let { header("X-Academic-Year", it) } }   // [2026-12-13] an earlier year being looked at

    private suspend inline fun <reified T> get(path: String, query: Map<String, String?> = emptyMap()): List<T> =
        execute(builder(url(path, query)).get().build()).map { gson.fromJson(it, T::class.java) }

    private suspend inline fun <reified T> post(path: String, body: Any = emptyMap<String, Any>()): List<T> {
        val req = builder(url(path)).post(gson.toJson(body).toRequestBody("application/json".toMediaType())).build()
        return execute(req).map { gson.fromJson(it, T::class.java) }
    }

    // MARK: Endpoints

    // [2026-11-27] Parent app: homework, exams, results, school calendar (StudentAppScreens.kt); staff exams (same API as the web)
    suspend fun parentHomework(studentId: String?): SAHomeworkList =
        get<SAHomeworkList>("parent/homework", mapOf("student_id" to studentId)).firstOrNull() ?: throw FeedApiException("Could not load homework")
    suspend fun parentHomeworkDone(id: String, studentId: String?, done: Boolean) {
        post<JsonObject>("parent/homework/$id/done", mapOf("student_id" to studentId, "done" to done))
    }
    suspend fun parentExams(studentId: String?): List<SAExams.Exam> = get<SAExams>("parent/exams", mapOf("student_id" to studentId)).firstOrNull()?.exams.orEmpty()
    suspend fun parentResults(studentId: String?): SAResults = get<SAResults>("parent/results", mapOf("student_id" to studentId)).firstOrNull() ?: SAResults()

    // [2026-11-28] Student leave: parent apply / history, class teacher inbox with the child's record (StudentLeaveScreens.kt)
    suspend fun parentLeaves(studentId: String?): SLParentData =
        get<SLParentData>("parent/leaves", mapOf("student_id" to studentId)).firstOrNull() ?: throw FeedApiException("Could not load the leave requests")
    suspend fun applyLeave(body: Map<String, Any?>): SLLeave = post<SLLeave>("parent/leaves", body).firstOrNull() ?: throw FeedApiException("Could not send the leave request")
    suspend fun cancelLeave(id: String) { post<JsonObject>("parent/leaves/$id/cancel") }
    suspend fun leaveInbox(schoolId: String, decided: Boolean): SLInbox =
        get<SLInbox>("staff/leave-inbox", mapOf("school_id" to schoolId, "status" to if (decided) "decided" else "pending")).firstOrNull() ?: SLInbox()
    suspend fun leaveDetail(id: String): SLDetail = get<SLDetail>("staff/leave-inbox/$id").firstOrNull() ?: throw FeedApiException("Leave request not found")
    suspend fun decideLeave(id: String, approve: Boolean, remark: String) {
        post<JsonObject>("staff/leave-inbox/$id/decision", mapOf("status" to if (approve) "approved" else "rejected", "remark" to remark))
    }
    suspend fun schoolCalendar(month: String, studentId: String?, schoolId: String?): SACalendar =
        get<SACalendar>("calendar", mapOf("month" to month, "student_id" to studentId, "school_id" to schoolId)).firstOrNull() ?: throw FeedApiException("Could not load the calendar")
    suspend fun staffExams(schoolId: String): List<SAStaffExam> = get("erp/exams", mapOf("school_id" to schoolId))
    suspend fun staffExam(schoolId: String, id: String): SAStaffExamDetail =
        get<SAStaffExamDetail>("erp/exams/$id", mapOf("school_id" to schoolId)).firstOrNull() ?: throw FeedApiException("Exam not found")
    suspend fun erpClasses(schoolId: String): List<SAClass> = get("erp/setup/classes", mapOf("school_id" to schoolId))
    // [2026-12-04] session: FN, AN or both (2 papers a day), with each session's start and end time
    suspend fun scheduleExam(schoolId: String, name: String, classes: List<String>, from: String, to: String, max: Int, pass: Int, notify: Boolean,
                             session: String = "FN", fnFrom: String = "10:00", fnTo: String = "12:30", anFrom: String = "14:00", anTo: String = "16:30") {
        post<JsonObject>("erp/exams", mapOf("school_id" to schoolId, "name" to name, "classes" to classes, "start_date" to from, "end_date" to to,
            "max_marks" to max, "pass_marks" to pass, "notify" to notify, "session" to session, "fn_from" to fnFrom, "fn_to" to fnTo, "an_from" to anFrom, "an_to" to anTo))
    }

    suspend fun options(schoolId: String): AudienceOptions =
        get<AudienceOptions>("feed/audience/options", mapOf("school_id" to schoolId)).firstOrNull() ?: throw FeedApiException("Could not load classes")

    suspend fun students(schoolId: String, sectionId: String): List<AudiencePerson> =
        get("feed/audience/students", mapOf("school_id" to schoolId, "section_id" to sectionId))

    suspend fun staff(schoolId: String): List<AudiencePerson> = get("feed/audience/staff", mapOf("school_id" to schoolId))

    suspend fun preview(schoolId: String, audience: Map<String, Any>): AudiencePreview? =
        post<AudiencePreview>("feed/audience/preview", mapOf("school_id" to schoolId, "audience" to audience)).firstOrNull()

    suspend fun templates(type: String): List<FeedTemplate> = get("feed/templates", mapOf("type" to type))
    // [2026-12-03] 7-day trial pack: days and calls left (TrialBanner.kt)
    suspend fun trial(schoolId: String): TrialStatus? = get<TrialStatus>("feed/trial", mapOf("school_id" to schoolId)).firstOrNull()
    // [2026-12-03] the child's fees, terms and receipts (parent app); enabled=false when the school has no fee module
    suspend fun childFees(schoolId: String, studentId: String?): ChildFees? = get<ChildFees>("erp/fees/child", mapOf("school_id" to schoolId, "student_id" to studentId)).firstOrNull()
    // [2026-12-03] principal: fees on Today, the Fee collection report and reminders (app message + call)
    suspend fun feeSummary(schoolId: String): FeeSummary? = get<FeeSummary>("erp/fees/summary", mapOf("school_id" to schoolId)).firstOrNull()
    suspend fun feeReport(schoolId: String, yearId: String?, from: String?, to: String?): FeeReport? =
        get<FeeReport>("erp/fees/report", mapOf("school_id" to schoolId, "year_id" to yearId, "from" to from, "to" to to)).firstOrNull()
    // [2026-12-03] parent-teacher meetings (PtmScreens.kt): parent books a slot; staff see who booked
    suspend fun ptmChild(studentId: String?): PtmChild =
        get<PtmChild>("erp/ptm/child", mapOf("school_id" to FeedSession.schoolId, "student_id" to studentId)).firstOrNull() ?: PtmChild()
    suspend fun ptmBook(studentId: String?, slotId: String): String {
        val j = post<JsonObject>("erp/ptm/book", mapOf("school_id" to FeedSession.schoolId, "student_id" to studentId, "slot_id" to slotId)).firstOrNull()
        return "Booked: ${j?.get("teacher")?.takeIf { it.isJsonPrimitive }?.asString ?: "teacher"} at ${ptmTime(j?.get("from")?.takeIf { it.isJsonPrimitive }?.asString ?: "")}"
    }
    suspend fun ptmUnbook(studentId: String?, slotId: String) {
        post<JsonObject>("erp/ptm/unbook", mapOf("school_id" to FeedSession.schoolId, "student_id" to studentId, "slot_id" to slotId))
    }
    suspend fun ptmMine(): PtmMine = get<PtmMine>("erp/ptm/mine", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: PtmMine()
    suspend fun ptmDetail(id: String): PtmDetail? = get<PtmDetail>("erp/ptm/$id", mapOf("school_id" to FeedSession.schoolId)).firstOrNull()
    suspend fun ptmCloseSlot(slotId: String, reason: String) {
        post<JsonObject>("erp/ptm/slots/$slotId/close", mapOf("school_id" to FeedSession.schoolId, "reason" to reason))
    }
    // [2026-12-06] class group chat (ChatScreens.kt): groups, messages, post, delete, block / unblock, settings
    // [2026-12-13] academic year switch: current year first, then earlier years
    suspend fun years(schoolId: String): List<SXYearItem> = get<SXYears>("erp/years", mapOf("school_id" to schoolId)).firstOrNull()?.years.orEmpty()
    suspend fun chatGroups(): ChatGroups = get<ChatGroups>("erp/chat/threads", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: ChatGroups()
    suspend fun chatMessages(id: String): ChatThreadData = get<ChatThreadData>("erp/chat/threads/$id/messages", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: throw FeedApiException("Group not found")
    suspend fun chatSend(id: String, text: String) { post<JsonObject>("erp/chat/threads/$id/messages", mapOf("school_id" to FeedSession.schoolId, "text" to text)) }
    suspend fun chatDelete(messageId: String) { execute(builder(url("erp/chat/messages/$messageId", mapOf("school_id" to FeedSession.schoolId))).delete().build()) }
    suspend fun chatMembers(id: String): ChatMembers = get<ChatMembers>("erp/chat/threads/$id/members", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: ChatMembers()
    suspend fun chatBlock(id: String, studentId: String, blocked: Boolean): String {
        post<JsonObject>("erp/chat/threads/$id/block", mapOf("school_id" to FeedSession.schoolId, "student_id" to studentId, "blocked" to blocked))
        return if (blocked) "Blocked: cannot post in this group" else "Unblocked: can post again"
    }
    suspend fun chatSaveGroup(id: String, title: String, staffOnly: Boolean) {
        execute(builder(url("erp/chat/threads/$id", mapOf("school_id" to FeedSession.schoolId))).put(gson.toJson(mapOf("title" to title, "staff_only" to staffOnly)).toRequestBody("application/json".toMediaType())).build())
    }
    suspend fun chatClasses(): List<ChatClass> = get("erp/setup/classes", mapOf("school_id" to FeedSession.schoolId))
    suspend fun chatMakeGroup(sectionId: String, title: String, staffOnly: Boolean): String =
        post<JsonObject>("erp/chat/threads", mapOf("school_id" to FeedSession.schoolId, "section_id" to sectionId, "title" to title, "staff_only" to staffOnly)).firstOrNull()
            ?.get("id")?.takeIf { it.isJsonPrimitive }?.asString ?: throw FeedApiException("Could not make the group")
    // [2026-12-03] parent: certificate requests (with the child's fee status) and a new request to the school
    suspend fun myCertificates(studentId: String?): CertRequests =
        get<CertRequests>("certificate/my-requests", mapOf("student_id" to studentId)).firstOrNull() ?: CertRequests()
    suspend fun requestCertificate(studentId: String?, type: String, reason: String) {
        post<JsonObject>("certificate/send-request", mapOf("student_id" to studentId, "requested_for" to type, "reason" to reason, "urgency_level" to "Normal"))
    }
    // [2026-12-03] class teachers get the list of who has not paid
    suspend fun feeRemindTeachers(schoolId: String, body: Map<String, Any>): FeeTeacherResult? {
        val j = post<JsonObject>("erp/fees/remind-teachers", body + mapOf("school_id" to schoolId)).firstOrNull()
        return j?.let { gson.fromJson(it, FeeTeacherResult::class.java) }
    }
    // [2026-12-03] Student 360 (Student360Screens.kt): classes I can open, a class at a glance, one child, behaviour notes
    suspend fun s360Classes(schoolId: String): S360Classes? = get<S360Classes>("erp/s360/classes", mapOf("school_id" to schoolId)).firstOrNull()
    suspend fun s360Section(schoolId: String, sectionId: String): S360Section? = get<S360Section>("erp/s360/sections/$sectionId", mapOf("school_id" to schoolId)).firstOrNull()
    suspend fun s360Student(schoolId: String, studentId: String): S360Student? = get<S360Student>("erp/s360/students/$studentId", mapOf("school_id" to schoolId)).firstOrNull()
    suspend fun s360AddNote(schoolId: String, studentId: String, kind: String, category: String, note: String) {
        post<JsonObject>("erp/s360/students/$studentId/notes", mapOf("school_id" to schoolId, "kind" to kind, "category" to category, "note" to note))
    }
    suspend fun s360DeleteNote(schoolId: String, noteId: String) {
        execute(builder(url("erp/s360/notes/$noteId", mapOf("school_id" to schoolId))).delete().build())
    }
    suspend fun feeRemind(schoolId: String, body: Map<String, Any>): FeeRemindResult? {
        val j = post<JsonObject>("erp/fees/remind", body + mapOf("school_id" to schoolId)).firstOrNull()
        return j?.let { gson.fromJson(it, FeeRemindResult::class.java) }
    }

    suspend fun publish(body: Map<String, Any?>): PublishResult =
        post<PublishResult>("feed/posts", body).firstOrNull() ?: throw FeedApiException("Could not send")

    // [2026-12-16] the sender edits / deletes their message; staff forward one to other classes / people
    suspend fun editPost(id: String, body: Map<String, Any?>): FeedPost =
        post<FeedPost>("feed/posts/$id/edit", body).firstOrNull() ?: throw FeedApiException("Could not save")
    suspend fun deletePost(id: String) { post<JsonObject>("feed/posts/$id/delete") }
    suspend fun forwardPost(id: String, schoolId: String, audience: Map<String, Any>): PublishResult =
        post<PublishResult>("feed/posts/$id/forward", mapOf("school_id" to schoolId, "audience" to audience)).firstOrNull() ?: throw FeedApiException("Could not forward")

    suspend fun inboxForStudent(studentId: String, type: String, filter: String, cursor: String?): FeedPage =
        get<FeedPage>("feed/inbox", mapOf("student_id" to studentId, "type" to type, "filter" to filter, "cursor" to cursor)).firstOrNull() ?: FeedPage()

    suspend fun inboxForStaff(staffId: String, schoolId: String, type: String, filter: String, cursor: String?): FeedPage =
        get<FeedPage>("feed/inbox", mapOf("staff_id" to staffId, "school_id" to schoolId, "type" to type, "filter" to filter, "cursor" to cursor)).firstOrNull() ?: FeedPage()

    suspend fun sent(schoolId: String, type: String, status: String, scope: String, cursor: String?): FeedPage =
        get<FeedPage>("feed/sent", mapOf("school_id" to schoolId, "type" to type, "status" to status, "scope" to scope, "cursor" to cursor)).firstOrNull() ?: FeedPage()

    suspend fun markRead(postId: String, receiver: Map<String, String>) {
        try { post<JsonObject>("feed/posts/$postId/read", receiver) } catch (_: Exception) { /* read receipts are best effort */ }
    }

    suspend fun acknowledge(postId: String, receiver: Map<String, String>) { post<JsonObject>("feed/posts/$postId/ack", receiver) }

    // [2026-11-21] Staff Modules card + late-coming regularization (backend: feed/staff-summary.routes.ts)
    suspend fun staffSummary(): StaffSummary =
        get<StaffSummary>("staff/me/summary", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: throw FeedApiException("Could not load your summary")

    suspend fun applyRegularization(date: String, reason: String) {
        post<JsonObject>("staff/regularization", mapOf("school_id" to FeedSession.schoolId, "date" to date, "reason" to reason))
    }

    // [2026-11-22] Principal "Staff Attendance Report" (backend: staff-attendance/staff-attendance-report.routes.ts)
    suspend fun staffAttendanceOverview(): StaffAttendanceOverview =
        get<StaffAttendanceOverview>("staff-attendance/report/overview", mapOf("school_id" to FeedSession.schoolId)).firstOrNull() ?: throw FeedApiException("Could not load staff attendance")

    suspend fun staffAttendanceDay(ymd: String): StaffDayReport =
        get<StaffDayReport>("staff-attendance/report/day", mapOf("school_id" to FeedSession.schoolId, "date" to ymd)).firstOrNull() ?: throw FeedApiException("Could not load staff attendance")

    suspend fun staffAttendanceMonth(staffId: String, month: String): StaffMonthReport =
        get<StaffMonthReport>("staff-attendance/report/staff/$staffId", mapOf("school_id" to FeedSession.schoolId, "month" to month)).firstOrNull() ?: throw FeedApiException("Could not load this month")

    // [2026-11-22] Principal "Staff Leave Approval" (backend: staff-leave/leave-approvals.routes.ts)
    /** status: pending | history */
    /** kind: leave | regularization (separate tabs) */
    suspend fun staffLeaveApprovals(status: String, kind: String = "leave"): LeaveApprovalPage =
        get<LeaveApprovalPage>("staff-leave/approvals", mapOf("school_id" to FeedSession.schoolId, "status" to status, "kind" to kind)).firstOrNull() ?: LeaveApprovalPage()

    /** [2026-11-22] My regularization requests with status + principal's remarks */
    suspend fun myRegularizations(): MyRegularizations? =
        get<MyRegularizations>("staff/regularizations", mapOf("school_id" to FeedSession.schoolId)).firstOrNull()

    /** [2026-11-22] Staff: "Needs attention" on my pending leave -> top of the principal's Today */
    suspend fun setLeaveAttention(id: String, on: Boolean) {
        post<JsonObject>("staff-leave/$id/attention", mapOf("on" to on))
    }

    suspend fun decideStaffLeave(id: String, approve: Boolean, remarks: String) {
        val body = mutableMapOf<String, Any>("id" to id, "status" to if (approve) "approved" else "rejected")
        if (remarks.isNotBlank()) body["remarks"] = remarks.trim()
        post<JsonObject>("staff-leave/update-status", body)
    }

    /** [2026-11-29] phone calls of a voice post: who answered, who is waiting, which try, who did not answer (sender / principal) */
    suspend fun postCalls(postId: String): CallReport =
        get<CallReport>("feed/posts/$postId/calls").firstOrNull() ?: throw FeedApiException("Could not load the calls")

    /** group: all | students | staff (staff only for the principal / office; others always get students) */
    suspend fun recipients(postId: String, status: String, group: String = "all"): RecipientReport =
        get<RecipientReport>("feed/posts/$postId/recipients", mapOf("status" to status, "group" to group)).firstOrNull() ?: RecipientReport()

    suspend fun remind(postId: String): Int =
        post<JsonObject>("feed/posts/$postId/remind").firstOrNull()?.get("reminded")?.asInt ?: 0

    suspend fun cancel(postId: String) { post<JsonObject>("feed/posts/$postId/cancel") }

    // [2026-11-21] Phase 2: Today home screens
    suspend fun todayPrincipal(schoolId: String): PrincipalToday =
        get<PrincipalToday>("today/principal", mapOf("school_id" to schoolId)).firstOrNull() ?: throw FeedApiException("Could not load today")

    suspend fun todayTeacher(schoolId: String): TeacherToday =
        get<TeacherToday>("today/teacher", mapOf("school_id" to schoolId)).firstOrNull() ?: throw FeedApiException("Could not load today")

    suspend fun todayParent(studentId: String?): ParentToday =
        get<ParentToday>("today/parent", mapOf("student_id" to studentId)).firstOrNull() ?: throw FeedApiException("Could not load today")

    // [2026-11-21] Phase 2: student attendance
    suspend fun attendanceClasses(date: String): AttClassList =
        get<AttClassList>("attendance/v2/classes", mapOf("school_id" to FeedSession.schoolId, "date" to date)).firstOrNull() ?: throw FeedApiException("Could not load classes")

    /** session: full_day | forenoon | afternoon (same as the existing Take Attendance screen). */
    suspend fun attendanceRoster(sectionId: String, date: String, session: String = "full_day"): AttRoster =
        get<AttRoster>("attendance/v2/class", mapOf("school_id" to FeedSession.schoolId, "section_id" to sectionId, "date" to date, "session" to session)).firstOrNull() ?: throw FeedApiException("Could not load students")

    suspend fun saveAttendance(sectionId: String, date: String, session: String, entries: List<Map<String, String>>): AttSaveResult =
        post<AttSaveResult>("attendance/v2/class", mapOf("school_id" to FeedSession.schoolId, "section_id" to sectionId, "date" to date, "session" to session, "entries" to entries)).firstOrNull()
            ?: throw FeedApiException("Could not save attendance")

    suspend fun attendanceReport(sectionId: String, month: String): AttReport =
        get<AttReport>("attendance/v2/report", mapOf("school_id" to FeedSession.schoolId, "section_id" to sectionId, "month" to month)).firstOrNull() ?: throw FeedApiException("Could not load report")

    suspend fun studentAttendance(studentId: String?, month: String): AttStudentMonth =
        get<AttStudentMonth>("attendance/v2/student", mapOf("student_id" to studentId, "month" to month)).firstOrNull() ?: throw FeedApiException("Could not load attendance")

    // [2026-11-22] White-label colours of a school (SchoolXManagment → App colours)
    data class AppThemeDto(val primary: String? = null, val secondary: String? = null, val appName: String? = null, val logoUrl: String? = null,
                           val whiteLabel: Boolean? = null)   // [2026-11-25] false = SchoolX brand colours
    suspend fun appTheme(schoolId: String): AppThemeDto? = get<AppThemeDto>("app-theme", mapOf("school_id" to schoolId)).firstOrNull()

    // [2026-11-22] Profile tab (all logins): my details, edit, photo
    suspend fun myProfile(schoolId: String, asRole: String): MyProfileData =
        get<MyProfileData>("me/profile", mapOf("school_id" to schoolId, "as" to asRole)).firstOrNull() ?: throw FeedApiException("Could not load your profile")
    suspend fun saveMyProfile(body: Map<String, Any?>) { post<JsonObject>("me/profile", body) }
    suspend fun saveMyChild(studentId: String, body: Map<String, Any?>) { post<JsonObject>("me/children/$studentId", body) }

    // MARK: [2026-11-25] File uploads with progress (photos, documents: our server · video: Vimeo). Same as iOS.

    /** Photo / document from a file -> our server (multipart). `onProgress` 0..1 (called on a background thread). */
    suspend fun uploadFile(file: java.io.File, filename: String, mime: String, onProgress: (Double) -> Unit): FeedAttachment {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", filename.replace("\"", ""), SXProgressBody(file, mime.toMediaType(), onProgress))
            .build()
        val res = execute(builder(url("feed/upload")).post(body).build())
        val o = res.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
        val link = (o?.get("url") ?: o?.get("voice_url"))?.takeIf { it.isJsonPrimitive }?.asString ?: throw FeedApiException("Upload failed")
        return FeedAttachment(link, filename, mime, file.length())
    }

    data class VideoTicket(val uploadLink: String = "", val videoId: String = "", val attachment: FeedAttachment = FeedAttachment())

    /** One-time Vimeo upload link from our server (the Vimeo key stays on the server) */
    suspend fun videoTicket(schoolId: String, size: Long, name: String): VideoTicket =
        post<VideoTicket>("feed/video/ticket", mapOf("school_id" to schoolId, "size" to size, "name" to name)).firstOrNull()
            ?.takeIf { it.uploadLink.isNotBlank() } ?: throw FeedApiException("Could not start the video upload")

    /** Vimeo needs no login header from us: a client without the token renewal / Authorization */
    private val vimeoClient: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    }

    /** Uploads the video straight to Vimeo (tus) in 8 MB pieces. If the internet drops it asks Vimeo how much
     *  arrived and continues from there (also when the user taps Send again with the same ticket). */
    suspend fun uploadVideoToVimeo(file: java.io.File, uploadLink: String, size: Long, onProgress: (Double) -> Unit) = withContext(Dispatchers.IO) {
        val chunk = 8L * 1024 * 1024
        var offset = runCatching { vimeoOffset(uploadLink) }.getOrDefault(0L)
        onProgress(offset.toDouble() / size)
        var failures = 0
        while (offset < size) {
            if (!NetworkMonitor.isConnected && !NetworkMonitor.checkNow()) throw FeedApiException("No internet connection. Tap Send again to continue the video upload.")
            val len = minOf(chunk, size - offset)
            val base = offset
            val req = Request.Builder().url(uploadLink)
                .header("Tus-Resumable", "1.0.0")
                .header("Upload-Offset", offset.toString())
                .patch(SXProgressBody(file, "application/offset+octet-stream".toMediaType(), { f -> onProgress((base + f * len) / size) }, offset, len))
                .build()
            try {
                vimeoClient.newCall(req).execute().use { res ->
                    val next = res.header("Upload-Offset")?.toLongOrNull()
                    if (res.code != 204 || next == null) throw FeedApiException("Vimeo did not accept the video (${res.code})")
                    offset = next
                }
                failures = 0
            } catch (e: Exception) {
                failures++
                if (failures >= 3) throw FeedApiException("Video upload stopped. Check the internet and tap Send again to continue.")
                kotlinx.coroutines.delay(2000)
                offset = runCatching { vimeoOffset(uploadLink) }.getOrDefault(offset)
            }
        }
        onProgress(1.0)
    }

    /** How many bytes Vimeo already has (tus HEAD) */
    private fun vimeoOffset(uploadLink: String): Long =
        vimeoClient.newCall(Request.Builder().url(uploadLink).head().header("Tus-Resumable", "1.0.0").build()).execute().use {
            it.header("Upload-Offset")?.toLongOrNull() ?: 0L
        }

    /** Uploads a photo / PDF / voice note through the existing upload endpoint and returns its public URL. */
    suspend fun upload(bytes: ByteArray, filename: String, mime: String): String {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("file", filename, bytes.toRequestBody(mime.toMediaType()))
            .build()
        // [2026-11-21] feed/upload gives every file its own name; a server without it yet falls back to voice/upload.
        val res = try {
            execute(builder(url("feed/upload")).post(body).build())
        } catch (e: FeedApiException) {
            if (e.message?.startsWith("This feature isn't available") != true) throw e
            execute(builder(url("voice/upload")).post(body).build())
        }
        val o = res.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
        return (o?.get("url") ?: o?.get("voice_url"))?.takeIf { it.isJsonPrimitive }?.asString ?: throw FeedApiException("Upload failed")
    }

    // MARK: [2026-11-25] Timetable for the day (TimetableScreens.kt; server timetable-day.routes.ts)

    private val ttSchoolId get() = FeedSession.schoolId
    private fun <T> List<T>.one(): T = firstOrNull() ?: throw FeedApiException("Could not load the timetable")

    suspend fun ttClassDay(sectionId: String, date: String?): TTDay =
        get<TTDay>("timetable/day", mapOf("section_id" to sectionId, "date" to date)).one()
    suspend fun ttTeacherDay(staffId: String, date: String?): TTDay =
        get<TTDay>("timetable/day", mapOf("school_id" to ttSchoolId, "staff_id" to staffId, "date" to date)).one()
    suspend fun ttMyDay(): TTMyDay = get<TTMyDay>("timetable/my-day", mapOf("school_id" to ttSchoolId)).one()
    suspend fun ttCheckin(periodNo: Int) { post<com.google.gson.JsonElement>("timetable/checkin", mapOf("school_id" to ttSchoolId, "period_no" to periodNo)) }
    suspend fun ttLive(): TTLive = get<TTLive>("timetable/live", mapOf("school_id" to ttSchoolId)).one()
    suspend fun ttCover(): TTCover = get<TTCover>("timetable/cover", mapOf("school_id" to ttSchoolId)).one()
    /** action: assign (with staffId) / free / clear */
    suspend fun ttAssign(date: String, sectionId: String, periodNo: Int, action: String, staffId: String?) {
        val body = mutableMapOf<String, Any>("school_id" to ttSchoolId, "date" to date, "section_id" to sectionId, "period_no" to periodNo, "action" to action)
        if (staffId != null) body["staff_id"] = staffId
        post<com.google.gson.JsonElement>("timetable/cover", body)
    }
    suspend fun ttSwapOptions(periodNo: Int): TTSwapOptions =
        get<TTSwapOptions>("timetable/swap/options", mapOf("school_id" to ttSchoolId, "period_no" to periodNo.toString())).one()
    suspend fun ttRequestSwap(periodNo: Int, toStaffId: String, takeBack: Int?) {
        val body = mutableMapOf<String, Any>("school_id" to ttSchoolId, "period_no" to periodNo, "to_staff_id" to toStaffId)
        if (takeBack != null) body["take_back_period_no"] = takeBack
        post<com.google.gson.JsonElement>("timetable/swap", body)
    }
    suspend fun ttRespond(id: String, accept: Boolean) { post<com.google.gson.JsonElement>("timetable/swap/$id/respond", mapOf("accept" to accept)) }
    suspend fun ttCancelSwap(id: String) { post<com.google.gson.JsonElement>("timetable/swap/$id/cancel") }
    /** [2026-11-25] Swaps / acting classes / left free, newest day first. staffId null = whole school (principal);
     *  teachers always get only their own history from the server. */
    suspend fun ttHistory(staffId: String?, days: Int, type: String): TTHistory {
        val to = java.util.Date()
        val from = java.util.Date(to.time - (days - 1) * 86_400_000L)
        return get<TTHistory>("timetable/history", mapOf("school_id" to ttSchoolId, "from" to SXDate.ymd(from), "to" to SXDate.ymd(to), "type" to type, "staff_id" to staffId)).one()
    }
    suspend fun ttSchool(): TTSchool = get<TTSchool>("timetable/school", mapOf("school_id" to ttSchoolId)).one()
}

/**
 * [2026-11-21] App-wide signal that a push arrived while the app is running (SchoolXMessagingService).
 * Today screens and the child attendance screen reload on it, so e.g. "Aarav is absent today" updates the
 * parent's Today card at once.
 */
object FeedEvents {
    val pushReceived = kotlinx.coroutines.flow.MutableSharedFlow<Map<String, String>>(extraBufferCapacity = 8)
    fun push(data: Map<String, String>) { pushReceived.tryEmit(data) }
}

/** Sends the user back to the login screen once when the server rejects their login. */
object FeedSessionExpiry {
    @Volatile var appContext: android.content.Context? = null
    private val inProgress = java.util.concurrent.atomic.AtomicBoolean(false)

    fun signOut() {
        val ctx = appContext ?: return
        if (!inProgress.compareAndSet(false, true)) return
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            SessionManager.logout()
            ctx.startActivity(
                android.content.Intent(ctx, com.schoolx.schoolxmessenger.feature.auth.LoginActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            inProgress.set(false)
        }
    }
}

// MARK: - Session helpers (same rules as iOS FeedSession)

object FeedSession {
    val schoolId: String
        get() = SessionManager.selectedSchoolId
            ?: SessionManager.selectedChild?.schoolId
            ?: SessionManager.userDetails?.staffDetails?.firstOrNull()?.schoolId
            ?: SessionManager.userDetails?.principalSchools?.firstOrNull()?.schoolId
            ?: ""

    /** Staff profile id when the app knows it; otherwise "me" (the backend resolves it from the login). */
    val staffId: String
        get() {
            val profileId = SessionManager.selectedProfileId.orEmpty()
            val isStaff = SessionManager.userDetails?.staffDetails?.any { it.staffId == profileId } == true
            return if (isStaff) profileId else "me"
        }

    val studentId: String? get() = SessionManager.selectedChild?.studentId
    val childName: String get() = SessionManager.selectedChild?.name.orEmpty()
    val childClass: String
        get() = listOfNotNull(SessionManager.selectedChild?.standardName, SessionManager.selectedChild?.sectionName).joinToString("-")

    val isManager: Boolean
        get() {
            // AuthNavigator sets "principal" or "teaching"; the server makes the final decision either way.
            val role = SessionManager.selectedRoleType.orEmpty().lowercase()
            return role == "principal" || role == "admin"
        }
}


/** [2026-11-25] Request body read from a file (optionally a part of it) that reports how much was sent (0..1). */
class SXProgressBody(
    private val file: java.io.File,
    private val type: okhttp3.MediaType?,
    private val onProgress: (Double) -> Unit,
    private val offset: Long = 0,
    private val length: Long = file.length() - offset
) : okhttp3.RequestBody() {
    override fun contentType() = type
    override fun contentLength() = length
    override fun writeTo(sink: okio.BufferedSink) {
        java.io.RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buf = ByteArray(64 * 1024)
            var sent = 0L
            var lastPercent = -1
            while (sent < length) {
                val n = raf.read(buf, 0, minOf(buf.size.toLong(), length - sent).toInt())
                if (n <= 0) break
                sink.write(buf, 0, n)
                sent += n
                val pct = (sent * 100 / length).toInt()
                if (pct != lastPercent) { lastPercent = pct; onProgress(sent.toDouble() / length) }   // only whole-percent changes
            }
        }
    }
}
