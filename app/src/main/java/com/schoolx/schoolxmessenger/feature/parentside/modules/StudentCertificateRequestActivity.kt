package com.schoolx.schoolxmessenger.feature.parentside.modules

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityStudentCertificateRequestBinding
import com.schoolx.schoolxmessenger.databinding.ItemCertificateHistoryCardBinding
import java.text.SimpleDateFormat
import java.util.*

data class CertificateRequestHistory(
    val id: String,
    val type: String,
    val purpose: String,
    val dateText: String,
    val status: String
)

class StudentCertificateRequestActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStudentCertificateRequestBinding
    private val historyList = mutableListOf(
        CertificateRequestHistory("CERT-9082", "Bonafide Certificate", "Passport Application", "Requested on 02 Nov 2026 • Ready for collection", "Approved"),
        CertificateRequestHistory("CERT-8711", "Fee Paid Certificate", "Income Tax Reimbursement", "Requested on 14 Oct 2026 • Dispatched digitally", "Approved")
    )
    private lateinit var adapter: HistoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStudentCertificateRequestBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.headerView)

        val child = SessionManager.selectedChild
        val childName = child?.name ?: "Kavya Shanmugam"
        val std = child?.standardName ?: "5"

        binding.tvHeaderSubtitle.text = "$childName • Class $std Official Documents"
        binding.btnBack.setOnClickListener { finish() }

        setupRecyclerView()
        setupSubmitButton()
    }

    private fun setupRecyclerView() {
        adapter = HistoryAdapter(historyList)
        binding.rvCertHistory.layoutManager = LinearLayoutManager(this)
        binding.rvCertHistory.adapter = adapter
    }

    private fun setupSubmitButton() {
        binding.btnSubmitRequest.setOnClickListener {
            val reason = binding.etReason.text.toString().trim()
            if (reason.isEmpty()) {
                binding.etReason.error = "Please enter reason for certificate"
                return@setOnClickListener
            }

            val certType = when (binding.rgCertTypes.checkedRadioButtonId) {
                binding.rbConduct.id -> "Study & Conduct Certificate"
                binding.rbFeeReceipt.id -> "Fee Paid Certificate"
                binding.rbTransfer.id -> "Transfer Certificate (TC)"
                else -> "Bonafide Certificate"
            }

            com.schoolx.schoolxmessenger.core.utils.ConfirmationDialogHelper.confirmAction(
                context = this,
                title = "Submit Certificate Request",
                message = "Are you sure you want to submit a request for \"$certType\"?",
                confirmText = "Submit",
                onConfirm = {
                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                    val newReq = CertificateRequestHistory(
                        id = "CERT-${(1000..9999).random()}",
                        type = certType,
                        purpose = reason,
                        dateText = "Requested on $dateStr • Under administrative review",
                        status = "Processing"
                    )

                    historyList.add(0, newReq)
                    adapter.notifyItemInserted(0)
                    binding.etReason.text.clear()
                    Toast.makeText(this, "Certificate request submitted successfully!", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    inner class HistoryAdapter(private val list: List<CertificateRequestHistory>) :
        RecyclerView.Adapter<HistoryAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val itemBinding = ItemCertificateHistoryCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = list[position]
            holder.b.tvCertHistoryTitle.text = item.type
            holder.b.tvCertStatusBadge.text = item.status
            holder.b.tvCertPurpose.text = "Reason: ${item.purpose} • Req #${item.id}"
            holder.b.tvCertDate.text = item.dateText
        }

        override fun getItemCount(): Int = list.size

        inner class ViewHolder(val b: ItemCertificateHistoryCardBinding) : RecyclerView.ViewHolder(b.root)
    }
}
