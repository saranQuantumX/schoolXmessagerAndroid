package com.schoolx.schoolxmessenger.feature.parentside.modules

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.schoolx.schoolxmessenger.feature.feed.FeedSessionExpiry
import com.schoolx.schoolxmessenger.feature.feed.SARole
import com.schoolx.schoolxmessenger.feature.feed.StudentAppContent

/**
 * [2026-11-27] Exam marks. It showed sample marks; it now shows (StudentAppScreens.kt):
 *  - parents: report cards of every exam whose results the school has sent
 *  - staff:   the school's exams with how much of the marks are entered
 */
class StudentExamMarksActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        setContent { StudentAppContent("results", SARole.isParent) { finish() } }
    }
}
