package com.schoolx.schoolxmessenger.feature.parentside

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.databinding.ActivityParentMainBinding
import com.schoolx.schoolxmessenger.feature.parentside.circulars.ParentCircularsFragment
import com.schoolx.schoolxmessenger.feature.parentside.dashboard.ParentDashboardFragment
import com.schoolx.schoolxmessenger.feature.parentside.homework.ParentHomeworkFragment
import com.schoolx.schoolxmessenger.feature.parentside.profile.ParentProfileFragment

class ParentMainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityParentMainBinding

    // [2026-11-21] Phase 2: Today is the new home; the old dashboard is the "Modules" tab
    private val todayFragment = com.schoolx.schoolxmessenger.feature.feed.ParentTodayFragment()
    private val homeFragment = ParentDashboardFragment()
    private val homeworkFragment = ParentHomeworkFragment()
    // [2026-11-21] "From school" inbox: every post addressed to the selected child, with Acknowledge.
    // The old circulars list opens from "Earlier circulars" inside it.
    private val circularsFragment = com.schoolx.schoolxmessenger.feature.feed.ParentFromSchoolFragment()
    // [2026-11-22] real details from the server + edit + child / parent photo (old screen showed sample data)
    private val profileFragment = com.schoolx.schoolxmessenger.feature.feed.MyProfileFragment.newInstance(isParent = true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.schoolx.schoolxmessenger.feature.feed.SARole.isParent = true // [2026-11-27] shared screens show the parent view
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        // [2026-11-22] White-label: the school's saved colours before the screen is built
        com.schoolx.schoolxmessenger.core.theme.BrandTheme.activate(com.schoolx.schoolxmessenger.feature.feed.FeedSession.schoolId)
        binding = ActivityParentMainBinding.inflate(layoutInflater)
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

        setupBottomNavigation()
        if (savedInstanceState == null) {
            loadFragment(todayFragment)
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_today -> {
                    loadFragment(todayFragment)
                    true
                }
                R.id.nav_home -> {
                    loadFragment(homeFragment)
                    true
                }
                R.id.nav_homework -> {
                    loadFragment(homeworkFragment)
                    true
                }
                R.id.nav_circulars -> {
                    loadFragment(circularsFragment)
                    true
                }
                R.id.nav_profile -> {
                    loadFragment(profileFragment)
                    true
                }
                else -> false
            }
        }
    }

    fun selectTab(tabIndex: Int) {
        when (tabIndex) {
            0 -> binding.bottomNav.selectedItemId = R.id.nav_home
            1 -> binding.bottomNav.selectedItemId = R.id.nav_homework
            2 -> binding.bottomNav.selectedItemId = R.id.nav_circulars
            3 -> binding.bottomNav.selectedItemId = R.id.nav_profile
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}

