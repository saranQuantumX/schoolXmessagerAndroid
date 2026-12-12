package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-03] Fees (parent app): what the school set for this child, term by term, what is paid, what is due,
// and the receipts. Read only: parents pay at the school office; the office's receipt shows here at once.
// GET /erp/fees/child?student_id=… (enabled=false when the school does not use the fee module). Same as iOS SXFees.swift.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// [2026-12-03] covered = what a scholarship (government / trust) pays; toPay = the family's part; balance = what the family still owes
data class ChildFees(
    val enabled: Boolean = false,
    val total: Int = 0,
    val covered: Int = 0,
    val toPay: Int = 0,
    val paid: Int = 0,
    val balance: Int = 0,
    val overdue: Int = 0,
    val terms: List<Term>? = null,
    val scholarships: List<Scholarship>? = null,
    val receipts: List<Receipt>? = null
) {
    data class Term(val id: String = "", val name: String = "", val year: String? = null, val dueDate: String? = null, val overdue: Boolean = false,
                    val amount: Int = 0, val covered: Int = 0, val toPay: Int = 0, val paid: Int = 0, val balance: Int = 0, val lines: List<Line>? = null)
    data class Line(val id: String = "", val head: String = "", val amount: Int = 0, val covered: Int = 0, val paid: Int = 0, val balance: Int = 0)
    data class Scholarship(val id: String = "", val name: String = "", val payerLabel: String = "", val covers: String = "", val total: Int = 0)
    data class Receipt(val id: String = "", val no: String = "", val date: String? = null, val amount: Int = 0, val mode: String = "", val reference: String? = null,
                       val payer: String? = null, val scholarship: String? = null)
}

/** ₹1,25,000 (Indian grouping) */
fun rupees(n: Int): String = "₹" + java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(n)

@Composable
fun ParentFeesScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<ChildFees?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        try { data = FeedApi.childFees(FeedSession.schoolId, FeedSession.studentId); error = null } catch (e: Exception) { error = e.message }
    }
    val sub = listOf(FeedSession.childName, FeedSession.childClass).filter { it.isNotEmpty() }.joinToString(" · ")
    SAScaffold("Fees", sub, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            !d.enabled -> SXEmptyState(Icons.Filled.CurrencyRupee, "Fees are not in the app yet", "Your school does not show fees in the app. Please ask the school office.")
            d.terms.isNullOrEmpty() -> SXEmptyState(Icons.Filled.CurrencyRupee, "No fees yet", "When the school sets this year’s fees, each term and its due date shows here.")
            else -> SXCardGrid {  // [2026-12-13] tablet / wide: the same cards two side by side; phone = one column as before
                item(span = SXFullSpan) { FeeSummary(d) }
                items(d.terms.orEmpty(), key = { it.id }) { FeeTermCard(it) }
                if (!d.receipts.isNullOrEmpty()) {
                    item(span = SXFullSpan) { Text("Receipts", style = SX.headline, modifier = Modifier.padding(top = 6.dp)) }
                    items(d.receipts.orEmpty(), key = { it.id }) { r ->
                        Row(Modifier.fillMaxWidth().sxCard(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.no, style = SX.captionBold)
                                Text(listOfNotNull(r.date?.let { SAFmt.fmt(it, "d MMM yyyy") }, r.mode, if (r.payer == "scholarship") "from ${r.scholarship ?: "scholarship"}" else null).joinToString(" · "), style = SX.caption)
                            }
                            Text(rupees(r.amount), style = SX.headline)
                        }
                    }
                }
                item(span = SXFullSpan) { Text("Pay at the school office. Your receipt shows here as soon as the office enters it.", style = SX.caption, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)) }
            }
        }
    }
}

