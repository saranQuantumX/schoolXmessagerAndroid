package com.schoolx.schoolxmessenger.feature.schoolside

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.databinding.ActivitySchoolMainBinding
import com.schoolx.schoolxmessenger.feature.schoolside.dashboard.SchoolDashboardFragment
import com.schoolx.schoolxmessenger.feature.schoolside.profile.SchoolProfileFragment

class SchoolMainActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySchoolMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.schoolx.schoolxmessenger.feature.feed.SARole.isParent = false // [2026-11-27] shared screens show the staff view
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        // [2026-11-22] White-label: the school's saved colours before the screen is built
        com.schoolx.schoolxmessenger.core.theme.BrandTheme.activate(com.schoolx.schoolxmessenger.feature.feed.FeedSession.schoolId)
        binding = ActivitySchoolMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // [2026-11-26] Notification permission (Android 13+) + this phone's push token, every time the main screen opens
        com.schoolx.schoolxmessenger.core.service.PushNotificationManager.registerAfterLogin(this)

        // [2026-11-22] then check the server; if the SchoolX team changed the colours, rebuild this screen in them
        lifecycleScope.launch {
            val sid = com.schoolx.schoolxmessenger.feature.feed.FeedSession.schoolId
            val t = try { com.schoolx.schoolxmessenger.feature.feed.FeedApi.appTheme(sid) } catch (_: Exception) { null }
            if (t != null && sid.isNotEmpty()) {
                val coloursChanged = com.schoolx.schoolxmessenger.core.theme.BrandTheme.store(sid, t.primary, t.secondary, t.appName, whiteLabel = t.whiteLabel == true)
                val logoChanged = com.schoolx.schoolxmessenger.core.theme.BrandTheme.storeLogo(sid, t.logoUrl) // [2026-11-23] splash logo
                if (coloursChanged || logoChanged) recreate()
            }
        }

        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.setupBottomNavInsets(
            activity = this,
            rootView = binding.root,
            bottomNavContainer = binding.bottomNavContainer,
            bottomNav = binding.bottomNav
        )

        if (savedInstanceState == null) {
            // [2026-11-21] Phase 2: open on Today (principal overview or teacher day)
            switchFragment("today") { com.schoolx.schoolxmessenger.feature.feed.StaffTodayFragment() }
        }

        binding.bottomNav.setOnItemReselectedListener { } // [2026-12-01] tapping the open tab again doesn't reload it
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_school_today -> {
                    switchFragment("today") { com.schoolx.schoolxmessenger.feature.feed.StaffTodayFragment() }
                    true
                }
                R.id.nav_school_dashboard -> {
                    switchFragment("modules") { SchoolDashboardFragment() }
                    true
                }
                R.id.nav_school_messages -> {
                    // [2026-11-21] New Messages hub (Create -> Recipients -> Review, Sent with "N / M seen",
                    // Remind, Who read it, From management). The old screen opens from "Earlier messages".
                    switchFragment("messages") { com.schoolx.schoolxmessenger.feature.feed.StaffMessagesHubFragment() }
                    true
                }
                R.id.nav_school_profile -> {
                    // [2026-11-22] real details from the server + edit + photo (old screen showed sample data)
                    switchFragment("profile") { com.schoolx.schoolxmessenger.feature.feed.MyProfileFragment.newInstance(isParent = false) }
                    true
                }
                else -> false
            }
        }
    }

    // [2026-12-01] tabs keep their screen (no rebuild, no loader flash, scroll position kept), like iOS
    private fun switchFragment(tag: String, create: () -> Fragment) {
        com.schoolx.schoolxmessenger.core.utils.TabHost.show(this, R.id.fragmentContainer, tag, create)
    }
}

