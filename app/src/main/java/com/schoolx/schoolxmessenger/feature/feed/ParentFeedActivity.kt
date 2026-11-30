package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Student side: one menu = one kind of post. Notice Board shows only notices, Homework only
// homework, Voice & Emergency only voice notes, etc. Same posts (and attachments / voice playback) as the
// "From school" tab, without the filter chips.
//   ParentFeedActivity.intent(ctx, "notice", "Notice Board")

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.CompositionLocalProvider

class ParentFeedActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_TYPE = "feed_type"
        private const val EXTRA_TITLE = "feed_title"
        /** type: message | voice | notice | homework | files | event */
        fun intent(ctx: Context, type: String, title: String): Intent =
            Intent(ctx, ParentFeedActivity::class.java).putExtra(EXTRA_TYPE, type).putExtra(EXTRA_TITLE, title)
    }

    private val model: InboxModel by viewModels { InboxModelFactory(InboxAudience.PARENT) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        val type = intent.getStringExtra(EXTRA_TYPE) ?: "all"
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "From school"
        if (model.items.isEmpty()) model.filter = type
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                CompositionLocalProvider(LocalTopInset provides top) {
                    InboxScreen(model, showsHeader = true, lockedTitle = title, onClose = { finish() })
                }
            }
        }
    }
}