@Composable
private fun FeeSummary(d: ChildFees) {
    Column(Modifier.fillMaxWidth().sxCard(18.dp)) {
        Text(if (d.balance > 0) "To pay" else "All paid", style = SX.caption)
        Text(rupees(d.balance), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = if (d.overdue > 0) SX.red else if (d.balance == 0) SX.green else SX.ink)
        Spacer(Modifier.height(8.dp))
        SXProgressBar(if (d.toPay > 0) d.paid.toFloat() / d.toPay else if (d.total > 0) 1f else 0f)
        Spacer(Modifier.height(6.dp))
        Text("Paid ${rupees(d.paid)} of ${rupees(if (d.covered > 0) d.toPay else d.total)} this year", style = SX.caption)
        // [2026-12-03] scholarship: the government / trust pays part of the fee
        d.scholarships.orEmpty().forEach { sc ->
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.greenBg).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("${sc.name} pays ${rupees(sc.total)}", style = SX.captionBold.copy(color = SX.green))
                Text(listOf(sc.payerLabel, sc.covers).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption)
            }
        }
        if (d.covered > 0) {
            Spacer(Modifier.height(6.dp))
            Text("Fee ${rupees(d.total)} − scholarship ${rupees(d.covered)} = you pay ${rupees(d.toPay)}", style = SX.caption)
        }
        if (d.overdue > 0) {
            Spacer(Modifier.height(8.dp))
            Text("${rupees(d.overdue)} is past its due date", style = SX.captionBold.copy(color = SX.red),
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(SX.redBg).padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun FeeTermCard(t: ChildFees.Term) {
    Column(Modifier.fillMaxWidth().sxCard(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.name, style = SX.headline)
                Text(listOfNotNull(t.dueDate?.let { "Due by " + SAFmt.fmt(it, "d MMM yyyy") }, t.year).joinToString(" · "), style = SX.caption)
            }
            when {
                t.balance == 0 -> SXTag("Paid", fg = SX.green, bg = SX.greenBg)
                t.overdue -> SXTag("Overdue", fg = SX.red, bg = SX.redBg)
                t.paid > 0 -> SXTag("Part paid", fg = SX.amber, bg = SX.amberBg)
                else -> SXTag("Due")
            }
        }
        t.lines.orEmpty().forEach { l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.head, style = SX.body.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
                Text(rupees(l.amount), style = SX.body.copy(fontSize = 14.sp))
            }
            // [2026-12-03] part paid: what is paid and what is still left on this fee
            if (l.paid > 0 && l.balance > 0) Text("  ${rupees(l.paid)} paid · ${rupees(l.balance)} left", style = SX.caption.copy(color = SX.amber))
            if (l.covered > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("  Scholarship", style = SX.caption.copy(color = SX.green), modifier = Modifier.weight(1f))
                Text("− ${rupees(l.covered)}", style = SX.caption.copy(color = SX.green))
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(SX.canvas).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (t.paid > 0) "Paid ${rupees(t.paid)}" else "Not paid yet", style = SX.caption, modifier = Modifier.weight(1f))
            Text(if (t.balance > 0) "Balance ${rupees(t.balance)}" else "Nothing due", style = SX.captionBold.copy(color = if (t.balance > 0 && t.overdue) SX.red else if (t.balance > 0) SX.ink else SX.green))
        }
    }
}

// ================================================================================================
// [2026-12-03] Principal: fees on Today (collected, pending, today) and the Fee collection report
// (this year / this month / today; class-wise, fee-type-wise, children who owe; reminder call buttons).
// GET /erp/fees/summary, GET /erp/fees/report, POST /erp/fees/remind. Same as iOS SXFees.swift.

data class FeeSummary(val year: String = "", val expected: Int = 0, val collected: Int = 0, val overdue: Int = 0,
                      val parents: Part? = null, val today: Today? = null, val scholarships: Sch? = null) {
    data class Part(val expected: Int = 0, val collected: Int = 0, val pending: Int = 0)
    data class Today(val total: Int = 0, val cash: Int = 0, val online: Int = 0, val receipts: Int = 0)
    data class Sch(val covered: Int = 0, val received: Int = 0, val pending: Int = 0)
}
data class FeeReport(val year: Year? = null, val years: List<Year>? = null, val from: String = "", val to: String = "", val currentYear: Boolean = true,
                     val fees: Int = 0, val collected: Int = 0, val collectedAllTime: Int = 0, val pending: Int = 0, val scholarshipPending: Int = 0, val childrenDue: Int = 0,
                     val classes: List<Row>? = null, val heads: List<Row>? = null, val children: List<Kid>? = null) {
    data class Year(val id: String = "", val label: String = "")
    data class Row(val standardId: String? = null, val headId: String? = null, val name: String = "", val fees: Int = 0, val collected: Int = 0, val pending: Int = 0, val childrenDue: Int = 0)
    data class Kid(val id: String = "", val name: String = "", val className: String = "", val admissionNo: String = "", val fatherName: String? = null, val mobile: String? = null,
                   val fees: Int = 0, val paid: Int = 0, val pending: Int = 0, val headsDue: List<String>? = null, val lastPaid: String? = null)
}
data class FeeRemindResult(val families: Int = 0, val children: Int = 0, val calls: Int = 0, val callAvailable: Boolean = false, val message: String = "")

