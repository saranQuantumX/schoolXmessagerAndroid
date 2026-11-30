package com.schoolx.schoolxmessenger.core.service

// [2026-11-21] Silent session renewal. Since the security update the server's access tokens (and the
// per-profile staff / child tokens) last 15 minutes; the refresh token from login lasts much longer.
// Every OkHttp client in the app (ApiClient for the old screens, FeedApi for the new ones) uses
// [TokenAuthenticator]: on HTTP 401 it renews the tokens through /auth/auto-login and retries the request
// once with the new token. The user is signed out only when renewal itself fails.
// Renewal keeps the user on the profile they picked (staff profile, principal school or selected child).

import com.google.gson.Gson
import okhttp3.Authenticator
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import java.util.concurrent.TimeUnit

object TokenRefresher {
    private val gson = Gson()
    private val lock = Any()
    @Volatile private var lastSuccessAt = 0L

    private val plainClient by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /**
     * Renews the tokens (blocking; call from a background thread). Returns true when tokens are fresh.
     * Requests that fail at the same time share one renewal: whoever comes second sees the new token.
     */
    fun refresh(tokenThatFailed: String?): Boolean = synchronized(lock) {
        // Another request already renewed while we waited for the lock
        val current = SessionManager.effectiveToken
        if (tokenThatFailed != null && current.isNotEmpty() && current != tokenThatFailed.removePrefix("Bearer ")) return true
        if (System.currentTimeMillis() - lastSuccessAt < 15_000) return true

        val body = mutableMapOf<String, Any>("device_type" to "android", "secure_id" to SessionManager.secureId)
        val rt = SessionManager.refreshToken
        val phone = SessionManager.savedMobileNumber
        val pwd = SessionManager.savedPassword
        when {
            !rt.isNullOrEmpty() -> body["refreshToken"] = rt
            !phone.isNullOrEmpty() && !pwd.isNullOrEmpty() -> { body["mobileNumber"] = phone; body["password"] = pwd }
            else -> return false
        }
        return try {
            val req = Request.Builder()
                .url(ApiConstants.baseUrl + ApiConstants.Endpoints.AUTO_LOGIN)
                .post(gson.toJson(body).toRequestBody("application/json".toMediaType()))
                .header("Accept", "application/json")
                .build()
            plainClient.newCall(req).execute().use { res ->
                val parsed = gson.fromJson(res.body?.string().orEmpty(), LoginResponse::class.java)
                val login = parsed?.data?.firstOrNull()
                if (parsed?.status != true || login == null || login.accessToken.isNullOrEmpty()) return false
                apply(login)
                lastSuccessAt = System.currentTimeMillis()
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Saves the new tokens and puts the user back on the profile they were using. */
    private fun apply(login: LoginData) {
        SessionManager.accessToken = login.accessToken
        if (!login.refreshToken.isNullOrEmpty()) SessionManager.refreshToken = login.refreshToken
        login.user?.let { SessionManager.currentUser = it }
        login.userDetails?.let { SessionManager.userDetails = it }

        val id = SessionManager.selectedProfileId
        val d = login.userDetails
        val staff = d?.staffDetails?.firstOrNull { it.staffId == id }
        val principal = d?.principalSchools?.firstOrNull { it.schoolId == id }
        val child = d?.childDetails?.firstOrNull { it.studentId == id }
        val token = when {
            staff != null && !staff.accessToken.isNullOrEmpty() -> staff.accessToken
            principal != null && !principal.accessToken.isNullOrEmpty() -> principal.accessToken
            child != null && !child.accessToken.isNullOrEmpty() -> { SessionManager.selectedChild = child; child.accessToken }
            else -> null
        }
        // No matching profile (or none selected yet): use the login token
        SessionManager.selectedRoleToken = token ?: login.accessToken
    }
}

/** OkHttp hook: on 401 renew once and retry with the new token; give up (null) if renewal fails. */
class TokenAuthenticator : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.request.header("X-SX-Retried") != null) return null          // already retried once
        val failed = response.request.header("Authorization") ?: return null      // nothing to renew
        if (!TokenRefresher.refresh(failed)) return null
        val fresh = SessionManager.effectiveToken
        if (fresh.isEmpty()) return null
        return response.request.newBuilder()
            .header("Authorization", if (fresh.startsWith("Bearer ")) fresh else "Bearer $fresh")
            .header("X-SX-Retried", "1")
            .build()
    }
}
