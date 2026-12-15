package com.schoolx.schoolxmessenger.core.service

// [2026-12-16] Voice messages ring like a WhatsApp call on Android too (same as the iPhone app's SXVoiceCalls.swift).
//
// 1. After sign-in the app sends a second token to the server: "call:" + its Firebase token, device_type
//    "android_call" (only phones with this version ring; older versions just get the normal notification).
//    Sign-out removes it with the other tokens (PushNotificationManager.unregisterOnLogout).
// 2. A voice message arrives as a high-priority Firebase data message (type = voice_call). The phone rings at once
//    with the ringtone: on the lock screen the call screen (VoiceCallActivity) opens full screen; while the phone is
//    in use a call notification with Answer / Decline shows at the top.
//    It does not ring when: the message is for another account on this phone, it was already rung, it is older than
//    3 minutes (10 for emergencies), or the phone is on a call (-> "busy").
// 3. Answer -> the call screen plays the recording (loudspeaker; the microphone is never used) and hangs up by
//    itself when it ends. Decline -> "declined". No answer in 30 s -> "missed" (Do Not Disturb -> "missed (do not
//    disturb)").
// 4. Every step goes to the server (POST feed/voice-calls/<id>/event) with the seconds heard. Without network the
//    report is kept on the phone and sent at the next app start. The sender sees it on the message (App call).

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.schoolx.schoolxmessenger.R
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** One ringing voice message (from the push; also passed to the call screen in its intent). */
data class SXRing(
    val callId: String, val postId: String, val userId: String, val school: String, val sender: String, val title: String,
    val voiceUrl: String, val voiceSec: Int, val emergency: Boolean, val sentAt: String
) {
    fun toJson(): String = JSONObject().put("call_id", callId).put("post_id", postId).put("user_id", userId).put("school_name", school)
        .put("sender", sender).put("title", title).put("voice_url", voiceUrl).put("voice_sec", voiceSec).put("emergency", if (emergency) 1 else 0)
        .put("sent_at", sentAt).toString()

    companion object {
        fun from(d: Map<String, String>) = SXRing(
            callId = d["call_id"].orEmpty(), postId = d["post_id"].orEmpty(), userId = d["user_id"].orEmpty(),
            school = d["school_name"].orEmpty().ifEmpty { "School" }, sender = d["sender"].orEmpty(), title = d["title"].orEmpty().ifEmpty { "Voice message" },
            voiceUrl = d["voice_url"].orEmpty(), voiceSec = d["voice_sec"]?.toIntOrNull() ?: 0, emergency = d["emergency"] == "1", sentAt = d["sent_at"].orEmpty()
        )
        fun fromJson(s: String?): SXRing? = try {
            val j = JSONObject(s ?: return null)
            from(j.keys().asSequence().associateWith { j.optString(it) })
        } catch (_: Exception) { null }
    }
}

object SXVoiceCalls {
    private const val TAG = "SchoolXCall"
    const val CHANNEL_CALLS = "voice_message_calls"
    const val NOTIFICATION_ID = 4711
    const val EXTRA_RING = "sx_ring"
    const val ACTION_ANSWER = "com.schoolx.schoolxmessenger.call.ANSWER"
    const val ACTION_INCOMING = "com.schoolx.schoolxmessenger.call.INCOMING"
    const val ACTION_DECLINE = "com.schoolx.schoolxmessenger.call.DECLINE"
    const val ACTION_MISSED = "com.schoolx.schoolxmessenger.call.MISSED"
    private const val RING_MS = 30_000L
    private const val PREFS = "com.schoolx.schoolxmessenger.calls"

    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    // ---------------------------------------------------------------- setup

    /** The ringing channel: ringtone sound, vibration, shown over Do Not Disturb only if the user allows it. */
    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL_CALLS, "Voice message calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Voice messages from school ring like a phone call"
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 600, 800, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    /** Sends this phone's call token (called with the normal Firebase token, after sign-in and when it changes). */
    fun uploadCallToken(fcmToken: String) {
        val auth = authHeader() ?: return
        val body = JSONObject()
            .put("device_token", "call:$fcmToken")
            .put("device_type", "android_call")
            .put("secure_id", SessionManager.secureId)
            .put("device_info", "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE}")
        io.execute { runCatching { http.newCall(request("auth/device-token", body, auth)).execute().close() }.onFailure { Log.w(TAG, "call token: ${it.message}") } }
    }

    // ---------------------------------------------------------------- incoming

