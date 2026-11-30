package com.schoolx.schoolxmessenger.feature.parentside.dashboard

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.databinding.ItemParentQuickActionBinding

class ParentQuickActionAdapter(
    private val items: List<ParentQuickActionItem>,
    private val onActionClicked: (ParentQuickActionItem) -> Unit
) : RecyclerView.Adapter<ParentQuickActionAdapter.ActionViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ActionViewHolder {
        val binding = ItemParentQuickActionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ActionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ActionViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ActionViewHolder(private val binding: ItemParentQuickActionBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: ParentQuickActionItem) {
            binding.tvTitle.text = item.title
            binding.tvSubtitle.text = item.subtitle
            binding.ivIcon.setImageResource(item.iconRes)

            if (!item.badgeText.isNullOrEmpty()) {
                binding.tvBadge.visibility = View.VISIBLE
                binding.tvBadge.text = item.badgeText
            } else {
                binding.tvBadge.visibility = View.GONE
            }

            binding.root.setOnClickListener {
                onActionClicked(item)
            }
        }
    }
}

