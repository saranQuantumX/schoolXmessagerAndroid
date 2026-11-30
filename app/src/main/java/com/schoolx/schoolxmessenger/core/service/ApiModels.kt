package com.schoolx.schoolxmessenger.core.service

import com.google.gson.annotations.SerializedName
import java.io.Serializable

// MARK: - Country Models
data class CountryData(
    @SerializedName("id") val id: Int?,
    @SerializedName("name") val name: String?,
    @SerializedName("code") val code: Int?,
    @SerializedName("mobile_number_length") val mobileNumberLength: Int?,
    @SerializedName("mobile_no_hint") val mobileNoHint: String?,
    @SerializedName("base_url") val baseUrl: String?,
    @SerializedName("reporting_url") val reportingUrl: String?,
    @SerializedName("flag_url") val flagUrl: String?
) : Serializable

data class CountryListResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<CountryData>?
) : Serializable

data class Country(
    val id: Int? = null,
    val name: String,
    val code: String,
    val dialCode: String,
    val numericCode: Int? = null,
    val mobileNumberLength: Int = 10,
    val mobileNoHint: String? = null,
    val baseUrl: String? = null,
    val reportingUrl: String? = null,
    val flagUrl: String? = null,
    val flag: String
) : Serializable {
    companion object {
        fun fromData(data: CountryData): Country {
            val rawName = data.name?.trim() ?: ""
            val rawCode = data.code ?: 0
            val dial = "+$rawCode"
            return Country(
                id = data.id,
                name = rawName.replaceFirstChar { it.uppercase() },
                code = dial,
                dialCode = dial,
                numericCode = data.code,
                mobileNumberLength = data.mobileNumberLength ?: 10,
                mobileNoHint = data.mobileNoHint,
                baseUrl = data.baseUrl,
                reportingUrl = data.reportingUrl,
                flagUrl = data.flagUrl,
                flag = flagEmoji(rawName, rawCode)
            )
        }

        fun flagEmoji(name: String, code: Int): String {
            return when (name.uppercase()) {
                "INDIA", "IN" -> "🇮🇳"
                "UAE", "UNITED ARAB EMIRATES", "AE" -> "🇦🇪"
                "SINGAPORE", "SG" -> "🇸🇬"
                "USA", "UNITED STATES", "UNITED STATES OF AMERICA", "US" -> "🇺🇸"
                "UK", "UNITED KINGDOM", "GB" -> "🇬🇧"
                else -> when (code) {
                    91 -> "🇮🇳"
                    971 -> "🇦🇪"
                    65 -> "🇸🇬"
                    1 -> "🇺🇸"
                    44 -> "🇬🇧"
                    else -> "🏳️"
                }
            }
        }
    }
}

// MARK: - Login Models
data class LoginRequest(
    @SerializedName("mobileNumber") val mobileNumber: String,
    @SerializedName("password") val password: String,
    @SerializedName("device_type") val deviceType: String? = "android",
    @SerializedName("secure_id") val secureId: String? = null
)

data class LoginResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<LoginData>?
) : Serializable

data class LoginData(
    @SerializedName("user") val user: LoginUser?,
    @SerializedName("user_details") val userDetails: UserDetails?,
    @SerializedName("accessToken") val accessToken: String?,
    @SerializedName("refreshToken") val refreshToken: String?,
    @SerializedName("device_type") val deviceType: String?,
    @SerializedName("secure_id") val secureId: String?
) : Serializable

data class LoginUser(
    @SerializedName("id") val id: String?,
    @SerializedName("mobileNumber") val mobileNumber: String?,
    @SerializedName("role") val role: String?,
    @SerializedName("priority_type") val priorityType: String?,
    @SerializedName("priority_label") val priorityLabel: String?,
    @SerializedName("institute") val institute: InstituteDetails?
) : Serializable

data class InstituteDetails(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("code") val code: String?
) : Serializable

data class UserDetails(
    @SerializedName("priority_type") val priorityType: String?,
    @SerializedName("priority_label") val priorityLabel: String?,
    @SerializedName("is_principal") val isPrincipal: Boolean?,
    @SerializedName("principal_schools") val principalSchools: List<PrincipalSchool>?,
    @SerializedName("is_staff") val isStaff: Boolean?,
    @SerializedName("staff_role") val staffRole: String?,
    @SerializedName("staff_details") val staffDetails: List<StaffDetail>?,
    @SerializedName("is_parent") val isParent: Boolean?,
    @SerializedName("child_details") val childDetails: List<ChildDetail>?
) : Serializable

data class PrincipalSchool(
    @SerializedName("school_id") val schoolId: String?,
    @SerializedName("school_name") val schoolName: String?,
    @SerializedName("school_code") val schoolCode: String?,
    @SerializedName("school_address") val schoolAddress: String?,
    @SerializedName("priority_type") val priorityType: String?,
    @SerializedName("priority_label") val priorityLabel: String?,
    @SerializedName("access_token") val accessToken: String?
) : Serializable

