package com.schoolx.schoolxmessenger.feature.parentside.homework

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import com.schoolx.schoolxmessenger.feature.feed.LocalTopInset
import com.schoolx.schoolxmessenger.feature.feed.ParentHomeworkScreen
import com.schoolx.schoolxmessenger.feature.feed.SXTheme
import com.schoolx.schoolxmessenger.feature.feed.edgeToEdgeTop
import com.schoolx.schoolxmessenger.feature.feed.statusBarTopDp

/**
 * [2026-11-27] Homework tab. It showed sample homework; it now shows the child's real homework (from the staff app and
 * the web) with To do / Late / Done and a tick for "done" (ParentHomeworkScreen in StudentAppScreens.kt).
 * The tab is rebuilt each time it is opened (ParentMainActivity replaces the fragment), so the list is always fresh.
 */
class ParentHomeworkFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { SXTheme { CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) { ParentHomeworkScreen(onBack = null) } } }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
    }
}
