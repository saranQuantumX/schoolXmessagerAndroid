package com.schoolx.schoolxmessenger.feature.feed

// [2026-12-03] 7-day trial pack (switched on by the owner in SchoolX Management).
// The staff app shows it on Today, on the voice recorder and on Take attendance:
//   3 emergency voice messages and 2 voice messages are also rung as phone calls,
//   and parents of absent children get a phone call on 3 days, all within 7 days.
// Numbers come from GET /feed/trial; nothing shows when the school has no trial.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class TrialQuota(val limit: Int = 0, val used: Int = 0, val left: Int = 0)
data class TrialPaid(val emergencyCalls: Boolean = false, val voiceCalls: Boolean = false, val absentCalls: Boolean = false)
data class TrialStatus(
    val on: Boolean = false, val active: Boolean = false, val daysLeft: Int = 0, val endsAt: String? = null,
    val emergencyCalls: TrialQuota? = null, val voiceCalls: TrialQuota? = null, val absentCallDays: TrialQuota? = null,
    val paid: TrialPaid? = null
)

/** one shared copy, so Today, the recorder and attendance don't each ask the server (fresh for 30 s) */
object TrialStore {
    private var value: TrialStatus? = null
    private var at = 0L
    suspend fun get(force: Boolean = false): TrialStatus? {
        if (!force && value != null && System.currentTimeMillis() - at < 30_000) return value
        val school = FeedSession.schoolId
        if (school.isEmpty()) return null
        value = runCatching { FeedApi.trial(school) }.getOrNull() ?: value
        at = System.currentTimeMillis()
        return value
    }
}

enum class TrialPlace { HOME, VOICE, ATTENDANCE }

private fun more(n: Int) = if (n == 1) "1 more time" else "$n more times"
private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

/** the trial box for one screen; draws nothing when there is no trial or nothing to say */
@Composable
fun TrialBanner(place: TrialPlace, emergency: Boolean = false, modifier: Modifier = Modifier) {
    var t by remember { mutableStateOf<TrialStatus?>(null) }
    LaunchedEffect(place) { t = TrialStore.get(force = place == TrialPlace.HOME) }
    val s = t ?: return
    if (!s.on) return
    val paid = s.paid ?: TrialPaid()
    val em = s.emergencyCalls?.left ?: 0
    val vo = s.voiceCalls?.left ?: 0
    val ab = s.absentCallDays?.left ?: 0
    val (title, body) = if (!s.active) {
        "Your 7-day trial has ended" to "Phone calls to parents are off. Messages and the app keep working. Call QuantumX on 04146 250067 to continue the calls."
    } else when (place) {
        TrialPlace.HOME -> "You are using the 7-day trial" to listOfNotNull(
            "${days(s.daysLeft)} left.",
            if (!paid.emergencyCalls) "Emergency voice as a call: $em of 3 left." else null,
            if (!paid.voiceCalls) "Voice message as a call: $vo of 2 left." else null,
            if (!paid.absentCalls) "Absent calls to parents: $ab of 3 days left." else null
        ).joinToString(" ")
        TrialPlace.VOICE -> {
            if (emergency && paid.emergencyCalls || !emergency && paid.voiceCalls) return
            val left = if (emergency) em else vo
            "You are in the trial pack" to (
                "You can still send emergency voice as a phone call ${more(em)} (3 in the trial) and a voice message as a call ${more(vo)} (2 in the trial). ${days(s.daysLeft)} left." +
                (if (left == 0) " This ${if (emergency) "emergency" else "voice"} message will reach parents in the app only, without a phone call." else "")
            )
        }
        TrialPlace.ATTENDANCE -> {
            if (paid.absentCalls) return
            "You are in the trial pack" to (
                if (ab > 0) "When attendance is saved, parents of absent students get a phone call. This works on ${days(ab)} more (3 in the trial). ${days(s.daysLeft)} of trial left."
                else "The trial's 3 days of absent calls are used. Parents still see the attendance in the app."
            )
        }
    }
    val ended = !s.active
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (ended) Color(0xFFFDECEC) else Color(0xFFFFF4DC)).padding(14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.Filled.CardGiftcard, null, tint = if (ended) Color(0xFFB42318) else Color(0xFF8A5A00), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = if (ended) Color(0xFF7A1A12) else Color(0xFF5A3A00))
            Text(body, fontSize = 13.sp, color = Color(0xFF3B2A00), lineHeight = 18.sp)
        }
    }
}