data class StaffDetail(
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("staff_id_number") val staffIdNumber: String? = null,
    @SerializedName("staff_type") val staffType: String? = null,
    @SerializedName("role_name") val roleName: String? = null,
    @SerializedName("priority_type") val priorityType: String? = null,
    @SerializedName("priority_label") val priorityLabel: String? = null,
    @SerializedName("is_class_teacher") val isClassTeacher: Boolean? = null,
    @SerializedName("using_smartphone") val usingSmartphone: Boolean? = null,
    @SerializedName("school_id") val schoolId: String? = null,
    @SerializedName("school_name") val schoolName: String? = null,
    @SerializedName("school_code") val schoolCode: String? = null,
    @SerializedName("access_token") val accessToken: String? = null
) : Serializable

data class ChildDetail(
    @SerializedName("student_id") val studentId: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("priority_type") val priorityType: String? = null,
    @SerializedName("priority_label") val priorityLabel: String? = null,
    @SerializedName("roll_number") val rollNumber: String? = null,
    @SerializedName("admission_number") val admissionNumber: String? = null,
    @SerializedName("standard_id") val standardId: String? = null,
    @SerializedName("standard_name") val standardName: String? = null,
    @SerializedName("section_id") val sectionId: String? = null,
    @SerializedName("section_name") val sectionName: String? = null,
    @SerializedName("student_type") val studentType: String? = null,
    @SerializedName("gender") val gender: String? = null,
    @SerializedName("school_id") val schoolId: String? = null,
    @SerializedName("school_name") val schoolName: String? = null,
    @SerializedName("school_code") val schoolCode: String? = null,
    @SerializedName("school_address") val schoolAddress: String? = null,
    @SerializedName("access_token") val accessToken: String? = null
) : Serializable

// MARK: - Password Lifecycle
data class ForgotPasswordRequest(
    @SerializedName("mobile_number") val mobileNumber: String
)

data class ForgotPasswordResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<ForgotPasswordData>?
) : Serializable

data class ForgotPasswordData(
    @SerializedName("mobileNumber") val mobileNumber: String?,
    @SerializedName("resetToken") val resetToken: String?,
    @SerializedName("otp") val otp: String?,
    @SerializedName("expiresInSeconds") val expiresInSeconds: Int?
) : Serializable

data class VerifyResetOTPRequest(
    @SerializedName("mobile_number") val mobileNumber: String,
    @SerializedName("otp") val otp: String
)

data class VerifyResetOTPResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?
) : Serializable

data class ResetPasswordRequest(
    @SerializedName("mobile_number") val mobileNumber: String,
    @SerializedName("otp") val otp: String,
    @SerializedName("new_password") val newPassword: String,
    @SerializedName("confirm_password") val confirmPassword: String
)

data class CommonApiSuc(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: Any? = null
) : Serializable

// MARK: - Attendance Models
data class AttendanceStudentListResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<AttendanceStudentListData>?
) : Serializable

data class AttendanceStudentListData(
    @SerializedName("is_edit") val isEdit: Boolean?,
    @SerializedName("total_strength") val totalStrength: String?,
    @SerializedName("attd_details") val attdDetails: List<AttendanceStudentListDetails>?
) : Serializable

data class AttendanceStudentListDetails(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("admission_no") val admissionNo: String? = null,
    @SerializedName("roll_no") val rollNo: String? = null,
    @SerializedName("att_type") var attType: String? = null,
    @SerializedName("att_status") var attStatus: String? = null,
    @SerializedName("is_leave_approved") val isLeaveApproved: Boolean? = false,
    @SerializedName("reason") val reason: String? = null
) : Serializable {
    val studentId: String? get() = id
    val admissionNumber: String? get() = admissionNo
    val rollNumber: String? get() = rollNo
}

data class StandardsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StandardData>?
) : Serializable

data class StandardData(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("sections") val sections: List<SectionData>?,
    var isSelect: Boolean? = false
) : Serializable {
    val displayName: String get() = name ?: ""
}

data class SectionData(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    var isSelect: Boolean? = false
) : Serializable {
    val displayName: String get() = name ?: ""
}

data class AttendanceReportResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<AttendanceReportRecord>?
) : Serializable

data class AttendanceReportRecord(
    @SerializedName("id") val id: String? = null,
    @SerializedName("student_id") val studentId: String? = null,
    @SerializedName("student_name") val studentName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("admission_no") val admissionNo: String? = null,
    @SerializedName("roll_no") val rollNo: String? = null,
    @SerializedName("att_type") val attType: String? = null,
    @SerializedName("att_status") val attStatus: String? = null,
    @SerializedName("fn_status") val fnStatus: String? = null,
    @SerializedName("an_status") val anStatus: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("attd_date") val attdDate: String? = null,
    @SerializedName("reason") val reason: String? = null,
    @SerializedName("is_holiday") val isHoliday: Boolean? = null,
    @SerializedName("holiday_reason") val holidayReason: String? = null
) : Serializable {
    val displayName: String get() = studentName?.ifBlank { null } ?: name ?: "Student"
    val displayDate: String get() = date?.ifBlank { null } ?: attdDate ?: ""
}

// MARK: - School Dashboard Details Models
data class DashboardDetailsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<DashboardData>?
) : Serializable

data class DashboardData(
    @SerializedName("import_notices") val importNotices: List<ImportNoticeDto>?,
    @SerializedName("schools_strength") val schoolsStrength: List<SchoolStrengthDto>?,
    @SerializedName("menu_details") val menuDetails: List<MenuDetailDto>?
) : Serializable

