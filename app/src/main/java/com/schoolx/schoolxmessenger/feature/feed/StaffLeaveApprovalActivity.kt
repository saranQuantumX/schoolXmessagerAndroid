package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-22] Principal "Staff Leave Approval" (backend: staff-leave/leave-approvals.routes.ts). Mirrors iOS
// StaffLeaveApproval.swift.
//  - Every staff leave request lands here (Pending tab, newest first) — also late regularizations.
//  - Each card shows the staff member's leave year: per type used / balance (incl. carried-forward days),
//    the balance after approving, and their earlier approved leaves this year.
//  - Approve / Reject (reject asks for a reason). Nobody approves their own leave.
//  Days per year + carry-forward come from the school's leave policy (set in schoolXManagment).
//    startActivity(StaffLeaveApprovalActivity.intent(ctx))

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StaffLeaveApprovalModel : ViewModel() {
    var tab by mutableStateOf("pending")
    var kind by mutableStateOf("leave") // [2026-11-22] leave | regularization (separate tabs)
    var page by mutableStateOf<LeaveApprovalPage?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var busyId by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)

    fun load() {
        loading = true; error = null
        viewModelScope.launch {
            try { page = FeedApi.staffLeaveApprovals(tab, kind) } catch (e: Exception) { error = e.message ?: "Could not load" }
            loading = false
        }
    }

    fun switchTab(t: String) { if (t != tab) { tab = t; page = null; load() } }
    fun switchKind(k: String) { if (k != kind) { kind = k; tab = "pending"; page = null; load() } }

    fun decide(item: LeaveApprovalItem, approve: Boolean, remarks: String) {
        busyId = item.id
        viewModelScope.launch {
            try {
                FeedApi.decideStaffLeave(item.id, approve, remarks)
                show(if (approve) "Leave approved" else "Leave rejected")
                load()
            } catch (e: Exception) {
                show(e.message ?: "Something went wrong")
            }
            busyId = null
        }
    }

    private fun show(text: String) {
        toast = text
        viewModelScope.launch { delay(2200); if (toast == text) toast = null }
    }
}

class StaffLeaveApprovalActivity : ComponentActivity() {
    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, StaffLeaveApprovalActivity::class.java)
    }

    private val model: StaffLeaveApprovalModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FeedSessionExpiry.appContext = applicationContext
        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, null, lightStatusBar = false)
        if (model.page == null) model.load()
        setContent {
            SXTheme {
                val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                CompositionLocalProvider(LocalTopInset provides top) {
                    StaffLeaveApprovalScreen(model) { finish() }
                }
            }
        }
    }
}

private fun leaveColor(hex: String?): Color = try {
    val s = hex.orEmpty().trim().removePrefix("#")
    if (s.length == 6) Color(0xFF000000 or s.toLong(16)) else SX.indigo
} catch (_: Exception) { SX.indigo }

