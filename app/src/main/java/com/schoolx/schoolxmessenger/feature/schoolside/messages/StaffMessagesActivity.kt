package com.schoolx.schoolxmessenger.feature.schoolside.messages

import android.os.Bundle
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity

class StaffMessagesActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val containerId = android.view.View.generateViewId()
        val container = FrameLayout(this).apply { id = containerId }
        setContentView(container)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(containerId, StaffMessagesFragment.newInstance(showBack = true))
                .commit()
        }
    }
}