data class ImportNoticeDto(
    @SerializedName("id") val id: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("date") val date: String?,
    @SerializedName("posted_by") val postedBy: String?,
    @SerializedName("type") val type: String?
) : Serializable

data class SchoolStrengthDto(
    @SerializedName("total_school_strength") val totalSchoolStrength: String?,
    @SerializedName("total_boys") val totalBoys: String?,
    @SerializedName("total_girl") val totalGirl: String?,
    @SerializedName("male_staff") val maleStaff: String?,
    @SerializedName("female_staff") val femaleStaff: String?,
    // [2026-11-22] all staff of the school (also those without a gender)
    @SerializedName("total_staff") val totalStaff: String? = null
) : Serializable

data class MenuDetailDto(
    @SerializedName("menu_id") val menuId: String?,
    @SerializedName("menu_name") val menuName: String?,
    @SerializedName("menu_slugname") val menuSlugname: String?,
    @SerializedName("icon_name") val iconName: String?,
    @SerializedName("is_readstatus") val isReadstatus: Boolean?
) : Serializable

// MARK: - Text Message & Recipient Models
data class SendTextMessageRequest(
    @SerializedName("title") val title: String,
    @SerializedName("content") val content: String,
    @SerializedName("description") val description: String,
    @SerializedName("target_type") val targetType: String,
    @SerializedName("target_code") val targetCode: String? = null,
    @SerializedName("school_id") val schoolId: String? = null,
    @SerializedName("school_ids") val schoolIds: List<String>? = null,
    @SerializedName("standard_ids") val standardIds: List<String>? = null,
    @SerializedName("section_ids") val sectionIds: List<String>? = null,
    @SerializedName("group_ids") val groupIds: List<String>? = null,
    @SerializedName("staff_ids") val staffIds: List<String>? = null,
    @SerializedName("student_ids") val studentIds: List<String>? = null,
    @SerializedName("is_emergency") val isEmergency: Boolean? = false,
    @SerializedName("priority_type") val priorityType: String? = "normal"
)

data class UpdateTextMessageRequest(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("description") val description: String,
    @SerializedName("content") val content: String = description
)

data class DeleteTextMessageRequest(
    @SerializedName("id") val id: String
)

data class AllowedRecipientTypesResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<AllowedRecipientTypesData>?
) : Serializable

data class AllowedRecipientTypesData(
    @SerializedName("sender_name") val senderName: String?,
    @SerializedName("sender_role") val senderRole: String?,
    @SerializedName("priority_type") val priorityType: String?,
    @SerializedName("has_multiple_schools") val hasMultipleSchools: Boolean?,
    @SerializedName("allowed_recipient_types") val allowedRecipientTypes: List<AllowedRecipientTypeItem>?
) : Serializable

data class AllowedRecipientTypeItem(
    @SerializedName("id") val id: String?,
    @SerializedName("code") val code: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("icon") val icon: String?,
    @SerializedName("requiresSelection") val requiresSelection: Boolean?,
    @SerializedName("selectionType") val selectionType: String?
) : Serializable

data class RecipientSchoolsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<RecipientSchoolItem>?
) : Serializable

data class RecipientSchoolItem(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("school_code") val schoolCode: String?,
    @SerializedName("address") val address: String?,
    @SerializedName("principal_name") val principalName: String?,
    @SerializedName("isSelect") var isSelect: Boolean? = false
) : Serializable

data class RecipientStudentsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<RecipientStudentItem>?
) : Serializable

data class RecipientStudentItem(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("admission_no") val admissionNo: String?,
    @SerializedName("roll_no") val rollNo: String?,
    @SerializedName("isSelect") var isSelect: Boolean? = false,
    @SerializedName("isAbsent") val isAbsent: Boolean? = false
) : Serializable

data class RecipientStaffResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<RecipientStaffItem>?
) : Serializable

data class RecipientStaffItem(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("emp_id") val empId: String?,
    @SerializedName("designation") val designation: String?,
    @SerializedName("isSelect") var isSelect: Boolean? = false
) : Serializable

data class RecipientGroupsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<RecipientGroupItem>?
) : Serializable

data class RecipientGroupItem(
    @SerializedName("id") val id: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("member_count") val memberCount: Int?,
    @SerializedName("isSelect") var isSelect: Boolean? = false
) : Serializable

data class TextMessageHistoryResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<TextMessageHistoryItem>?
) : Serializable

data class TextMessageHistoryItem(
    @SerializedName("id") val id: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("content") val content: String?,
    @SerializedName("message") val message: String?,
    @SerializedName("target_type") val targetType: String?,
    @SerializedName("recipient_summary") val recipientSummary: String?,
    @SerializedName("recipient_count") val recipientCount: Int?,
    @SerializedName("sender_name") val senderName: String?,
    @SerializedName("sender_role") val senderRole: String?,
    @SerializedName("priority_type") val priorityType: String?,
    @SerializedName("status") val status: String?,
    @SerializedName("sent_at") val sentAt: String?,
    @SerializedName("sent_at_formatted") val sentAtFormatted: String?,
    @SerializedName("created_at") val createdAt: String?,
    @SerializedName("is_emergency") val isEmergency: Boolean?
) : Serializable {
    val displayDescription: String
        get() = description?.ifEmpty { null } ?: content?.ifEmpty { null } ?: message ?: ""

    val displayTime: String
        get() = sentAtFormatted?.ifEmpty { null } ?: sentAt?.ifEmpty { null } ?: createdAt ?: ""

    val isEmergencyBroadcast: Boolean
        get() = (isEmergency == true) || (priorityType?.equals("emergency", ignoreCase = true) == true)
}

