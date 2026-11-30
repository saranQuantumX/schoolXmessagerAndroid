package com.schoolx.schoolxmessenger.feature.schoolside.dashboard

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.repository.SchoolXRepository
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.DashboardData
import com.schoolx.schoolxmessenger.core.service.ImportantNotice
import com.schoolx.schoolxmessenger.core.service.MenuDetailDto
import com.schoolx.schoolxmessenger.core.service.SchoolStrengthDto
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.DialogEventPhotoViewerBinding
import com.schoolx.schoolxmessenger.databinding.FragmentDashboardBinding
import com.schoolx.schoolxmessenger.databinding.ItemQuickActionBinding
import com.schoolx.schoolxmessenger.feature.auth.LoginActivity
import com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity
import com.schoolx.schoolxmessenger.feature.parentside.modules.StudentExamMarksActivity
import com.schoolx.schoolxmessenger.feature.parentside.modules.StudentExamTimeTableActivity
import com.schoolx.schoolxmessenger.feature.schoolside.attendance.PrincipalStaffAttendanceActivity
import com.schoolx.schoolxmessenger.feature.schoolside.attendance.StaffBiometricAttendanceActivity
import com.schoolx.schoolxmessenger.feature.schoolside.leave.StaffLeaveRequestActivity
import com.schoolx.schoolxmessenger.feature.schoolside.leave.StudentLeaveApprovalActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SchoolQuickAction(
    val id: String,
    val title: String,
    val slug: String,
    val iconRes: Int,
    val colorHex: String
)

class SchoolDashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    private val repository = SchoolXRepository()

    private var isStrengthExpanded = false
    private var activeEmergencyNotice: ImportantNotice? = null
    private var allQuickActions = listOf<SchoolQuickAction>()
    private lateinit var quickActionAdapter: QuickActionGridAdapter

    private val isPrincipal: Boolean
        get() {
            val selectedProfileId = SessionManager.selectedProfileId ?: ""
            if (selectedProfileId.startsWith("principal_")) return true

            val staff = SessionManager.userDetails?.staffDetails?.firstOrNull {
                it.staffId == selectedProfileId || it.schoolId == SessionManager.selectedSchoolId
            }
            if (staff?.staffType?.equals("principal", ignoreCase = true) == true ||
                staff?.priorityType?.equals("p1", ignoreCase = true) == true ||
                staff?.roleName?.contains("principal", ignoreCase = true) == true
            ) {
                return true
            }

            val principalSchools = SessionManager.userDetails?.principalSchools
            if (!principalSchools.isNullOrEmpty()) {
                val hasStaffProfiles = SessionManager.userDetails?.staffDetails?.isNotEmpty() == true
                if (!hasStaffProfiles || principalSchools.any { "principal_${it.schoolId}" == selectedProfileId }) {
                    return true
                }
            }

            val role = SessionManager.currentUser?.role?.lowercase() ?: ""
            val userDetailsPrincipal = SessionManager.userDetails?.isPrincipal == true
            val priority = SessionManager.userDetails?.priorityType?.lowercase()
                ?: SessionManager.currentUser?.priorityType?.lowercase() ?: ""

            return userDetailsPrincipal || role == "principal" || priority == "p1" || priority == "p6"
        }

    private val isClassTeacher: Boolean
        get() {
            val selectedProfileId = SessionManager.selectedProfileId ?: ""
            val staff = SessionManager.userDetails?.staffDetails?.firstOrNull {
                it.staffId == selectedProfileId || it.schoolId == SessionManager.selectedSchoolId
            } ?: SessionManager.userDetails?.staffDetails?.firstOrNull()
            return staff?.isClassTeacher == true ||
                staff?.roleName?.contains("class teacher", ignoreCase = true) == true ||
                SessionManager.savedMobileNumber == "9876543223"
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        StatusBarUtils.initStatusBar(requireActivity(), binding.headerBlueBgView, lightStatusBar = false)

        updateHeaderUserInfo()
        setupMenuAndProfileClicks()
        setupEventBanner()
        setupPrincipalWidgets()
        setupStaffWidgets()
        setupStrengthToggle()
        setupQuickActionsGrid()
        setupSearchFilter()

        // [2026-11-29] the mic opens the new voice message composer (record or pick a file, emergency switch, schedule)
        binding.floatingMicButton.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.FeedComposeActivity.intent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.SXPostKind.VOICE))
        }

        // [2026-11-29] the bell opens the Messages tab (sent + from management), like the bell on Today
        binding.notificationButton.setOnClickListener {
            openTab(R.id.nav_school_messages)
        }

        binding.swipeRefreshLayout.setOnRefreshListener {
            fetchDashboardData()
        }

        parentFragmentManager.setFragmentResultListener("voice_announcement_posted", viewLifecycleOwner) { _, _ ->
            fetchDashboardData()
        }

        fetchDashboardData()
    }

    override fun onResume() {
        super.onResume()
        updateHeaderUserInfo()
    }

    private fun updateHeaderUserInfo() {
        val userDetails = SessionManager.userDetails
        val selectedId = SessionManager.selectedProfileId
        val selectedSchoolId = SessionManager.selectedSchoolId

        val staff = userDetails?.staffDetails?.firstOrNull {
            (!selectedId.isNullOrEmpty() && it.staffId == selectedId) ||
                (!selectedSchoolId.isNullOrEmpty() && it.schoolId == selectedSchoolId)
        } ?: userDetails?.staffDetails?.firstOrNull()

        val principalSchool = userDetails?.principalSchools?.firstOrNull {
            "principal_${it.schoolId}" == selectedId || it.schoolId == selectedSchoolId
        } ?: userDetails?.principalSchools?.firstOrNull()

        val staffName = staff?.name?.ifBlank { null }
            ?: if (isPrincipal) "Dr. K. S. Ramanathan" else "Mr. Karthik Raja"
        val schoolName = principalSchool?.schoolName?.ifBlank { null }
            ?: staff?.schoolName?.ifBlank { null }
            ?: SessionManager.currentUser?.institute?.name?.ifBlank { null }
            ?: getString(R.string.default_school_name)

        val roleSubtitle = if (isPrincipal) {
            "Principal • $schoolName"
        } else {
            "Std IX-A Class Teacher & Mathematics"
        }

        binding.schoolBrandLabel.text = schoolName
        binding.welcomeLabel.text = "Hello, $staffName"
        binding.roleSubLabel.text = roleSubtitle
    }

    private fun setupMenuAndProfileClicks() {
        val openRoleOrLogout = View.OnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Switch Account / Logout")
                .setMessage("Choose an option to switch your login role or log out of SchoolX:")
                .setPositiveButton("Switch Role") { _, _ ->
                    startActivity(Intent(requireContext(), RoleSelectionActivity::class.java))
                }
                .setNeutralButton("Log Out") { _, _ ->
                    SessionManager.logout()
                    startActivity(Intent(requireContext(), LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    activity?.finish()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.menuButton.setOnClickListener(openRoleOrLogout)
        binding.profileCard.setOnClickListener(openRoleOrLogout)
    }

    private fun setupEventBanner() {
        // Event Banner Explore click
        binding.sectionEventBanner.btnExploreEvent.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "calendar"))   // [2026-11-29] school calendar (old event list removed)
        }

        // View Photos click
        binding.sectionEventBanner.btnViewEventPhotos.setOnClickListener {
            showEventPhotoViewerDialog()
        }

        binding.sectionEventBanner.cardEventRoot.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "calendar"))   // [2026-11-29] school calendar (old event list removed)
        }

        // [2026-11-21] Staff Modules: no event banner; only the summary card above the menus
        if (!isPrincipal) {
            binding.sectionEventBanner.cardEventRoot.visibility = View.GONE
            showStaffSummaryCard()
        } else {
            // [2026-11-22] Principal Modules = School Strength + Quick Actions only
            binding.sectionEventBanner.cardEventRoot.visibility = View.GONE
            binding.sectionEmergency.cardEmergencyRoot.visibility = View.GONE
            binding.containerPrincipalWidgets.visibility = View.GONE
        }
    }

    /**
     * [2026-11-21] One live card for staff (feature/feed/StaffSummaryCard.kt): my attendance + leave balance,
     * late days -> apply regularization, student leave requests waiting, students below 75 %.
     * It hides itself when there's nothing to show.
     */
    private var staffSummaryView: androidx.compose.ui.platform.ComposeView? = null
    private fun showStaffSummaryCard() {
        val container = binding.containerStaffWidgets
        for (i in 0 until container.childCount) container.getChildAt(i).visibility = View.GONE // old sample widgets
        if (staffSummaryView == null || staffSummaryView?.parent == null) {
            staffSummaryView = androidx.compose.ui.platform.ComposeView(requireContext()).apply {
                setViewCompositionStrategy(androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    com.schoolx.schoolxmessenger.feature.feed.SXTheme {
                        com.schoolx.schoolxmessenger.feature.feed.StaffSummaryCard(
                            onStudentLeaves = { startActivity(Intent(requireContext(), StudentLeaveApprovalActivity::class.java)) },
                            onLowAttendance = { startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.reportIntent(requireContext())) },
                            onLeave = { startActivity(Intent(requireContext(), StaffLeaveRequestActivity::class.java)) }
                        )
                    }
                }
            }
            container.addView(staffSummaryView)
        }
        staffSummaryView?.visibility = View.VISIBLE
        container.visibility = View.VISIBLE
    }

    private fun showEventPhotoViewerDialog() {
        val dialogBinding = DialogEventPhotoViewerBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogBinding.root)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.btnClosePhotoViewer.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnDialogDismiss.setOnClickListener { dialog.dismiss() }
        dialogBinding.btnDialogExplore.setOnClickListener {
            dialog.dismiss()
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "calendar"))   // [2026-11-29] school calendar (old event list removed)
        }

        dialog.show()
    }

    private fun setupPrincipalWidgets() {
        // Staff Leave Approvals Widget Actions
        // [2026-11-22] Both open the principal's Staff Leave Approval screen (pending + history, each staff's year).
        binding.sectionPrincipalLeave.btnReviewApproveStaffLeave.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffLeaveApprovalActivity.intent(requireContext()))
        }

        binding.sectionPrincipalLeave.btnViewAllStaffLeaves.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffLeaveApprovalActivity.intent(requireContext()))
        }
    }

    private fun setupStaffWidgets() {
        // 1. My Leave Status: Apply Leave
        binding.sectionStaffLeave.btnApplyStaffLeave.setOnClickListener {
            startActivity(Intent(requireContext(), StaffLeaveRequestActivity::class.java).apply {
                putExtra(StaffLeaveRequestActivity.EXTRA_INITIAL_TAB, "apply")
            })
        }

        // 2. My Biometric Punch: Punch or Details
        binding.sectionStaffBiometric.btnPunchNowOrView.setOnClickListener {
            startActivity(Intent(requireContext(), StaffBiometricAttendanceActivity::class.java))
        }
        binding.sectionStaffBiometric.btnViewPunchHistory.setOnClickListener {
            startActivity(Intent(requireContext(), StaffBiometricAttendanceActivity::class.java))
        }

        // 3. Homework Status: Manage Homework
        binding.sectionStaffHomework.btnManageHomework.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffFeedActivity.intent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.SXPostKind.HOMEWORK))   // [2026-11-29] new homework list
        }
        binding.sectionStaffHomework.btnViewSubmissions.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffFeedActivity.intent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.SXPostKind.HOMEWORK))   // [2026-11-29] new homework list
        }

        // 4. Student Leave Requests: Review & Approve
        binding.sectionStaffStudentLeave.btnReviewApproveStudentLeave.setOnClickListener {
            startActivity(Intent(requireContext(), StudentLeaveApprovalActivity::class.java))
        }
        binding.sectionStaffStudentLeave.btnViewAllStudentLeaves.setOnClickListener {
            startActivity(Intent(requireContext(), StudentLeaveApprovalActivity::class.java))
        }
    }

    private fun setupStrengthToggle() {
        binding.sectionStrength.expandButton.setOnClickListener {
            isStrengthExpanded = !isStrengthExpanded
            binding.sectionStrength.expandedGridContainer.visibility = if (isStrengthExpanded) View.VISIBLE else View.GONE
            binding.sectionStrength.expandButton.text = if (isStrengthExpanded) "Hide Details  ˄" else "View Details  ˅"
        }
    }

    private fun setupQuickActionsGrid() {
        quickActionAdapter = QuickActionGridAdapter(emptyList())
        // [2026-11-21] Quick-create grid: 4 tiles a row on phones, 6 on tablets
        val spanCount = if (resources.configuration.screenWidthDp >= 600) 6 else 4
        binding.sectionActions.actionsRecyclerView.layoutManager = GridLayoutManager(requireContext(), spanCount)
        binding.sectionActions.actionsRecyclerView.adapter = quickActionAdapter
    }

    private fun setupSearchFilter() {
        binding.searchTextField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                filterQuickActions(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun filterQuickActions(query: String) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            allQuickActions
        } else {
            allQuickActions.filter { it.title.lowercase().contains(q) || it.slug.lowercase().contains(q) }
        }
        quickActionAdapter.update(filtered)
    }

    private fun fetchDashboardData() {
        lifecycleScope.launch {
            val schoolId = SessionManager.selectedSchoolId
            val emergencyLocal = repository.getEmergencyNotices()
            val result = repository.getDashboardDetails(schoolId)

            _binding?.let { b ->
                b.swipeRefreshLayout.isRefreshing = false
                result.fold(
                    onSuccess = { data -> applyDashboardData(data, emergencyLocal) },
                    onFailure = {
                        applyEmergencyAndBanner(emergencyLocal)
                        applyRoleWidgets(null)
                        applyStrength(null)
                        applyRoleQuickActions()
                    }
                )
            }
        }
    }

    private fun applyDashboardData(data: DashboardData, emergencyLocal: List<ImportantNotice>) {
        val apiNotices = data.importNotices.orEmpty().mapIndexed { idx, dto ->
            val isEmg = dto.status?.contains("emergency", ignoreCase = true) == true ||
                dto.type?.equals("EMERGENCY", ignoreCase = true) == true ||
                dto.type?.equals("VOICE", ignoreCase = true) == true
            ImportantNotice(
                id = dto.id ?: "notice_$idx",
                title = dto.title?.ifBlank { null } ?: "School Notice",
                summary = dto.description?.ifBlank { null } ?: "",
                dateText = dto.date ?: "",
                isEmergency = isEmg,
                category = dto.status?.ifBlank { null } ?: "Announcement",
                postedBy = dto.postedBy?.ifBlank { null } ?: "School Administration"
            )
        }

        val combinedNotices = mutableListOf<ImportantNotice>()
        combinedNotices.addAll(emergencyLocal)
        apiNotices.forEach { n ->
            if (combinedNotices.none { it.id == n.id || (it.title == n.title && it.summary == n.summary) }) {
                combinedNotices.add(n)
            }
        }

        applyEmergencyAndBanner(combinedNotices)
        applyRoleWidgets(data)
        applyStrength(data.schoolsStrength?.firstOrNull())
        applyRoleQuickActions()
    }

    private fun applyEmergencyAndBanner(notices: List<ImportantNotice>) {
        val todayEmergency = notices.firstOrNull { it.isEmergency }
        activeEmergencyNotice = todayEmergency
        // [2026-11-22] Principal Modules = School Strength + Quick Actions only (emergencies are on Today)
        if (isPrincipal) {
            binding.sectionEmergency.cardEmergencyRoot.visibility = View.GONE
            binding.sectionEventBanner.cardEventRoot.visibility = View.GONE
            return
        }

        if (todayEmergency != null) {
            // Display Emergency Alert Card, hide Event Banner
            binding.sectionEmergency.cardEmergencyRoot.visibility = View.VISIBLE
            binding.sectionEventBanner.cardEventRoot.visibility = View.GONE

            binding.sectionEmergency.tvEmergencyTitle.text = todayEmergency.title
            binding.sectionEmergency.tvEmergencyDesc.text = todayEmergency.summary
            binding.sectionEmergency.tvEmergencyDate.text = if (todayEmergency.dateText.isNotBlank()) todayEmergency.dateText else "Today"
            binding.sectionEmergency.tvEmergencyPostedBy.text = "By ${todayEmergency.postedBy}"

            val isVoiceAlert = todayEmergency.category.contains("voice", ignoreCase = true) ||
                todayEmergency.title.contains("voice", ignoreCase = true)
            if (isVoiceAlert) {
                binding.sectionEmergency.tvEmergencyBadge.text = "VOICE BROADCAST"
                binding.sectionEmergency.btnEmergencyAction.text = "Listen Broadcast ›"
                binding.sectionEmergency.btnEmergencyAction.setIconResource(R.drawable.ic_play)
                // [2026-11-29] the emergency voice plays on Today (top card); the old Voice Broadcast page is removed
                binding.sectionEmergency.btnEmergencyAction.setOnClickListener { openTab(R.id.nav_school_today) }
            } else {
                binding.sectionEmergency.tvEmergencyBadge.text = "EMERGENCY ALERT"
                binding.sectionEmergency.btnEmergencyAction.text = "Read Alert ›"
                binding.sectionEmergency.btnEmergencyAction.setIconResource(R.drawable.ic_doc)
                binding.sectionEmergency.btnEmergencyAction.setOnClickListener {
                    showNoticeDetailDialog(todayEmergency)
                }
            }
            binding.sectionEmergency.cardEmergencyRoot.setOnClickListener {
                if (isVoiceAlert) {
                    openTab(R.id.nav_school_today)
                } else {
                    showNoticeDetailDialog(todayEmergency)
                }
            }
        } else {
            // No Emergency -> Display Event Banner, hide Emergency Alert Card
            binding.sectionEmergency.cardEmergencyRoot.visibility = View.GONE
            // [2026-11-21] Staff Modules: no event banner at the top (the menus come first).
            binding.sectionEventBanner.cardEventRoot.visibility = if (isPrincipal) View.VISIBLE else View.GONE

            binding.sectionEventBanner.tvEventBadge.text = "SPORTS & ATHLETICS"
            binding.sectionEventBanner.tvEventDate.text = "28 Nov 2026"
            binding.sectionEventBanner.tvEventTitle.text = "Annual Sports Day 2026"
            binding.sectionEventBanner.tvEventDesc.text = "Track & field championships, relay races, and annual trophy ceremony."
            binding.sectionEventBanner.tvEventLocation.text = "Main Sports Ground • 09:00 AM"
        }
    }

    private fun showNoticeDetailDialog(notice: ImportantNotice) {
        AlertDialog.Builder(requireContext())
            .setTitle(notice.title)
            .setMessage("${notice.category} • ${notice.dateText}\nPosted by: ${notice.postedBy}\n\n${notice.summary}")
            .setPositiveButton("Close", null)
            .show()
    }

    private fun applyRoleWidgets(data: DashboardData?) {
        if (isPrincipal) {
            // [2026-11-22] Principal Modules = School Strength + Quick Actions only: the staff leave widget (sample
            // data) is hidden; staff leave is in the Staff Leave Approval menu and on Today.
            binding.containerPrincipalWidgets.visibility = View.GONE
            binding.containerStaffWidgets.visibility = View.GONE
            return

            // Bind Staff Leave Approvals Widget
            binding.sectionPrincipalLeave.tvPendingStaffName.text = "Mrs. Sangeetha M."
            binding.sectionPrincipalLeave.tvPendingStaffRole.text = "Mathematics Teacher • Std IX-A"
            binding.sectionPrincipalLeave.tvLeaveTypeAndDates.text = "Casual Leave • 20 Nov 2026 → 21 Nov 2026 (2 Days)"
            binding.sectionPrincipalLeave.tvLeaveReason.text = "Reason: Family function in hometown."
            binding.sectionPrincipalLeave.tvStaffLeaveBadge.text = "PENDING REVIEW"
        } else {
            // Staff Mode: Show Staff Widgets, hide Principal Widgets
            binding.containerPrincipalWidgets.visibility = View.GONE
            // [2026-11-21] Staff Modules: the old sample widgets (My leave status, Biometric status, Homework status,
            // Student leave requests) are replaced by one live summary card (biometric status is on Today).
            showStaffSummaryCard()
            return

            // 1. My Leave Status Widget
            binding.sectionStaffLeave.tvStaffLeaveAvailable.text = "24"
            binding.sectionStaffLeave.tvStaffLeaveApproved.text = "4"
            binding.sectionStaffLeave.tvStaffLeavePending.text = "1"

            // 2. Fetch live biometric status from API in background
            lifecycleScope.launch {
                try {
                    val res = withContext(Dispatchers.IO) {
                        ApiClient.api.getBiometricTodayStatus()
                    }
                    if (res.isSuccessful && res.body()?.status == true) {
                        val status = res.body()?.data?.firstOrNull()
                        if (status?.hasPunchedIn == true) {
                            val timeStr = status.punchInTimeFormatted ?: "08:45 AM"
                            binding.sectionStaffBiometric.tvBiometricStatusTitle.text = "Punched In at $timeStr"
                            binding.sectionStaffBiometric.tvBiometricShiftDetails.text = "Shift: 08:30 AM - 04:30 PM • Logged"
                            binding.sectionStaffBiometric.tvBiometricBadge.text = "PRESENT"
                            binding.sectionStaffBiometric.tvBiometricBadge.setTextColor(Color.parseColor("#047857"))
                            binding.sectionStaffBiometric.tvBiometricBadge.backgroundTintList =
                                ColorStateList.valueOf(Color.parseColor("#DEF7EC"))
                            binding.sectionStaffBiometric.btnPunchNowOrView.text = "View Punch Details ›"
                        } else {
                            binding.sectionStaffBiometric.tvBiometricStatusTitle.text = "Punch In Pending"
                            binding.sectionStaffBiometric.tvBiometricShiftDetails.text = "Shift: 08:30 AM - 04:30 PM"
                            binding.sectionStaffBiometric.tvBiometricBadge.text = "PENDING"
                            binding.sectionStaffBiometric.tvBiometricBadge.setTextColor(Color.parseColor("#B45309"))
                            binding.sectionStaffBiometric.tvBiometricBadge.backgroundTintList =
                                ColorStateList.valueOf(Color.parseColor("#FEF3C7"))
                            binding.sectionStaffBiometric.btnPunchNowOrView.text = "Punch Attendance ›"
                        }
                    } else {
                        setDefaultBiometricStatus()
                    }
                } catch (_: Exception) {
                    setDefaultBiometricStatus()
                }
            }

            // 3. Homework Status Widget
            binding.sectionStaffHomework.tvHomeworkSubjectClass.text = "MATHEMATICS • STD IX-A"
            binding.sectionStaffHomework.tvHomeworkTitle.text = "Chapter 4: Linear Equations Exercise 4.2"
            binding.sectionStaffHomework.tvHomeworkDueDate.text = "Due: Tomorrow 05:00 PM"
            binding.sectionStaffHomework.tvSubmissionCountLabel.text = "24 / 30 Students Submitted"
            binding.sectionStaffHomework.tvSubmissionPct.text = "80%"
            binding.sectionStaffHomework.progressHomeworkSubmissions.progress = 80

            // 4. Student Leave Requests Widget
            binding.sectionStaffStudentLeave.tvStudentName.text = "Swetha Mythili (Roll: 14)"
            binding.sectionStaffStudentLeave.tvStudentClassSec.text = "Class Std IX-A • General Section"
            binding.sectionStaffStudentLeave.tvStudentLeaveDates.text = "Sick Leave • 19 Nov 2026 → 20 Nov 2026 (2 Days)"
            binding.sectionStaffStudentLeave.tvStudentLeaveReason.text = "Reason: High fever and doctor advised 2 days rest."
            binding.sectionStaffStudentLeave.tvStudentLeaveBadge.text = "PENDING"
        }
    }

    private fun setDefaultBiometricStatus() {
        _binding?.let { b ->
            b.sectionStaffBiometric.tvBiometricStatusTitle.text = "Punched In at 08:45 AM"
            b.sectionStaffBiometric.tvBiometricShiftDetails.text = "Shift: 08:30 AM - 04:30 PM • 4h 15m logged"
            b.sectionStaffBiometric.tvBiometricBadge.text = "PRESENT"
            b.sectionStaffBiometric.tvBiometricBadge.setTextColor(Color.parseColor("#047857"))
            b.sectionStaffBiometric.tvBiometricBadge.backgroundTintList =
                ColorStateList.valueOf(Color.parseColor("#DEF7EC"))
            b.sectionStaffBiometric.btnPunchNowOrView.text = "Punch Attendance ›"
        }
    }

    private fun applyStrength(strength: SchoolStrengthDto?) {
        // [2026-11-22] Real counts of this school only (same as iOS). No sample numbers (1,248 / 680...):
        // when the dashboard can't load, "—" is shown.
        val boys = strength?.totalBoys?.toIntOrNull()
        val girls = strength?.totalGirl?.toIntOrNull()
        val maleStaff = strength?.maleStaff?.toIntOrNull()
        val femaleStaff = strength?.femaleStaff?.toIntOrNull()
        val totalStudents = strength?.totalSchoolStrength?.toIntOrNull()
        // percentages of everyone in the school (students / staff without a gender count in the total)
        val totalStaff = strength?.totalStaff?.toIntOrNull() ?: ((maleStaff ?: 0) + (femaleStaff ?: 0))

        binding.sectionStrength.totalLabel.text = totalStudents?.toString() ?: "—"
        binding.sectionStrength.boysLabel.text = boys?.toString() ?: "—"
        binding.sectionStrength.girlsLabel.text = girls?.toString() ?: "—"
        binding.sectionStrength.maleStaffLabel.text = maleStaff?.toString() ?: "—"
        binding.sectionStrength.femaleStaffLabel.text = femaleStaff?.toString() ?: "—"

        fun pct(part: Int?, whole: Int?, of: String) = if (part != null && whole != null && whole > 0) "${part * 100 / whole}% of $of" else ""
        binding.sectionStrength.boysPctLabel.text = pct(boys, totalStudents, "students")
        binding.sectionStrength.girlsPctLabel.text = pct(girls, totalStudents, "students")
        binding.sectionStrength.maleStaffPctLabel.text = pct(maleStaff, totalStaff, "staff")
        binding.sectionStrength.femaleStaffPctLabel.text = pct(femaleStaff, totalStaff, "staff")
    }

    private fun applyRoleQuickActions() {
        val actions = mutableListOf<SchoolQuickAction>()

        if (isPrincipal) {
            // Principal Quick Actions Grid
            actions.add(SchoolQuickAction("mnu001", "Emergency Voice Message", "emergency_voice_message", R.drawable.ic_mic, "#DC2626"))
            actions.add(SchoolQuickAction("mnu005", "Text Message", "text_message", R.drawable.ic_message, "#2563EB"))
            actions.add(SchoolQuickAction("mnu004", "Event", "event", R.drawable.ic_calendar, "#7C3AED"))
            actions.add(SchoolQuickAction("mnu015", "Biometric Attendance", "biometric_attendance", R.drawable.ic_check_circle, "#0D9488"))
            // [2026-11-22] Staff attendance report: today / yesterday / any date, per staff month
            actions.add(SchoolQuickAction("mnu019", "Staff Attendance Report", "staff_attendance_report", R.drawable.ic_people, "#0F766E"))
            actions.add(SchoolQuickAction("mnu016", "Staff Leave Approval", "staff_leave_approve", R.drawable.ic_person, "#D97706"))
            actions.add(SchoolQuickAction("mnu003", "Notice Board", "notice_board", R.drawable.ic_bell, "#EA580C"))
            // [2026-11-25] Timetable: classes right now, cover for leave, full school timetable
            actions.add(SchoolQuickAction("mnu024", "Timetable", "timetable", R.drawable.ic_calendar, "#4F46E5"))
            actions.add(SchoolQuickAction("mnu017", "School Strength", "school_strength", R.drawable.ic_people, "#0284C7"))
            actions.add(SchoolQuickAction("mnu002", "Homework", "homework", R.drawable.ic_doc, "#4F46E5"))

            // Plus (if Principal is also a class teacher / administrative reporting):
            if (isClassTeacher || isPrincipal) {
                actions.add(SchoolQuickAction("mnu008", "Student Attendance Marking", "student_attendance_marking", R.drawable.ic_check_circle, "#059669"))
                actions.add(SchoolQuickAction("mnu018", "Staff Biometric Report", "staff_attendance_details", R.drawable.ic_people, "#10B981"))
                actions.add(SchoolQuickAction("mnu019", "Add Exam", "add_exam", R.drawable.ic_school, "#9333EA"))
                actions.add(SchoolQuickAction("mnu020", "Create Exam Timetable", "create_exam_timetable", R.drawable.ic_calendar, "#6366F1"))
                actions.add(SchoolQuickAction("mnu009", "Student Reports", "student_report", R.drawable.ic_doc, "#0891B2"))
            }
        } else {
            // Staff Quick Actions Grid
            actions.add(SchoolQuickAction("mnu001", "Emergency Voice Message", "emergency_voice_message", R.drawable.ic_mic, "#DC2626"))
            actions.add(SchoolQuickAction("mnu005", "Text Message", "text_message", R.drawable.ic_message, "#2563EB"))
            actions.add(SchoolQuickAction("mnu004", "Event", "event", R.drawable.ic_calendar, "#7C3AED"))
            actions.add(SchoolQuickAction("mnu015", "Biometric Attendance", "biometric_attendance", R.drawable.ic_check_circle, "#0D9488"))
            actions.add(SchoolQuickAction("mnu021", "Student Leave Approve", "student_leave_approve", R.drawable.ic_person, "#E11D48"))
            actions.add(SchoolQuickAction("mnu003", "Notice Board", "notice_board", R.drawable.ic_bell, "#EA580C"))
            // [2026-11-25] Timetable: my classes today, "I'm in class", swap a period
            actions.add(SchoolQuickAction("mnu024", "Timetable", "timetable", R.drawable.ic_calendar, "#4F46E5"))
            actions.add(SchoolQuickAction("mnu002", "Homework", "homework", R.drawable.ic_doc, "#4F46E5"))
            actions.add(SchoolQuickAction("mnu008", "Student Attendance Marking", "student_attendance_marking", R.drawable.ic_check_circle, "#059669"))
            actions.add(SchoolQuickAction("mnu019", "Add Exam", "add_exam", R.drawable.ic_school, "#9333EA"))
            actions.add(SchoolQuickAction("mnu022", "Add Exam Marks", "add_exam_marks", R.drawable.ic_doc, "#0284C7"))
            actions.add(SchoolQuickAction("mnu023", "Staff Leave Request", "staff_leave_request", R.drawable.ic_person, "#D97706"))
        }

        allQuickActions = actions
        filterQuickActions(binding.searchTextField.text?.toString() ?: "")
    }

    private fun handleMenuClick(action: SchoolQuickAction) {
        when (action.slug.lowercase()) {
            // [2026-11-21] Message / Voice / Notice / Homework / Event open the same new create flow as Today's
            // "Quick create" (recipients are chosen on the next step; history is in the Messages tab).
            "emergency_voice_message", "voice_broadcast" -> openCreate(com.schoolx.schoolxmessenger.feature.feed.SXPostKind.VOICE)
            "text_message" -> openCreate(com.schoolx.schoolxmessenger.feature.feed.SXPostKind.MESSAGE)
            "event" -> openCreate(com.schoolx.schoolxmessenger.feature.feed.SXPostKind.EVENT)
            // [2026-11-22] Principal: Staff Attendance Report (present / late / OD / leave / absent)
            // [2026-11-25] Timetable (not the exam timetable): principal -> classes right now; teacher -> my classes today
            "timetable", "time_table" -> startActivity(
                if (isPrincipal) com.schoolx.schoolxmessenger.feature.feed.TimetableActivity.principal(requireContext())
                else com.schoolx.schoolxmessenger.feature.feed.TimetableActivity.teacher(requireContext())
            )
            "staff_attendance_report" -> startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffAttendanceReportActivity.intent(requireContext()))
            "biometric_attendance", "biometric" -> {
                val target = if (isPrincipal) PrincipalStaffAttendanceActivity::class.java else StaffBiometricAttendanceActivity::class.java
                startActivity(Intent(requireContext(), target))
            }
            "staff_leave_approve" -> {
                // [2026-11-22] Principal: Staff Leave Approval (every request + each staff member's leave year)
                startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffLeaveApprovalActivity.intent(requireContext()))
            }
            "staff_leave_request", "leave_request", "staff_leave" -> {
                startActivity(Intent(requireContext(), StaffLeaveRequestActivity::class.java).apply {
                    putExtra(StaffLeaveRequestActivity.EXTRA_INITIAL_TAB, "apply")
                })
            }
            "student_leave_approve", "student_leave" -> {
                startActivity(Intent(requireContext(), StudentLeaveApprovalActivity::class.java))
            }
            "notice_board", "notice", "circular", "noticeboard" -> openCreate(com.schoolx.schoolxmessenger.feature.feed.SXPostKind.NOTICE)
            "school_strength" -> {
                // Expand and smooth scroll to school strength card
                if (!isStrengthExpanded) {
                    isStrengthExpanded = true
                    binding.sectionStrength.expandedGridContainer.visibility = View.VISIBLE
                    binding.sectionStrength.expandButton.text = "Hide Details  ˄"
                }
                binding.nestedScrollView.smoothScrollTo(0, binding.sectionStrength.root.top)
            }
            "homework", "assignment" -> openCreate(com.schoolx.schoolxmessenger.feature.feed.SXPostKind.HOMEWORK)
            "student_attendance_marking" -> {
                // [2026-11-21] New attendance screens (feature/feed/AttendanceScreens.kt)
                startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.markIntent(requireContext()))
            }
            "staff_attendance_details", "staff_biometric_report" -> {
                // [2026-11-22] Principal gets the new report (late vs shift start, OD / leave / absent separate)
                if (isPrincipal) startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffAttendanceReportActivity.intent(requireContext()))
                else startActivity(Intent(requireContext(), PrincipalStaffAttendanceActivity::class.java))
            }
            "add_exam", "create_exam_timetable" -> {
                startActivity(Intent(requireContext(), StudentExamTimeTableActivity::class.java))
            }
            "add_exam_marks" -> {
                startActivity(Intent(requireContext(), StudentExamMarksActivity::class.java))
            }
            "student_report", "absentees_report" -> {
                startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.reportIntent(requireContext()))
            }
            else -> {
                AlertDialog.Builder(requireContext())
                    .setTitle(action.title)
                    .setMessage("This feature is under development.")
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
    }

    // [2026-11-21] Each Modules menu opens its own list (e.g. Notice Board = the notices sent, with seen counts),
    // like the student side, with a "Create" button at the bottom. Today's Quick create still opens Create directly.
    private fun openCreate(kind: com.schoolx.schoolxmessenger.feature.feed.SXPostKind) {
        startActivity(com.schoolx.schoolxmessenger.feature.feed.StaffFeedActivity.intent(requireContext(), kind))
    }

    private inner class QuickActionGridAdapter(private var items: List<SchoolQuickAction>) :
        RecyclerView.Adapter<QuickActionGridAdapter.ViewHolder>() {

        fun update(list: List<SchoolQuickAction>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val itemBinding = ItemQuickActionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(items[position])
        override fun getItemCount() = items.size

        inner class ViewHolder(val itemBinding: ItemQuickActionBinding) : RecyclerView.ViewHolder(itemBinding.root) {
            fun bind(item: SchoolQuickAction) {
                itemBinding.titleLabel.text = item.title
                itemBinding.iconImageView.setImageResource(item.iconRes)
                // Uniform Quick-create colours (set in item_quick_action.xml); the per-menu colour is not used
                itemBinding.root.setOnClickListener { handleMenuClick(item) }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        staffSummaryView = null // a new card is added to the next view
        _binding = null
    }

    /** [2026-11-29] select a tab of the school bottom bar */
    private fun openTab(itemId: Int) {
        activity?.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)?.selectedItemId = itemId
    }
}