/** Today card for the principal: shows only when the school uses the fee module */
@Composable
fun FeeTodayCard() {
    var s by remember { mutableStateOf<FeeSummary?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        try { s = FeedApi.feeSummary(FeedSession.schoolId) } catch (e: Exception) {
            // [2026-12-03] say why instead of hiding: module off for the school, or the server not updated yet
            val m = e.message.orEmpty()
            note = when {
                m.contains("not switched on", true) -> "Fee module is off for your school. Ask the SchoolX team to switch it on."
                m.contains("available yet", true) || m.contains("not found", true) || m.contains("404") -> "Fees will show here after the SchoolX server update."
                m.contains("academic year", true) -> "Set the academic year on the website to see fees."
                else -> null
            }
        }
    }
    note?.let { n ->
        Row(Modifier.fillMaxWidth().sxCard(14.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(Icons.Filled.CurrencyRupee, null, tint = SX.indigo)
            Spacer(Modifier.width(10.dp))
            Column { Text("Fees", style = SX.headline); Text(n, style = SX.caption) }
        }
        return
    }
    val d = s ?: return
    Column(Modifier.fillMaxWidth().sxCard().clickable { ctx.startActivity(StudentAppActivity.intent(ctx, "fee_report")) }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Fees · ${d.year}", style = SX.headline, modifier = Modifier.weight(1f))
            Text("Report ›", style = SX.captionBold.copy(color = SX.indigo))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FeeStat("Collected", rupees(d.collected), SX.green, Modifier.weight(1f))
            FeeStat("Pending", rupees(d.parents?.pending ?: 0), if ((d.parents?.pending ?: 0) > 0) SX.red else SX.ink, Modifier.weight(1f))
            FeeStat("Today", rupees(d.today?.total ?: 0), SX.ink, Modifier.weight(1f))
        }
        SXProgressBar(if (d.expected > 0) d.collected.toFloat() / d.expected else 0f)
        Text(listOfNotNull("${if (d.expected > 0) d.collected * 100 / d.expected else 0}% of ${rupees(d.expected)}", if (d.overdue > 0) "${rupees(d.overdue)} past due" else null,
            (d.scholarships?.pending ?: 0).takeIf { it > 0 }?.let { "scholarships to come ${rupees(it)}" }).joinToString(" · "), style = SX.caption)
    }
}

@Composable
private fun FeeStat(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(SX.canvas).padding(10.dp)) {
        Text(label, style = SX.caption)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}

