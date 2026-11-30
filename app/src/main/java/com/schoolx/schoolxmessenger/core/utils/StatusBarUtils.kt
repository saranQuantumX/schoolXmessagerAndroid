package com.schoolx.schoolxmessenger.core.utils

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.schoolx.schoolxmessenger.R

object StatusBarUtils {

    fun getSystemStatusBarHeight(activity: Activity): Int {
        var result = 0
        val resourceId = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (resourceId > 0) {
            result = activity.resources.getDimensionPixelSize(resourceId)
        }
        val minSafe = (26 * activity.resources.displayMetrics.density).toInt()
        return if (result > 0) maxOf(result, minSafe) else minSafe
    }

    fun initStatusBar(activity: Activity, headerView: View? = null, lightStatusBar: Boolean = false) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        activity.window.statusBarColor = android.graphics.Color.TRANSPARENT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity.window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = lightStatusBar
        }

        if (headerView != null) {
            val basePaddingTop = (headerView.getTag(R.id.tag_base_padding_top) as? Int)
                ?: headerView.paddingTop.also {
                    headerView.setTag(R.id.tag_base_padding_top, it)
                }

            val fallbackTopInset = getSystemStatusBarHeight(activity)

            // 1. Immediately apply fallback in case insets event hasn't fired yet
            headerView.updatePadding(top = basePaddingTop + fallbackTopInset)

            // 2. Attach listener to headerView directly so decorView listener is not overwritten
            ViewCompat.setOnApplyWindowInsetsListener(headerView) { _, windowInsets ->
                val insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
                )
                val topInset = maxOf(insets.top, fallbackTopInset)
                headerView.updatePadding(top = basePaddingTop + topInset)
                windowInsets
            }

            // 3. Check if rootWindowInsets already exists
            ViewCompat.getRootWindowInsets(headerView)?.let { rootInsets ->
                val insets = rootInsets.getInsets(
                    WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
                )
                val topInset = maxOf(insets.top, fallbackTopInset)
                headerView.updatePadding(top = basePaddingTop + topInset)
            }

            headerView.requestApplyInsets()
        }
    }

    fun setupBottomNavInsets(
        activity: Activity,
        rootView: View,
        bottomNavContainer: View,
        bottomNav: View
    ) {
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightNavigationBars = true
        }

        ViewCompat.setOnApplyWindowInsetsListener(bottomNav) { _, insets -> insets }

        fun applyNavInsets(windowInsets: WindowInsetsCompat?) {
            val navBars = windowInsets?.getInsets(
                WindowInsetsCompat.Type.navigationBars() or
                WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout()
            )
            val density = bottomNavContainer.resources.displayMetrics.density
            val minClearance = (8 * density).toInt()
            val navBottom = navBars?.bottom ?: 0
            val safeBottom = if (navBottom > 0) navBottom else minClearance
            bottomNavContainer.updatePadding(bottom = safeBottom)
        }

        ViewCompat.setOnApplyWindowInsetsListener(bottomNavContainer) { _, windowInsets ->
            applyNavInsets(windowInsets)
            windowInsets
        }

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, windowInsets ->
            applyNavInsets(windowInsets)
            windowInsets
        }

        rootView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                applyNavInsets(ViewCompat.getRootWindowInsets(v))
            }
            override fun onViewDetachedFromWindow(v: View) {}
        })

        if (rootView.isAttachedToWindow) {
            applyNavInsets(ViewCompat.getRootWindowInsets(rootView))
        }
        ViewCompat.requestApplyInsets(bottomNavContainer)
        ViewCompat.requestApplyInsets(rootView)
    }
}
