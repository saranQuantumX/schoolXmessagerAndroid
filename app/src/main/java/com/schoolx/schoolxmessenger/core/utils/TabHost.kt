package com.schoolx.schoolxmessenger.core.utils

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle

/**
 * [2026-12-01] Bottom tabs that keep their screen, like the iOS tab bar.
 * Before, every tab tap replaced the fragment: the screen was rebuilt, flashed a loader and jumped to the top.
 * Now each tab is created once and then shown / hidden. A hidden tab is held at STARTED, so its onResume runs
 * again when it comes back: the existing "refresh on resume" code still refreshes it, quietly, with the old
 * content on screen.
 */
object TabHost {
    fun show(activity: FragmentActivity, containerId: Int, tag: String, create: () -> Fragment) {
        val fm = activity.supportFragmentManager
        if (fm.isStateSaved || activity.isFinishing) return
        val existing = fm.findFragmentByTag(tag)
        val tx = fm.beginTransaction().setReorderingAllowed(true)
        fm.fragments.filter { it.id == containerId && it !== existing && !it.isHidden }.forEach {
            tx.hide(it)
            tx.setMaxLifecycle(it, Lifecycle.State.STARTED)
        }
        val target = existing ?: create().also { tx.add(containerId, it, tag) }
        if (existing != null) tx.show(existing)
        tx.setMaxLifecycle(target, Lifecycle.State.RESUMED)
        tx.commit()
    }
}
