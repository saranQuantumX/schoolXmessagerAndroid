package com.schoolx.schoolxmessenger.feature.parentside.modules

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.schoolx.schoolxmessenger.feature.feed.FeedSessionExpiry
import com.schoolx.schoolxmessenger.feature.feed.SARole
import com.schoolx.schoolxmessenger.feature.feed.StudentAppContent

/**
 * [2026-11-27] Exam timetable. It showed sample papers; it now shows real exams (StudentAppScreens.kt):
 *  - parents: every exam of the child's class with each paper's date and time
 *  - staff:   every exam of the school, its papers, and "Schedule an exam" (same API as the web)
 * An exam scheduled in the app or on schoolxmessenger.com appears for parents straight away.
 */
class StudentExamTimeTableActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        setContent { StudentAppContent("exams", SARole.isParent) { finish() } }
    }
}