// MARK: - Dashboard & Notice Models
data class ImportantNotice(
    val id: String,
    val title: String,
    val summary: String,
    val dateText: String,
    val postedDate: String? = null, // e.g. "2026-11-11"
    val isEmergency: Boolean = false,
    val audioUrl: String? = null,
    val audioDurationSeconds: Int = 0,
    val category: String = "Announcement",
    val postedBy: String = "Principal Office"
) : Serializable

data class ParentDashboardSummary(
    val childName: String,
    val standardName: String,
    val sectionName: String,
    val rollNumber: String,
    val admissionNumber: String,
    val schoolName: String,
    val schoolCode: String,
    val attendancePercentage: String,
    val presentDays: Int,
    val totalDays: Int,
    val todayStatus: String,
    val pendingHomeworkCount: Int,
    val unreadNoticesCount: Int
) : Serializable

// MARK: - Biometric Attendance Models
data class GeofenceLocationItem(
    @SerializedName("id") val id: String? = null,
    @SerializedName("school_id") val schoolId: String? = null,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("location") val location: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("latitude") private val latRaw: Any? = null,
    @SerializedName("longitude") private val lonRaw: Any? = null,
    @SerializedName("radius_meters") private val radiusRaw: Any? = null,
    @SerializedName("distance") private val distanceRaw: Any? = null,
    @SerializedName("is_active") val isActive: Boolean = true,
    @SerializedName("is_authorized_manager") val isAuthorizedManager: Boolean? = null
) : Serializable {
    val displayName: String
        get() = locationName ?: location ?: "Main Campus"

    val latitude: Double
        get() = when (val lat = latRaw) {
            is Number -> lat.toDouble()
            is String -> lat.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }

    val longitude: Double
        get() = when (val lon = lonRaw) {
            is Number -> lon.toDouble()
            is String -> lon.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }

    val radiusMeters: Double
        get() {
            val r = radiusRaw
            if (r is Number) return r.toDouble()
            if (r is String) return r.toDoubleOrNull() ?: 100.0
            val d = distanceRaw
            if (d is Number) return d.toDouble()
            if (d is String) return d.toDoubleOrNull() ?: 100.0
            return 100.0
        }
}

data class SetBiometricLocationRequest(
    @SerializedName("id") val id: String? = null,
    @SerializedName("school_id") val schoolId: String? = null,
    @SerializedName("location_name") val locationName: String,
    @SerializedName("address") val address: String? = null,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("radius_meters") val radiusMeters: Double = 100.0,
    @SerializedName("is_active") val isActive: Boolean = true
)

data class BiometricTodayStatus(
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("hasPunchedIn") val hasPunchedIn: Boolean = false,
    @SerializedName("punchInTimeFormatted") val punchInTimeFormatted: String? = null,
    @SerializedName("hasPunchedOut") val hasPunchedOut: Boolean = false,
    @SerializedName("punchOutTimeFormatted") val punchOutTimeFormatted: String? = null,
    @SerializedName("workDurationFormatted") val workDurationFormatted: String? = null,
    @SerializedName("workingHours") val workingHours: String? = null,
    @SerializedName("isLate") val isLate: Boolean = false,
    @SerializedName("lateByMinutes") val lateByMinutes: Int = 0,
    @SerializedName("isGeofenceValid") val isGeofenceValid: Boolean = true,
    @SerializedName("status") val status: String? = null,
    @SerializedName("is_authorized_manager") val isAuthorizedManager: Boolean? = null,
    @SerializedName("campusLocations") val campusLocations: List<GeofenceLocationItem>? = null,
    @SerializedName("shiftTiming", alternate = ["shift_timing"]) val shiftTiming: String? = null,
    @SerializedName("shiftHours", alternate = ["shift_hours"]) val shiftHours: String? = null
) : Serializable

data class PunchBiometricRequest(
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("punch_type") val punchType: String? = null,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("address") val address: String? = null,
    @SerializedName("device_info") val deviceInfo: String? = null,
    @SerializedName("device_id") val deviceId: String? = null,
    @SerializedName("deviceId") val deviceIdCamel: String? = null,
    @SerializedName("secure_id") val secureId: String? = null
)

data class BiometricPunchResult(
    @SerializedName("attendanceId") val attendanceId: String? = null,
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("punchType") val punchType: String? = null,
    @SerializedName("punchTimeFormatted") val punchTimeFormatted: String? = null,
    @SerializedName("workingHours") val workingHours: String? = null,
    @SerializedName("isGeofenceValid") val isGeofenceValid: Boolean = true,
    @SerializedName("isWithinGeofence") val isWithinGeofence: Boolean = true,
    @SerializedName("message") val message: String? = null
) : Serializable

