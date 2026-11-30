package com.schoolx.schoolxmessenger.feature.parentside.attendance

import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.databinding.ActivityStudentAttendanceDetailBinding

class StudentAttendanceDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStudentAttendanceDetailBinding
    private var allExceptionRecords: List<StudentAttendanceLogRecord> = emptyList()
    private var filteredRecords: List<StudentAttendanceLogRecord> = emptyList()
    private var activeCategory: AttendanceCategory = AttendanceCategory.ALL
    private lateinit var adapter: StudentAttendanceAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStudentAttendanceDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, binding.headerView)

        setupStudentHeader()
        loadAttendanceData()
        setupRecyclerView()
        binding.btnBack.setOnClickListener { finish() }
    }

    private fun setupStudentHeader() {
        val child = SessionManager.selectedChild
        val childName = child?.name ?: "Kavya Shanmugam"
        val std = child?.standardName ?: "5"
        val sec = child?.sectionName ?: "A"
        val roll = child?.rollNumber ?: "01"
        val adm = child?.admissionNumber ?: "STU-2026-001"

        binding.tvStudentName.text = childName
        binding.tvStudentMeta.text = "Roll No: $roll • Adm: $adm"
        val cleanStd = if (std.startsWith("Grade", ignoreCase = true) || std.startsWith("Class", ignoreCase = true)) std else if (std.isNotEmpty()) "Grade $std" else "Student"
        val classSec = if (sec.isNotEmpty()) "$cleanStd-$sec" else cleanStd
        binding.tvGradePill.text = classSec

        val initials = childName.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
        binding.tvAvatarInitials.text = if (initials.isEmpty()) "ST" else initials
    }

    private fun loadAttendanceData() {
        val child = SessionManager.selectedChild
        val isGrade10 = child?.standardName == "10" || child?.standardName?.equals("X", ignoreCase = true) == true
        val teacherName = if (isGrade10) "Mr. Rajesh Kumar (Class Teacher)" else "Mrs. Anita Sharma (Class Teacher)"

        // Pure App Attendance: Only Absences, Half Days, Late arrivals, and On-Duty records (Present days excluded)
        allExceptionRecords = listOf(
            StudentAttendanceLogRecord(
                dateFormatted = "06 Nov 2026",
                dayOfWeek = "Thursday",
                dayNumber = "06",
                monthShort = "NOV",
                sessionType = "full_day",
                attType = "P/A",
                category = AttendanceCategory.SECOND_HALF,
                statusLabel = "½ 2nd Half Absent (AN)",
                forenoonCode = "P",
                afternoonCode = "A",
                remarks = "Early departure for Dental Clinic appointment (Gate pass #402)",
                isLeaveApproved = true,
                smsSent = true,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "04 Nov 2026",
                dayOfWeek = "Tuesday",
                dayNumber = "04",
                monthShort = "NOV",
                sessionType = "full_day",
                attType = "OD/OD",
                category = AttendanceCategory.ON_DUTY,
                statusLabel = "School On Duty (OD/OD)",
                forenoonCode = "OD",
                afternoonCode = "OD",
                remarks = "Represented school in Inter-School Science Olympiad (District Level)",
                isLeaveApproved = true,
                smsSent = false,
                markedBy = "Coordinator Dr. M. Iyer"
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "03 Nov 2026",
                dayOfWeek = "Monday",
                dayNumber = "03",
                monthShort = "NOV",
                sessionType = "full_day",
                attType = "~P/P",
                category = AttendanceCategory.LATE,
                statusLabel = "Late Arrival (~P/P)",
                forenoonCode = "~P",
                afternoonCode = "P",
                remarks = "Late entry permitted due to School Bus Route #12 breakdown",
                isLeaveApproved = false,
                smsSent = true,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "30 Oct 2026",
                dayOfWeek = "Thursday",
                dayNumber = "30",
                monthShort = "OCT",
                sessionType = "full_day",
                attType = "A/A",
                category = AttendanceCategory.FULL_DAY,
                statusLabel = "Full Day Absent (A/A)",
                forenoonCode = "A",
                afternoonCode = "A",
                remarks = "Unplanned absence without intimation • Automated SMS sent to parent",
                isLeaveApproved = false,
                smsSent = true,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "29 Oct 2026",
                dayOfWeek = "Wednesday",
                dayNumber = "29",
                monthShort = "OCT",
                sessionType = "full_day",
                attType = "L/L",
                category = AttendanceCategory.FULL_DAY,
                statusLabel = "Approved Medical Leave (L/L)",
                forenoonCode = "L",
                afternoonCode = "L",
                remarks = "Medical Leave Certificate submitted • Approved in teacher app",
                isLeaveApproved = true,
                smsSent = true,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "14 Oct 2026",
                dayOfWeek = "Tuesday",
                dayNumber = "14",
                monthShort = "OCT",
                sessionType = "full_day",
                attType = "A/P",
                category = AttendanceCategory.FIRST_HALF,
                statusLabel = "1st Half Absent (A/P)",
                forenoonCode = "A",
                afternoonCode = "P",
                remarks = "Attended morning passport verification • Reported for afternoon session",
                isLeaveApproved = true,
                smsSent = true,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "22 Sep 2026",
                dayOfWeek = "Tuesday",
                dayNumber = "22",
                monthShort = "SEP",
                sessionType = "full_day",
                attType = "~P/P",
                category = AttendanceCategory.LATE,
                statusLabel = "Late Arrival (~P/P)",
                forenoonCode = "~P",
                afternoonCode = "P",
                remarks = "Heavy rain waterlogging on highway • Excused by Vice Principal",
                isLeaveApproved = false,
                smsSent = false,
                markedBy = teacherName
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "09 Sep 2026",
                dayOfWeek = "Wednesday",
                dayNumber = "09",
                monthShort = "SEP",
                sessionType = "full_day",
                attType = "P/A",
                category = AttendanceCategory.SECOND_HALF,
                statusLabel = "2nd Half Absent (P/A)",
                forenoonCode = "P",
                afternoonCode = "A",
                remarks = "Mild fever reported at school infirmary • Parent picked up at 12:30 PM",
                isLeaveApproved = true,
                smsSent = true,
                markedBy = "School Nurse & Class Teacher"
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "19 Aug 2026",
                dayOfWeek = "Wednesday",
                dayNumber = "19",
                monthShort = "AUG",
                sessionType = "full_day",
                attType = "OD/OD",
                category = AttendanceCategory.ON_DUTY,
                statusLabel = "School On Duty (OD/OD)",
                forenoonCode = "OD",
                afternoonCode = "OD",
                remarks = "State Level Under-14 Badminton Championship Tournament",
                isLeaveApproved = true,
                smsSent = false,
                markedBy = "Sports Coach Mr. David"
            ),
            StudentAttendanceLogRecord(
                dateFormatted = "28 Jul 2026",
                dayOfWeek = "Tuesday",
                dayNumber = "28",
                monthShort = "JUL",
                sessionType = "full_day",
                attType = "A/A",
                category = AttendanceCategory.FULL_DAY,
                statusLabel = "Full Day Absent (A/A)",
                forenoonCode = "A",
                afternoonCode = "A",
                remarks = "Family function leave application submitted via SchoolX app",
                isLeaveApproved = true,
                smsSent = true,
                markedBy = teacherName
            )
        )

        applyFilter(activeCategory)
    }

    private fun setupRecyclerView() {
        adapter = StudentAttendanceAdapter(
            context = this,
            records = filteredRecords,
            allRecords = allExceptionRecords,
            activeCategory = activeCategory,
            presenceRateText = "95.8%",
            fullDayCount = 2,
            firstHalfCount = 1,
            secondHalfCount = 2,
            lateCount = 2,
            onDutyCount = 2,
            onCategorySelected = { category ->
                activeCategory = category
                applyFilter(category)
            },
            onRecordClicked = { record ->
                showRecordDetailDialog(record)
            }
        )

        binding.rvAttendanceRecords.layoutManager = LinearLayoutManager(this)
        binding.rvAttendanceRecords.adapter = adapter
    }

    private fun applyFilter(category: AttendanceCategory) {
        filteredRecords = if (category == AttendanceCategory.ALL) {
            allExceptionRecords
        } else {
            allExceptionRecords.filter { it.category == category }
        }
        if (::adapter.isInitialized) {
            adapter.updateRecords(filteredRecords, category)
        }
    }

    private fun showRecordDetailDialog(record: StudentAttendanceLogRecord) {
        val fnStatus = when (record.forenoonCode) {
            "P" -> "Present"
            "A" -> "Absent"
            "OD" -> "On Duty"
            "~P" -> "Late Arrival"
            "L" -> "Leave"
            else -> record.forenoonCode
        }
        val anStatus = when (record.afternoonCode) {
            "P" -> "Present"
            "A" -> "Absent"
            "OD" -> "On Duty"
            "~P" -> "Late Arrival"
            "L" -> "Leave"
            else -> record.afternoonCode
        }

        AlertDialog.Builder(this)
            .setTitle("Attendance Record Details")
            .setMessage(
                """
                Date: ${record.dateFormatted} (${record.dayOfWeek})
                Status: ${record.statusLabel}
                Session Code: ${record.attType}
                Forenoon (FN): $fnStatus
                Afternoon (AN): $anStatus
                Remarks / Intimation: ${record.remarks ?: "Recorded via School App"}
                Marked By: ${record.markedBy}
                SMS Alert Sent: ${if (record.smsSent) "Yes (Parent Notified)" else "No"}
                """.trimIndent()
            )
            .setPositiveButton("OK", null)
            .show()
    }
}

