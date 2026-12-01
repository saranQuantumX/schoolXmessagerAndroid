package com.schoolx.schoolxmessenger.feature.schoolside.messages

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.repository.SchoolXRepository
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.FragmentStaffMessagesBinding
import com.schoolx.schoolxmessenger.databinding.ItemStaffMessageBinding
import kotlinx.coroutines.launch

data class StaffInboxMessage(
    val id: String,
    val title: String,
    val content: String,
    val senderName: String,
    val senderRole: String,
    val audience: String,
    val targetType: String,
    val dateTime: String,
    val isEmergency: Boolean
)

class StaffMessagesFragment : Fragment() {

    private var _binding: FragmentStaffMessagesBinding? = null
    private val binding get() = _binding!!
    private val repository = SchoolXRepository()

    private var allMessages = listOf<StaffInboxMessage>()
    private var currentFilter = "all" // all, emergency, principal, management
    private var searchQuery = ""
    private lateinit var adapter: StaffMessageAdapter

    companion object {
        const val ARG_SHOW_BACK = "arg_show_back"
        fun newInstance(showBack: Boolean = false): StaffMessagesFragment {
            return StaffMessagesFragment().apply {
                arguments = Bundle().apply { putBoolean(ARG_SHOW_BACK, showBack) }
            }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentStaffMessagesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        StatusBarUtils.initStatusBar(requireActivity(), binding.topHeaderLayout, lightStatusBar = false)

        val showBack = arguments?.getBoolean(ARG_SHOW_BACK, false) ?: false
        binding.btnBack.visibility = if (showBack) View.VISIBLE else View.GONE
        binding.btnBack.setOnClickListener { activity?.finish() }

        val schoolName = SessionManager.userDetails?.principalSchools?.firstOrNull {
            it.schoolId == SessionManager.selectedSchoolId
        }?.schoolName ?: SessionManager.userDetails?.staffDetails?.firstOrNull()?.schoolName ?: getString(R.string.default_school_name)
        binding.tvSubtitle.text = "$schoolName • Messages from Principal & Management"

        val isPrincipalOrAdmin = SessionManager.userDetails?.isPrincipal == true ||
            SessionManager.currentUser?.role?.equals("principal", ignoreCase = true) == true ||
            SessionManager.userDetails?.staffRole?.equals("principal", ignoreCase = true) == true
        binding.btnCompose.visibility = if (isPrincipalOrAdmin) View.VISIBLE else View.GONE
        binding.btnCompose.setOnClickListener {
            startActivity(com.schoolx.schoolxmessenger.feature.feed.FeedComposeActivity.intent(requireContext()))   // [2026-11-29] new composer
        }

        adapter = StaffMessageAdapter(emptyList())
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter

        setupFilters()
        setupSearch()

        binding.swipeRefreshLayout.setOnRefreshListener { fetchMessages() }
        fetchMessages()
    }

    override fun onResume() {
        super.onResume()
        fetchMessages()
    }

    private fun setupFilters() {
        binding.chipAll.setOnClickListener { selectFilter("all") }
        binding.chipEmergency.setOnClickListener { selectFilter("emergency") }
        binding.chipPrincipal.setOnClickListener { selectFilter("principal") }
        binding.chipManagement.setOnClickListener { selectFilter("management") }
    }

    private fun selectFilter(filter: String) {
        currentFilter = filter
        val chips = listOf(
            "all" to binding.chipAll,
            "emergency" to binding.chipEmergency,
            "principal" to binding.chipPrincipal,
            "management" to binding.chipManagement
        )
        chips.forEach { (key, tv) ->
            if (key == filter) {
                tv.setBackgroundResource(R.drawable.bg_segment_selected)
                tv.setTextColor(Color.WHITE)
            } else {
                tv.background = null
                tv.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(requireContext().getColor(R.color.textSecondary)))
            }
        }
        applyFilters()
    }

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                searchQuery = s?.toString()?.trim()?.lowercase() ?: ""
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun fetchMessages() {
        if (!binding.swipeRefreshLayout.isRefreshing) {
            binding.progressBar.visibility = View.VISIBLE
        }
        lifecycleScope.launch {
            // [2026-12-01] a failed or slow call can't leave the spinner turning (same fix as the dashboard)
            val emergencyLocal = (try { repository.getEmergencyNotices() } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; emptyList() }).map { notice ->
                StaffInboxMessage(
                    id = notice.id,
                    title = notice.title,
                    content = notice.summary,
                    senderName = notice.postedBy,
                    senderRole = "Principal",
                    audience = "Emergency Alert",
                    targetType = "entire_school",
                    dateTime = notice.dateText,
                    isEmergency = true
                )
            }

            val apiResult = try {
                kotlinx.coroutines.withTimeout(20_000) {
                    repository.getTextMessageHistory(limit = 50, schoolId = SessionManager.selectedSchoolId)
                }
            } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e; Result.failure(e) }

