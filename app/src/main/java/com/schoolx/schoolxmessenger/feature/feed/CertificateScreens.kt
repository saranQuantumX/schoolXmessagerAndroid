package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-03] Certificates (parent app): ask the school for a Bonafide, Study & Conduct, Transfer (TC) or Fee paid
// certificate, see the school's answer, and see the child's fee status at the top: "₹x still due" or "Fees fully
// paid" (a school usually asks for fees to be cleared before a TC). Replaces the old screen that never sent anything.
// API: GET /certificate/my-requests?student_id=, POST /certificate/send-request. Same as iOS SXCertificates.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

data class CertFee(val pending: Int = 0, val overdue: Int = 0, val fullyPaid: Boolean = true)
data class CertRequests(val fee: CertFee? = null, val types: List<String> = emptyList(), val requests: List<Req> = emptyList()) {
    data class Req(val id: String = "", val type: String = "", val reason: String? = null, val status: String = "pending", val remarks: String? = null, val askedOn: String = "")
}

private fun rsC(n: Int) = "₹" + java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)

/** the fee line: green "Fees fully paid", or red "₹x still due" (with the overdue part) */
@Composable
fun CertFeeCard(fee: CertFee, tc: Boolean, onFees: () -> Unit) {
    val paid = fee.fullyPaid
    val fg = if (paid) SX.green else SX.red
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (paid) SX.greenBg else SX.redBg).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(if (paid) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = fg, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (paid) "Fees fully paid" else "${rsC(fee.pending)} fee still due", style = SX.headline.copy(color = fg))
            Text(
                when {
                    paid -> "Nothing is pending for this child."
                    fee.overdue > 0 -> "${rsC(fee.overdue)} is past its due date." + if (tc) " Please clear fees before the TC is issued." else ""
                    else -> "Not yet due." + if (tc) " Please clear fees before the TC is issued." else ""
                }, style = SX.caption.copy(color = SX.ink)
            )
        }
        if (!paid) TextButton(onClick = onFees) { Text("View fees", color = fg, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun ParentCertificatesScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<CertRequests?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    var type by remember { mutableStateOf("Bonafide Certificate") }
    var reason by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) { try { data = FeedApi.myCertificates(FeedSession.studentId); error = null } catch (e: Exception) { error = e.message } }
    val sub = listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ")
    SAScaffold("Certificates", sub, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val tc = type.contains("TC") || type.startsWith("Transfer")
                d.fee?.let { f -> item { CertFeeCard(f, tc) { ctx.startActivity(StudentAppActivity.intent(ctx, "fees")) } } }
                item {
                    Column(Modifier.fillMaxWidth().sxCard(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Ask for a certificate", style = SX.headline)
                        d.types.ifEmpty { listOf("Bonafide Certificate", "Study & Conduct Certificate", "Transfer Certificate (TC)", "Fee Paid Certificate") }.forEach { t ->
                            val on = t == type
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) SX.tint else Color.Transparent)
                                .border(1.5.dp, if (on) SX.indigo else SX.hairline, RoundedCornerShape(12.dp)).clickable { type = t }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(18.dp).clip(CircleShape).border(2.dp, if (on) SX.indigo else SX.muted, CircleShape), contentAlignment = Alignment.Center) {
                                    if (on) Box(Modifier.size(9.dp).clip(CircleShape).background(SX.indigo))
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(t, style = SX.body.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal))
                            }
                        }
                        OutlinedTextField(reason, { if (it.length <= 300) reason = it }, label = { Text("Why do you need it?") }, placeholder = { Text("e.g. Passport application") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        SXPrimaryButton(if (sending) "Sending…" else "Send to school", isLoading = sending, enabled = reason.trim().length >= 3 && !sending) {
                            sending = true
                            scope.launch {
                                try {
                                    FeedApi.requestCertificate(FeedSession.studentId, type, reason.trim())
                                    android.widget.Toast.makeText(ctx, "Sent. The school office will tell you when it is ready.", android.widget.Toast.LENGTH_LONG).show()
                                    reason = ""; reload++
                                } catch (e: Exception) { android.widget.Toast.makeText(ctx, e.message, android.widget.Toast.LENGTH_LONG).show() }
                                sending = false
                            }
                        }
                    }
                }
                item { Text("My requests", style = SX.headline, modifier = Modifier.padding(top = 4.dp)) }
                if (d.requests.isEmpty()) item { SXEmptyState(Icons.Filled.Description, "No requests yet", "Requests you send show here with the school's answer.") }
                items(d.requests, key = { it.id }) { r ->
                    val (label, fg, bg) = when (r.status) {
                        "completed" -> Triple("Ready · collect from office", SX.green, SX.greenBg)
                        "rejected" -> Triple("Not issued", SX.red, SX.redBg)
                        "approved" -> Triple("Approved", SX.indigo, SX.tint)
                        else -> Triple("Waiting", SX.amber, SX.amberBg)
                    }
                    Column(Modifier.fillMaxWidth().sxCard(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(r.type, style = SX.headline.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                            Text(label, style = SX.caption.copy(color = fg, fontWeight = FontWeight.SemiBold), modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp))
                        }
                        Text(listOfNotNull(r.reason, "asked ${SAFmt.fmt(r.askedOn, "d MMM")}").joinToString(" · "), style = SX.caption)
                        r.remarks?.takeIf { it.isNotBlank() }?.let { Text(if (r.status == "rejected") "School: $it" else it, style = SX.caption.copy(color = SX.ink)) }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}