/** 12.0 -> "12", 1.5 -> "1.5" */
private fun num(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else String.format("%.1f", d)

@Composable
fun StaffLeaveApprovalScreen(model: StaffLeaveApprovalModel, onClose: () -> Unit) {
    var approving by remember { mutableStateOf<LeaveApprovalItem?>(null) }
    var rejecting by remember { mutableStateOf<LeaveApprovalItem?>(null) }
    var remarks by rememberSaveable { mutableStateOf("") }

    Box(Modifier.fillMaxSize().background(SX.canvas)) {
        Column(Modifier.fillMaxSize()) {
            SXTopBar("Staff Leave Approval", model.page?.year?.label?.takeIf { it.isNotEmpty() }?.let { "Leave year $it" } ?: "Leave requests from staff") {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Close, "Close", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            // [2026-11-22] Leave and Regularization in separate tabs
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).clip(RoundedCornerShape(12.dp)).background(SX.hairline).padding(3.dp)
            ) {
                listOf("leave" to "Leave", "regularization" to "Regularization").forEach { (k, label) ->
                    val n = if (k == "leave") model.page?.pendingLeaveCount ?: 0 else model.page?.pendingRegularizationCount ?: 0
                    val on = model.kind == k
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) Color.White else Color.Transparent)
                            .clickable { model.switchKind(k) }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) { Text(if (n > 0) "$label ($n)" else label, style = SX.captionBold.copy(color = if (on) SX.indigo else SX.muted, fontSize = 13.sp)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SXChip("Pending", selected = model.tab == "pending", count = model.page?.pendingCount, icon = Icons.Filled.DateRange) { model.switchTab("pending") }
                SXChip("History", selected = model.tab == "history", icon = Icons.Filled.List) { model.switchTab("history") }
            }
            val page = model.page
            when {
                model.loading && page == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
                model.error != null && page == null -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    SXEmptyState(Icons.Filled.Warning, "Couldn't load", model.error.orEmpty())
                    TextButton(onClick = { model.load() }) { Text("Try again", color = SX.indigo) }
                }
                // [2026-12-13] tablet / wide (SXSplit): the same request cards with the same Approve / Reject buttons, two side by side
                page != null && page.items.isNotEmpty() -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (maxWidth >= SXSplit.minWidth) 2 else 1),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(page.items, key = { it.id }) { item ->
                            LeaveApprovalCard(
                                item, busy = model.busyId == item.id,
                                onApprove = { remarks = ""; approving = item },
                                onReject = { remarks = ""; rejecting = item }
                            )
                        }
                    }
                }
                else -> SXEmptyState(
                    if (model.tab == "pending") Icons.Filled.CheckCircle else Icons.Filled.Info,
                    if (model.tab == "pending") "No pending requests" else "No decisions yet",
                    if (model.tab == "pending") "New staff leave requests will appear here." else "Approved and rejected leaves of this year appear here."
                )
            }
        }
        model.toast?.let { SXToast(it, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp)) }
    }

    approving?.let { item ->
        AlertDialog(
            onDismissRequest = { approving = null },
            title = { Text("Approve leave?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summaryLine(item))
                    item.balanceAfter?.let { Text("${item.code} balance after approval: ${num(it)} day(s)", color = if (item.exceedsBalance) SX.red else SX.ink) }
                    if (item.exceedsBalance) Text("This is more than the available balance.", color = SX.red)
                    OutlinedTextField(remarks, { remarks = it }, label = { Text("Remarks (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { approving = null; model.decide(item, true, remarks) }) { Text("Approve", color = SX.green) } },
            dismissButton = { TextButton(onClick = { approving = null }) { Text("Cancel") } }
        )
    }
    rejecting?.let { item ->
        AlertDialog(
            onDismissRequest = { rejecting = null },
            title = { Text("Reject leave?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summaryLine(item))
                    OutlinedTextField(remarks, { remarks = it }, label = { Text("Reason for rejecting") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(onClick = { rejecting = null; model.decide(item, false, remarks) }) { Text("Reject", color = SX.red) } },
            dismissButton = { TextButton(onClick = { rejecting = null }) { Text("Cancel") } }
        )
    }
}

private fun summaryLine(i: LeaveApprovalItem): String =
    "${i.staff.name} · ${i.daysText} · ${i.fromText}" + if (i.toText != i.fromText) " to ${i.toText}" else ""

@Composable
private fun LeaveApprovalCard(item: LeaveApprovalItem, busy: Boolean, onApprove: () -> Unit, onReject: () -> Unit) {
    var showPrevious by remember { mutableStateOf(false) }
    val typeBalance = item.year.types.firstOrNull { it.code == item.code }
    val (statusText, statusFg, statusBg) = when (item.status) {
        "approved", "accepted" -> Triple("Approved", SX.green, SX.greenBg)
        "rejected" -> Triple("Rejected", SX.red, SX.redBg)
        else -> Triple("Pending", SX.amber, SX.amberBg)
    }
    val typeColor = leaveColor(item.color)

    Column(Modifier.fillMaxWidth().sxCard(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Who
        Row(verticalAlignment = Alignment.CenterVertically) {
            SXAvatar(item.staff.name, 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.staff.name, style = SX.headline)
                Text(listOfNotNull(item.staff.role?.replaceFirstChar { it.uppercase() }, item.staff.staffIdNumber).joinToString(" · "), style = SX.caption)
            }
            SXTag(statusText, statusFg, statusBg)
        }

        // What
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SXTag(if (item.isRegularization) (if (item.regKind == "absent") "Missed punch" else "Late") else item.leaveType, typeColor, typeColor.copy(alpha = 0.12f))
                Spacer(Modifier.width(8.dp))
                Text(item.daysText, style = SX.captionBold)
                if (item.isUrgent) { Spacer(Modifier.width(8.dp)); SXTag("URGENT", Color.White, SX.red) } // [2026-11-22]
                Spacer(Modifier.weight(1f))
                Text("Applied ${item.appliedText}", style = SX.caption)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DateRange, null, tint = SX.indigo, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(dateLine(item), style = SX.body)
            }
            Text(item.reason, style = SX.caption)
            if (!item.remarks.isNullOrBlank() && item.status != "pending") Text("Remarks: ${item.remarks}", style = SX.caption.copy(color = SX.ink))
        }

        // Balance of this type
        if (!item.isRegularization && typeBalance != null) {
            val warn = item.exceedsBalance
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (warn) SX.redBg else SX.tint).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (warn) Icons.Filled.Warning else Icons.Filled.Info, null, tint = if (warn) SX.red else SX.indigo, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("${typeBalance.name}: ${num(typeBalance.balance)} of ${num(typeBalance.total)} days left", style = SX.captionBold.copy(color = if (warn) SX.red else SX.ink))
                    if (typeBalance.carried > 0) Text("${num(typeBalance.allotted)} this year + ${num(typeBalance.carried)} carried forward", style = SX.caption)
                    if (item.balanceAfter != null && item.status == "pending") {
                        Text(if (warn) "Not enough balance for this request" else "After approval: ${num(item.balanceAfter)} left", style = SX.caption.copy(color = if (warn) SX.red else SX.muted))
                    }
                }
            }
        }

        // This leave year, all types (not for regularization)
        if (!item.isRegularization) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                Text("Leave year ${item.year.label}", style = SX.captionBold)
                Spacer(Modifier.weight(1f))
                Text("Taken ${num(item.year.totals.used)} · Left ${num(item.year.totals.balance)}", style = SX.caption)
            }
            item.year.types.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { t ->
                        val c = leaveColor(t.color)
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.copy(alpha = 0.08f)).padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(t.code, style = SX.caption.copy(color = c, fontWeight = FontWeight.Bold, fontSize = 11.sp))
                            Text("${num(t.balance)}/${num(t.total)}", style = SX.headline.copy(fontSize = 15.sp))
                            Text("used ${num(t.used)}", style = SX.caption.copy(fontSize = 10.5.sp))
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        // Earlier leaves this year
        if (item.isRegularization) {
            // regularization: no leave history needed
        } else if (item.previousCount > 0) {
            Row(Modifier.fillMaxWidth().clickable { showPrevious = !showPrevious }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Earlier leaves this year (${item.previousCount})", style = SX.captionBold.copy(color = SX.indigo))
                Spacer(Modifier.weight(1f))
                Icon(if (showPrevious) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = SX.indigo)
            }
            if (showPrevious) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.previousLeaves.forEach { l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(l.code, style = SX.caption.copy(color = leaveColor(l.color), fontWeight = FontWeight.Bold, fontSize = 11.sp), modifier = Modifier.width(34.dp))
                            Text(l.fromText + if (l.toText != l.fromText) " – ${l.toText}" else "", style = SX.caption.copy(color = SX.ink))
                            Spacer(Modifier.weight(1f))
                            Text(l.daysText, style = SX.caption)
                        }
                    }
                }
            }
        } else if (item.status == "pending") {
            Text("No other leave taken this year", style = SX.caption)
        }

        // Actions
        if (item.status == "pending") {
            if (item.isOwn) {
                Text("This is your own request — it needs another approver.", style = SX.caption)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(SX.redBg).clickable(enabled = !busy) { onReject() },
                        contentAlignment = Alignment.Center
                    ) { Text("Reject", style = SX.headline.copy(color = SX.red, fontSize = 15.sp)) }
                    Row(
                        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(SX.green).clickable(enabled = !busy) { onApprove() },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (busy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Approve", style = SX.headline.copy(color = Color.White, fontSize = 15.sp))
                    }
                }
            }
        }
    }
}

private fun dateLine(i: LeaveApprovalItem): String {
    var s = i.fromText
    if (i.fSession == "Afternoon") s += " (AN)"
    if (i.toText != i.fromText) s += "  →  ${i.toText}"
    if (i.tSession == "Forenoon") s += " (FN)"
    return s
}
