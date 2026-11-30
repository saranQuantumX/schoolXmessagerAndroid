package com.schoolx.schoolxmessenger.feature.parentside.attendance

import java.io.Serializable

enum class AttendanceCategory(val title: String) {
    ALL("All"),
    FULL_DAY("Full Day"),
    FIRST_HALF("1st Half"),
    SECOND_HALF("2nd Half"),
    LATE("Late"),
    ON_DUTY("On Duty")
}

data class StudentAttendanceLogRecord(
    val dateFormatted: String,       // "06 Nov 2026"
    val dayOfWeek: String,           // "Thursday"
    val dayNumber: String,           // "06"
    val monthShort: String,          // "NOV"
    val sessionType: String,         // "full_day"
    val attType: String,             // "P/A", "A/A", "OD/OD", "~P/P", "L/L"
    val category: AttendanceCategory,
    val statusLabel: String,
    val forenoonCode: String,        // "P", "A", "OD", "~P", "L"
    val afternoonCode: String,       // "P", "A", "OD", "~P", "L"
    val remarks: String?,
    val isLeaveApproved: Boolean,
    val smsSent: Boolean,
    val markedBy: String
) : Serializable

