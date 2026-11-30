package com.schoolx.schoolxmessenger.core.service

object ApiConstants {
    // [2026-11-24] APP VERSION for the force-update check (sent as version_code on every app start).
    // Change it by hand: 1 now -> 2 for the next Play Store release -> 3 ...
    // After the new release is live in the Play Store, put the same number on the website (App versions → Android):
    // "Latest build" = new number, and "Minimum build" = new number (or tick Force update) to force older apps to update.
    const val APP_VERSION_CODE = 2

    const val DEFAULT_BASE_URL = "https://api.schoolqx.com/api/v1/"
    const val DEFAULT_REPORTING_URL = "https://api.schoolqx.com/api/v1/"

    val baseUrl: String
        get() {
            val custom = SessionManager.selectedCountry?.baseUrl
            return if (!custom.isNullOrEmpty()) {
                if (custom.endsWith("/")) custom else "$custom/"
            } else {
                DEFAULT_BASE_URL
            }
        }

    val reportingUrl: String
        get() {
            val custom = SessionManager.selectedCountry?.reportingUrl
            return if (!custom.isNullOrEmpty()) {
                if (custom.endsWith("/")) custom else "$custom/"
            } else {
                DEFAULT_REPORTING_URL
            }
        }

    object Endpoints {
        const val COUNTRY_LIST = "country-list"
        const val LOGIN = "auth/login"
        const val AUTO_LOGIN = "auth/auto-login"
        const val FORGOT_PASSWORD = "auth/forgot-password"
        const val VERIFY_RESET_OTP = "auth/verify-reset-otp"
        const val RESET_PASSWORD = "auth/reset-password"
        const val CREATE_PASSWORD = "auth/create-password"

        // Attendance
        const val ATTENDANCE_STUDENT_LIST = "stud-attd/api/attendance/student-list"
        const val MARK_STUDENT_ATTENDANCE = "stud-attd/api/attendance/send-absentees-sms-with-session-type"
        const val STUDENT_ATTENDANCE_REPORT = "stud-attd/api/attendance/student-attendance-report"
        const val GET_STANDARDS = "stud-attd/api/attendance/get-standards"

        // Text Message
        const val SEND_TEXT_MESSAGE = "text-message/send-text"
        const val TEXT_MESSAGE_HISTORY = "text-message/get-text-history"
        const val DELETE_TEXT_MESSAGE = "text-message/delete"
        const val UPDATE_TEXT_MESSAGE = "text-message/update"

        // Recipient Selection
        const val ALLOWED_RECIPIENT_TYPES = "recipient/get-allowed-recipient-types"
        const val RECIPIENT_SCHOOLS = "recipient/get-schools"
        const val RECIPIENT_STANDARDS = "recipient/get-standards"
        const val RECIPIENT_STUDENTS = "recipient/get-student-list"
        const val RECIPIENT_STAFF = "recipient/get-staff-list"
        const val RECIPIENT_GROUPS = "recipient/get-group-list"

        // Dashboard
        const val DASHBOARD_DETAILS = "dashboard/details"
    }
}

