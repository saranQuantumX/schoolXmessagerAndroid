package com.schoolx.schoolxmessenger.feature.auth

// [2026-11-24] Version check / force update, called from the splash screen on every app start (before sign-in).
// Same behaviour as iOS AppVersionCheck.swift.
//
// POST setup/version-check { device_type: "Android", version_code: <versionCode>, country_id, mobile_number }
// The SchoolX owner sets the latest / minimum build on the website (App versions).
//  - force_update true     -> "Update required" dialog that cannot be closed: only "Update now" (Play Store)
//  - update_available true -> "Update available" dialog with Update / Later (asked once per new version)
//  - no network / server error -> the app just continues (never locks people out because the check failed)
//
// version_code = versionCode from app/build.gradle (BuildConfig.VERSION_CODE). Raise it for every Play Store release.

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import com.schoolx.schoolxmessenger.core.service.ApiConstants
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppVersionCheck {

    data class Result(
        val updateAvailable: Boolean,
        val forceUpdate: Boolean,
        val newVersion: String,
        val notes: String,
        val storeLink: String,
        val marketId: String,
        val message: String
    )

    private const val PREFS = "sx_update"
    private const val KEY_SKIPPED = "skippedVersion"

    /** null when the check could not be done (no network, server error): the caller just continues. */
    suspend fun check(ctx: Context): Result? = withContext(Dispatchers.IO) {
        try {
            val base = SessionManager.selectedCountry?.baseUrl?.takeIf { it.isNotBlank() } ?: ApiConstants.DEFAULT_BASE_URL
            val url = URL((if (base.endsWith("/")) base else "$base/") + "setup/version-check")
            val body = JSONObject()
                .put("device_type", "Android")
                .put("version_code", com.schoolx.schoolxmessenger.BuildConfig.VERSION_CODE)   // [2026-12-05] the real build number (versionCode in build.gradle), no hand-set copy to forget
                .put("country_id", SessionManager.selectedCountry?.id ?: 1)
                .put("mobile_number", SessionManager.savedMobileNumber ?: "")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                if (c.responseCode != 200) return@withContext null
                val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val d = json.optJSONArray("data")?.optJSONObject(0) ?: return@withContext null
                Result(
                    updateAvailable = d.optBoolean("update_available", false),
                    forceUpdate = d.optBoolean("force_update", false),
                    newVersion = d.optString("new_version", ""),
                    notes = d.optString("new_version_updates", ""),
                    storeLink = d.optString("play_store_link", ""),
                    marketId = d.optString("play_store_market_id", ""),
                    message = d.optString("description", "")
                )
            } finally { c.disconnect() }
        } catch (_: Exception) { null }
    }

    /** Play Store app first, then the Play Store web page.
     *  [2026-12-05] Always this app's own page (packageName), so a wrong link typed on the website can't send people
     *  to another app. The Play Store app is asked for by name (com.android.vending) so the link never opens in some
     *  other store; if the Play Store app is missing, the web page opens in the browser. */
    fun openStore(activity: Activity, @Suppress("UNUSED_PARAMETER") r: Result) {
        val id = activity.packageName
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))
            .setPackage("com.android.vending")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (i in listOf(market, web)) {
            try { activity.startActivity(i); return } catch (_: Exception) { }
        }
    }

    /** Blocking dialog: cannot be closed; "Update now" opens the store and the dialog stays. */
    fun showForceUpdate(activity: Activity, r: Result) {
        val version = if (r.newVersion.isBlank()) "" else " (version ${r.newVersion})"
        val text = "A new version of ${com.schoolx.schoolxmessenger.core.theme.BrandTheme.appName}$version is required. " +
            "Please update the app to continue." + if (r.notes.isBlank()) "" else "\n\nWhat's new:\n${r.notes}"
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Update required")
            .setMessage(text)
            .setCancelable(false)
            .setPositiveButton("Update now", null)
            .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.primary)
                setOnClickListener { openStore(activity, r) }   // keep the dialog open
            }
        }
        dialog.show()
    }

    /** "Update available" (Update / Later), once per new version. `done` runs after the choice (or at once). */
    fun offerOptionalUpdate(activity: Activity, r: Result, done: () -> Unit) {
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = r.newVersion.ifBlank { "?" }
        if (prefs.getString(KEY_SKIPPED, null) == key) { done(); return }
        val text = listOfNotNull(
            if (r.newVersion.isBlank()) null else "Version ${r.newVersion} is available.",
            r.notes.ifBlank { null }
        ).joinToString("\n\n").ifBlank { r.message }
        AlertDialog.Builder(activity)
            .setTitle("Update available")
            .setMessage(text)
            .setCancelable(false)
            .setNegativeButton("Later") { _, _ -> prefs.edit().putString(KEY_SKIPPED, key).apply(); done() }
            .setPositiveButton("Update") { _, _ -> openStore(activity, r); done() }
            .show()
    }
}
