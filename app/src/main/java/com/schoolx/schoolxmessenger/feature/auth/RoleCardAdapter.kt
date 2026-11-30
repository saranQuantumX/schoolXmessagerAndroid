package com.schoolx.schoolxmessenger.feature.auth

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.ChildDetail
import com.schoolx.schoolxmessenger.core.service.StaffDetail
import com.schoolx.schoolxmessenger.databinding.ItemRoleCardBinding

enum class RoleType {
    TEACHING,
    STUDENT
}

data class RoleProfile(
    val id: String,
    val type: RoleType,
    val name: String,
    val subtext1: String,
    val subtext2: String?,
    val schoolName: String,
    val footerText: String,
    val token: String? = null,
    val schoolId: String? = null,
    val rawChild: ChildDetail? = null,
    val rawStaff: StaffDetail? = null
)

class RoleCardAdapter(
    private var items: List<RoleProfile>,
    private var selectedIndex: Int = -1,
    private val onRoleSelected: (RoleProfile, Int) -> Unit
) : RecyclerView.Adapter<RoleCardAdapter.RoleViewHolder>() {

    fun updateItems(newItems: List<RoleProfile>, defaultIndex: Int = -1) {
        this.items = newItems
        this.selectedIndex = defaultIndex
        notifyDataSetChanged()
    }

    fun setSelectedIndex(index: Int) {
        val prev = selectedIndex
        selectedIndex = index
        if (prev != -1) notifyItemChanged(prev)
        if (index != -1) notifyItemChanged(index)
    }

    fun getSelectedItem(): RoleProfile? {
        return if (selectedIndex in items.indices) items[selectedIndex] else null
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoleViewHolder {
        val binding = ItemRoleCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return RoleViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RoleViewHolder, position: Int) {
        holder.bind(items[position], position == selectedIndex)
    }

    override fun getItemCount(): Int = items.size

    inner class RoleViewHolder(private val binding: ItemRoleCardBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RoleProfile, isSelected: Boolean) {
            val context = binding.root.context
            val density = context.resources.displayMetrics.density

            binding.nameLabel.text = item.name
            binding.subtext1Label.text = item.subtext1

            if (!item.subtext2.isNullOrEmpty()) {
                binding.subtext2Label.text = item.subtext2
                binding.subtext2Label.visibility = View.VISIBLE
            } else {
                binding.subtext2Label.visibility = View.GONE
            }

            binding.schoolNameLabel.text = item.schoolName
            binding.footerLabel.text = item.footerText

            // Type-based badge, icons and gradient colors matching iOS RoleCardCell.swift
            if (item.type == RoleType.TEACHING) {
                val bt = com.schoolx.schoolxmessenger.core.theme.BrandTheme
                if (bt.isDefault) binding.gradientContainer.setBackgroundResource(R.drawable.bg_gradient_teaching)
                else binding.gradientContainer.background = android.graphics.drawable.GradientDrawable(   // [2026-11-23] school's second -> main colour
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(bt.secondary, bt.primary)
                ).apply { cornerRadius = 16f * binding.root.resources.displayMetrics.density }
                binding.iconImageView.setImageResource(R.drawable.ic_school)
                binding.rightTopIconImg.setImageResource(R.drawable.ic_graduation_cap)
                binding.rightTopBoxView.setCardBackgroundColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#D9EBFF"))
                binding.rightTopIconImg.imageTintList = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2962F6"))
            } else {
                binding.gradientContainer.setBackgroundResource(R.drawable.bg_gradient_student)
                binding.iconImageView.setImageResource(R.drawable.ic_person)
                binding.rightTopIconImg.setImageResource(R.drawable.ic_person)
                binding.rightTopBoxView.setCardBackgroundColor(Color.parseColor("#FFF299"))
                binding.rightTopIconImg.imageTintList = ColorStateList.valueOf(Color.parseColor("#CC9900"))
            }

            // Selection state matching iOS 3pt border and shadow elevation
            if (isSelected) {
                binding.cardRoot.strokeWidth = (3 * density).toInt()
                binding.cardRoot.strokeColor = Color.WHITE
                binding.cardRoot.cardElevation = 8 * density
                binding.arrowCircleView.setCardBackgroundColor(Color.WHITE)
                binding.arrowIconImg.imageTintList = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.parse("#2563EB"))
            } else {
                binding.cardRoot.strokeWidth = 0
                binding.cardRoot.cardElevation = 2 * density
                binding.arrowCircleView.setCardBackgroundColor(0x4DFFFFFF)
                binding.arrowIconImg.imageTintList = ColorStateList.valueOf(Color.WHITE)
            }

            binding.root.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) {
                    setSelectedIndex(pos)
                    onRoleSelected(items[pos], pos)
                }
            }
        }
    }
}