data class BiometricLocationsResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<GeofenceLocationItem>?
) : Serializable

data class BiometricTodayStatusResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<BiometricTodayStatus>?
) : Serializable

data class BiometricPunchResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<BiometricPunchResult>?
) : Serializable


// MARK: - Staff Attendance Report & Multi-Location Models

data class StaffPunchReportItem(
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("staff_name") val staffName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("staff_type") val staffType: String? = null,
    @SerializedName("priority_type") val priorityType: String? = null,
    @SerializedName("staff_id_number") val staffIdNumber: String? = null,
    @SerializedName("mobile_number") val mobileNumber: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("first_punch_time") val firstPunchTime: String? = null,
    @SerializedName("firstPunchFormatted") val firstPunchFormatted: String? = null,
    @SerializedName("last_punch_time") val lastPunchTime: String? = null,
    @SerializedName("lastPunchFormatted") val lastPunchFormatted: String? = null,
    @SerializedName("working_hours") val workingHours: String? = null,
    @SerializedName("workingHoursText") val workingHoursText: String? = null,
    @SerializedName("work_duration_minutes") val workDurationMinutes: Int? = null,
    @SerializedName("punch_in_address") val punchInAddress: String? = null,
    @SerializedName("punch_in_location_name") val punchInLocationName: String? = null,
    @SerializedName("device_info") val deviceInfo: String? = null,
    @SerializedName("is_late") val isLate: Boolean = false,
    @SerializedName("late_by_minutes") val lateByMinutes: Int = 0,
    @SerializedName("avatar") val avatar: String? = null
) : Serializable {
    val displayName: String
        get() = staffName ?: name ?: "Staff Member"
    val inTime: String
        get() = firstPunchTime ?: firstPunchFormatted ?: "--:--"
    val outTime: String
        get() = lastPunchTime ?: lastPunchFormatted ?: "--:--"
    val durationText: String
        get() = workingHours ?: workingHoursText ?: "0h 00m"
}

data class StaffPunchSummary(
    @SerializedName("total_staff") val totalStaff: Int = 0,
    @SerializedName("present_count") val presentCount: Int = 0,
    @SerializedName("absent_count") val absentCount: Int = 0,
    @SerializedName("late_count") val lateCount: Int = 0,
    @SerializedName("half_day_count") val halfDayCount: Int = 0,
    @SerializedName("attendance_percentage") val attendancePercentage: Double = 0.0
) : Serializable

data class StaffPunchDailyReportData(
    @SerializedName("summary") val summary: StaffPunchSummary? = null,
    @SerializedName("report") val report: List<StaffPunchReportItem>? = null,
    @SerializedName("staff") val staff: List<StaffPunchReportItem>? = null
) : Serializable {
    val items: List<StaffPunchReportItem>
        get() = report ?: staff ?: emptyList()
}

data class StaffDailyReportResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StaffPunchDailyReportData>?
) : Serializable

data class StaffIndividualPunchLogItem(
    @SerializedName("id") val id: String? = null,
    @SerializedName("punchType") val punchType: String? = null,
    @SerializedName("punchTimeFormatted") val punchTimeFormatted: String? = null,
    @SerializedName("locationName") val locationName: String? = null,
    @SerializedName("address") val address: String? = null,
    @SerializedName("deviceInfo", alternate = ["device_info"]) val deviceInfo: String? = null,
    @SerializedName("isGeofenceValid") val isGeofenceValid: Boolean = true,
    @SerializedName("distanceMeters") val distanceMeters: Double? = null
) : Serializable

data class StaffPersonalAttendanceHistoryItem(
    @SerializedName("id") val id: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("punchInTimeFormatted") val punchInTimeFormatted: String? = null,
    @SerializedName("first_punch_time") val firstPunchTime: String? = null,
    @SerializedName("punchOutTimeFormatted") val punchOutTimeFormatted: String? = null,
    @SerializedName("last_punch_time") val lastPunchTime: String? = null,
    @SerializedName("working_hours") val workingHours: String? = null,
    @SerializedName("workingHoursText") val workingHoursText: String? = null,
    @SerializedName("workDurationFormatted") val workDurationFormatted: String? = null,
    @SerializedName("is_late") val isLate: Boolean = false,
    @SerializedName("late_by_minutes") val lateByMinutes: Int = 0,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("punchInLocationName") val punchInLocationName: String? = null,
    @SerializedName("is_geofence_valid") val isGeofenceValid: Boolean = true,
    @SerializedName("deviceInfo", alternate = ["device_info"]) val deviceInfo: String? = null,
    @SerializedName("shiftTiming", alternate = ["shift_timing"]) val shiftTiming: String? = null,
    @SerializedName("shiftHours", alternate = ["shift_hours"]) val shiftHours: String? = null,
    @SerializedName("punchLogs", alternate = ["punch_logs"]) val punchLogs: List<StaffIndividualPunchLogItem>? = null
) : Serializable {
    val displayDate: String
        get() = date ?: "--"
    val inTime: String
        get() = punchInTimeFormatted ?: firstPunchTime ?: "--:--"
    val outTime: String
        get() = punchOutTimeFormatted ?: lastPunchTime ?: "--:--"
    val hoursText: String
        get() = workingHours ?: workingHoursText ?: workDurationFormatted ?: "0h 0m"
    val deviceName: String
        get() = deviceInfo ?: "Android Device"
}

