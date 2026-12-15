package com.schoolx.schoolxmessenger.core.service

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.schoolx.schoolxmessenger.BuildConfig
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException

/**
 * [2026-11-21] Push notifications through Firebase Cloud Messaging (FCM). The SchoolX backend sends
 * them from src/utils/push.ts.
 *
 * Flow:
 *  1. SchoolXApplication.onCreate -> init(): notification channels + Firebase (from BuildConfig values)
 *  2. After login (AuthNavigator.navigateAfterAuth) -> uploadCurrentToken(); and every time the main screen
 *     opens (SchoolMainActivity / ParentMainActivity) -> registerAfterLogin(): asks for the POST_NOTIFICATIONS
 *     permission on Android 13+ and uploads the FCM token (POST auth/device-token).
 *     [2026-11-26] The permission is asked from the main screen: asked from the login/splash screen, which closes
 *     straight away, the system popup was dismissed before it showed. Users already signed in before an update
 *     never passed login, so the main screen also covers them.
 *  3. FCM rotates the token -> SchoolXMessagingService.onNewToken -> uploadToken()
 *  4. Logout (SessionManager.logout) -> unregisterOnLogout(): POST auth/logout with the token, so this
 *     phone stops receiving the previous user's notifications
 */
object PushNotificationManager {

    private const val TAG = "SchoolXPush"
    private const val PREFS = "com.schoolx.schoolxmessenger.push"
    private const val KEY_TOKEN = "fcmToken"
    const val REQUEST_CODE_NOTIFICATIONS = 4201

    // Channel ids must match the backend (android.notification.channel_id in src/utils/push.ts).
    const val CHANNEL_UPDATES = "school_updates"
    const val CHANNEL_EMERGENCY = "emergency_alerts"

    private val http = OkHttpClient()
    private lateinit var appContext: Context
    private var firebaseReady = false

