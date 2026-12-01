package com.schoolx.schoolxmessenger.feature.parentside.dashboard

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.ImportantNotice
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.FragmentParentDashboardBinding
import com.schoolx.schoolxmessenger.databinding.ItemEmergencyCardBinding
import com.schoolx.schoolxmessenger.feature.auth.LoginActivity
import com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity
import com.schoolx.schoolxmessenger.feature.parentside.attendance.StudentAttendanceDetailActivity
import com.schoolx.schoolxmessenger.feature.parentside.modules.*
import kotlinx.coroutines.launch

class ParentDashboardFragment : Fragment() {

    private var _binding: FragmentParentDashboardBinding? = null
    private val binding get() = _binding!!
    private val viewModel: ParentDashboardViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentParentDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        StatusBarUtils.initStatusBar(requireActivity(), binding.dashboardTopBar, lightStatusBar = false)

        setupChildInfo()
        setupQuickActions()
        setupListeners()
        observeViewModel()
    }

    // [2026-12-01] tabs are kept now (not rebuilt): when the parent switched child on another tab, update this one
    private var shownChildId: String? = null
    override fun onResume() {
        super.onResume()
        val id = SessionManager.selectedChild?.studentId
        if (shownChildId != null && id != shownChildId) { setupChildInfo(); viewModel.loadDashboardData() }
    }

    private fun setupChildInfo() {
        shownChildId = SessionManager.selectedChild?.studentId
        val child = SessionManager.selectedChild
        // [2026-11-27] no sample names / numbers when a value is missing
        val childName = child?.name ?: "Your child"
        val std = child?.standardName ?: ""
        val sec = child?.sectionName ?: ""
        val roll = child?.rollNumber ?: "—"
        val adm = child?.admissionNumber ?: "—"
        val school = child?.schoolName ?: ""

        val formattedStdSec = buildString {
            val cleanStd = if (std.startsWith("Grade", ignoreCase = true) || std.startsWith("Class", ignoreCase = true)) {
                std
            } else if (std.isNotEmpty()) {
                "Grade $std"
            } else {
                "Student"
            }
            append(cleanStd)
            if (sec.isNotEmpty()) {
                append("-$sec")
            }
        }

        binding.tvSchoolNameHeader.text = school
        binding.tvViewingChild.text = "Viewing: $childName • $formattedStdSec"

        val initials = childName.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
        binding.tvHeroInitials.text = if (initials.isEmpty()) "ST" else initials
        binding.tvHeroChildName.text = childName
        binding.tvHeroGradePill.text = formattedStdSec
        binding.tvHeroRollAdm.text = "Roll: $roll • Adm: $adm"
        binding.tvHeroSchool.text = school
    }

    /** [2026-11-27] The Homework tab shows every homework (app + web) with done ticks. */
    private fun openHomeworkTab() {
        activity?.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.bottomNav)?.selectedItemId = R.id.nav_homework
    }

    private fun openFeed(type: String, title: String) {
        startActivity(com.schoolx.schoolxmessenger.feature.feed.ParentFeedActivity.intent(requireContext(), type, title))
    }

    private fun setupQuickActions() {
        val actions = listOf(
            ParentQuickActionItem("Messages", "School SMS & Broadcasts", R.drawable.ic_message, "New", ParentQuickActionType.MESSAGES),
            ParentQuickActionItem("Voice & Emergency", "Urgent audio broadcasts", R.drawable.ic_mic, "Alert", ParentQuickActionType.VOICE_EMERGENCY),
            ParentQuickActionItem("Notice Board", "Circulars & Advisories", R.drawable.ic_bell, "Latest", ParentQuickActionType.NOTICE_BOARD),
            ParentQuickActionItem("School Calendar", "Holidays, events & exams", R.drawable.ic_calendar, "Holidays", ParentQuickActionType.EVENTS), // [2026-11-27]
            ParentQuickActionItem("Homework", "Work with photos & files", R.drawable.ic_doc, "New", ParentQuickActionType.HOMEWORK),
            ParentQuickActionItem("Attendance", "Presence & Monthly Register", R.drawable.ic_check_circle, null, ParentQuickActionType.ATTENDANCE),
            ParentQuickActionItem("Time Table", "Daily Period Schedule", R.drawable.ic_calendar, "Today", ParentQuickActionType.TIME_TABLE),
            ParentQuickActionItem("Exam Time Table", "Exam dates & subjects", R.drawable.ic_doc, "Dates", ParentQuickActionType.EXAM_TIME_TABLE),
            ParentQuickActionItem("Exam Marks", "Subject scores & report card", R.drawable.ic_graduation_cap, "Results", ParentQuickActionType.EXAM_MARKS),
            ParentQuickActionItem("Leave Request", "Apply · see status", R.drawable.ic_calendar, "Apply", ParentQuickActionType.LEAVE_REQUEST) // [2026-11-28]
            // [2026-11-29] one menu only: the History tab inside Leave Request shows every request and its status
            // [2026-12-01] "Certificate Request" and "Question Paper" hidden: both screens had only hard-coded sample
            // data and no server (certificate requests were never sent to the school). Add them back once the backend exists.
        )

        val spanCount = if (resources.configuration.screenWidthDp >= 600) 4 else 2
        binding.rvQuickActions.layoutManager = GridLayoutManager(requireContext(), spanCount)
        binding.rvQuickActions.adapter = ParentQuickActionAdapter(actions) { action ->
            when (action.type) {
                // [2026-11-21] Each menu shows only its own kind of post (attachments open in-app, voice plays),
                // e.g. Notice Board shows only notices. Same posts as the "From school" tab.
                ParentQuickActionType.MESSAGES -> openFeed("message", "Messages")
                ParentQuickActionType.VOICE_EMERGENCY -> openFeed("voice", "Voice & Emergency")
                ParentQuickActionType.NOTICE_BOARD -> openFeed("notice", "Notice Board")
                // [2026-11-27] School calendar (holidays, events, exam days); Homework -> the Homework tab (app + web homework)
                ParentQuickActionType.EVENTS -> startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "calendar"))
                ParentQuickActionType.HOMEWORK -> openHomeworkTab()
                ParentQuickActionType.LEAVE_REQUEST -> startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "leave_apply"))
                ParentQuickActionType.LEAVE_HISTORY -> startActivity(com.schoolx.schoolxmessenger.feature.feed.StudentAppActivity.intent(requireContext(), "leave_history"))
                ParentQuickActionType.ATTENDANCE -> {
                    startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.childIntent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.FeedSession.studentId)) // [2026-11-21]
                }
                ParentQuickActionType.TIME_TABLE -> {
                    // [2026-11-25] Real class timetable from the school (StudentTimeTableActivity showed sample periods)
                    com.schoolx.schoolxmessenger.feature.feed.TimetableActivity.openForSelectedChild(requireContext())
                }
                ParentQuickActionType.EXAM_TIME_TABLE -> {
                    startActivity(Intent(requireContext(), StudentExamTimeTableActivity::class.java))
                }
                ParentQuickActionType.EXAM_MARKS -> {
                    startActivity(Intent(requireContext(), StudentExamMarksActivity::class.java))
                }
                ParentQuickActionType.CERTIFICATE_REQUEST -> {
                    startActivity(Intent(requireContext(), StudentCertificateRequestActivity::class.java))
                }
                ParentQuickActionType.QUESTION_PAPER -> {
                    startActivity(Intent(requireContext(), AiQuestionPaperActivity::class.java))
                }
            }
        }
    }

    private fun setupListeners() {
        binding.btnSwitchChild.setOnClickListener {
            val sheet = ChildSwitcherBottomSheet { selectedChild ->
                setupChildInfo()
                viewModel.loadDashboardData()
            }
            sheet.show(parentFragmentManager, "ChildSwitcher")
        }

        binding.boxAttendance.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.childIntent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.FeedSession.studentId)) // [2026-11-21]
        }

        binding.attendanceGlanceCard.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.AttendanceActivity.childIntent(requireContext(), com.schoolx.schoolxmessenger.feature.feed.FeedSession.studentId)) // [2026-11-21]
        }

        binding.boxHomework.setOnClickListener {
            (activity as? ParentMainActivity)?.selectTab(1)
        }

        binding.btnLogout.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Switch Account / Logout")
                .setMessage("Choose an option to switch your login role or log out of SchoolX:")
                .setPositiveButton("Switch Role") { _, _ ->
                    startActivity(Intent(requireContext(), com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity::class.java))
                }
                .setNeutralButton("Log Out") { _, _ ->
                    SessionManager.logout()
                    startActivity(Intent(requireContext(), com.schoolx.schoolxmessenger.feature.auth.LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    activity?.finish()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        binding.btnNotifications.setOnClickListener {
            (activity as? ParentMainActivity)?.selectTab(2)
        }
    }

    private fun observeViewModel() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.emergencyNotices.collect { notices ->
                renderEmergencyNotices(notices)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.attendanceGlance.collect { glance ->
                // [2026-11-27] the three boxes always show the real values; the glance card only once marked today
                binding.tvBoxAttendanceVal.text = glance.presenceRateText
                binding.tvBoxTodayStatusVal.text = glance.todayStatusText
                binding.tvBoxHomeworkVal.text = glance.homeworkDueText
                if (glance.isMarked) {
                    binding.attendanceGlanceCard.visibility = View.VISIBLE
                    binding.tvGlanceTitle.text = glance.title
                    binding.tvGlanceSub.text = glance.subtitle
                } else {
                    binding.attendanceGlanceCard.visibility = View.GONE
                }
            }
        }
    }

    private fun renderEmergencyNotices(notices: List<ImportantNotice>) {
        binding.emergencyCardsContainer.removeAllViews()
        if (notices.isEmpty()) {
            binding.emergencyCardsContainer.visibility = View.GONE
            return
        }

        binding.emergencyCardsContainer.visibility = View.VISIBLE
        for (notice in notices) {
            val itemBinding = ItemEmergencyCardBinding.inflate(layoutInflater, binding.emergencyCardsContainer, false)
            itemBinding.tvEmergencyTitle.text = notice.title
            itemBinding.tvEmergencySummary.text = notice.summary
            itemBinding.tvEmergencyFooter.text = "Posted: ${notice.dateText} • ${notice.postedBy}"

            if (!notice.audioUrl.isNullOrEmpty()) {
                itemBinding.voiceBarContainer.visibility = View.VISIBLE
                itemBinding.tvAudioDuration.text = "0:${notice.audioDurationSeconds}"
                var isPlaying = false
                itemBinding.btnPlayAudio.setOnClickListener {
                    isPlaying = !isPlaying
                    itemBinding.btnPlayAudio.setImageResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
                    Toast.makeText(requireContext(), if (isPlaying) "Playing audio broadcast..." else "Paused audio", Toast.LENGTH_SHORT).show()
                }
            } else {
                itemBinding.voiceBarContainer.visibility = View.GONE
            }

            itemBinding.btnDismissEmergency.setOnClickListener {
                viewModel.dismissEmergencyNotice(notice.id)
            }

            binding.emergencyCardsContainer.addView(itemBinding.root)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

