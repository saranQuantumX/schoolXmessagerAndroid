package com.schoolx.schoolxmessenger.core.service

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

interface SchoolXApi {

    @GET(ApiConstants.Endpoints.COUNTRY_LIST)
    suspend fun getCountryList(): Response<CountryListResponse>

    @POST(ApiConstants.Endpoints.LOGIN)
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST(ApiConstants.Endpoints.FORGOT_PASSWORD)
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ForgotPasswordResponse>

    @POST(ApiConstants.Endpoints.VERIFY_RESET_OTP)
    suspend fun verifyResetOtp(@Body request: VerifyResetOTPRequest): Response<VerifyResetOTPResponse>

    @POST(ApiConstants.Endpoints.RESET_PASSWORD)
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<CommonApiSuc>

    // Dashboard
    @GET(ApiConstants.Endpoints.DASHBOARD_DETAILS)
    suspend fun getDashboardDetails(
        @Query("school_id") schoolId: String? = null
    ): Response<DashboardDetailsResponse>

    // Attendance (uses full URL matching iOS stud-attd root routing)
    @GET
    suspend fun getAttendanceStudentList(
        @Url fullUrl: String,
        @Query("class_id") classId: String?,
        @Query("section_id") sectionId: String?,
        @Query("date") date: String?,
        @Query("attendance_type") attendanceType: String = "F/H"
    ): Response<AttendanceStudentListResponse>

    @POST
    suspend fun markStudentAttendance(
        @Url fullUrl: String,
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<CommonApiSuc>

    @GET
    suspend fun getStandards(
        @Url fullUrl: String,
        @Query("school_id") schoolId: String? = null
    ): Response<StandardsResponse>

    @GET
    suspend fun getStudentAttendanceReport(
        @Url fullUrl: String,
        @Query("class_id") classId: String?,
        @Query("section_id") sectionId: String?,
        @Query("from_date") fromDate: String?,
        @Query("to_date") toDate: String?
    ): Response<AttendanceReportResponse>

    // Text Message & Recipients
    @GET(ApiConstants.Endpoints.ALLOWED_RECIPIENT_TYPES)
    suspend fun getAllowedRecipientTypes(): Response<AllowedRecipientTypesResponse>

    @GET(ApiConstants.Endpoints.RECIPIENT_SCHOOLS)
    suspend fun getRecipientSchools(): Response<RecipientSchoolsResponse>

    @GET(ApiConstants.Endpoints.RECIPIENT_STANDARDS)
    suspend fun getRecipientStandards(
        @Query("school_id") schoolId: String? = null
    ): Response<StandardsResponse>

    @GET(ApiConstants.Endpoints.RECIPIENT_STUDENTS)
    suspend fun getRecipientStudents(
        @Query("standard_id") standardId: String?,
        @Query("section_id") sectionId: String? = null
    ): Response<RecipientStudentsResponse>

    @GET(ApiConstants.Endpoints.RECIPIENT_STAFF)
    suspend fun getRecipientStaff(
        @Query("school_id") schoolId: String? = null
    ): Response<RecipientStaffResponse>

    @GET(ApiConstants.Endpoints.RECIPIENT_GROUPS)
    suspend fun getRecipientGroups(
        @Query("school_id") schoolId: String? = null
    ): Response<RecipientGroupsResponse>

    @POST(ApiConstants.Endpoints.SEND_TEXT_MESSAGE)
    suspend fun sendTextMessage(@Body request: SendTextMessageRequest): Response<CommonApiSuc>

    @GET(ApiConstants.Endpoints.TEXT_MESSAGE_HISTORY)
    suspend fun getTextMessageHistory(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50,
        @Query("school_id") schoolId: String? = null
    ): Response<TextMessageHistoryResponse>

    @POST(ApiConstants.Endpoints.DELETE_TEXT_MESSAGE)
    suspend fun deleteTextMessage(@Body request: DeleteTextMessageRequest): Response<CommonApiSuc>

    @POST(ApiConstants.Endpoints.UPDATE_TEXT_MESSAGE)
    suspend fun updateTextMessage(@Body request: UpdateTextMessageRequest): Response<CommonApiSuc>

    // Biometric Attendance Endpoints
    @GET("staff-attendance/locations")
    suspend fun getBiometricLocations(
        @Query("school_id") schoolId: String? = null
    ): Response<BiometricLocationsResponse>

    @POST("staff-attendance/locations")
    suspend fun setBiometricLocation(
        @Body request: SetBiometricLocationRequest
    ): Response<BiometricLocationsResponse>

    @GET("staff-attendance/today-status")
    suspend fun getBiometricTodayStatus(
        @Query("staff_id") staffId: String? = null
    ): Response<BiometricTodayStatusResponse>

    @POST("staff-attendance/punch")
    suspend fun punchBiometricAttendance(
        @Body request: PunchBiometricRequest
    ): Response<BiometricPunchResponse>

    @POST("staff-attendance/locations/delete")
    suspend fun deleteBiometricLocation(
        @Body request: Map<String, String>
    ): Response<CommonApiSuc>

    @GET("staff-attendance/reports/daily")
    suspend fun getStaffDailyAttendanceReport(
        @Query("date") date: String? = null,
        @Query("school_id") schoolId: String? = null,
        @Query("status") status: String? = null
    ): Response<StaffDailyReportResponse>

    @GET("staff-attendance/reports/staff-history")
    suspend fun getStaffAttendanceHistory(
        @Query("staff_id") staffId: String? = null,
        @Query("from_date") fromDate: String? = null,
        @Query("to_date") toDate: String? = null,
        @Query("limit") limit: Int? = null
    ): Response<StaffHistoryReportResponse>

    @GET("staff-attendance/staff-list")
    suspend fun getStaffList(
        @Query("school_id") schoolId: String? = null,
        @Query("search") search: String? = null
    ): Response<StaffListResponse>

    // Staff Leave Endpoints
    @GET("staff-leave/balance")
    suspend fun getStaffLeaveBalance(
        @Query("staff_id") staffId: String? = null,
        @Query("school_id") schoolId: String? = null
    ): Response<StaffLeaveBalanceResponse>

    @POST("staff-leave/apply")
    suspend fun applyStaffLeave(
        @Body request: ApplyStaffLeaveRequest
    ): Response<ApplyStaffLeaveResponse>

    @GET("staff-leave/history")
    suspend fun getStaffLeaveHistory(
        @Query("staff_id") staffId: String? = null,
        @Query("status") status: String? = null
    ): Response<StaffLeaveHistoryResponse>

    @GET("staff-leave/principal-list")
    suspend fun getPrincipalStaffLeaves(
        @Query("school_id") schoolId: String? = null,
        @Query("status") status: String? = null,
        @Query("search") search: String? = null
    ): Response<StaffLeaveHistoryResponse>

    @PUT("staff-leave/update-status")
    suspend fun updateStaffLeaveStatus(
        @Body request: UpdateStaffLeaveStatusRequest
    ): Response<UpdateStaffLeaveStatusResponse>

    // Voice Message Endpoints
    @Multipart
    @POST("voice/send-voice")
    suspend fun sendVoiceAnnouncement(
        @Part("title") title: okhttp3.RequestBody,
        @Part("is_emergency") isEmergency: okhttp3.RequestBody,
        @Part("duration") duration: okhttp3.RequestBody,
        @Part("target_type") targetType: okhttp3.RequestBody,
        @Part("school_id") schoolId: okhttp3.RequestBody,
        @Part file: okhttp3.MultipartBody.Part?,
        @Part("is_scheduled") isScheduled: okhttp3.RequestBody? = null,
        @Part("scheduled_dates") scheduledDates: okhttp3.RequestBody? = null,
        @Part("scheduled_time") scheduledTime: okhttp3.RequestBody? = null
    ): Response<VoiceDispatchResponse>

    @GET("voice/get-voice-history")
    suspend fun getVoiceHistory(
        @Query("school_id") schoolId: String? = null,
        @Query("staff_id") staffId: String? = null,
        @Query("include_scheduled") includeScheduled: Boolean? = null
    ): Response<VoiceHistoryResponse>

    @DELETE("voice/schedule/{id}")
    suspend fun cancelScheduledVoice(
        @Path("id") voiceId: String
    ): Response<VoiceDispatchResponse>

    // Notice Board Endpoints (Principal-Only Creation, Up to 10 Attachments, Role & Date-Window Filtered Report, Creator-Only Delete)
    @Multipart
    @POST("notice-board/send-notice")
    suspend fun createNoticeBoard(
        @Part("title") title: okhttp3.RequestBody,
        @Part("description") description: okhttp3.RequestBody,
        @Part("intended_for") intendedFor: okhttp3.RequestBody,
        @Part("visible_from") visibleFrom: okhttp3.RequestBody,
        @Part("visible_to") visibleTo: okhttp3.RequestBody,
        @Part("school_id") schoolId: okhttp3.RequestBody,
        @Part files: List<okhttp3.MultipartBody.Part>
    ): Response<NoticeBoardListResponse>

    @POST("notice-board/send-notice")
    suspend fun createNoticeBoardJson(
        @Body body: Map<String, @JvmSuppressWildcards Any>
    ): Response<NoticeBoardListResponse>

    @Multipart
    @POST("voice/upload")
    suspend fun uploadNoticeAttachmentFile(
        @Part file: okhttp3.MultipartBody.Part
    ): Response<Map<String, @JvmSuppressWildcards Any>>

    @GET("notice-board/get-notice")
    suspend fun getNoticeBoardList(
        @Query("school_id") schoolId: String? = null
    ): Response<NoticeBoardListResponse>

    @DELETE("notice-board/{id}")
    suspend fun deleteNoticeBoard(
        @Path("id") noticeId: String
    ): Response<CommonApiSuc>
}

object ApiClient {

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val builder = original.newBuilder()
            .header("Accept", "application/json")