/** Fee collection report (principal / fee staff): period, class-wise, fee-type-wise, children who owe, reminders */
@Composable
fun FeeReportScreen(onBack: () -> Unit) {
    var data by remember { mutableStateOf<FeeReport?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var period by remember { mutableStateOf("year") }   // year, month, today
    var yearId by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf("classes") }
    var reload by remember { mutableStateOf(0) }
    var remind by remember { mutableStateOf<Pair<String, Map<String, Any>>?>(null) }   // title + body
    var teachers by remember { mutableStateOf<Pair<String, Map<String, Any>>?>(null) }   // [2026-12-03] tell class teachers
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(reload, period, yearId) {
        val today = SAFmt.today()
        val (from, to) = when (period) { "month" -> today.substring(0, 8) + "01" to today; "today" -> today to today; else -> null to null }
        try { data = FeedApi.feeReport(FeedSession.schoolId, yearId, from, to); error = null } catch (e: Exception) { error = e.message }
    }
    SAScaffold("Fee collection", data?.year?.label?.let { "Academic year $it" }, onBack) {
        val d = data
        when {
            d == null && error != null -> SAError(error!!) { reload++ }
            d == null -> androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = SX.indigo) }
            else -> SXCardGrid {  // [2026-12-13] tablet / wide: the same cards two side by side; phone = one column as before
                item(span = SXFullSpan) {
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SXChip("This year", period == "year") { period = "year" }
                        SXChip("This month", period == "month") { period = "month" }
                        SXChip("Today", period == "today") { period = "today" }
                        d.years.orEmpty().filter { it.id != d.year?.id }.forEach { y -> SXChip(y.label, false) { yearId = y.id; period = "year" } }
                        if (yearId != null) SXChip("Back to this year", false) { yearId = null }
                    }
                }
                item(span = SXFullSpan) {
                    Column(Modifier.fillMaxWidth().sxCard(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${SAFmt.fmt(d.from, "d MMM yyyy")} – ${SAFmt.fmt(d.to, "d MMM yyyy")}", style = SX.caption)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FeeStat("Collected", rupees(d.collected), SX.green, Modifier.weight(1f))
                            FeeStat("Pending", rupees(d.pending), if (d.pending > 0) SX.red else SX.ink, Modifier.weight(1f))
                        }
                        Text("Fees of the year ${rupees(d.fees)} · collected so far ${rupees(d.collectedAllTime)} · ${d.childrenDue} children owe" +
                            (if (d.scholarshipPending > 0) " · scholarships to come ${rupees(d.scholarshipPending)}" else ""), style = SX.caption)
                    }
                }
                item(span = SXFullSpan) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SXChip("Class-wise", tab == "classes") { tab = "classes" }
                        SXChip("Fee type", tab == "heads") { tab = "heads" }
                        SXChip("Children", tab == "children", d.children.orEmpty().size) { tab = "children" }
                    }
                }
                when (tab) {
                    "classes", "heads" -> {
                        val rows = if (tab == "classes") d.classes.orEmpty() else d.heads.orEmpty()
                        if (rows.isEmpty()) item(span = SXFullSpan) { SXEmptyState(Icons.Filled.CurrencyRupee, "Nothing here", "No fees for this year yet.") }
                        items(rows, key = { (it.standardId ?: it.headId ?: it.name) }) { r ->
                            Column(Modifier.fillMaxWidth().sxCard(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text((if (tab == "classes") "Class " else "") + r.name, style = SX.headline, modifier = Modifier.weight(1f))
                                    Text(if (r.pending > 0) rupees(r.pending) else "Nil", style = SX.headline.copy(color = if (r.pending > 0) SX.red else SX.green))
                                }
                                SXProgressBar(if (r.fees > 0) (r.fees - r.pending).toFloat() / r.fees else 1f)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Fees ${rupees(r.fees)} · collected in dates ${rupees(r.collected)} · ${r.childrenDue} owe", style = SX.caption, modifier = Modifier.weight(1f))
                                    if (r.pending > 0 && d.currentYear) androidx.compose.material3.TextButton(onClick = {
                                        remind = (if (tab == "classes") "Class ${r.name}" else "${r.name} not paid") to (if (tab == "classes") mapOf("standard_id" to (r.standardId ?: "")) else mapOf("head_id" to (r.headId ?: "")))
                                    }) { Text("Remind", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
                                    // [2026-12-03] the class teacher gets the list of who has not paid (app message)
                                    if (r.pending > 0 && d.currentYear) androidx.compose.material3.TextButton(onClick = {
                                        teachers = (if (tab == "classes") "Class ${r.name}" else "${r.name} not paid") to (if (tab == "classes") mapOf("standard_id" to (r.standardId ?: "")) else mapOf("head_id" to (r.headId ?: "")))
                                    }) { Text(if (tab == "classes") "Class teacher" else "Class teachers", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }
                    }
                    else -> {
                        val kids = d.children.orEmpty()
                        if (kids.isEmpty()) item(span = SXFullSpan) { SXEmptyState(Icons.Filled.CurrencyRupee, "Nobody owes", "Every family has paid for this year.") }
                        else if (d.currentYear) item(span = SXFullSpan) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SXPrimaryButton("Remind all ${kids.size} families", Modifier.fillMaxWidth()) { remind = "${kids.size} families who owe" to mapOf("student_ids" to kids.map { it.id }) }
                                // [2026-12-03] every class teacher gets their class's list
                                androidx.compose.material3.OutlinedButton(onClick = { teachers = "Every class" to emptyMap() }, modifier = Modifier.fillMaxWidth()) { Text("Tell class teachers who has not paid", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                        items(kids, key = { it.id }) { k ->
                            Column(Modifier.fillMaxWidth().sxCard(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(k.name, style = SX.headline)
                                        Text(listOfNotNull(k.className, k.admissionNo, k.fatherName, k.mobile).filter { it.isNotEmpty() }.joinToString(" · "), style = SX.caption)
                                    }
                                    Text(rupees(k.pending), style = SX.headline.copy(color = SX.red))
                                }
                                Text("Paid ${rupees(k.paid)} of ${rupees(k.fees)}" + (k.lastPaid?.let { " · last paid ${SAFmt.fmt(it, "d MMM")}" } ?: " · not paid yet") +
                                    (if (!k.headsDue.isNullOrEmpty()) " · due: ${k.headsDue.joinToString(", ")}" else ""), style = SX.caption)
                                if (d.currentYear) Row {
                                    Spacer(Modifier.weight(1f))
                                    androidx.compose.material3.TextButton(onClick = { remind = k.name to mapOf("student_ids" to listOf(k.id)) }) { Text("Remind", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    remind?.let { (title, body) -> FeeRemindDialog(title, body, onDone = { remind = null }, ctx = ctx) }
    teachers?.let { (title, body) -> FeeTeacherDialog(title, body, onDone = { teachers = null }, ctx = ctx) }
}

// [2026-12-03] Remind class teachers: each class teacher gets an app message listing the children of their class
// whose parents still owe (POST /erp/fees/remind-teachers). Preview first: which classes, which teacher.
data class FeeTeacherResult(val teachers: Int = 0, val children: Int = 0, val amount: Int = 0, val sections: List<Sec> = emptyList(), val noTeacher: List<String> = emptyList()) {
    data class Sec(val sectionId: String = "", val name: String = "", val classTeacher: String? = null, val children: Int = 0, val amount: Int = 0)
}

@Composable
private fun FeeTeacherDialog(title: String, body: Map<String, Any>, onDone: () -> Unit, ctx: android.content.Context) {
    var preview by remember { mutableStateOf<FeeTeacherResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(body) { try { preview = FeedApi.feeRemindTeachers(FeedSession.schoolId, body + mapOf("preview" to true)) } catch (e: Exception) { err = e.message } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Tell class teachers", style = SX.headline) },
        text = {
            val p = preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = SX.caption)
                when {
                    err != null -> Text(err!!, style = SX.body.copy(color = SX.red))
                    p == null -> CircularProgressIndicator(color = SX.indigo)
                    else -> {
                        Text(if (p.teachers > 0) "Each class teacher gets the list of their class: ${p.children} children, ${rupees(p.amount)} in all." else "No class teacher to send to.", style = SX.body)
                        p.sections.take(8).forEach { r ->
                            Row { Text(r.name, style = SX.captionBold, modifier = Modifier.width(56.dp)); Text(r.classTeacher ?: "No class teacher", style = SX.caption.copy(color = if (r.classTeacher == null) SX.red else SX.muted), modifier = Modifier.weight(1f)); Text("${r.children} · ${rupees(r.amount)}", style = SX.caption) }
                        }
                        if (p.sections.size > 8) Text("and ${p.sections.size - 8} more classes", style = SX.caption)
                        if (p.noTeacher.isNotEmpty()) Text("No class teacher for ${p.noTeacher.joinToString(", ")}: left out.", style = SX.caption)
                        Text("App message to the teacher only, not to parents. Once a day.", style = SX.caption)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = (preview?.teachers ?: 0) > 0 && !sending, onClick = {
                sending = true
                scope.launch {
                    try { FeedApi.feeRemindTeachers(FeedSession.schoolId, body)
                        android.widget.Toast.makeText(ctx, "Sent to ${preview?.teachers ?: 0} class teacher(s)", android.widget.Toast.LENGTH_LONG).show(); onDone()
                    } catch (e: Exception) { err = e.message; sending = false }
                }
            }) { Text(if (sending) "Sending…" else "Send", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDone) { Text("Not now") } }
    )
}

/** preview → "Send to N families (and ring them)" → send */
@Composable
private fun FeeRemindDialog(title: String, body: Map<String, Any>, onDone: () -> Unit, ctx: android.content.Context) {
    var preview by remember { mutableStateOf<FeeRemindResult?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var ring by remember { mutableStateOf(true) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(body) { try { preview = FeedApi.feeRemind(FeedSession.schoolId, body + mapOf("kind" to "unpaid", "preview" to true)) } catch (e: Exception) { err = e.message } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Remind: $title", style = SX.headline) },
        text = {
            val p = preview
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    err != null -> Text(err!!, style = SX.body.copy(color = SX.red))
                    p == null -> CircularProgressIndicator(color = SX.indigo)
                    else -> {
                        Text(if (p.families > 0) "Goes to ${p.families} famil${if (p.families == 1) "y" else "ies"}." else "Nobody to remind.", style = SX.body)
                        Text(p.message, style = SX.caption)
                        if (p.callAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(checked = ring, onCheckedChange = { ring = it })
                            Text("Also ring them (fee reminder call)", style = SX.body.copy(fontSize = 14.sp))
                        } else Text("Fee reminder calls are not switched on for your school, so only the app message goes.", style = SX.caption)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = (preview?.families ?: 0) > 0 && !sending, onClick = {
                sending = true
                scope.launch {
                    try {
                        val r = FeedApi.feeRemind(FeedSession.schoolId, body + mapOf("kind" to "unpaid", "call" to (ring && preview?.callAvailable == true)))
                        android.widget.Toast.makeText(ctx, "Sent to ${r?.families ?: 0} families" + (if ((r?.calls ?: 0) > 0) " · ${r?.calls} calls on the way" else ""), android.widget.Toast.LENGTH_LONG).show(); onDone()
                    } catch (e: Exception) { err = e.message; sending = false }
                }
            }) { Text(if (sending) "Sending…" else "Send", color = SX.indigo, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDone) { Text("Not now") } }
    )
}
