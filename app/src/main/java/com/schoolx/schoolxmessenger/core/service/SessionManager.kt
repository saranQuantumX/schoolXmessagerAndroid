package com.schoolx.schoolxmessenger.core.service

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import java.util.UUID

object SessionManager {

    private const val PREF_NAME = "com.schoolx.schoolxmessenger.prefs"
    private const val KEY_ACCESS_TOKEN = "accessToken"
    private const val KEY_REFRESH_TOKEN = "refreshToken"
    private const val KEY_SELECTED_ROLE_TOKEN = "selectedRoleToken"
    private const val KEY_SELECTED_SCHOOL_ID = "selectedSchoolId"
    private const val KEY_SELECTED_PROFILE_ID = "selectedProfileId"
    private const val KEY_SELECTED_ROLE_TYPE = "selectedRoleType"
    private const val KEY_SELECTED_CHILD = "selectedChild"
    private const val KEY_CURRENT_USER = "currentUser"
    private const val KEY_USER_DETAILS = "userDetails"
    private const val KEY_SELECTED_COUNTRY = "selectedCountry"
    private const val KEY_SAVED_MOBILE = "savedMobile"
    private const val KEY_SAVED_PASSWORD = "savedPassword"
    private const val KEY_SECURE_ID = "secureId"
    private const val KEY_DISMISSED_EMERGENCY_IDS = "dismissedEmergencyIds"

    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    var secureId: String
        get() {
            var id = prefs.getString(KEY_SECURE_ID, null)
            if (id.isNullOrEmpty()) {
                id = UUID.randomUUID().toString()
                prefs.edit().putString(KEY_SECURE_ID, id).apply()
            }
            return id
        }
        set(value) = prefs.edit().putString(KEY_SECURE_ID, value).apply()

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply()

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_REFRESH_TOKEN, value).apply()

    var selectedRoleToken: String?
        get() = prefs.getString(KEY_SELECTED_ROLE_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_SELECTED_ROLE_TOKEN, value).apply()

    val effectiveToken: String
        get() = selectedRoleToken ?: accessToken ?: ""

    var selectedSchoolId: String?
        get() = prefs.getString(KEY_SELECTED_SCHOOL_ID, null)
        set(value) = prefs.edit().putString(KEY_SELECTED_SCHOOL_ID, value).apply()

    var selectedProfileId: String?
        get() = prefs.getString(KEY_SELECTED_PROFILE_ID, null)
        set(value) = prefs.edit().putString(KEY_SELECTED_PROFILE_ID, value).apply()

    var selectedRoleType: String?
        get() = prefs.getString(KEY_SELECTED_ROLE_TYPE, null)
        set(value) = prefs.edit().putString(KEY_SELECTED_ROLE_TYPE, value).apply()

    var selectedChild: ChildDetail?
        get() {
            val json = prefs.getString(KEY_SELECTED_CHILD, null) ?: return null
            return try { gson.fromJson(json, ChildDetail::class.java) } catch (e: Exception) { null }
        }
        set(value) {
            val json = if (value != null) gson.toJson(value) else null
            prefs.edit().putString(KEY_SELECTED_CHILD, json).apply()
        }

    fun selectChild(child: ChildDetail) {
        this.selectedChild = child
        if (!child.accessToken.isNullOrEmpty()) {
            this.selectedRoleToken = child.accessToken
        }
        if (!child.schoolId.isNullOrEmpty()) {
            this.selectedSchoolId = child.schoolId
        }
        if (!child.studentId.isNullOrEmpty()) {
            this.selectedProfileId = child.studentId
        }
        this.selectedRoleType = "parent"
    }

    var currentUser: LoginUser?
        get() {
            val json = prefs.getString(KEY_CURRENT_USER, null) ?: return null
            return try { gson.fromJson(json, LoginUser::class.java) } catch (e: Exception) { null }
        }
        set(value) {
            val json = if (value != null) gson.toJson(value) else null
            prefs.edit().putString(KEY_CURRENT_USER, json).apply()
        }

    var userDetails: UserDetails?
        get() {
            val json = prefs.getString(KEY_USER_DETAILS, null) ?: return null
            return try { gson.fromJson(json, UserDetails::class.java) } catch (e: Exception) { null }
        }
        set(value) {
            val json = if (value != null) gson.toJson(value) else null
            prefs.edit().putString(KEY_USER_DETAILS, json).apply()
        }

    var selectedCountry: Country?
        get() {
            val json = prefs.getString(KEY_SELECTED_COUNTRY, null) ?: return null
            return try { gson.fromJson(json, Country::class.java) } catch (e: Exception) { null }
        }
        set(value) {
            val json = if (value != null) gson.toJson(value) else null
            prefs.edit().putString(KEY_SELECTED_COUNTRY, json).apply()
        }

    var savedMobileNumber: String?
        get() = prefs.getString(KEY_SAVED_MOBILE, null)
        set(value) = prefs.edit().putString(KEY_SAVED_MOBILE, value).apply()

    var savedPassword: String?
        get() = prefs.getString(KEY_SAVED_PASSWORD, null)
        set(value) = prefs.edit().putString(KEY_SAVED_PASSWORD, value).apply()

    val isLoggedIn: Boolean
        get() = !accessToken.isNullOrEmpty()

    fun dismissEmergencyNotice(noticeId: String) {
        val set = getDismissedEmergencyIds().toMutableSet()
        set.add(noticeId)
        prefs.edit().putStringSet(KEY_DISMISSED_EMERGENCY_IDS, set).apply()
    }

    fun isNoticeDismissed(noticeId: String): Boolean {
        return getDismissedEmergencyIds().contains(noticeId)
    }

    private fun getDismissedEmergencyIds(): Set<String> {
        return prefs.getStringSet(KEY_DISMISSED_EMERGENCY_IDS, emptySet()) ?: emptySet()
    }

    fun logout() {
        // [2026-11-21] Tell the backend this phone is signed out (stops push notifications for this
        // account, revokes the refresh token) before the tokens are removed.
        PushNotificationManager.unregisterOnLogout(accessToken, refreshToken)
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_SELECTED_ROLE_TOKEN)
            .remove(KEY_SELECTED_SCHOOL_ID)
            .remove(KEY_SELECTED_PROFILE_ID)
            .remove(KEY_SELECTED_ROLE_TYPE)
            .remove(KEY_SELECTED_CHILD)
            .remove(KEY_CURRENT_USER)
            .remove(KEY_USER_DETAILS)
            .apply()
    }
}

