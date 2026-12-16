package com.schoolx.schoolxmessenger.core.service

import android.app.Activity
import android.content.Intent
import com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity
import com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity
import com.schoolx.schoolxmessenger.feature.schoolside.SchoolMainActivity

enum class AuthDestination {
    PRIORITY_SCREEN,   // RoleSelectionActivity
    STAFF_DASHBOARD,   // SchoolMainActivity
    PARENT_DASHBOARD   // ParentMainActivity
}

object AuthNavigator {

    fun destinationForCurrentSession(): AuthDestination {
        val userDetails = SessionManager.userDetails
        if (userDetails == null) {
            val user = SessionManager.currentUser
            if (user != null && (user.priorityType?.equals("p4", ignoreCase = true) == true || user.role?.equals("student", ignoreCase = true) == true)) {
                return AuthDestination.PARENT_DASHBOARD
            }
            return AuthDestination.PRIORITY_SCREEN
        }

        val staffList = userDetails.staffDetails ?: emptyList()
        val principalList = userDetails.principalSchools ?: emptyList()

        // Merge staffDetails and any additional principalSchools not already represented by schoolId
        // (1:1 match with RoleSelectionActivity.loadProfiles so counts always align with Role Selection cards)
        val staffSchoolIds = staffList.mapNotNull { it.schoolId?.takeIf { id -> id.isNotEmpty() } }.toSet()
        val extraPrincipalSchools = principalList
            .filter { !it.schoolId.isNullOrEmpty() && it.schoolId !in staffSchoolIds }
            .distinctBy { it.schoolId }

        val totalStaffCount = staffList.size + extraPrincipalSchools.size

        val childList = userDetails.childDetails ?: emptyList()
        val childCount = childList.size

        // Exactly 1 staff/principal profile and 0 children -> Direct to Staff Dashboard
        if (totalStaffCount == 1 && childCount == 0) {
            val staff = staffList.firstOrNull()
            if (staff != null) {
                SessionManager.selectedRoleToken = staff.accessToken ?: SessionManager.accessToken
                SessionManager.selectedSchoolId = staff.schoolId
                SessionManager.selectedProfileId = staff.staffId
                val isPrincipal = staff.staffType?.equals("principal", ignoreCase = true) == true ||
                    staff.priorityType?.equals("p1", ignoreCase = true) == true
                SessionManager.selectedRoleType = if (isPrincipal) "principal" else "teaching"
            } else if (extraPrincipalSchools.isNotEmpty()) {
                val ps = extraPrincipalSchools.first()
                SessionManager.selectedRoleToken = ps.accessToken ?: SessionManager.accessToken
                SessionManager.selectedSchoolId = ps.schoolId
                SessionManager.selectedProfileId = ps.schoolId
                SessionManager.selectedRoleType = "principal"
            }
            return AuthDestination.STAFF_DASHBOARD
        }

        // Exactly 1 child and 0 staff/principal profiles -> Direct to Parent Dashboard
        if (childCount == 1 && totalStaffCount == 0) {
            val child = childList.firstOrNull()
            if (child != null) {
                SessionManager.selectChild(child)
            }
            return AuthDestination.PARENT_DASHBOARD
        }

        // Multiple profiles of any kind:
        // - totalStaffCount > 1 (multiple staff roles or multiple principal schools)
        // - childCount > 1 (multiple children)
        // - totalStaffCount >= 1 && childCount >= 1 (both staff and parent/child)
        // Show Priority Role Selection Page!
        return AuthDestination.PRIORITY_SCREEN
    }

    /**
     * [2026-12-05] More than one login on this number (staff and parent, or staff of more than one school / role):
     * every app open lands on the role-choice (priority) screen, never straight on the last dashboard.
     * A parent with only children (no staff role) is not counted: they switch child inside the parent app.
     */
    fun isMultiRole(): Boolean {
        val d = SessionManager.userDetails ?: return false
        val staff = d.staffDetails ?: emptyList()
        val staffSchoolIds = staff.mapNotNull { it.schoolId?.takeIf { id -> id.isNotEmpty() } }.toSet()
        val extraPrincipal = (d.principalSchools ?: emptyList()).filter { !it.schoolId.isNullOrEmpty() && it.schoolId !in staffSchoolIds }.distinctBy { it.schoolId }
        val staffCount = staff.size + extraPrincipal.size
        val childCount = d.childDetails?.size ?: 0
        return staffCount > 1 || (staffCount >= 1 && childCount >= 1)
    }

    /**
     * [2026-12-16] More than one login card on Role Selection (staff roles, schools, children): only then is "Switch
     * login" offered; with one, the menus show just "Log out". Same count as RoleSelectionActivity.loadProfiles.
     */
    fun canSwitchLogin(): Boolean {
        val d = SessionManager.userDetails ?: return false
        val staff = d.staffDetails ?: emptyList()
        val staffSchoolIds = staff.mapNotNull { it.schoolId?.takeIf { id -> id.isNotEmpty() } }.toSet()
        val extraPrincipal = (d.principalSchools ?: emptyList()).filter { !it.schoolId.isNullOrEmpty() && it.schoolId !in staffSchoolIds }.distinctBy { it.schoolId }
        return staff.size + extraPrincipal.size + (d.childDetails?.size ?: 0) > 1
    }

    fun navigateAfterAuth(activity: Activity) {
        com.schoolx.schoolxmessenger.feature.feed.SXYearStore.current = null   // [2026-12-13] sign-in / role switch: current year
        // [2026-11-21] Signed in: register this phone's FCM token with the backend for the signed-in account.
        // [2026-11-26] The notification permission is asked on the main screen (this screen closes at once).
        PushNotificationManager.uploadCurrentToken()
        val destination = destinationForCurrentSession()
        val intent = when (destination) {
            AuthDestination.STAFF_DASHBOARD -> Intent(activity, SchoolMainActivity::class.java)
            AuthDestination.PARENT_DASHBOARD -> Intent(activity, ParentMainActivity::class.java)
            AuthDestination.PRIORITY_SCREEN -> Intent(activity, RoleSelectionActivity::class.java)
        }
        activity.startActivity(intent)
        activity.finish()
    }
}

