package com.schoolx.schoolxmessenger

import android.app.Activity
import android.app.Application
import android.content.pm.ActivityInfo
import android.os.Bundle
import com.schoolx.schoolxmessenger.core.service.NetworkMonitor
import com.schoolx.schoolxmessenger.core.service.PushNotificationManager
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.KeyboardAutoScrollManager

class SchoolXApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        SessionManager.init(this)
        // [2026-11-22] White-label colours (last school's theme for splash / login; recolours XML layouts)
        com.schoolx.schoolxmessenger.core.theme.BrandTheme.init(this)
        NetworkMonitor.init(this)
        KeyboardAutoScrollManager.init(this)
        // [2026-11-21] Notification channels + Firebase (only when the SCHOOLX_FIREBASE_* values are set).
        PushNotificationManager.init(this)
        // [2026-12-13] Tablets turn to landscape (for the list + detail screens). Every screen is portrait-only in
        // the manifest, which stays right for phones; on a tablet (smallest width 600 dp or more) the lock is lifted
        // when each screen opens. Android 16 already ignores the lock on tablets for apps targeting SDK 36; this makes
        // older tablets behave the same.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity.resources.configuration.smallestScreenWidthDp >= 600 &&
                    activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            override fun onActivityStarted(activity: Activity) {}
            // [2026-12-13] "Viewing 2025-26 · view-only" bar on every screen while an earlier year is open
            override fun onActivityResumed(activity: Activity) { com.schoolx.schoolxmessenger.feature.feed.SXYearBar.sync(activity) }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}

