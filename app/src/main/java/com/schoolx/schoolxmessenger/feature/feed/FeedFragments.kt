package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] Fragments that put the Compose feed screens into the existing XML activities:
//  - StaffMessagesHubFragment -> Messages tab in SchoolMainActivity
//  - ParentFromSchoolFragment -> "From school" tab in ParentMainActivity
// The old screens stay reachable from an "Earlier messages / circulars" link, so nothing sent before this
// release disappears.

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.feature.parentside.circulars.ParentCircularsFragment
import com.schoolx.schoolxmessenger.feature.schoolside.messages.StaffMessagesActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Builds an InboxModel for the given audience (it takes a constructor argument, so it needs a factory). */
internal class InboxModelFactory(private val audience: InboxAudience) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = InboxModel(audience) as T
}

class StaffMessagesHubFragment : Fragment() {
    // [2026-11-21] Edge-to-edge: the common top bar draws its gradient behind the status bar (white icons)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
    }

    private val sentModel by lazy { ViewModelProvider(this)[SentHistoryModel::class.java] }
    private val inboxModel by lazy { ViewModelProvider(this, InboxModelFactory(InboxAudience.STAFF))[InboxModel::class.java] }
    private var toast by mutableStateOf<String?>(null)

    // After a successful send: show "Sent to 42" and reload the history so the new post is on top
    private val createLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            toast = result.data?.getStringExtra(FeedComposeActivity.EXTRA_RESULT_TEXT)
            sentModel.load()
            viewLifecycleOwner.lifecycleScope.launch { delay(2500); toast = null }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                SXTheme { androidx.compose.runtime.CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) {
                    StaffMessagesHub(
                        sent = sentModel,
                        inbox = inboxModel,
                        onCreate = { createLauncher.launch(FeedComposeActivity.intent(requireContext())) },
                        onOpenLegacy = { startActivity(Intent(requireContext(), StaffMessagesActivity::class.java)) },
                        toast = toast
                    )
                } }
            }
        }
}

class ParentFromSchoolFragment : Fragment() {
    // [2026-11-21] Edge-to-edge: the common top bar draws its gradient behind the status bar (white icons)
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
    }

    private val inboxModel by lazy { ViewModelProvider(this, InboxModelFactory(InboxAudience.PARENT))[InboxModel::class.java] }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                SXTheme { androidx.compose.runtime.CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) {
                    Column(Modifier.fillMaxSize().background(SX.canvas)) {
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { InboxScreen(inboxModel) }
                        LegacyLink("Earlier circulars") {
                            // Old circulars screen, pushed on top of this tab; system Back returns here
                            parentFragmentManager.beginTransaction()
                                .replace(R.id.fragmentContainer, ParentCircularsFragment())
                                .addToBackStack("earlier_circulars")
                                .commit()
                        }
                    }
                } }
            }
        }

    override fun onResume() {
        super.onResume()
        // The child can be switched on the Home tab; follow it here
        if (inboxModel.studentId != FeedSession.studentId) {
            inboxModel.studentId = FeedSession.studentId
            inboxModel.load()
        }
    }
}

// MARK: - [2026-11-21] Phase 2: Today home tabs