            _binding?.let { b ->
                b.progressBar.visibility = View.GONE
                b.swipeRefreshLayout.isRefreshing = false

                val apiItems = apiResult.getOrNull().orEmpty().map { item ->
                    StaffInboxMessage(
                        id = item.id ?: "",
                        title = item.title?.ifBlank { null } ?: "School Circular",
                        content = item.displayDescription,
                        senderName = item.senderName?.ifBlank { null } ?: "School Administration",
                        senderRole = item.senderRole?.ifBlank { null } ?: "Staff",
                        audience = item.recipientSummary?.ifBlank { null } ?: item.targetType ?: "Entire School",
                        targetType = item.targetType ?: "",
                        dateTime = item.displayTime,
                        isEmergency = item.isEmergencyBroadcast
                    )
                }

                val combined = mutableListOf<StaffInboxMessage>()
                combined.addAll(emergencyLocal)
                apiItems.forEach { msg ->
                    if (combined.none { it.title == msg.title && it.content == msg.content }) {
                        combined.add(msg)
                    }
                }
                allMessages = combined
                applyFilters()
            }
        }
    }

    private fun applyFilters() {
        var filtered = allMessages
        filtered = when (currentFilter) {
            "emergency" -> filtered.filter { it.isEmergency }
            "principal" -> filtered.filter { it.senderRole.contains("principal", ignoreCase = true) }
            "management" -> filtered.filter {
                !it.senderRole.contains("principal", ignoreCase = true) ||
                    it.senderRole.contains("admin", ignoreCase = true) ||
                    it.senderRole.contains("management", ignoreCase = true)
            }
            else -> filtered
        }

        if (searchQuery.isNotEmpty()) {
            filtered = filtered.filter {
                it.title.lowercase().contains(searchQuery) ||
                    it.content.lowercase().contains(searchQuery) ||
                    it.senderName.lowercase().contains(searchQuery) ||
                    it.audience.lowercase().contains(searchQuery)
            }
        }

        adapter.update(filtered)
        binding.emptyStateLayout.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private inner class StaffMessageAdapter(private var items: List<StaffInboxMessage>) :
        RecyclerView.Adapter<StaffMessageAdapter.VH>() {

        fun update(list: List<StaffInboxMessage>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val b = ItemStaffMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return VH(b)
        }

        override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])
        override fun getItemCount() = items.size

        inner class VH(val b: ItemStaffMessageBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: StaffInboxMessage) {
                b.tvTitle.text = item.title
                b.tvBody.text = item.content
                b.tvDate.text = item.dateTime
                b.tvSender.text = "From: ${item.senderName}"
                b.tvAudience.text = item.audience

                if (item.isEmergency) {
                    b.cardRoot.strokeColor = Color.parseColor("#DC2626")
                    b.cardRoot.setCardBackgroundColor(Color.parseColor("#FEF2F2"))
                    b.tvRoleBadge.text = "EMERGENCY"
                    b.tvRoleBadge.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FEE2E2"))
                    b.tvRoleBadge.setTextColor(Color.parseColor("#DC2626"))
                } else {
                    b.cardRoot.strokeColor = com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(requireContext().getColor(R.color.cardBorder))
                    b.cardRoot.setCardBackgroundColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(requireContext().getColor(R.color.cardBackground)))
                    b.tvRoleBadge.text = item.senderRole
                    b.tvRoleBadge.backgroundTintList = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(requireContext().getColor(R.color.status_info_bg)))
                    b.tvRoleBadge.setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(requireContext().getColor(R.color.status_info_text)))
                }

                b.root.setOnClickListener {
                    AlertDialog.Builder(requireContext())
                        .setTitle(item.title)
                        .setMessage("${item.senderRole} (${item.senderName})\nAudience: ${item.audience}\n${item.dateTime}\n\n${item.content}")
                        .setPositiveButton("Close", null)
                        .show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
