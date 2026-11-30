package com.schoolx.schoolxmessenger.feature.parentside.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.schoolx.schoolxmessenger.core.service.ChildDetail
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.databinding.BottomSheetChildSwitcherBinding
import com.schoolx.schoolxmessenger.databinding.ItemChildPickerBinding

class ChildSwitcherBottomSheet(
    private val onChildSelected: (ChildDetail) -> Unit
) : BottomSheetDialogFragment() {

    private var _binding: BottomSheetChildSwitcherBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = BottomSheetChildSwitcherBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val apiChildren = SessionManager.userDetails?.childDetails
        val children = if (!apiChildren.isNullOrEmpty()) {
            apiChildren
        } else {
            listOfNotNull(SessionManager.selectedChild)
        }
        val currentChild = SessionManager.selectedChild

        binding.rvChildren.layoutManager = LinearLayoutManager(requireContext())
        binding.rvChildren.adapter = ChildPickerAdapter(children, currentChild) { child ->
            SessionManager.selectChild(child)
            onChildSelected(child)
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    inner class ChildPickerAdapter(
        private val list: List<ChildDetail>,
        private val current: ChildDetail?,
        private val onClick: (ChildDetail) -> Unit
    ) : RecyclerView.Adapter<ChildPickerAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val itemBinding = ItemChildPickerBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(list[position])
        }

        override fun getItemCount(): Int = list.size

        inner class ViewHolder(private val b: ItemChildPickerBinding) : RecyclerView.ViewHolder(b.root) {
            fun bind(child: ChildDetail) {
                b.tvChildName.text = child.name ?: "Student"
                val std = child.standardName ?: ""
                val sec = child.sectionName ?: ""
                val cleanStd = if (std.startsWith("Grade", ignoreCase = true) || std.startsWith("Class", ignoreCase = true)) std else if (std.isNotEmpty()) "Grade $std" else "Student"
                val classSec = if (sec.isNotEmpty()) "$cleanStd-$sec" else cleanStd
                b.tvChildMeta.text = "$classSec • Roll: ${child.rollNumber ?: ""} • Adm: ${child.admissionNumber ?: ""}"
                val initials = child.name?.split(" ")?.mapNotNull { it.firstOrNull() }?.take(2)?.joinToString("") ?: "ST"
                b.tvChildInitials.text = initials.uppercase()

                val isSelected = child.studentId == current?.studentId
                b.ivCheckmark.visibility = if (isSelected) View.VISIBLE else View.GONE

                b.root.setOnClickListener {
                    onClick(child)
                }
            }
        }
    }
}

