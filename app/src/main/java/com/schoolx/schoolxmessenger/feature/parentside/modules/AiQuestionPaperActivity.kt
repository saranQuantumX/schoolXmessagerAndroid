package com.schoolx.schoolxmessenger.feature.parentside.modules

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.card.MaterialCardView
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityAiQuestionPaperBinding

class AiQuestionPaperActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAiQuestionPaperBinding

    private data class QaStandard(
        val name: String,
        val subtitle: String,
        val accentHex: String,
        val subjects: List<String>
    )

    private val standards = listOf(
        QaStandard("Standard 10", "SSLC / Board Prep Question Papers • 5 Subjects", "#2563EB", listOf("Mathematics", "Science", "Social Science", "English", "Tamil")),
        QaStandard("Standard 11", "Higher Secondary First Year • 6 Subjects", "#7C3AED", listOf("Physics", "Chemistry", "Mathematics", "Biology", "Computer Science", "English")),
        QaStandard("Standard 12", "Higher Secondary Board Exam • 6 Subjects", "#059669", listOf("Physics", "Chemistry", "Mathematics", "Biology", "Computer Science", "English"))
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAiQuestionPaperBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.topHeaderLayout, lightStatusBar = false)
        binding.btnBack.setOnClickListener { finish() }

        renderStandardCards()
    }

    private fun renderStandardCards() {
        val container = binding.standardsContainer
        container.removeAllViews()
        val dp = resources.displayMetrics.density

        standards.forEach { std ->
            val card = MaterialCardView(this).apply {
                radius = 16 * dp
                cardElevation = 3 * dp
                setCardBackgroundColor(Color.WHITE)
                strokeWidth = (1 * dp).toInt()
                strokeColor = com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.cardBorder))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * dp).toInt() }
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val p = (16 * dp).toInt()
                setPadding(p, p, p, p)
            }

            val iconBox = MaterialCardView(this).apply {
                radius = 12 * dp
                cardElevation = 0f
                setCardBackgroundColor(Color.parseColor(std.accentHex))
                layoutParams = LinearLayout.LayoutParams((46 * dp).toInt(), (46 * dp).toInt())
            }
            val icon = ImageView(this).apply {
                setImageResource(R.drawable.ic_doc)
                setColorFilter(Color.WHITE)
                val pad = (11 * dp).toInt()
                setPadding(pad, pad, pad, pad)
            }
            iconBox.addView(icon)

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (14 * dp).toInt()
                }
            }
            textCol.addView(TextView(this).apply {
                text = std.name
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.textPrimary)))
            })
            textCol.addView(TextView(this).apply {
                text = std.subtitle
                textSize = 12f
                setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.textSecondary)))
            })

            val chevron = ImageView(this).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.textMuted)))
            }

            row.addView(iconBox)
            row.addView(textCol)
            row.addView(chevron)
            card.addView(row)

            card.setOnClickListener { showSubjectDialog(std) }
            container.addView(card)
        }
    }

    private fun showSubjectDialog(std: QaStandard) {
        val subjectsArr = std.subjects.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("${std.name} — Select Subject")
            .setItems(subjectsArr) { _, which ->
                val subj = subjectsArr[which]
                AlertDialog.Builder(this)
                    .setTitle("${std.name} • $subj")
                    .setMessage(
                        "Sample Sets Available:\n" +
                            "• Half-Yearly Model Question Paper (100 Marks)\n" +
                            "• Unit Test 1 — Chapter 1 to 3 (50 Marks)\n" +
                            "• Full Syllabus Revision Paper\n\n" +
                            "Ready for classroom distribution & preview."
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
