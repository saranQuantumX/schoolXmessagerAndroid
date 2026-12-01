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
        val childName = child?.name ?: "Student" // [2026-12-01] no sample name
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
        // [2026-12-01] Sample attendance rows (Mr. Rajesh Kumar, Science Olympiad...) removed. This old screen is no
        // longer opened; parents use the real attendance screen (AttendanceActivity.childIntent).
        allExceptionRecords = emptyList()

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

