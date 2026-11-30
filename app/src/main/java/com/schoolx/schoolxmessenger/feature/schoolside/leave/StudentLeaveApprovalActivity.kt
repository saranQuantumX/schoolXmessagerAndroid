package com.schoolx.schoolxmessenger.feature.schoolside.leave

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.feature.feed.FeedSessionExpiry
import com.schoolx.schoolxmessenger.feature.feed.StudentAppContent

/**
 * [2026-11-28] Student leave inbox for the class teacher (principal / office: every class).
 * Every place that opened this screen (dashboard card, "Review", "View all", Today) now shows the real requests:
 * each one opens with the child's leave this year, attendance % and exam marks %, then Accept / Reject
 * (StudentLeaveScreens.kt). The old screen showed sample requests and saved nothing.
 */
class StudentLeaveApprovalActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        setContent { StudentAppContent("leave_staff", parent = false) { finish() } }
    }
}