    fun init(context: Context) {
        appContext = context.applicationContext
        createChannels()
        SXVoiceCalls.createChannel(appContext)      // [2026-12-16] voice message calls
        SXVoiceCalls.flushPending(appContext)       // call reports kept while offline
        if (BuildConfig.FIREBASE_APP_ID.isBlank() || BuildConfig.FIREBASE_PROJECT_ID.isBlank()) {
            Log.i(TAG, "Firebase config not set (SCHOOLX_FIREBASE_* in gradle.properties): push disabled")
            return
        }
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build()
                FirebaseApp.initializeApp(appContext, options)
            }
            firebaseReady = true
        } catch (e: Exception) {
            Log.w(TAG, "Firebase init failed: ${e.message}")
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "School updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Messages, voice notes and notices from school"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_EMERGENCY, "Emergency alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Urgent announcements from the principal"
            }
        )
    }

    /** asked once per app run (the main screen can be recreated, e.g. when the school colours load) */
    private var askedThisRun = false

    /** Called from the main screen (it stays open, so the system popup can show): permission + token upload. */
    fun registerAfterLogin(activity: Activity) {
        reportBuild(activity)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedThisRun &&
            ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedThisRun = true
            // Shown once by the system; the token is uploaded either way, delivery starts when allowed.
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE_NOTIFICATIONS)
        }
        askFullScreenOnce(activity)
        if (!firebaseReady) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> uploadToken(token) }
    }

    /** [2026-12-16] Android 14+: showing the call screen over the lock screen needs the user's OK for this app.
     *  Asked once (after notifications are allowed); without it the call still rings as a notification. */
    private fun askFullScreenOnce(activity: Activity) {
        if (Build.VERSION.SDK_INT < 34) return
        val nm = activity.getSystemService(NotificationManager::class.java) ?: return
        if (nm.canUseFullScreenIntent() || prefs().getBoolean("askedFullScreen", false)) return
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        prefs().edit().putBoolean("askedFullScreen", true).apply()
        android.app.AlertDialog.Builder(activity)
            .setTitle("Let voice messages ring")
            .setMessage("Voice messages from school can ring like a phone call, also when the phone is locked. Turn on “Allow full screen notifications” on the next screen.")
            .setPositiveButton("Open settings") { _, _ ->
                runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, android.net.Uri.parse("package:" + activity.packageName))) }
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    /** [2026-11-26] once per app run */
    private var reportedThisRun = false

    /** [2026-11-26] Tells the server which build this phone runs and who installed it (Play Store = an opted-in
     *  closed-test tester). The website's Testers page shows it per tester. Fire-and-forget, once per app run. */
    private fun reportBuild(context: Context) {
        if (reportedThisRun) return
        val accessToken = SessionManager.accessToken
        if (accessToken.isNullOrEmpty()) return
        reportedThisRun = true
        val installer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            else @Suppress("DEPRECATION") context.packageManager.getInstallerPackageName(context.packageName)
        } catch (e: Exception) { null }
        val body = JSONObject()
            .put("device_type", "android")
            .put("version_code", BuildConfig.VERSION_CODE)
            .put("version_name", BuildConfig.VERSION_NAME)
            .put("installer", installer ?: JSONObject.NULL)   // "com.android.vending" = Play Store; null = Android Studio / APK
            .put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("os_version", Build.VERSION.RELEASE)
            .put("secure_id", SessionManager.secureId)
        post("app/checkin", body, accessToken)
    }

    /** [2026-11-26] Right after login (no popup there: that screen closes at once): just send the token. */
    fun uploadCurrentToken() {
        if (!firebaseReady) return
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> uploadToken(token) }
    }

    /** Sends the FCM token to the backend for the signed-in account. */
    fun uploadToken(token: String) {
        // [2026-11-26] Debug builds only: the FCM token in Logcat (filter "SchoolXPush"), to send a test push from
        // the Firebase console (Messaging → New campaign → Send test message). Never printed in the Play Store build.
        if (BuildConfig.DEBUG) Log.d(TAG, "FCM token: $token")
        if (!::appContext.isInitialized) return
        prefs().edit().putString(KEY_TOKEN, token).apply()
        val accessToken = SessionManager.accessToken
        if (accessToken.isNullOrEmpty()) return // uploaded after the next login
        val body = JSONObject()
            .put("device_token", token)
            .put("device_type", "android")
            .put("secure_id", SessionManager.secureId)
            .put("device_info", "${Build.MANUFACTURER} ${Build.MODEL} Android ${Build.VERSION.RELEASE}")
        post("auth/device-token", body, accessToken)
        // [2026-12-16] and the call token, so voice messages ring this phone like a call
        SXVoiceCalls.uploadCallToken(token)
    }

    /** Called from SessionManager.logout before the tokens are cleared. */
    fun unregisterOnLogout(accessToken: String?, refreshToken: String?) {
        if (!::appContext.isInitialized) return
        val token = prefs().getString(KEY_TOKEN, null)
        // [2026-12-13] after sign-out: no notifications for the old account. The server deletes this phone's tokens
        // (device_token + secure_id); the Firebase token is deleted too, so even a sign-out without network stops
        // them (the next sign-in gets a new token, which is sent to the new account).
        runCatching { FirebaseMessaging.getInstance().deleteToken() }
        prefs().edit().remove(KEY_TOKEN).apply()
        SXVoiceCalls.signedOut(appContext)   // [2026-12-16] no ring left going for the old account
        if (accessToken.isNullOrEmpty()) return
        val body = JSONObject().put("secure_id", SessionManager.secureId)
        token?.let { body.put("device_token", it); body.put("voip_token", "call:$it") }
        refreshToken?.let { body.put("refreshToken", it) }
        post("auth/logout", body, accessToken)
    }

    private fun post(path: String, body: JSONObject, accessToken: String) {
        val bearer = if (accessToken.startsWith("Bearer ")) accessToken else "Bearer $accessToken"
        val request = Request.Builder()
            .url(ApiConstants.baseUrl + path)
            .header("Authorization", bearer)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w(TAG, "$path failed: ${e.message}")
            }
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    private fun prefs() = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