/** Opens a Today destination from either side's main activity. */
private fun Fragment.openToday(dest: TodayDestination) {
    val ctx = requireContext()
    fun start(cls: Class<*>) = startActivity(Intent(ctx, cls))
    fun selectTab(itemId: Int) {
        activity?.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)?.selectedItemId = itemId
    }
    when (dest) {
        // [2026-11-21] Quick create works like the Modules quick actions: the kind's own list, with Create at the bottom
        is TodayDestination.Create -> startActivity(StaffFeedActivity.intent(ctx, dest.kind))
        // [2026-11-21] New attendance screens (AttendanceScreens.kt). The class list shows marked / not marked for
        // every class with a report button per class, so both Today entries open it.
        TodayDestination.TakeAttendance, TodayDestination.AttendanceReport -> startActivity(AttendanceActivity.markIntent(ctx))
        TodayDestination.StudentLeaveApprovals -> start(com.schoolx.schoolxmessenger.feature.schoolside.leave.StudentLeaveApprovalActivity::class.java)
        TodayDestination.StaffLeaveApprovals -> startActivity(StaffLeaveApprovalActivity.intent(ctx)) // [2026-11-22]
        TodayDestination.StaffAttendance -> startActivity(StaffAttendanceReportActivity.intent(ctx)) // [2026-11-22]
        TodayDestination.Punch -> start(com.schoolx.schoolxmessenger.feature.schoolside.attendance.StaffBiometricAttendanceActivity::class.java)
        TodayDestination.Messages -> selectTab(R.id.nav_school_messages)
        TodayDestination.ChildAttendance -> startActivity(AttendanceActivity.childIntent(ctx, FeedSession.studentId))
        TodayDestination.Exams -> start(com.schoolx.schoolxmessenger.feature.parentside.modules.StudentExamTimeTableActivity::class.java)
        // [2026-11-27] Upcoming events / holidays and the header calendar button open the school calendar
        TodayDestination.Events, TodayDestination.Calendar -> startActivity(StudentAppActivity.intent(ctx, "calendar"))
        TodayDestination.HomeworkTab -> selectTab(R.id.nav_homework)
        TodayDestination.FromSchoolTab -> selectTab(R.id.nav_circulars)
        // Parents: "From school"; staff: the Messages tab (Sent / From management)
        TodayDestination.Notifications ->
            if (activity is com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity) selectTab(R.id.nav_circulars)
            else selectTab(R.id.nav_school_messages)
        // Same "Switch Account / Logout" dialog as the Modules dashboard
        TodayDestination.AccountMenu -> { val canSwitch = com.schoolx.schoolxmessenger.core.service.AuthNavigator.canSwitchLogin(); androidx.appcompat.app.AlertDialog.Builder(ctx)
            .setTitle(if (canSwitch) "Switch Account / Logout" else "Log out?")
            .setMessage(if (canSwitch) "Choose an option to switch your login role or log out of SchoolX:" else "You will need to sign in again to use SchoolX.")
            // [2026-12-16] "Switch login" only when this sign-in has another login to switch to
            .apply { if (canSwitch) setPositiveButton("Switch login") { _, _ ->
                startActivity(Intent(ctx, com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity::class.java))
            } }
            .setNeutralButton("Log Out") { _, _ ->
                com.schoolx.schoolxmessenger.core.service.SessionManager.logout()
                startActivity(Intent(ctx, com.schoolx.schoolxmessenger.feature.auth.LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                activity?.finish()
            }
            .setNegativeButton("Cancel", null)
            .show() }
    }
}

/**
 * [2026-11-21] Common top bar setup for every Compose tab: the screen starts at the very top (no padding),
 * the brand-gradient bar pads itself by the status-bar height (LocalTopInset), and the status-bar icons are white.
 */
internal fun Fragment.edgeToEdgeTop(view: View) {
    FeedSessionExpiry.appContext = requireContext().applicationContext
    view.setBackgroundColor(android.graphics.Color.parseColor("#F4F5FA"))
    view.setPadding(0, 0, 0, 0)
    com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(requireActivity(), null, lightStatusBar = false)
}

/** [2026-11-21] Run [reload] whenever a push arrives while this screen is visible (see FeedEvents). */
internal fun Fragment.reloadOnPush(reload: () -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            FeedEvents.pushReceived.collect { reload() }
        }
    }
}

/** Status-bar height in dp, the same value the existing XML screens pad their headers with. */
internal fun Fragment.statusBarTopDp(): androidx.compose.ui.unit.Dp {
    val px = com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.getSystemStatusBarHeight(requireActivity())
    return (px / resources.displayMetrics.density).dp
}

class StaffTodayFragment : Fragment() {
    private val model by lazy { ViewModelProvider(this)[StaffTodayModel::class.java] }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { SXTheme { androidx.compose.runtime.CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) { StaffTodayScreen(model) { openToday(it) } } } }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
        reloadOnPush { if (model.principal != null || model.teacher != null) model.load() }
    }

    // Coming back from attendance / leave / a new post: refresh the numbers
    override fun onResume() {
        super.onResume()
        if (model.principal != null || model.teacher != null) model.load()
    }
}

class ParentTodayFragment : Fragment() {
    private val model by lazy { ViewModelProvider(this)[ParentTodayModel::class.java] }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { SXTheme { androidx.compose.runtime.CompositionLocalProvider(LocalTopInset provides statusBarTopDp()) { ParentTodayScreen(model) { openToday(it) } } } }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        edgeToEdgeTop(view)
        // e.g. "Aarav is absent today": update the attendance card at once
        reloadOnPush { if (model.data != null) model.load() }
    }

    override fun onResume() {
        super.onResume()
        // The child may have been switched on the Modules tab
        if (model.studentId != FeedSession.studentId) { model.studentId = FeedSession.studentId; model.load() }
        else if (model.data != null) model.load()
    }
}
