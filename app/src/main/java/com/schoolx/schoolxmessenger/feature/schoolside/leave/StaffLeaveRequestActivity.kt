package com.schoolx.schoolxmessenger.feature.schoolside.leave

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.*
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityStaffLeaveRequestBinding
import com.schoolx.schoolxmessenger.databinding.ItemStaffLeaveCategoryCardBinding
import com.schoolx.schoolxmessenger.databinding.ItemStaffLeaveHistoryRowBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class StaffLeaveRequestActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStaffLeaveRequestBinding

    private var balanceData: StaffLeaveBalanceData? = null
    private var categoriesList: List<StaffLeaveCategoryModel> = emptyList()
    private var allHistoryList: List<StaffLeaveHistoryItem> = emptyList()
    private var filteredHistoryList: List<StaffLeaveHistoryItem> = emptyList()
    private var selectedCategory: StaffLeaveCategoryModel? = null

    private var fromCalendar: Calendar = Calendar.getInstance()
    private var toCalendar: Calendar = Calendar.getInstance()
    private var selectedFilterStatus: String = "all"
    private var isSubmitting: Boolean = false

    private val isPrincipalUser: Boolean
        get() {
            val role = SessionManager.currentUser?.role?.lowercase() ?: ""
            val staffRole = SessionManager.userDetails?.staffRole?.lowercase() ?: ""
            val priority = SessionManager.userDetails?.priorityType?.lowercase()
                ?: SessionManager.currentUser?.priorityType?.lowercase() ?: ""
            return SessionManager.userDetails?.isPrincipal == true ||
                role == "principal" || staffRole == "principal" || priority == "p1" || priority == "p6" ||
                !SessionManager.userDetails?.principalSchools.isNullOrEmpty()
        }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_FILTER = "extra_filter"
    }

    private val historyAdapter = LeaveHistoryAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStaffLeaveRequestBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupListeners()
        setupRecyclerView()

        updateDateButtons()
        recalculateDuration()

        val initialTab = intent.getStringExtra(EXTRA_INITIAL_TAB)
        if (initialTab == "report" || (isPrincipalUser && initialTab != "apply")) {
            binding.tabLayoutMain.getTabAt(1)?.select()
        }
        val initialFilter = intent.getStringExtra(EXTRA_FILTER)
        if (initialFilter == "pending") {
            binding.tabLayoutFilter.getTabAt(1)?.select()
        }

        loadLeaveBalance()
        loadLeaveHistory()
    }

    private fun setupToolbar() {
        StatusBarUtils.initStatusBar(this, binding.appBarLayout, lightStatusBar = false)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val statusBarInsets = insets.getInsets(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            binding.appBarLayout.updatePadding(top = statusBarInsets.top)
            binding.root.updatePadding(bottom = navInsets.bottom)
            insets
        }

        val schoolName = SessionManager.userDetails?.staffDetails?.firstOrNull()?.schoolName
            ?: SessionManager.userDetails?.principalSchools?.firstOrNull()?.schoolName
            ?: "School Campus"
        binding.tvSchoolNameHeader.text = "$schoolName • Leave Quotas"

        binding.btnBack.setOnClickListener {
            hideKeyboard()
            finish()
        }
        binding.btnRefresh.setOnClickListener {
            hideKeyboard()
            loadLeaveBalance()
            loadLeaveHistory()
            Toast.makeText(this, "Refreshed leave status", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideKeyboard() {
        val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(binding.root.windowToken, 0)
    }

    private fun setupListeners() {
        // Dismiss keyboard on scrolling
        binding.nestedScrollView.setOnTouchListener { _, _ ->
            hideKeyboard()
            false
        }

        binding.etReason.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                true
            } else {
                false
            }
        }
        // Main Tab Selection (Apply & Quota vs Leave Report)
        binding.tabLayoutMain.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                if (tab?.position == 0) {
                    binding.layoutApplyTab.visibility = View.VISIBLE
                    binding.layoutReportTab.visibility = View.GONE
                } else {
                    binding.layoutApplyTab.visibility = View.GONE
                    binding.layoutReportTab.visibility = View.VISIBLE
                    loadLeaveHistory()
                }
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        // Report Filter Tabs (All, Pending, Approved, Rejected)
        binding.tabLayoutFilter.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                selectedFilterStatus = when (tab?.position) {
                    1 -> "pending"
                    2 -> "approved"
                    3 -> "rejected"
                    else -> "all"
                }
                filterHistoryList()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.btnSelectCategory.setOnClickListener { showCategoryPicker() }
        binding.btnFromDate.setOnClickListener { showDatePicker(isFromDate = true) }
        binding.btnToDate.setOnClickListener { showDatePicker(isFromDate = false) }
        binding.btnSubmitLeave.setOnClickListener { submitLeaveRequest() }
    }

    private fun setupRecyclerView() {
        binding.rvLeaveHistory.layoutManager = LinearLayoutManager(this)
        binding.rvLeaveHistory.adapter = historyAdapter
    }

    // MARK: - Date Handlers
    private fun updateDateButtons() {
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        binding.btnFromDate.text = df.format(fromCalendar.time)
        binding.btnToDate.text = df.format(toCalendar.time)
    }

    private fun showDatePicker(isFromDate: Boolean) {
        val targetCal = if (isFromDate) fromCalendar else toCalendar
        val dialog = DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                targetCal.set(year, month, dayOfMonth, 0, 0, 0)
                if (isFromDate && toCalendar.before(fromCalendar)) {
                    toCalendar.timeInMillis = fromCalendar.timeInMillis
                } else if (!isFromDate && fromCalendar.after(toCalendar)) {
                    fromCalendar.timeInMillis = toCalendar.timeInMillis
                }
                updateDateButtons()
                recalculateDuration()
            },
            targetCal.get(Calendar.YEAR),
            targetCal.get(Calendar.MONTH),
            targetCal.get(Calendar.DAY_OF_MONTH)
        )

        if (!isFromDate) {
            dialog.datePicker.minDate = fromCalendar.timeInMillis
        }
        dialog.show()
    }

    private fun calculateRequestedDays(): Double {
        val diffMs = toCalendar.timeInMillis - fromCalendar.timeInMillis
        val diffDays = TimeUnit.MILLISECONDS.toDays(diffMs) + 1
        return Math.max(1.0, diffDays.toDouble())
    }

    private fun recalculateDuration() {
        val days = calculateRequestedDays()
        val daysStr = if (days == 1.0) "1 Day" else "${days.toInt()} Days"
        val df = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
        binding.tvDurationText.text = "Requested Duration: $daysStr (${df.format(fromCalendar.time)} to ${df.format(toCalendar.time)})"

        val cat = selectedCategory
        if (cat != null && days > cat.balance) {
            binding.cardDurationBanner.setCardBackgroundColor(Color.parseColor("#FEF2F2"))
            binding.cardDurationBanner.strokeColor = Color.parseColor("#FECACA")
            binding.ivDurationIcon.setImageResource(R.drawable.ic_warning)
            binding.ivDurationIcon.setColorFilter(Color.parseColor("#DC2626"))
            binding.tvDurationText.setTextColor(Color.parseColor("#B91C1C"))
            binding.tvDurationWarning.visibility = View.VISIBLE
            binding.tvDurationWarning.text = "Exceeds available ${cat.name} balance of ${formatDays(cat.balance)} day(s)!"
        } else {
            binding.cardDurationBanner.setCardBackgroundColor(Color.parseColor("#F0FDF4"))
            binding.cardDurationBanner.strokeColor = Color.parseColor("#BBF7D0")
            binding.ivDurationIcon.setImageResource(R.drawable.ic_check_circle)
            binding.ivDurationIcon.setColorFilter(Color.parseColor("#15803D"))
            binding.tvDurationText.setTextColor(Color.parseColor("#166534"))
            binding.tvDurationWarning.visibility = View.GONE
        }
    }

    // MARK: - Category Picker
    private fun showCategoryPicker() {
        if (categoriesList.isEmpty()) {
            loadLeaveBalance()
            return
        }

        val names = categoriesList.map { "${it.name} (${formatDays(it.balance)} Days Available)" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Leave Category")
            .setItems(names) { _, which ->
                selectCategory(categoriesList[which])
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun selectCategory(cat: StaffLeaveCategoryModel) {
        selectedCategory = cat
        binding.btnSelectCategory.text = "${cat.name} — ${formatDays(cat.balance)} Days Available"
        recalculateDuration()
    }

    // MARK: - API Calls
    private fun loadLeaveBalance() {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.getStaffLeaveBalance()
                }
                if (res.isSuccessful && res.body()?.status == true) {
                    balanceData = res.body()?.data?.firstOrNull()
                    categoriesList = balanceData?.categories ?: emptyList()
                    updateBalanceUI()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun updateBalanceUI() {
        val data = balanceData ?: return

        binding.tvTotalAllocated.text = "${data.totalAllocated} Days"
        binding.tvTotalUsed.text = "${formatDays(data.totalUsed)} Days"
        binding.tvTotalBalance.text = "${formatDays(data.totalBalance)} Days"

        // Populate Category Cards
        binding.layoutCategoryCards.removeAllViews()

        val inflater = LayoutInflater.from(this)
        for (cat in categoriesList) {
            val itemBinding = ItemStaffLeaveCategoryCardBinding.inflate(inflater, binding.layoutCategoryCards, false)
            itemBinding.tvCategoryCode.text = cat.code ?: "LV"
            itemBinding.tvCategoryName.text = cat.name
            itemBinding.tvCategoryBalance.text = formatDays(cat.balance)
            itemBinding.tvCategoryTotal.text = "of ${cat.total} Left"

            try {
                val catColor = Color.parseColor(cat.colorHex ?: "#2563EB")
                itemBinding.tvCategoryCode.setTextColor(catColor)
                itemBinding.tvCategoryBalance.setTextColor(catColor)
                itemBinding.cardCategoryRoot.strokeColor = catColor
            } catch (_: Exception) {}

            itemBinding.cardCategoryRoot.setOnClickListener {
                selectCategory(cat)
            }
            binding.layoutCategoryCards.addView(itemBinding.root)
        }

        if (selectedCategory == null && categoriesList.isNotEmpty()) {
            selectCategory(categoriesList[0])
        } else if (selectedCategory != null) {
            categoriesList.find { it.category == selectedCategory?.category }?.let {
                selectCategory(it)
            }
        }
    }

    private fun loadLeaveHistory() {
        lifecycleScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    if (isPrincipalUser) {
                        ApiClient.api.getPrincipalStaffLeaves()
                    } else {
                        ApiClient.api.getStaffLeaveHistory()
                    }
                }
                if (res.isSuccessful && res.body()?.status == true) {
                    val body = res.body()
                    allHistoryList = body?.allItems ?: emptyList()
                    updateSummaryCounters(body?.data?.firstOrNull()?.summary)
                    filterHistoryList()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun updateSummaryCounters(summary: StaffLeaveHistorySummary?) {
        if (summary != null) {
            binding.tvRepTotal.text = "${summary.total ?: allHistoryList.size}"
            binding.tvRepPending.text = "${summary.pending ?: 0}"
            binding.tvRepApproved.text = "${summary.approved ?: 0}"
            binding.tvRepRejected.text = "${summary.rejected ?: 0}"
        } else {
            val total = allHistoryList.size
            val pending = allHistoryList.count { it.status.lowercase() == "pending" }
            val approved = allHistoryList.count { it.status.lowercase() in listOf("approved", "accepted") }
            val rejected = allHistoryList.count { it.status.lowercase() == "rejected" }

            binding.tvRepTotal.text = "$total"
            binding.tvRepPending.text = "$pending"
            binding.tvRepApproved.text = "$approved"
            binding.tvRepRejected.text = "$rejected"
        }
    }

    private fun filterHistoryList() {
        filteredHistoryList = if (selectedFilterStatus == "all") {
            allHistoryList
        } else {
            allHistoryList.filter {
                val s = it.status.lowercase()
                if (selectedFilterStatus == "approved") {
                    s == "approved" || s == "accepted"
                } else {
                    s == selectedFilterStatus
                }
            }
        }

        historyAdapter.submitList(filteredHistoryList)
        binding.layoutEmptyHistory.visibility = if (filteredHistoryList.isEmpty()) View.VISIBLE else View.GONE
    }

    // [2026-11-22] Staff: switch "Needs attention" on / off for a pending request
    private fun setNeedsAttention(item: StaffLeaveHistoryItem, on: Boolean) {
        lifecycleScope.launch {
            try {
                com.schoolx.schoolxmessenger.feature.feed.FeedApi.setLeaveAttention(item.id, on)
                Toast.makeText(this@StaffLeaveRequestActivity, if (on) "The principal will see this leave on top of Today" else "Needs attention switched off", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@StaffLeaveRequestActivity, e.message ?: "Couldn't update", Toast.LENGTH_LONG).show()
            }
            loadLeaveHistory()
        }
    }

    // MARK: - Submit Leave Request
    private fun submitLeaveRequest() {
        if (isSubmitting) return

        val cat = selectedCategory
        if (cat == null) {
            Toast.makeText(this, "Please select a leave category", Toast.LENGTH_SHORT).show()
            return
        }

        val reason = binding.etReason.text?.toString()?.trim() ?: ""
        if (reason.isEmpty()) {
            Toast.makeText(this, "Please provide reason for leave application", Toast.LENGTH_SHORT).show()
            return
        }

        val days = calculateRequestedDays()
        if (days > cat.balance) {
            AlertDialog.Builder(this)
                .setTitle("Insufficient Leave Balance")
                .setMessage("You requested ${formatDays(days)} day(s), but only have ${formatDays(cat.balance)} day(s) of ${cat.name} remaining.")
                .setPositiveButton("OK", null)
                .show()
            return
        }

        val df = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val fromStr = df.format(fromCalendar.time)
        val toStr = df.format(toCalendar.time)

        val emergency = binding.switchEmergencyLeave.isChecked // [2026-11-22]
        com.schoolx.schoolxmessenger.core.utils.ConfirmationDialogHelper.confirmAction(
            context = this,
            title = if (emergency) "Submit Emergency Leave" else "Submit Leave Request",
            message = "Are you sure you want to apply for ${formatDays(days)} day(s) of ${cat.name} from $fromStr to $toStr?" +
                if (emergency) "\n\nThe principal will see it on top of Today." else "",
            confirmText = "Submit",
            onConfirm = { executeSubmitLeaveRequest(cat.name, fromStr, toStr, reason, emergency) }
        )
    }

    private fun executeSubmitLeaveRequest(leaveType: String, fromStr: String, toStr: String, reason: String, isEmergency: Boolean = false) {
        isSubmitting = true
        binding.btnSubmitLeave.isEnabled = false
        binding.progressBarSubmit.visibility = View.VISIBLE

        lifecycleScope.launch {
            try {
                val req = ApplyStaffLeaveRequest(
                    leaveType = leaveType,
                    leaveFrom = fromStr,
                    leaveTo = toStr,
                    reason = reason,
                    isEmergency = isEmergency
                )
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.applyStaffLeave(req)
                }

                binding.btnSubmitLeave.isEnabled = true
                binding.progressBarSubmit.visibility = View.GONE
                isSubmitting = false

                if (res.isSuccessful && res.body()?.status == true) {
                    val msg = res.body()?.message ?: "Leave request submitted to Principal successfully!"
                    AlertDialog.Builder(this@StaffLeaveRequestActivity)
                        .setTitle("Leave Request Submitted")
                        .setMessage(msg)
                        .setPositiveButton("OK") { _, _ ->
                            binding.etReason.setText("")
                            binding.switchEmergencyLeave.isChecked = false
                            loadLeaveBalance()
                            loadLeaveHistory()
                            binding.tabLayoutMain.getTabAt(1)?.select()
                        }
                        .show()
                } else {
                    val errorMsg = res.errorBody()?.string() ?: res.body()?.message ?: "Failed to submit leave request"
                    Toast.makeText(this@StaffLeaveRequestActivity, errorMsg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                binding.btnSubmitLeave.isEnabled = true
                binding.progressBarSubmit.visibility = View.GONE
                isSubmitting = false
                Toast.makeText(this@StaffLeaveRequestActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // MARK: - Principal Approve / Reject
    private fun showPrincipalDecisionDialog(item: StaffLeaveHistoryItem, newStatus: String) {
        val actionTitle = if (newStatus == "approved") "Approve Leave" else "Reject Leave"
        val input = EditText(this).apply {
            hint = if (newStatus == "approved") "Approved by Principal" else "Reason for rejection"
            setPadding(40, 20, 40, 20)
        }

        AlertDialog.Builder(this)
            .setTitle(actionTitle)
            .setMessage("Remarks for ${item.staffName ?: "staff member"}'s leave request (${item.daysText ?: "${item.numberOfDays} Days"}): ")
            .setView(input)
            .setPositiveButton(actionTitle) { _, _ ->
                val remarks = input.text.toString().trim()
                performPrincipalStatusUpdate(item.id, newStatus, remarks)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performPrincipalStatusUpdate(requestId: String, status: String, remarks: String) {
        lifecycleScope.launch {
            try {
                val req = UpdateStaffLeaveStatusRequest(id = requestId, status = status, remarks = remarks)
                val res = withContext(Dispatchers.IO) {
                    ApiClient.api.updateStaffLeaveStatus(req)
                }
                if (res.isSuccessful && res.body()?.status == true) {
                    Toast.makeText(this@StaffLeaveRequestActivity, res.body()?.message ?: "Leave request updated!", Toast.LENGTH_SHORT).show()
                    loadLeaveBalance()
                    loadLeaveHistory()
                } else {
                    Toast.makeText(this@StaffLeaveRequestActivity, "Update failed", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@StaffLeaveRequestActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun formatDays(days: Double): String {
        return if (days % 1.0 == 0.0) "${days.toInt()}" else String.format(Locale.US, "%.1f", days)
    }

    // MARK: - RecyclerView Adapter
    private inner class LeaveHistoryAdapter : RecyclerView.Adapter<LeaveHistoryAdapter.VH>() {
        private var items: List<StaffLeaveHistoryItem> = emptyList()

        fun submitList(newItems: List<StaffLeaveHistoryItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemStaffLeaveHistoryRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val b: ItemStaffLeaveHistoryRowBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: StaffLeaveHistoryItem) {
                b.tvLeaveTypePill.text = if (item.isUrgent == true) "${item.leaveType} · URGENT" else item.leaveType
                b.tvStaffName.text = item.staffName ?: "Staff Member"

                val fromFmt = item.leaveFromFormatted ?: item.leaveFrom ?: ""
                val toFmt = item.leaveToFormatted ?: item.leaveTo ?: ""
                val daysStr = item.daysText ?: "${item.numberOfDays} Days"
                b.tvDateRangeAndDays.text = "$fromFmt → $toFmt  •  $daysStr"
                b.tvLeaveReason.text = "Reason: ${item.reason}"

                if (!item.remarks.isNullOrEmpty()) {
                    b.tvRemarks.visibility = View.VISIBLE
                    b.tvRemarks.text = "Remarks: ${item.remarks}"
                } else {
                    b.tvRemarks.visibility = View.GONE
                }

                b.tvAppliedDate.text = "Applied on: ${item.createdAtFormatted ?: item.createdAt ?: ""}"

                val statusLower = item.status.lowercase()
                b.tvStatusBadge.text = (item.statusBadge ?: item.status).uppercase()

                when (statusLower) {
                    "approved", "accepted" -> {
                        b.tvStatusBadge.setTextColor(Color.parseColor("#047857"))
                        b.tvStatusBadge.setBackgroundColor(Color.parseColor("#DEF7EC"))
                    }
                    "rejected" -> {
                        b.tvStatusBadge.setTextColor(Color.parseColor("#DC2626"))
                        b.tvStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                    }
                    else -> {
                        b.tvStatusBadge.setTextColor(Color.parseColor("#F59E0B"))
                        b.tvStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"))
                    }
                }

                try {
                    val catColor = Color.parseColor(item.categoryColor ?: "#2563EB")
                    b.tvLeaveTypePill.setTextColor(catColor)
                } catch (_: Exception) {}

                // Principal Actions
                val isPending = statusLower == "pending"
                if (isPrincipalUser && isPending) {
                    b.layoutPrincipalActions.visibility = View.VISIBLE
                    b.btnApproveLeave.setOnClickListener {
                        showPrincipalDecisionDialog(item, "approved")
                    }
                    b.btnRejectLeave.setOnClickListener {
                        showPrincipalDecisionDialog(item, "rejected")
                    }
                } else {
                    b.layoutPrincipalActions.visibility = View.GONE
                }

                // [2026-11-22] Staff: "Needs attention" toggle while pending -> top of the principal's Today
                if (!isPrincipalUser && isPending) {
                    val on = item.isUrgent == true
                    b.layoutNeedsAttention.visibility = View.VISIBLE
                    b.layoutNeedsAttention.setBackgroundColor(Color.parseColor(if (on) "#FEF2F2" else "#F8FAFC"))
                    b.tvNeedsAttention.text = if (on) "Needs attention · on top of principal's Today" else "Needs attention (show on top of principal's Today)"
                    b.tvNeedsAttention.setTextColor(Color.parseColor(if (on) "#991B1B" else "#334155"))
                    b.switchNeedsAttention.setOnCheckedChangeListener(null)
                    b.switchNeedsAttention.isChecked = on
                    b.switchNeedsAttention.setOnCheckedChangeListener { _, checked -> setNeedsAttention(item, checked) }
                } else {
                    b.layoutNeedsAttention.visibility = View.GONE
                }
            }
        }
    }
}

