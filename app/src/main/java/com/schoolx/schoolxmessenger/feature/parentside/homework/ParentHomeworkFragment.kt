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
 * [2026-12-01] The tab is kept between visits and refreshes quietly when it comes back (onResume -> refreshKey).
 */
class ParentHomeworkFragment : Fragment() {
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { SXTheme { CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) { ParentHomeworkScreen(onBack = null, refreshKey = resumes.intValue) } } }
        }

    // [2026-12-01] the tab is kept now (not rebuilt), so refresh quietly each time it comes back
    private val resumes = androidx.compose.runtime.mutableIntStateOf(0)
    private var firstResume = true
    override fun onResume() { super.onResume(); if (firstResume) firstResume = false else resumes.intValue++ }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
    }
}