data class StaffHistoryWrapper(
    @SerializedName("attendances") val attendances: List<StaffPersonalAttendanceHistoryItem>? = null,
    @SerializedName("report") val report: List<StaffPersonalAttendanceHistoryItem>? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("punchInTimeFormatted") val punchInTimeFormatted: String? = null,
    @SerializedName("first_punch_time") val firstPunchTime: String? = null,
    @SerializedName("punchOutTimeFormatted") val punchOutTimeFormatted: String? = null,
    @SerializedName("last_punch_time") val lastPunchTime: String? = null,
    @SerializedName("working_hours") val workingHours: String? = null,
    @SerializedName("workingHoursText") val workingHoursText: String? = null,
    @SerializedName("workDurationFormatted") val workDurationFormatted: String? = null,
    @SerializedName("is_late") val isLate: Boolean = false,
    @SerializedName("late_by_minutes") val lateByMinutes: Int = 0,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("punchInLocationName") val punchInLocationName: String? = null
) : Serializable {
    fun toAttendanceItem(): StaffPersonalAttendanceHistoryItem? {
        if (!date.isNullOrEmpty() || !status.isNullOrEmpty()) {
            return StaffPersonalAttendanceHistoryItem(
                date = date,
                status = status,
                punchInTimeFormatted = punchInTimeFormatted,
                firstPunchTime = firstPunchTime,
                punchOutTimeFormatted = punchOutTimeFormatted,
                lastPunchTime = lastPunchTime,
                workingHours = workingHours,
                workingHoursText = workingHoursText,
                workDurationFormatted = workDurationFormatted,
                isLate = isLate,
                lateByMinutes = lateByMinutes,
                locationName = locationName,
                punchInLocationName = punchInLocationName
            )
        }
        return null
    }
}

data class StaffHistoryReportResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StaffHistoryWrapper>?
) : Serializable {
    val items: List<StaffPersonalAttendanceHistoryItem>
        get() {
            val list = mutableListOf<StaffPersonalAttendanceHistoryItem>()
            data?.forEach { wrapper ->
                if (!wrapper.attendances.isNullOrEmpty()) {
                    list.addAll(wrapper.attendances)
                } else if (!wrapper.report.isNullOrEmpty()) {
                    list.addAll(wrapper.report)
                } else {
                    wrapper.toAttendanceItem()?.let { list.add(it) }
                }
            }
            return list
        }
}

data class StaffSimpleItem(
    @SerializedName("id") val id: String? = null,
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("staff_name") val staffName: String? = null,
    @SerializedName("staff_type") val staffType: String? = null,
    @SerializedName("role_name") val roleName: String? = null,
    @SerializedName("staff_id_number") val staffIdNumber: String? = null,
    @SerializedName("mobile_number") val mobileNumber: String? = null,
    @SerializedName("avatar") val avatar: String? = null
) : Serializable {
    val displayName: String
        get() = staffName ?: name ?: "Staff"
    val displayRole: String
        get() = roleName ?: staffType ?: "Faculty"
}

data class StaffListResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StaffSimpleItem>?
) : Serializable

// MARK: - Staff Leave Request Models
data class StaffLeaveCategoryModel(
    @SerializedName("category") val category: String,
    @SerializedName("name") val name: String,
    @SerializedName("code") val code: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("total") val total: Int = 0,
    @SerializedName("used") val used: Double = 0.0,
    @SerializedName("balance") val balance: Double = 0.0,
    @SerializedName("pending") val pending: Double = 0.0,
    @SerializedName("colorHex") val colorHex: String? = null,
    @SerializedName("bgHex") val bgHex: String? = null,
    @SerializedName("iconName") val iconName: String? = null
) : Serializable

data class StaffLeaveBalanceData(
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("staffIdNumber") val staffIdNumber: String? = null,
    @SerializedName("schoolId") val schoolId: String? = null,
    @SerializedName("totalAllocated") val totalAllocated: Int = 49,
    @SerializedName("totalUsed") val totalUsed: Double = 0.0,
    @SerializedName("totalBalance") val totalBalance: Double = 49.0,
    @SerializedName("totalPending") val totalPending: Double = 0.0,
    @SerializedName("categories") val categories: List<StaffLeaveCategoryModel>? = null
) : Serializable

data class StaffLeaveBalanceResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StaffLeaveBalanceData>?
) : Serializable

data class ApplyStaffLeaveRequest(
    @SerializedName("leave_type") val leaveType: String,
    @SerializedName("leave_from") val leaveFrom: String,
    @SerializedName("leave_to") val leaveTo: String,
    @SerializedName("reason") val reason: String,
    @SerializedName("f_session") val fSession: String = "Forenoon",
    @SerializedName("t_session") val tSession: String = "Afternoon",
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("is_emergency") val isEmergency: Boolean = false // [2026-11-22] top of principal's Today
) : Serializable

data class ApplyStaffLeaveResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: Any? = null
) : Serializable

