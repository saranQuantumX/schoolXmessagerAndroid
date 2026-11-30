package com.schoolx.schoolxmessenger.feature.parentside.attendance

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.theme.AppTheme
import com.schoolx.schoolxmessenger.databinding.ItemStudentAttendanceRecordBinding
import com.schoolx.schoolxmessenger.databinding.LayoutAttendanceHeaderBinding

class StudentAttendanceAdapter(
    private val context: Context,
    private var records: List<StudentAttendanceLogRecord>,
    private val allRecords: List<StudentAttendanceLogRecord>,
    private var activeCategory: AttendanceCategory,
    private val presenceRateText: String = "95.8%",
    private val fullDayCount: Int = 2,
    private val firstHalfCount: Int = 1,
    private val secondHalfCount: Int = 2,
    private val lateCount: Int = 2,
    private val onDutyCount: Int = 2,
    private val onCategorySelected: (AttendanceCategory) -> Unit,
    private val onRecordClicked: (StudentAttendanceLogRecord) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_RECORD = 1
    }

    fun updateRecords(newRecords: List<StudentAttendanceLogRecord>, category: AttendanceCategory) {
        records = newRecords
        activeCategory = category
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int {
        return if (position == 0) TYPE_HEADER else TYPE_RECORD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            val binding = LayoutAttendanceHeaderBinding.inflate(inflater, parent, false)
            HeaderViewHolder(binding)
        } else {
            val binding = ItemStudentAttendanceRecordBinding.inflate(inflater, parent, false)
            RecordViewHolder(binding)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is HeaderViewHolder) {
            holder.bind()
        } else if (holder is RecordViewHolder) {
            val record = records[position - 1]
            holder.bind(record)
        }
    }

    override fun getItemCount(): Int = records.size + 1

    inner class HeaderViewHolder(private val b: LayoutAttendanceHeaderBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind() {
            b.tvRateValue.text = presenceRateText
            b.tvStatFullDayVal.text = "$fullDayCount"
            b.tvStat1stHalfVal.text = "$firstHalfCount"
            b.tvStat2ndHalfVal.text = "$secondHalfCount"
            b.tvStatLateOdVal.text = "${lateCount + onDutyCount}"

            setupFilterChips(b.chipsContainer)
        }

        private fun setupFilterChips(container: LinearLayout) {
            container.removeAllViews()
            val categories = AttendanceCategory.values()

            for (cat in categories) {
                val btn = Button(context, null, android.R.attr.buttonStyleSmall).apply {
                    val count = when (cat) {
                        AttendanceCategory.ALL -> allRecords.size
                        AttendanceCategory.FULL_DAY -> allRecords.count { it.category == AttendanceCategory.FULL_DAY }
                        AttendanceCategory.FIRST_HALF -> allRecords.count { it.category == AttendanceCategory.FIRST_HALF }
                        AttendanceCategory.SECOND_HALF -> allRecords.count { it.category == AttendanceCategory.SECOND_HALF }
                        AttendanceCategory.LATE -> allRecords.count { it.category == AttendanceCategory.LATE }
                        AttendanceCategory.ON_DUTY -> allRecords.count { it.category == AttendanceCategory.ON_DUTY }
                    }

                    text = "${cat.title} ($count)"
                    textSize = 12f
                    isAllCaps = false
                    setPadding(32, 10, 32, 10)

                    val isSelected = cat == activeCategory
                    if (isSelected) {
                        setBackgroundResource(R.drawable.bg_button_primary)
                        setTextColor(Color.WHITE)
                    } else {
                        setBackgroundResource(R.drawable.bg_card_rounded)
                        setTextColor(Color.parseColor("#475569"))
                    }

                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd = 16
                    }
                    layoutParams = params

                    setOnClickListener {
                        onCategorySelected(cat)
                    }
                }
                container.addView(btn)
            }
        }
    }

    inner class RecordViewHolder(private val b: ItemStudentAttendanceRecordBinding) :
        RecyclerView.ViewHolder(b.root) {

        fun bind(r: StudentAttendanceLogRecord) {
            b.tvDayNumber.text = r.dayNumber
            b.tvMonth.text = r.monthShort
            b.tvWeekday.text = r.dayOfWeek.take(3)

            b.tvCompositePill.text = "[${r.attType}]"

            // Status Badge text and colors
            when (r.category) {
                AttendanceCategory.FULL_DAY -> {
                    if (r.attType == "L/L") {
                        b.tvStatusBadge.text = "Approved Medical Leave"
                        b.tvStatusBadge.setTextColor(AppTheme.primary)
                        b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.primaryLight)
                    } else {
                        b.tvStatusBadge.text = "✕ Full Day Absent"
                        b.tvStatusBadge.setTextColor(AppTheme.Status.dangerText)
                        b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.dangerBg)
                    }
                }
                AttendanceCategory.FIRST_HALF -> {
                    b.tvStatusBadge.text = "½ 1st Half Absent (FN)"
                    b.tvStatusBadge.setTextColor(Color.parseColor("#E67E22"))
                    b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#FEF5E7"))
                }
                AttendanceCategory.SECOND_HALF -> {
                    b.tvStatusBadge.text = "½ 2nd Half Absent (AN)"
                    b.tvStatusBadge.setTextColor(AppTheme.Status.warningText)
                    b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.warningBg)
                }
                AttendanceCategory.LATE -> {
                    b.tvStatusBadge.text = "Late Arrival"
                    b.tvStatusBadge.setTextColor(AppTheme.Status.warningText)
                    b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.warningBg)
                }
                AttendanceCategory.ON_DUTY -> {
                    b.tvStatusBadge.text = "School On Duty (OD)"
                    b.tvStatusBadge.setTextColor(AppTheme.Status.purpleText)
                    b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.purpleBg)
                }
                else -> {
                    b.tvStatusBadge.text = r.statusLabel
                    b.tvStatusBadge.setTextColor(AppTheme.primary)
                    b.tvStatusBadge.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.primaryLight)
                }
            }

            // Forenoon Session Badge
            when (r.forenoonCode) {
                "P" -> {
                    b.tvForenoonPill.text = "FN: Present"
                    b.tvForenoonPill.setTextColor(AppTheme.Status.successText)
                    b.tvForenoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.successBg)
                }
                "~P" -> {
                    b.tvForenoonPill.text = "FN: Late Arrival"
                    b.tvForenoonPill.setTextColor(AppTheme.Status.warningText)
                    b.tvForenoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.warningBg)
                }
                "OD" -> {
                    b.tvForenoonPill.text = "FN: On Duty"
                    b.tvForenoonPill.setTextColor(AppTheme.Status.purpleText)
                    b.tvForenoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.purpleBg)
                }
                "L" -> {
                    b.tvForenoonPill.text = "FN: Leave"
                    b.tvForenoonPill.setTextColor(AppTheme.primary)
                    b.tvForenoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.primaryLight)
                }
                else -> {
                    b.tvForenoonPill.text = "FN: Absent"
                    b.tvForenoonPill.setTextColor(AppTheme.Status.dangerText)
                    b.tvForenoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.dangerBg)
                }
            }

            // Afternoon Session Badge
            when (r.afternoonCode) {
                "P" -> {
                    b.tvAfternoonPill.text = "AN: Present"
                    b.tvAfternoonPill.setTextColor(AppTheme.Status.successText)
                    b.tvAfternoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.successBg)
                }
                "OD" -> {
                    b.tvAfternoonPill.text = "AN: On Duty"
                    b.tvAfternoonPill.setTextColor(AppTheme.Status.purpleText)
                    b.tvAfternoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.purpleBg)
                }
                "L" -> {
                    b.tvAfternoonPill.text = "AN: Leave"
                    b.tvAfternoonPill.setTextColor(AppTheme.primary)
                    b.tvAfternoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.primaryLight)
                }
                else -> {
                    b.tvAfternoonPill.text = "AN: Absent"
                    b.tvAfternoonPill.setTextColor(AppTheme.Status.dangerText)
                    b.tvAfternoonPill.backgroundTintList = android.content.res.ColorStateList.valueOf(AppTheme.Status.dangerBg)
                }
            }

            b.tvRemarks.text = r.remarks ?: "Recorded via School App Register"

            val teacherText = "Marked in App by ${r.markedBy}"
            b.tvAudit.text = if (r.smsSent) {
                "$teacherText\nAutomated SMS Notification Sent"
            } else {
                teacherText
            }

            b.root.setOnClickListener {
                onRecordClicked(r)
            }
        }
    }
}

