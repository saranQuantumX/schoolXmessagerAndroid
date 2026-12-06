package com.schoolx.schoolxmessenger.feature.auth

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.schoolx.schoolxmessenger.core.service.AuthNavigator
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.databinding.ActivitySplashBinding
import com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity
import com.schoolx.schoolxmessenger.feature.schoolside.SchoolMainActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // [2026-11-23] white-label app name; [2026-11-25] the SchoolX app itself is "SchoolX Messenger"
        binding.titleLabel.text = com.schoolx.schoolxmessenger.core.theme.BrandTheme.appName.let { if (it == "SchoolX") getString(com.schoolx.schoolxmessenger.R.string.app_name) else it }
        applyBrand()

        Handler(Looper.getMainLooper()).postDelayed({
            checkVersionThenContinue()
        }, 800)
    }

    /** [2026-11-23] White-label school: its own two colours as the background and its logo in the circle. */
    private fun applyBrand() {
        val bt = com.schoolx.schoolxmessenger.core.theme.BrandTheme
        if (!bt.isDefault) {
            binding.splashRoot.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(bt.primary, bt.secondary))
            window.statusBarColor = bt.primary
            binding.iconImageView.imageTintList = android.content.res.ColorStateList.valueOf(bt.primary)
        }
        bt.logo?.let {
            binding.iconImageView.imageTintList = null
            binding.iconImageView.setImageBitmap(it)
            binding.iconImageView.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
    }

    // [2026-11-24] Every app start: version check first. Force update -> "Update required" dialog that cannot be
    // closed; optional update -> Update / Later; no network -> just continue.
    private fun checkVersionThenContinue() {
        lifecycleScope.launch {
            val r = AppVersionCheck.check(this@SplashActivity)
            if (isFinishing || isDestroyed) return@launch
            when {
                r == null -> navigateNext()
                r.forceUpdate -> AppVersionCheck.showForceUpdate(this@SplashActivity, r)
                r.updateAvailable -> AppVersionCheck.offerOptionalUpdate(this@SplashActivity, r) { navigateNext() }
                else -> navigateNext()
            }
        }
    }

    private fun navigateNext() {
        if (SessionManager.isLoggedIn) {
            // [2026-12-05] teacher + parent (or more than one staff role) on one number: always the role-choice screen
            if (AuthNavigator.isMultiRole()) {
                startActivity(Intent(this, com.schoolx.schoolxmessenger.feature.auth.RoleSelectionActivity::class.java))
                finish()
                return
            }
            if (SessionManager.selectedChild != null && (SessionManager.selectedRoleType == "parent" || SessionManager.selectedRoleType == "student")) {
                startActivity(Intent(this, ParentMainActivity::class.java))
                finish()
            } else if (!SessionManager.selectedRoleToken.isNullOrEmpty() && (SessionManager.selectedRoleType == "teaching" || SessionManager.selectedRoleType == "staff" || SessionManager.selectedRoleType == "teacher" || SessionManager.selectedRoleType == "principal")) {
                startActivity(Intent(this, SchoolMainActivity::class.java))
                finish()
            } else {
                AuthNavigator.navigateAfterAuth(this)
            }
        } else {
            // First screen for unauthenticated users is ALWAYS Country Selection
            startActivity(Intent(this, CountryListActivity::class.java))
            finish()
        }
    }
}

