package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.ChildDetail
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityRoleSelectionBinding
import com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity
import com.schoolx.schoolxmessenger.feature.schoolside.SchoolMainActivity
import java.util.UUID

class RoleSelectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRoleSelectionBinding
    private lateinit var adapter: RoleCardAdapter

    private val allProfiles = mutableListOf<RoleProfile>()
    private var currentRole: RoleType = RoleType.TEACHING
    private var selectedProfileId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRoleSelectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        ViewCompat.setOnApplyWindowInsetsListener(binding.continueButton) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val params = v.layoutParams as? ViewGroup.MarginLayoutParams
            if (params != null) {
                params.bottomMargin = (20 * resources.displayMetrics.density).toInt() + insets.bottom
                v.layoutParams = params
            }
            windowInsets
        }

        applyBrand()
        setupRecyclerView()
        loadProfiles()
        updateSegmentUI()
        setupListeners()
    }

    /** [2026-11-23] White-label: app name + school logo in the header and the big circle (SchoolX cap / person otherwise). */
    private fun applyBrand() {
        val bt = com.schoolx.schoolxmessenger.core.theme.BrandTheme
        binding.schoolXBrand.text = bt.appName
        val logo = bt.logo ?: return
        (binding.customIconBase.getChildAt(0) as? android.widget.ImageView)?.apply {
            imageTintList = null; setImageBitmap(logo); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        binding.customIconBase.setCardBackgroundColor(Color.WHITE)
        (binding.coverImageView.getChildAt(0) as? android.widget.ImageView)?.apply {
            imageTintList = null; setImageBitmap(logo); scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            layoutParams = layoutParams.apply { val px = (84 * resources.displayMetrics.density).toInt(); width = px; height = px }
        }
        binding.coverImageView.setCardBackgroundColor(Color.WHITE)
    }

    private fun setupRecyclerView() {
        adapter = RoleCardAdapter(
            items = emptyList(),
            selectedIndex = -1
        ) { profile, _ ->
            selectedProfileId = profile.id
            updateContinueButton(true)
            if (currentRole == RoleType.TEACHING) {
                val staffTitle = getStaffRoleTitle()
                binding.teachingStaffButton.text = staffTitle
                binding.roleSubtitleLabel.text = "Login as $staffTitle"
            }
        }
        binding.roleRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.roleRecyclerView.adapter = adapter
    }

    private fun loadProfiles() {
        allProfiles.clear()
        val userDetails = SessionManager.userDetails

        if (userDetails != null) {
            // 1. Staff Profiles (matching iOS RoleSelectionViewModel.loadProfiles)
            userDetails.staffDetails?.forEach { staff ->
                val id = staff.staffId ?: UUID.randomUUID().toString()
                val name = (staff.name ?: "Staff").trim()
                val isPrincipal = staff.staffType?.equals("principal", ignoreCase = true) == true ||
                    staff.priorityType?.equals("p1", ignoreCase = true) == true
                val customRole = staff.roleName?.trim()?.ifEmpty { null }
                val roleTitle = customRole ?: if (isPrincipal) {
                    "Principal"
                } else {
                    (staff.staffType ?: "Teaching").replaceFirstChar { it.uppercase() }
                }
                val staffIdNum = if (staff.staffIdNumber.isNullOrEmpty()) null else "ID: ${staff.staffIdNumber}"
                val schoolName = (staff.schoolName ?: "").trim()
                val footer = customRole ?: if (isPrincipal) "Principal (P1)" else (staff.priorityLabel ?: "Teaching Staff")

                allProfiles.add(
                    RoleProfile(
                        id = id,
                        type = RoleType.TEACHING,
                        name = name,
                        subtext1 = roleTitle,
                        subtext2 = staffIdNum,
                        schoolName = schoolName,
                        footerText = footer,
                        token = staff.accessToken,
                        schoolId = staff.schoolId,
                        rawStaff = staff
                    )
                )
            }

            // 2. Principal Schools (multi-school principal support)
            userDetails.principalSchools?.forEach { ps ->
                val schoolId = ps.schoolId
                if (!schoolId.isNullOrEmpty() && allProfiles.none { it.schoolId == schoolId }) {
                    val id = "principal_$schoolId"
                    val defaultName = userDetails.staffDetails?.firstOrNull()?.name ?: "Principal"
                    val schoolName = (ps.schoolName ?: "School").trim()
                    val codeText = if (ps.schoolCode.isNullOrEmpty()) null else "Code: ${ps.schoolCode}"
                    val footer = ps.priorityLabel ?: "Principal (P1)"
                    val token = ps.accessToken ?: SessionManager.accessToken

                    allProfiles.add(
                        RoleProfile(
                            id = id,
                            type = RoleType.TEACHING,
                            name = defaultName,
                            subtext1 = "Principal",
                            subtext2 = codeText,
                            schoolName = schoolName,
                            footerText = footer,
                            token = token,
                            schoolId = schoolId
                        )
                    )
                }
            }

            // 3. Student / Parent Profiles
            userDetails.childDetails?.forEach { child ->
                val id = child.studentId ?: UUID.randomUUID().toString()
                val name = (child.name ?: "Student").trim()
                val std = child.standardName?.trim() ?: ""
                val sec = child.sectionName?.trim() ?: ""
                val standardSec = buildString {
                    val cleanStd = when {
                        std.startsWith("Class ", ignoreCase = true) || std.startsWith("Grade ", ignoreCase = true) -> std
                        std.isNotEmpty() -> "Grade $std"
                        else -> ""
                    }
                    if (cleanStd.isNotEmpty()) {
                        append(cleanStd)
                    }
                    if (sec.isNotEmpty()) {
                        if (isNotEmpty()) append(" - Sec $sec") else append("Sec $sec")
                    }
                    if (isEmpty()) append("Student")
                }

                val sub2 = when {
                    !child.admissionNumber.isNullOrEmpty() -> "Admission No: ${child.admissionNumber}"
                    !child.rollNumber.isNullOrEmpty() -> "Roll No: ${child.rollNumber}"
                    else -> null
                }

                val schoolName = (child.schoolName ?: "").trim()
                val footer = child.priorityLabel ?: "Students / Parents"

                allProfiles.add(
                    RoleProfile(
                        id = id,
                        type = RoleType.STUDENT,
                        name = name,
                        subtext1 = standardSec,
                        subtext2 = sub2,
                        schoolName = schoolName,
                        footerText = footer,
                        token = child.accessToken,
                        schoolId = child.schoolId,
                        rawChild = child
                    )
                )
            }
        }

        // Fallback to mock profiles ONLY if zero profiles found in session (matches iOS lines 138-177)
        if (allProfiles.isEmpty()) {
            allProfiles.addAll(
                listOf(
                    RoleProfile(
                        id = "t1",
                        type = RoleType.TEACHING,
                        name = "SARANRAJ SHANMUGAM",
                        subtext1 = "கலியச்சி பிள்ளைமெட்ரிக்",
                        subtext2 = "சோதனை டெமோ",
                        schoolName = "SAVYASASY BIOMETRIC TESTING DEMO",
                        footerText = "Teaching Staff"
                    ),
                    RoleProfile(
                        id = "t2",
                        type = RoleType.TEACHING,
                        name = "KARTHIK M",
                        subtext1 = "Senior Faculty",
                        subtext2 = "Computer Science",
                        schoolName = "VAGGYSVARI VIDALAYA SR. SEC. SCHOOL",
                        footerText = "Teaching Staff"
                    ),
                    RoleProfile(
                        id = "s1",
                        type = RoleType.STUDENT,
                        name = "Kavya Shanmugam",
                        subtext1 = "Class 5 - Sec A",
                        subtext2 = "Roll No: 05 • Adm No: ADM5012",
                        schoolName = "Oakridge International Global School",
                        footerText = "5th Grade (Child 1)"
                    ),
                    RoleProfile(
                        id = "s2",
                        type = RoleType.STUDENT,
                        name = "Rohan Shanmugam",
                        subtext1 = "Class 10 - Sec B",
                        subtext2 = "Roll No: 24 • Adm No: ADM10045",
                        schoolName = "Oakridge International Global School",
                        footerText = "10th Grade (Child 2)"
                    )
                )
            )
        }

        // Auto-select role tab that has available profiles (matches iOS lines 181-190)
        val hasTeaching = hasTeachingProfiles()
        val hasStudents = hasStudentProfiles()
        currentRole = when {
            isStaffDetailsEmpty() && hasStudents -> RoleType.STUDENT
            !hasTeaching && hasStudents -> RoleType.STUDENT
            allProfiles.none { it.type == currentRole } -> allProfiles.firstOrNull()?.type ?: RoleType.TEACHING
            else -> currentRole
        }
    }

    private fun hasTeachingProfiles(): Boolean = allProfiles.any { it.type == RoleType.TEACHING }

    private fun hasStudentProfiles(): Boolean = allProfiles.any { it.type == RoleType.STUDENT }

    private fun isStaffDetailsEmpty(): Boolean {
        val userDetails = SessionManager.userDetails
        return if (userDetails != null) {
            userDetails.staffDetails.isNullOrEmpty() && userDetails.principalSchools.isNullOrEmpty()
        } else {
            !hasTeachingProfiles()
        }
    }

    private fun getStaffRoleTitle(): String {
        // If a specific teaching profile is selected, prioritize its role title
        val selected = allProfiles.firstOrNull { it.id == selectedProfileId && it.type == RoleType.TEACHING }
        if (selected != null && selected.subtext1.isNotBlank()) {
            return selected.subtext1
        }
        // Otherwise, check if any staff profile has a custom roleName
        val userDetails = SessionManager.userDetails
        userDetails?.staffDetails?.forEach { staff ->
            val r = staff.roleName?.trim()
            if (!r.isNullOrEmpty()) {
                return r
            }
        }
        if (!userDetails?.principalSchools.isNullOrEmpty()) {
            return "Principal"
        }
        return getString(R.string.role_teaching_tab)
    }

    private fun updateSegmentUI() {
        val textSecondary = com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(ContextCompat.getColor(this, R.color.textSecondary))
        val hasStaff = hasTeachingProfiles() && !isStaffDetailsEmpty()
        val hasStudents = hasStudentProfiles()
        val staffRoleTitle = getStaffRoleTitle()
        binding.teachingStaffButton.text = staffRoleTitle

        if (!hasStaff && hasStudents) {
            // Staff details empty: show only Student/Parent tab
            binding.teachingStaffButton.visibility = View.GONE
            binding.studentParentButton.visibility = View.VISIBLE
            binding.studentParentButton.setBackgroundResource(R.drawable.bg_segment_selected)
            binding.studentParentButton.setTextColor(Color.WHITE)
            binding.segmentCardContainer.visibility = View.VISIBLE
            binding.roleSubtitleLabel.text = "Select your child's profile to continue"
            currentRole = RoleType.STUDENT
        } else if (hasStaff && !hasStudents) {
            // No student profiles: show only Teaching Staff tab
            binding.studentParentButton.visibility = View.GONE
            binding.teachingStaffButton.visibility = View.VISIBLE
            binding.teachingStaffButton.setBackgroundResource(R.drawable.bg_segment_selected)
            binding.teachingStaffButton.setTextColor(Color.WHITE)
            binding.segmentCardContainer.visibility = View.VISIBLE
            binding.roleSubtitleLabel.text = "Login as $staffRoleTitle"
            currentRole = RoleType.TEACHING
        } else {
            // Both tabs available
            binding.teachingStaffButton.visibility = View.VISIBLE
            binding.studentParentButton.visibility = View.VISIBLE
            binding.segmentCardContainer.visibility = View.VISIBLE

            if (currentRole == RoleType.TEACHING) {
                binding.teachingStaffButton.setBackgroundResource(R.drawable.bg_segment_selected)
                binding.teachingStaffButton.setTextColor(Color.WHITE)
                binding.studentParentButton.setBackgroundColor(Color.TRANSPARENT)
                binding.studentParentButton.setTextColor(textSecondary)
                binding.roleSubtitleLabel.text = "Login as $staffRoleTitle"
            } else {
                binding.studentParentButton.setBackgroundResource(R.drawable.bg_segment_selected)
                binding.studentParentButton.setTextColor(Color.WHITE)
                binding.teachingStaffButton.setBackgroundColor(Color.TRANSPARENT)
                binding.teachingStaffButton.setTextColor(textSecondary)
                binding.roleSubtitleLabel.text = "Login as Student / Parent"
            }
        }

        val visibleProfiles = allProfiles.filter { it.type == currentRole }
        val selectedIdx = visibleProfiles.indexOfFirst { it.id == selectedProfileId }
        adapter.updateItems(visibleProfiles, defaultIndex = selectedIdx)
        updateContinueButton(selectedIdx != -1)
    }

    private fun updateContinueButton(enabled: Boolean) {
        binding.continueButton.isEnabled = enabled
        if (enabled) {
            binding.continueButton.backgroundTintList = ColorStateList.valueOf(
                com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(ContextCompat.getColor(this, R.color.primaryColor))
            )
            binding.continueButton.setTextColor(Color.WHITE)
        } else {
            binding.continueButton.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E5E5E5"))
            binding.continueButton.setTextColor(Color.parseColor("#9CA3AF"))
        }
    }

    private fun setupListeners() {
        binding.teachingStaffButton.setOnClickListener {
            if (currentRole != RoleType.TEACHING) {
                currentRole = RoleType.TEACHING
                selectedProfileId = null
                updateSegmentUI()
            }
        }

        binding.studentParentButton.setOnClickListener {
            if (currentRole != RoleType.STUDENT) {
                currentRole = RoleType.STUDENT
                selectedProfileId = null
                updateSegmentUI()
            }
        }

        binding.continueButton.setOnClickListener {
            val selected = adapter.getSelectedItem() ?: return@setOnClickListener
            applySelectedProfile(selected)
            val targetIntent = if (selected.type == RoleType.STUDENT) {
                Intent(this, ParentMainActivity::class.java)
            } else {
                Intent(this, SchoolMainActivity::class.java)
            }
            targetIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(targetIntent)
            finish()
        }

        binding.logoutButton.setOnClickListener {
            SessionManager.logout()
            startActivity(Intent(this, CountryListActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            })
            finish()
        }
    }

    private fun applySelectedProfile(profile: RoleProfile) {
        if (!profile.token.isNullOrEmpty()) {
            SessionManager.selectedRoleToken = profile.token
        }
        if (!profile.schoolId.isNullOrEmpty()) {
            SessionManager.selectedSchoolId = profile.schoolId
        }
        SessionManager.selectedProfileId = profile.id
        SessionManager.selectedRoleType = if (profile.type == RoleType.STUDENT) "student" else "teaching"

        if (profile.type == RoleType.STUDENT) {
            val apiChild = SessionManager.userDetails?.childDetails?.firstOrNull { (it.studentId ?: "") == profile.id }
                ?: profile.rawChild
            if (apiChild != null) {
                SessionManager.selectChild(apiChild)
            } else {
                val fallbackChild = ChildDetail(
                    studentId = profile.id,
                    name = profile.name,
                    priorityType = "p4",
                    priorityLabel = "Students / Parents",
                    rollNumber = profile.subtext2?.split("•")?.firstOrNull()?.replace("Roll No:", "")?.trim(),
                    admissionNumber = profile.subtext2?.split("•")?.lastOrNull()?.replace("Adm No:", "")?.trim(),
                    standardName = profile.subtext1.replace("Class ", "").split("-").firstOrNull()?.trim(),
                    sectionName = profile.subtext1.split("Sec ").getOrNull(1)?.trim(),
                    studentType = "Day_Scholar",
                    gender = "Student",
                    schoolId = profile.schoolId,
                    schoolName = profile.schoolName,
                    accessToken = profile.token
                )
                SessionManager.selectChild(fallbackChild)
            }
        }
    }
}
