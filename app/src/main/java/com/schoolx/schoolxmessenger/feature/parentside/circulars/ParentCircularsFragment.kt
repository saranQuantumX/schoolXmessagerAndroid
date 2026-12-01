package com.schoolx.schoolxmessenger.feature.parentside.circulars

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.NoticeAttachmentDto
import com.schoolx.schoolxmessenger.core.service.NoticeBoardItemDto
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.FragmentParentCircularsBinding
import com.schoolx.schoolxmessenger.databinding.ItemParentCircularBinding
import com.schoolx.schoolxmessenger.feature.parentside.dashboard.ChildSwitcherBottomSheet
import com.schoolx.schoolxmessenger.feature.parentside.dashboard.ParentNoticeItem
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ParentCircularsFragment : Fragment() {

    private var _binding: FragmentParentCircularsBinding? = null
    private val binding get() = _binding!!

    private var allCirculars: List<ParentNoticeItem> = emptyList()
    private var filteredCirculars: List<ParentNoticeItem> = emptyList()
    private val attachmentsByNoticeId = mutableMapOf<String, List<NoticeAttachmentDto>>()
    private lateinit var adapter: CircularAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentParentCircularsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        StatusBarUtils.initStatusBar(requireActivity(), binding.headerView, lightStatusBar = false)

        setupChildInfo()
        setupRecyclerView()
        setupSearch()

        binding.btnSwitchChild.setOnClickListener {
            val sheet = ChildSwitcherBottomSheet {
                setupChildInfo()
                loadCirculars()
            }
            sheet.show(parentFragmentManager, "ChildSwitcher")
        }

        loadCirculars()
    }

    override fun onResume() {
        super.onResume()
        loadCirculars()
    }

    private fun setupChildInfo() {
        val child = SessionManager.selectedChild
        val childName = child?.name ?: "Student" // [2026-12-01] no sample name
        val std = child?.standardName ?: "5"
        val sec = child?.sectionName ?: "A"
        val formattedStd = if (std.startsWith("Grade", ignoreCase = true) || std.startsWith("Class", ignoreCase = true)) std else "Grade $std"
        val classSec = if (sec.isNotEmpty()) "$formattedStd-$sec" else formattedStd
        binding.tvChildSubtitle.text = "$childName • $classSec"
    }

    private fun isWithinActiveWindow(item: NoticeBoardItemDto): Boolean {
        val status = item.visibilityStatus?.lowercase()
        if (status == "upcoming" || status == "expired") return false
        val from = item.visibleFrom?.take(10)
        val to = item.visibleTo?.take(10)
        if (!from.isNullOrEmpty() && !to.isNullOrEmpty()) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            return today >= from && today <= to
        }
        return true
    }

    private fun loadCirculars() {
        val schoolId = SessionManager.selectedChild?.schoolId ?: SessionManager.selectedSchoolId ?: "sch001"
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val resp = ApiClient.api.getNoticeBoardList(schoolId = schoolId)
                if (resp.isSuccessful && resp.body()?.status == true) {
                    val liveNotices = (resp.body()?.data ?: emptyList())
                        .filter { item ->
                            val aud = (item.intendedFor ?: "all").lowercase()
                            val audienceAllowed = aud == "all" || aud == "student" || aud == "students" || aud == "entire_school" || aud == "parent"
                            audienceAllowed && isWithinActiveWindow(item)
                        }

                    attachmentsByNoticeId.clear()
                    allCirculars = liveNotices.map { n ->
                        val nid = n.id ?: System.nanoTime().toString()
                        val atts = n.resolvedAttachments()
                        attachmentsByNoticeId[nid] = atts
                        val fromDisp = n.resolvedVisibleFromLabel()
                        val toDisp = n.resolvedVisibleToLabel()
                        val dateRangeText = n.resolvedCreatedDateTime().ifBlank {
                            if (fromDisp.isNotEmpty() && toDisp.isNotEmpty()) "$fromDisp - $toDisp" else (n.formattedDate ?: "Today")
                        }
                        ParentNoticeItem(
                            id = nid,
                            title = n.title ?: "School Notice",
                            summary = n.description ?: "",
                            dateText = dateRangeText,
                            category = n.resolvedAudienceLabel(),
                            isUrgent = false,
                            hasAttachment = atts.isNotEmpty(),
                            postedBy = n.resolvedPostedBy()
                        )
                    }
                    filteredCirculars = allCirculars
                    if (_binding != null) {
                        adapter.updateData(filteredCirculars)
                    }
                    return@launch
                }
            } catch (_: Exception) {
                // Keep existing list on network error
            }
        }
    }

    private fun setupRecyclerView() {
        adapter = CircularAdapter(filteredCirculars) { circular ->
            showCircularDetail(circular)
        }
        binding.rvCirculars.layoutManager = LinearLayoutManager(requireContext())
        binding.rvCirculars.adapter = adapter
    }

    private fun setupSearch() {
        binding.etSearchCirculars.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty().trim().lowercase()
            filteredCirculars = if (query.isEmpty()) {
                allCirculars
            } else {
                allCirculars.filter {
                    it.title.lowercase().contains(query) ||
                    it.summary.lowercase().contains(query) ||
                    it.category.lowercase().contains(query)
                }
            }
            adapter.updateData(filteredCirculars)
        }
    }

    private fun showCircularDetail(item: ParentNoticeItem) {
        val atts = attachmentsByNoticeId[item.id].orEmpty()
        val attSummary = if (atts.isNotEmpty()) {
            "\n\nAttachments (${atts.size}):\n" + atts.joinToString("\n") { "• [${(it.type ?: "FILE").uppercase()}] ${it.name ?: "Attachment"}" }
        } else ""

        val builder = AlertDialog.Builder(requireContext())
            .setTitle(item.title)
            .setMessage(
                """
                Audience: ${item.category}
                Visible Window: ${item.dateText}
                Issued By: ${item.postedBy}

                ${item.summary}$attSummary
                """.trimIndent()
            )
            .setPositiveButton("Close", null)

        if (atts.isNotEmpty()) {
            builder.setNeutralButton("Open Attachment") { _, _ ->
                if (atts.size == 1) {
                    val first = atts.first()
                    openAttachmentPreview(first.url, first.name, first.type, item.title)
                } else {
                    val names = atts.map { "[${(it.type ?: "FILE").uppercase()}] ${it.name ?: "Attachment"}" }.toTypedArray()
                    AlertDialog.Builder(requireContext())
                        .setTitle("Select Attachment")
                        .setItems(names) { _, which ->
                            val selected = atts[which]
                            openAttachmentPreview(selected.url, selected.name, selected.type, item.title)
                        }
                        .setNegativeButton("Close", null)
                        .show()
                }
            }
        }
        builder.show()
    }

    private fun openAttachmentPreview(url: String?, name: String?, type: String?, circularTitle: String) {
        if (url.isNullOrEmpty()) return
        com.schoolx.schoolxmessenger.feature.parentside.preview.ParentAttachmentPreviewActivity.start(
            context = requireContext(),
            url = url,
            title = circularTitle,
            fileName = name ?: url.substringAfterLast('/'),
            menuName = "Circulars & Notices",
            fileType = type
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class CircularAdapter(
        private var list: List<ParentNoticeItem>,
        private val onClick: (ParentNoticeItem) -> Unit
    ) : RecyclerView.Adapter<CircularAdapter.ViewHolder>() {

        fun updateData(newList: List<ParentNoticeItem>) {
            list = newList
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val itemBinding = ItemParentCircularBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(list[position])
        }

        override fun getItemCount(): Int = list.size

        inner class ViewHolder(private val b: ItemParentCircularBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(item: ParentNoticeItem) {
                b.tvCategoryPill.text = item.category
                b.tvDate.text = item.dateText
                b.tvCircularTitle.text = item.title
                b.tvCircularSummary.text = item.summary
                b.tvPostedBy.text = "Issued by ${item.postedBy}"

                b.tvUrgentBadge.visibility = if (item.isUrgent) View.VISIBLE else View.GONE

                b.root.setOnClickListener {
                    onClick(item)
                }
            }
        }
    }
}

