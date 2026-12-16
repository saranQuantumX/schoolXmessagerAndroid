package com.schoolx.schoolxmessenger.feature.parentside.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.FragmentParentProfileBinding
import com.schoolx.schoolxmessenger.feature.auth.LoginActivity

class ParentProfileFragment : Fragment() {

    private var _binding: FragmentParentProfileBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentParentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        StatusBarUtils.initStatusBar(requireActivity(), binding.profileHeaderView, lightStatusBar = false)

        val child = SessionManager.selectedChild
        val childName = child?.name ?: "Student" // [2026-12-01] no sample name
        val std = child?.standardName ?: "5"
        val sec = child?.sectionName ?: "A"
        val roll = child?.rollNumber ?: "01"
        val adm = child?.admissionNumber ?: "STU-2026-001"
        val school = child?.schoolName ?: "St. Xavier International Academy"
        val mobile = SessionManager.currentUser?.mobileNumber ?: SessionManager.savedMobileNumber ?: "" // [2026-12-01] no sample number

        binding.tvProfileStudentName.text = childName
        val cleanStd = if (std.startsWith("Grade", ignoreCase = true) || std.startsWith("Class", ignoreCase = true)) std else if (std.isNotEmpty()) "Grade $std" else "Student"
        val classSec = if (sec.isNotEmpty()) "$cleanStd - Section $sec" else cleanStd
        binding.tvProfileClass.text = classSec
        binding.tvProfileRollAdm.text = "Roll No: $roll • Admission No: $adm"
        binding.tvProfileSchoolName.text = "$school"
        binding.tvProfileParentMobile.text = "Registered Mobile: $mobile"

        val initials = childName.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
        binding.tvProfileInitials.text = if (initials.isEmpty()) "ST" else initials

        binding.btnProfileLogout.setOnClickListener {
            val canSwitch = com.schoolx.schoolxmessenger.core.service.AuthNavigator.canSwitchLogin()
            AlertDialog.Builder(requireContext())
                .setTitle(if (canSwitch) "Switch Account / Logout" else "Log out?")
                .setMessage(if (canSwitch) "Choose an option to switch your login role or log out of SchoolX:" else "You will need to sign in again to use SchoolX.")
                // [2026-12-16] "Switch login" only when this sign-in has another login to switch to
                .apply { if (canSwitch) setPositiveButton("Switch login") { _, _ ->
                    startActivity(Intent(requireContext(), com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity::class.java))
                } }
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
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

