package com.schoolx.schoolxmessenger.feature.schoolside.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.FragmentSchoolProfileBinding
import com.schoolx.schoolxmessenger.feature.auth.LoginActivity
import com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity

class SchoolProfileFragment : Fragment() {

    private var _binding: FragmentSchoolProfileBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSchoolProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        StatusBarUtils.initStatusBar(requireActivity(), binding.headerView, lightStatusBar = false)

        val userDetails = SessionManager.userDetails
        val selectedId = SessionManager.selectedProfileId
        val selectedSchoolId = SessionManager.selectedSchoolId

        val staff = userDetails?.staffDetails?.firstOrNull {
            (!selectedId.isNullOrEmpty() && it.staffId == selectedId) ||
            (!selectedSchoolId.isNullOrEmpty() && it.schoolId == selectedSchoolId)
        } ?: userDetails?.staffDetails?.firstOrNull()

        val principalSchool = if (selectedId?.startsWith("principal_") == true || staff == null) {
            userDetails?.principalSchools?.firstOrNull {
                "principal_${it.schoolId}" == selectedId || it.schoolId == selectedSchoolId
            } ?: userDetails?.principalSchools?.firstOrNull()
        } else null

        val name = staff?.name ?: "Mrs. Anita Sharma"
        val role = if (principalSchool != null) "Principal" else (staff?.staffType ?: "Class Teacher")
        val school = principalSchool?.schoolName ?: staff?.schoolName ?: "St. Xavier International Academy"
        val empId = staff?.staffIdNumber ?: principalSchool?.schoolCode ?: "EMP-402"
        val priorityLabel = principalSchool?.priorityLabel ?: staff?.priorityLabel ?: "Faculty"
        val mobile = SessionManager.currentUser?.mobileNumber ?: SessionManager.savedMobileNumber ?: "" // [2026-12-01] no sample number

        binding.tvStaffName.text = name
        binding.tvStaffRole.text = "$role • $priorityLabel"
        binding.tvStaffSchoolName.text = "$school"
        binding.tvStaffEmpId.text = "Employee ID: $empId"
        binding.tvStaffMobile.text = "Registered Mobile: $mobile"

        val initials = name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
        binding.tvStaffInitials.text = if (initials.isEmpty()) "ST" else initials

        // [2026-12-16] only when this sign-in has another login to switch to
        binding.btnSwitchRole.visibility = if (com.schoolx.schoolxmessenger.core.service.AuthNavigator.canSwitchLogin()) View.VISIBLE else View.GONE
        binding.btnSwitchRole.setOnClickListener {
            startActivity(Intent(requireContext(), RoleSelectionActivity::class.java))
        }

        binding.btnStaffLogout.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Logout Confirmation")
                .setMessage("Are you sure you want to log out from SchoolX?")
                .setPositiveButton("Logout") { _, _ ->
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

