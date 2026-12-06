package com.schoolx.schoolxmessenger.feature.parentside.dashboard

import java.io.Serializable

enum class ParentQuickActionType {
    MESSAGES,
    VOICE_EMERGENCY,
    NOTICE_BOARD,
    EVENTS,
    ATTENDANCE,
    TIME_TABLE,
    EXAM_TIME_TABLE,
    EXAM_MARKS,
    CERTIFICATE_REQUEST,
    MEETINGS,   // [2026-12-03] parent-teacher meetings: book a slot
    CHAT,       // [2026-12-06] the class group chat
    QUESTION_PAPER,
    HOMEWORK, // [2026-11-21] homework with photos / files
    LEAVE_REQUEST, LEAVE_HISTORY, // [2026-11-28] apply for leave; every request with the class teacher's answer
    FEES // [2026-12-03] the child's fees and receipts (only when the school uses the fee module)
}

data class ParentQuickActionItem(
    val title: String,
    val subtitle: String,
    val iconRes: Int,
    val badgeText: String? = null,
    val type: ParentQuickActionType
) : Serializable

data class ParentHomeworkItem(
    val id: String,
    val subject: String,
    val subjectColorHex: String = "#2563EB",
    val title: String,
    val description: String,
    val dueDateText: String,
    val isUrgent: Boolean = false,
    val isCompleted: Boolean = false,
    val teacherName: String = "Class Teacher",
    val status: String = "Pending"
) : Serializable

data class ParentNoticeItem(
    val id: String,
    val title: String,
    val summary: String,
    val dateText: String,
    val category: String = "Announcement",
    val isUrgent: Boolean = false,
    val hasAttachment: Boolean = false,
    val postedBy: String = "School Admin"
) : Serializable

