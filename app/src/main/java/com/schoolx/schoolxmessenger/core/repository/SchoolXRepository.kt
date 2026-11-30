package com.schoolx.schoolxmessenger.core.repository

import com.schoolx.schoolxmessenger.core.service.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class SchoolXRepository {

    companion object {
        private val customEmergencyNotices = mutableListOf<ImportantNotice>()

        fun addCustomEmergencyNotice(title: String, summary: String, postedBy: String = "Principal Office") {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            val displayDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
            customEmergencyNotices.add(
                0,
                ImportantNotice(
                    id = "emg_custom_${System.currentTimeMillis()}",
                    title = title,
                    summary = summary,
                    dateText = displayDate,
                    postedDate = todayStr,
                    isEmergency = true,
                    category = "Emergency Broadcast",
                    postedBy = postedBy
                )
            )
        }
    }

    suspend fun getCountryList(): Result<List<Country>> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getCountryList()
            if (response.isSuccessful && response.body()?.status == true) {
                val data = response.body()?.data ?: emptyList()
                val countries = data.map { Country.fromData(it) }
                Result.success(countries)
            } else {
                Result.success(defaultCountries())
            }
        } catch (e: Exception) {
            Result.success(defaultCountries())
        }
    }

    private fun defaultCountries(): List<Country> {
        return listOf(
            Country(id = 1, name = "India", code = "+91", dialCode = "+91", numericCode = 91, mobileNumberLength = 10, mobileNoHint = "10 Digit Mobile Number eg. 9876543210", flag = "", baseUrl = ApiConstants.DEFAULT_BASE_URL),
            Country(id = 2, name = "United Arab Emirates", code = "+971", dialCode = "+971", numericCode = 971, mobileNumberLength = 9, mobileNoHint = "9 Digit Mobile Number eg. 501234567", flag = "", baseUrl = ApiConstants.DEFAULT_BASE_URL),
            Country(id = 3, name = "Singapore", code = "+65", dialCode = "+65", numericCode = 65, mobileNumberLength = 8, mobileNoHint = "8 Digit Mobile Number eg. 81234567", flag = "", baseUrl = ApiConstants.DEFAULT_BASE_URL),
            Country(id = 4, name = "United States", code = "+1", dialCode = "+1", numericCode = 1, mobileNumberLength = 10, mobileNoHint = "10 Digit Mobile Number eg. 2025550123", flag = "", baseUrl = ApiConstants.DEFAULT_BASE_URL),
            Country(id = 5, name = "United Kingdom", code = "+44", dialCode = "+44", numericCode = 44, mobileNumberLength = 10, mobileNoHint = "10 Digit Mobile Number eg. 7911123456", flag = "", baseUrl = ApiConstants.DEFAULT_BASE_URL)
        )
    }

    suspend fun login(mobile: String, pass: String): Result<LoginData> = withContext(Dispatchers.IO) {
        try {
            val req = LoginRequest(
                mobileNumber = mobile,
                password = pass,
                deviceType = "android",
                secureId = SessionManager.secureId
            )
            val response = ApiClient.api.login(req)
            if (response.isSuccessful && response.body()?.status == true) {
                val data = response.body()?.data?.firstOrNull()
                if (data != null) {
                    SessionManager.selectedChild = null
                    SessionManager.selectedRoleType = null
                    SessionManager.accessToken = data.accessToken
                    SessionManager.refreshToken = data.refreshToken
                    SessionManager.currentUser = data.user
                    SessionManager.userDetails = data.userDetails
                    SessionManager.savedMobileNumber = mobile
                    SessionManager.savedPassword = pass

                    // Set initial token reference (matching iOS SessionManager.saveSession) without skipping Role Selection
                    val firstStaff = data.userDetails?.staffDetails?.firstOrNull()
                    val firstPrincipal = data.userDetails?.principalSchools?.firstOrNull()
                    val firstChild = data.userDetails?.childDetails?.firstOrNull()
                    if (firstStaff != null && !firstStaff.accessToken.isNullOrEmpty()) {
                        SessionManager.selectedRoleToken = firstStaff.accessToken
                        SessionManager.selectedSchoolId = firstStaff.schoolId
                        SessionManager.selectedProfileId = firstStaff.staffId
                    } else if (firstPrincipal != null && !firstPrincipal.accessToken.isNullOrEmpty()) {
                        SessionManager.selectedRoleToken = firstPrincipal.accessToken
                        SessionManager.selectedSchoolId = firstPrincipal.schoolId
                        SessionManager.selectedProfileId = firstPrincipal.schoolId
                    } else if (firstChild != null && !firstChild.accessToken.isNullOrEmpty()) {
                        SessionManager.selectedRoleToken = firstChild.accessToken
                        SessionManager.selectedSchoolId = firstChild.schoolId
                        SessionManager.selectedProfileId = firstChild.studentId
                    }
                    Result.success(data)
                } else {
                    Result.failure(Exception(response.body()?.message ?: "Invalid login response"))
                }
            } else {
                val errBody = response.errorBody()?.string()
                val parsedErr = parseErrorMessage(errBody) ?: response.body()?.message ?: "Invalid credentials or server error"
                Result.failure(Exception(parsedErr))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Network request failed"))
        }
    }

    private fun parseErrorMessage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = org.json.JSONObject(raw)
            obj.optString("message").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun studAttdUrl(endpoint: String): String {
        val base = ApiConstants.baseUrl.trimEnd('/')
        val root = if (base.endsWith("/api/v1")) base.removeSuffix("/api/v1") else base
        return "$root/${endpoint.trimStart('/')}"
    }

    suspend fun getDashboardDetails(schoolId: String? = SessionManager.selectedSchoolId): Result<DashboardData> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getDashboardDetails(schoolId)
                val body = response.body()
                val data = body?.data?.firstOrNull()
                if (response.isSuccessful && body?.status == true && data != null) {
                    Result.success(data)
                } else {
                    val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to load dashboard"
                    Result.failure(Exception(msg))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getStandards(schoolId: String? = SessionManager.selectedSchoolId): Result<List<StandardData>> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getStandards(studAttdUrl(ApiConstants.Endpoints.GET_STANDARDS), schoolId)
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.data ?: emptyList())
                } else {
                    val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to load standards"
                    Result.failure(Exception(msg))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getAttendanceStudentList(
        classId: String,
        sectionId: String,
        date: String,
        attendanceType: String = "F/H"
    ): Result<AttendanceStudentListData> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getAttendanceStudentList(
                studAttdUrl(ApiConstants.Endpoints.ATTENDANCE_STUDENT_LIST),
                classId,
                sectionId,
                date,
                attendanceType
            )
            val body = response.body()
            val data = body?.data?.firstOrNull()
            if (response.isSuccessful && body?.status == true && data != null) {
                Result.success(data)
            } else {
                val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to load student list"
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markStudentAttendance(payload: Map<String, Any>): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.markStudentAttendance(
                studAttdUrl(ApiConstants.Endpoints.MARK_STUDENT_ATTENDANCE),
                payload
            )
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.message ?: "Attendance submitted successfully")
            } else {
                val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to submit attendance"
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getStudentAttendanceReport(
        classId: String,
        sectionId: String,
        fromDate: String,
        toDate: String
    ): Result<List<AttendanceReportRecord>> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getStudentAttendanceReport(
                studAttdUrl(ApiConstants.Endpoints.STUDENT_ATTENDANCE_REPORT),
                classId,
                sectionId,
                fromDate,
                toDate
            )
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.data ?: emptyList())
            } else {
                val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "No attendance report available."
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAllowedRecipientTypes(): Result<AllowedRecipientTypesData> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getAllowedRecipientTypes()
            val body = response.body()
            val data = body?.data?.firstOrNull()
            if (response.isSuccessful && body?.status == true && data != null) {
                Result.success(data)
            } else {
                val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to load recipient types"
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getRecipientSchools(): Result<List<RecipientSchoolItem>> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getRecipientSchools()
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.data ?: emptyList())
            } else {
                Result.failure(Exception(body?.message ?: "Failed to load schools"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getRecipientStandards(schoolId: String? = SessionManager.selectedSchoolId): Result<List<StandardData>> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getRecipientStandards(schoolId)
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.data ?: emptyList())
                } else {
                    Result.failure(Exception(body?.message ?: "Failed to load standards"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getRecipientStudents(standardId: String, sectionId: String?): Result<List<RecipientStudentItem>> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getRecipientStudents(standardId, sectionId)
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.data ?: emptyList())
                } else {
                    Result.failure(Exception(body?.message ?: "Failed to load students"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getRecipientStaff(schoolId: String? = SessionManager.selectedSchoolId): Result<List<RecipientStaffItem>> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getRecipientStaff(schoolId)
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.data ?: emptyList())
                } else {
                    Result.failure(Exception(body?.message ?: "Failed to load staff"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getRecipientGroups(schoolId: String? = SessionManager.selectedSchoolId): Result<List<RecipientGroupItem>> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.getRecipientGroups(schoolId)
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.data ?: emptyList())
                } else {
                    Result.failure(Exception(body?.message ?: "No groups found"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun sendTextMessage(request: SendTextMessageRequest): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.sendTextMessage(request)
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.message ?: "Text message sent successfully")
            } else {
                val msg = body?.message ?: parseErrorMessage(response.errorBody()?.string()) ?: "Failed to send message"
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTextMessageHistory(
        page: Int = 1,
        limit: Int = 50,
        schoolId: String? = SessionManager.selectedSchoolId
    ): Result<List<TextMessageHistoryItem>> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.getTextMessageHistory(page, limit, schoolId)
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.data ?: emptyList())
            } else {
                Result.failure(Exception(body?.message ?: "Failed to fetch message history"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTextMessage(id: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val response = ApiClient.api.deleteTextMessage(DeleteTextMessageRequest(id))
            val body = response.body()
            if (response.isSuccessful && body?.status == true) {
                Result.success(body.message ?: "Deleted successfully")
            } else {
                Result.failure(Exception(body?.message ?: "Failed to delete message"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTextMessage(id: String, title: String, description: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val response = ApiClient.api.updateTextMessage(UpdateTextMessageRequest(id, title, description))
                val body = response.body()
                if (response.isSuccessful && body?.status == true) {
                    Result.success(body.message ?: "Updated successfully")
                } else {
                    Result.failure(Exception(body?.message ?: "Failed to update message"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getEmergencyNotices(): List<ImportantNotice> = withContext(Dispatchers.IO) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val displayDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())

        val allNotices = listOf(
            ImportantNotice(
                id = "emg_notice_1",
                title = "Urgent: Severe Rain Alert - Half Day Closure",
                summary = "Due to heavy cyclone rainfall warnings issued by the district collector, the school will disperse early today at 12:30 PM. School buses will operate on normal routes starting 12:45 PM.",
                dateText = displayDate,
                postedDate = todayStr,
                isEmergency = true,
                audioUrl = "emergency_voice_alert.mp3",
                audioDurationSeconds = 42,
                category = "Emergency Advisory",
                postedBy = "Principal Office"
            ),
            ImportantNotice(
                id = "emg_notice_2",
                title = "Special Advisory: Annual Science Olympiad Reporting",
                summary = "Selected students representing standard 5 and standard 8 must report to Room 104 with their school ID cards before 09:00 AM tomorrow.",
                dateText = displayDate,
                postedDate = todayStr,
                isEmergency = true,
                category = "Academic Alert",
                postedBy = "Science Department"
            )
        )

        val combined = customEmergencyNotices + allNotices
        // Filter: only show if posted date matches today AND not dismissed by user
        combined.filter { notice ->
            val isToday = notice.postedDate == null || notice.postedDate == todayStr
            val isNotDismissed = !SessionManager.isNoticeDismissed(notice.id)
            isToday && isNotDismissed
        }
    }
}

