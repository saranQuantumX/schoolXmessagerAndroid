package com.schoolx.schoolxmessenger

import android.app.Application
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
    }
}

