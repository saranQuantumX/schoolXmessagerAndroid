package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] School side: one menu = one kind of post, like the student side. Notice Board shows the
// notices sent (by me, or the whole school for the principal / office), with seen counts, voice playback
// and attachments, and a "Create notice" button at the bottom.
//   StaffFeedActivity.intent(ctx, SXPostKind.NOTICE)

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class StaffFeedActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_KIND = "feed_kind"
        fun intent(ctx: Context, kind: SXPostKind): Intent = Intent(ctx, StaffFeedActivity::class.java).putExtra(EXTRA_KIND, kind.raw)

        fun title(kind: SXPostKind): String = when (kind) {
            SXPostKind.MESSAGE -> "Text messages"
            SXPostKind.VOICE -> "Voice messages"
            SXPostKind.NOTICE -> "Notice Board"
            SXPostKind.HOMEWORK -> "Homework"
            SXPostKind.FILES -> "Files"
            SXPostKind.EVENT -> "Events"
        }
    }

    private val model: SentHistoryModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        val kind = SXPostKind.from(intent.getStringExtra(EXTRA_KIND))
        if (model.items.isEmpty()) {
            model.filter = kind.raw
            // [2026-11-22] Everyone sees only what they sent themselves (principal included).
            model.wholeSchool = false
        }
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val create = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                    if (r.resultCode == RESULT_OK) model.load() // show the new post at once
                }
                CompositionLocalProvider(LocalTopInset provides top) {
                    Column(Modifier.fillMaxSize().background(SX.canvas)) {
                        SXTopBar(title(kind), if (FeedSession.isManager) "Sent by the school" else "Sent by you") {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { finish() },
                                contentAlignment = Alignment.Center
                            ) { Icon(Icons.Filled.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
                        }
                        Box(Modifier.weight(1f)) { SentHistoryScreen(model, canSeeWholeSchool = FeedSession.isManager, lockedType = true) }
                        SXPrimaryButton(
                            "Create ${kind.label.lowercase()}", Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), icon = Icons.Filled.Add
                        ) { create.launch(FeedComposeActivity.intent(this@StaffFeedActivity, kind)) }
                    }
                }
            }
        }
    }
}