    /** From SchoolXMessagingService for a push with type = voice_call. Runs on Firebase's background thread. */
    fun incoming(context: Context, data: Map<String, String>) {
        val ctx = context.applicationContext
        val r = SXRing.from(data)
        if (r.callId.isEmpty()) return
        val me = signedInUserId()
        val sent = parseIso(r.sentAt)
        val skip = when {
            seen(ctx, r.callId) -> "seen"
            me == null -> "signed_out"
            r.userId.isNotEmpty() && me != r.userId -> "other_account"
            sent != null && System.currentTimeMillis() - sent > (if (r.emergency) 600_000 else 180_000) -> "too_old"
            current(ctx) != null -> "busy"
            onPhoneCall(ctx) -> "busy"
            else -> null
        }
        if (skip != null) {
            Log.i(TAG, "not ringing ${r.callId}: $skip")
            when (skip) {
                "busy" -> { markSeen(ctx, r.callId); report(ctx, r.callId, "busy", reason = "on_another_call") }
                "too_old" -> { markSeen(ctx, r.callId); report(ctx, r.callId, "skipped", reason = "too_old") }
            }
            return
        }
        markSeen(ctx, r.callId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            report(ctx, r.callId, "missed", reason = "notifications_off")
            return
        }
        prefs(ctx).edit().putString("ring", r.toJson()).putBoolean("answered", false).apply()
        showRinging(ctx, r)
        report(ctx, r.callId, "ringing")
        // no answer in 30 s -> missed (a timer while the app is awake, an alarm in case Android stops it)
        main.postDelayed({ timeout(ctx, r.callId) }, RING_MS)
        runCatching {
            val am = ctx.getSystemService(AlarmManager::class.java)
            am?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + RING_MS + 2_000, pending(ctx, ACTION_MISSED, r, broadcast = true))
        }
    }

    private fun showRinging(ctx: Context, r: SXRing) {
        val person = Person.Builder().setName(r.school).setImportant(true).build()
        val full = pending(ctx, ACTION_INCOMING, r)
        val answer = pending(ctx, ACTION_ANSWER, r)
        val decline = pending(ctx, ACTION_DECLINE, r, broadcast = true)
        val n = NotificationCompat.Builder(ctx, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_brand_glyph)
            .setColor(ContextCompat.getColor(ctx, R.color.notification_accent))
            .setContentTitle(if (r.emergency) "Emergency · ${r.school}" else r.school)
            .setContentText("Voice message: ${r.title}")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(RING_MS + 1_000)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer))
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT   // the ringtone keeps going until answered / declined / 30 s
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n) }.onFailure { Log.w(TAG, "ring: ${it.message}") }
    }

    /** The intent for the call screen (Answer / the full-screen ring) or for the receiver (Decline / missed). */
    fun pending(ctx: Context, action: String, r: SXRing, broadcast: Boolean = false): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val code = (r.callId + action).hashCode()
        return if (broadcast) PendingIntent.getBroadcast(ctx, code, Intent(ctx, SXCallActionReceiver::class.java).setAction(action).putExtra(EXTRA_RING, r.toJson()), flags)
        else PendingIntent.getActivity(ctx, code, Intent(ctx, com.schoolx.schoolxmessenger.feature.feed.VoiceCallActivity::class.java)
            .setAction(action).putExtra(EXTRA_RING, r.toJson()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION), flags)
    }

    // ---------------------------------------------------------------- what happens to the ring

    /** the ring now going (not yet answered or ended), if any */
    fun current(ctx: Context): SXRing? = SXRing.fromJson(prefs(ctx).getString("ring", null))

    private fun clear(ctx: Context) {
        prefs(ctx).edit().remove("ring").putBoolean("answered", false).apply()
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
    }

    /** Answer (call screen): stops the ringing. Returns false when the ring is already over. */
    fun answered(ctx: Context, callId: String): Boolean {
        val r = current(ctx)
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
        if (r == null || r.callId != callId || prefs(ctx).getBoolean("answered", false)) return r?.callId == callId
        prefs(ctx).edit().putBoolean("answered", true).apply()
        report(ctx, callId, "answered")
        return true
    }

    /** The call screen closed after answering: completed, with the seconds heard. */
    fun ended(ctx: Context, callId: String, listenedSec: Int, reason: String? = null) {
        if (current(ctx)?.callId == callId) clear(ctx)
        report(ctx, callId, "ended", listenedSec, reason)
    }

    /** Decline (notification button or call screen) */
    fun declined(ctx: Context, callId: String) {
        val r = current(ctx)
        if (r?.callId != callId) { NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID); return }   // already over
        if (prefs(ctx).getBoolean("answered", false)) return   // answered: the call screen ends it
        clear(ctx)
        report(ctx, callId, "declined")
    }

    /** 30 s without an answer */
    fun timeout(ctx: Context, callId: String) {
        val r = current(ctx) ?: return
        if (r.callId != callId || prefs(ctx).getBoolean("answered", false)) return
        clear(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val dnd = nm != null && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        report(ctx, callId, "missed", reason = if (dnd) "do_not_disturb" else null)
    }

    private fun onPhoneCall(ctx: Context): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return false
        return am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    // ---------------------------------------------------------------- reports to the server

    fun report(ctx: Context, callId: String, event: String, listened: Int? = null, reason: String? = null) {
        val body = JSONObject().put("event", event)
        listened?.let { body.put("listened_sec", it) }
        reason?.let { body.put("reason", it) }
        io.execute { send(ctx.applicationContext, callId, body, keepIfFails = true) }
    }

    private fun send(ctx: Context, callId: String, body: JSONObject, keepIfFails: Boolean): Boolean {
        val auth = authHeader()
        val ok = auth != null && runCatching {
            http.newCall(request("feed/voice-calls/$callId/event", body, auth)).execute().use { it.isSuccessful || it.code == 404 || it.code == 400 }
        }.getOrDefault(false)
        if (!ok && keepIfFails) keep(ctx, callId, body)
        return ok
    }

    /** kept reports (no network at the time) go at the next app start */
    private fun keep(ctx: Context, callId: String, body: JSONObject) {
        synchronized(this) {
            val list = JSONArray(prefs(ctx).getString("pending", "[]"))
            if (list.length() < 50) list.put(JSONObject().put("id", callId).put("body", body))
            prefs(ctx).edit().putString("pending", list.toString()).apply()
        }
    }

    fun flushPending(context: Context) {
        val ctx = context.applicationContext
        io.execute {
            val list = synchronized(this) { JSONArray(prefs(ctx).getString("pending", "[]")).also { prefs(ctx).edit().remove("pending").apply() } }
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                send(ctx, o.optString("id"), o.optJSONObject("body") ?: continue, keepIfFails = true)
            }
        }
    }

    /** On sign-out: no ring left going, no reports for the old account. */
    fun signedOut(context: Context) {
        val ctx = context.applicationContext
        clear(ctx)
        prefs(ctx).edit().remove("pending").apply()
    }

    // ---------------------------------------------------------------- helpers

    private fun seen(ctx: Context, id: String) = prefs(ctx).getString("seen", "").orEmpty().split(',').contains(id)
    private fun markSeen(ctx: Context, id: String) {
        val list = prefs(ctx).getString("seen", "").orEmpty().split(',').filter { it.isNotEmpty() }.takeLast(40) + id
        prefs(ctx).edit().putString("seen", list.joinToString(",")).apply()
    }

    private fun parseIso(s: String): Long? = try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(s.take(19))?.time
    } catch (_: Exception) { null }

    /** the account's own sign-in (the same account the notification token and the ring's user_id belong to) */
    private fun authHeader(): String? {
        val t = SessionManager.accessToken ?: SessionManager.selectedRoleToken
        if (t.isNullOrEmpty()) return null
        return if (t.startsWith("Bearer ")) t else "Bearer $t"
    }

    /** the signed-in account's id, read from the sign-in token (as on iPhone) */
    private fun signedInUserId(): String? = try {
        val t = SessionManager.accessToken?.removePrefix("Bearer ") ?: return null
        val part = t.split('.').getOrNull(1) ?: return null
        JSONObject(String(Base64.decode(part, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))).optString("id").ifEmpty { null }
    } catch (_: Exception) { null }

    private fun request(path: String, body: JSONObject, auth: String) = Request.Builder()
        .url(ApiConstants.baseUrl + path)
        .header("Authorization", auth)
        .post(body.toString().toRequestBody("application/json".toMediaType()))
        .build()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** Decline on the call notification, and the 30 s "missed" alarm */
class SXCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val r = SXRing.fromJson(intent.getStringExtra(SXVoiceCalls.EXTRA_RING)) ?: return
        when (intent.action) {
            SXVoiceCalls.ACTION_DECLINE -> SXVoiceCalls.declined(context, r.callId)
            SXVoiceCalls.ACTION_MISSED -> SXVoiceCalls.timeout(context, r.callId)
        }
    }
}