data class StaffLeaveHistoryItem(
    @SerializedName("id") val id: String,
    @SerializedName("staffId") val staffId: String? = null,
    @SerializedName("staffName") val staffName: String? = null,
    @SerializedName("staffIdNumber") val staffIdNumber: String? = null,
    @SerializedName("staffType") val staffType: String? = null,
    @SerializedName("leaveType") val leaveType: String,
    @SerializedName("leaveCategory") val leaveCategory: String? = null,
    @SerializedName("categoryCode") val categoryCode: String? = null,
    @SerializedName("categoryColor") val categoryColor: String? = null,
    @SerializedName("leaveFrom") val leaveFrom: String? = null,
    @SerializedName("leaveTo") val leaveTo: String? = null,
    @SerializedName("leaveFromFormatted") val leaveFromFormatted: String? = null,
    @SerializedName("leaveToFormatted") val leaveToFormatted: String? = null,
    @SerializedName("fSession") val fSession: String? = null,
    @SerializedName("tSession") val tSession: String? = null,
    @SerializedName("numberOfDays") val numberOfDays: Double = 1.0,
    @SerializedName("daysText") val daysText: String? = null,
    @SerializedName("reason") val reason: String = "",
    @SerializedName("status") val status: String = "pending",
    @SerializedName("statusBadge") val statusBadge: String? = null,
    @SerializedName("statusColor") val statusColor: String? = null,
    @SerializedName("statusBg") val statusBg: String? = null,
    @SerializedName("remarks") val remarks: String? = null,
    @SerializedName("createdAt") val createdAt: String? = null,
    @SerializedName("createdAtFormatted") val createdAtFormatted: String? = null,
    @SerializedName("isUrgent") val isUrgent: Boolean? = null // [2026-11-22] emergency / needs attention
) : Serializable

data class StaffLeaveHistorySummary(
    @SerializedName("total") val total: Int? = 0,
    @SerializedName("pending") val pending: Int? = 0,
    @SerializedName("approved") val approved: Int? = 0,
    @SerializedName("rejected") val rejected: Int? = 0
) : Serializable

data class StaffLeaveHistoryData(
    @SerializedName("summary") val summary: StaffLeaveHistorySummary? = null,
    @SerializedName("report") val report: List<StaffLeaveHistoryItem>? = null,
    @SerializedName("leaveRequests") val leaveRequests: List<StaffLeaveHistoryItem>? = null
) : Serializable

data class StaffLeaveHistoryResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<StaffLeaveHistoryData>?
) : Serializable {
    val allItems: List<StaffLeaveHistoryItem>
        get() {
            val list = mutableListOf<StaffLeaveHistoryItem>()
            data?.forEach { d ->
                if (!d.report.isNullOrEmpty()) list.addAll(d.report)
                else if (!d.leaveRequests.isNullOrEmpty()) list.addAll(d.leaveRequests)
            }
            return list
        }
}

data class UpdateStaffLeaveStatusRequest(
    @SerializedName("id") val id: String,
    @SerializedName("status") val status: String,
    @SerializedName("remarks") val remarks: String? = null
) : Serializable

data class UpdateStaffLeaveStatusResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?
) : Serializable


// MARK: - Voice Message Models
data class VoiceItemDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("staff_id") val staffId: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("voice_link") val voiceLink: String? = null,
    @SerializedName("voice_url") val voiceUrl: String? = null,
    @SerializedName("duration") val duration: Int? = 0,
    @SerializedName("duration_text") val durationText: String? = null,
    @SerializedName("duration_formatted") val durationFormatted: String? = null,
    @SerializedName("is_emergency") val isEmergency: Boolean? = false,
    @SerializedName("target_type") val targetType: String? = null,
    @SerializedName("target_code") val targetCode: String? = null,
    @SerializedName("sender_name") val senderName: String? = null,
    @SerializedName("posted_by") val postedBy: String? = null,
    @SerializedName("speaker_role") val speakerRole: String? = null,
    @SerializedName("date_text") val dateText: String? = null,
    @SerializedName("formatted_date") val formattedDate: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("summary") val summary: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("is_scheduled") val isScheduled: Boolean? = false,
    @SerializedName("scheduled_at") val scheduledAt: String? = null,
    @SerializedName("scheduled_at_formatted") val scheduledAtFormatted: String? = null
) : Serializable

data class VoiceHistoryResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<VoiceItemDto>? = null
) : Serializable

data class VoiceDispatchResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<VoiceItemDto>? = null
) : Serializable

// MARK: - Notice Board Models
data class NoticeAttachmentDto(
    @SerializedName("url") val url: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("mime") val mime: String? = null
) : Serializable

