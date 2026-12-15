package com.schoolx.schoolxmessenger.core.service

import android.Manifest
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.schoolx.schoolxmessenger.R

/**
 * [2026-11-21] Receives FCM messages from the SchoolX backend (src/utils/push.ts).
 *
 * When the app is in the background, Android shows the notification itself (it carries a
 * "notification" block with the channel id). This class covers the app being open, where Android
 * does not show it, and token rotation.
 */
class SchoolXMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        PushNotificationManager.uploadToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // [2026-12-16] a voice message that rings like a call (SXVoiceCalls): no normal notification for it
        if (message.data["type"] == "voice_call") { SXVoiceCalls.incoming(this, message.data); return }
        // [2026-11-26] Debug builds: every push that reaches the app (Logcat filter "SchoolXPush")
        if (com.schoolx.schoolxmessenger.BuildConfig.DEBUG) android.util.Log.d("SchoolXPush", "Push received (app open): title=${message.notification?.title ?: message.data["title"]} data=${message.data}")
        // [2026-11-21] Let open screens refresh (e.g. the parent's Today card after an absent alert)
        com.schoolx.schoolxmessenger.feature.feed.FeedEvents.push(message.data)
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        val isEmergency = message.notification?.channelId == PushNotificationManager.CHANNEL_EMERGENCY ||
            title.startsWith("Emergency")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            android.util.Log.w("SchoolXPush", "Push not shown: notification permission is off (Settings → Apps → SchoolX Messenger → Notifications)")
            return
        }

        // Tapping opens the app; type / entity_id / school_id are passed along for future deep links.
        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            message.data.forEach { (key, value) -> putExtra(key, value) }
        }
        val pending = launch?.let {
            PendingIntent.getActivity(this, message.data["entity_id"]?.hashCode() ?: 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        val notification = NotificationCompat.Builder(
            this,
            if (isEmergency) PushNotificationManager.CHANNEL_EMERGENCY else PushNotificationManager.CHANNEL_UPDATES
        )
            // [2026-12-01] SchoolX ID-card logo in violet, same as notifications shown while the app is closed
            // (manifest default_notification_icon); it showed the old graduation cap (ic_school)
            .setSmallIcon(R.drawable.ic_brand_glyph)
            .setColor(ContextCompat.getColor(this, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isEmergency) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply { pending?.let { setContentIntent(it) } }
            .build()

        NotificationManagerCompat.from(this).notify((message.messageId ?: title).hashCode(), notification)
    }
}