        val token = SessionManager.effectiveToken
        if (token.isNotEmpty()) {
            val authHeader = if (token.startsWith("Bearer ")) token else "Bearer $token"
            builder.header("Authorization", authHeader)
        }
        // [2026-12-13] an earlier academic year being looked at (view-only)
        com.schoolx.schoolxmessenger.feature.feed.SXYearStore.headerValue?.let { builder.header("X-Academic-Year", it) }

        val ct = original.body?.contentType()
        if (ct == null || ct.type != "multipart") {
            builder.header("Content-Type", "application/json")
        }

        chain.proceed(builder.build())
    }

    // [2026-11-21] Full request/response logging (passwords, tokens, student data) only in debug builds.
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (com.schoolx.schoolxmessenger.BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(loggingInterceptor)
        // [2026-11-21] 15-minute access tokens: on 401 renew silently and retry once (TokenRefresher.kt)
        .authenticator(TokenAuthenticator())
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private var currentBaseUrl = ""
    private var retrofitInstance: Retrofit? = null

    val api: SchoolXApi
        get() {
            val neededUrl = ApiConstants.baseUrl
            if (retrofitInstance == null || currentBaseUrl != neededUrl) {
                currentBaseUrl = neededUrl
                retrofitInstance = Retrofit.Builder()
                    .baseUrl(neededUrl)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
            }
            return retrofitInstance!!.create(SchoolXApi::class.java)
        }
}