data class NoticeBoardItemDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName(value = "school_id", alternate = ["schoolId"]) val schoolId: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName(value = "intended_for", alternate = ["intendedFor"]) val intendedFor: String? = "all",
    @SerializedName("intended_for_label") val intendedForLabel: String? = null,
    @SerializedName("recipient_summary") val recipientSummary: String? = null,
    @SerializedName(value = "visible_from", alternate = ["visibleFrom"]) val visibleFrom: String? = null,
    @SerializedName(value = "visible_to", alternate = ["visibleTo"]) val visibleTo: String? = null,
    @SerializedName("visible_from_formatted") val visibleFromFormatted: String? = null,
    @SerializedName("visible_to_formatted") val visibleToFormatted: String? = null,
    @SerializedName("visibility_status") val visibilityStatus: String? = null,
    @SerializedName("attachments") val attachments: List<NoticeAttachmentDto>? = null,
    @SerializedName("attachment_count") val attachmentCount: Int? = 0,
    @SerializedName(value = "file_path", alternate = ["filePath"]) val filePath: String? = null,
    @SerializedName("sender_name") val senderName: String? = null,
    @SerializedName("posted_by") val postedBy: String? = null,
    @SerializedName("posted_by_role") val postedByRole: String? = null,
    @SerializedName("posted_by_user_id") val postedByUserId: String? = null,
    @SerializedName("can_delete") val canDelete: Boolean? = null,
    @SerializedName(value = "created_at", alternate = ["createdAt"]) val createdAt: String? = null,
    @SerializedName(value = "formatted_date", alternate = ["created_at_formatted", "sent_at_formatted", "created_at_date_time"]) val formattedDate: String? = null,
    @SerializedName("status") val status: String? = null
) : Serializable {

    fun resolvedCreatedDateTime(): String {
        if (!formattedDate.isNullOrBlank() && formattedDate.contains("•")) {
            return formattedDate
        }
        val raw = createdAt ?: return formattedDate ?: ""
        return try {
            val clean = raw.trim()
            val parser = if (clean.contains(".")) {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", java.util.Locale.US)
            } else {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
            }
            parser.timeZone = java.util.TimeZone.getTimeZone("UTC")
            val date = parser.parse(clean.take(23))
            if (date != null) {
                val outFmt = java.text.SimpleDateFormat("dd MMM yyyy • hh:mm a", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
                }
                outFmt.format(date)
            } else {
                formatIsoDateShort(clean) ?: clean.take(10)
            }
        } catch (_: Exception) {
            formatIsoDateShort(raw) ?: raw.take(10)
        }
    }

    fun resolvedAttachments(): List<NoticeAttachmentDto> {
        if (!attachments.isNullOrEmpty()) return attachments
        val raw = filePath?.trim() ?: return emptyList()
        if (raw.isEmpty()) return emptyList()
        if (raw.startsWith("{")) {
            return try {
                val obj = org.json.JSONObject(raw)
                val arr = obj.optJSONArray("attachments") ?: return emptyList()
                val result = mutableListOf<NoticeAttachmentDto>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val u = item.optString("url").ifEmpty { item.optString("file_url") }
                    if (u.isNotEmpty()) {
                        result.add(
                            NoticeAttachmentDto(
                                url = u,
                                name = item.optString("name").ifEmpty { u.substringAfterLast('/') },
                                type = item.optString("type").ifEmpty { "file" },
                                mime = item.optString("mime").ifEmpty { null }
                            )
                        )
                    }
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }
        val fullUrl = if (raw.startsWith("http")) raw else "https://api.schoolqx.com/${raw.trimStart('/')}"
        return listOf(NoticeAttachmentDto(url = fullUrl, name = fullUrl.substringAfterLast('/'), type = "file"))
    }

    fun resolvedPostedBy(): String {
        if (!postedBy.isNullOrBlank()) return postedBy
        if (!senderName.isNullOrBlank()) return senderName
        val raw = filePath?.trim() ?: return "Principal Office"
        if (raw.startsWith("{")) {
            return try {
                org.json.JSONObject(raw).optString("posted_by_name").ifBlank { "Principal Office" }
            } catch (_: Exception) { "Principal Office" }
        }
        return "Principal Office"
    }

    fun resolvedAudienceLabel(): String {
        if (!intendedForLabel.isNullOrBlank()) return intendedForLabel
        return when ((intendedFor ?: "all").lowercase()) {
            "staff" -> "Staff Only"
            "student" -> "Students Only"
            else -> "Entire School (All)"
        }
    }

    fun resolvedVisibleFromLabel(): String {
        if (!visibleFromFormatted.isNullOrBlank()) return visibleFromFormatted
        return formatIsoDateShort(visibleFrom) ?: (visibleFrom ?: "")
    }

    fun resolvedVisibleToLabel(): String {
        if (!visibleToFormatted.isNullOrBlank()) return visibleToFormatted
        return formatIsoDateShort(visibleTo) ?: (visibleTo ?: "")
    }

    fun resolvedVisibilityStatus(): String {
        if (!visibilityStatus.isNullOrBlank()) return visibilityStatus
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val f = visibleFrom?.take(10) ?: today
        val t = visibleTo?.take(10) ?: today
        return when {
            today < f -> "upcoming"
            today > t -> "expired"
            else -> "active"
        }
    }

    private fun formatIsoDateShort(iso: String?): String? {
        if (iso.isNullOrBlank() || iso.length < 10) return iso
        return try {
            val inFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            val outFmt = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.US)
            val d = inFmt.parse(iso.take(10))
            if (d != null) outFmt.format(d) else iso.take(10)
        } catch (_: Exception) {
            iso.take(10)
        }
    }
}

data class NoticeBoardListResponse(
    @SerializedName("status") val status: Boolean?,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<NoticeBoardItemDto>? = null
) : Serializable
