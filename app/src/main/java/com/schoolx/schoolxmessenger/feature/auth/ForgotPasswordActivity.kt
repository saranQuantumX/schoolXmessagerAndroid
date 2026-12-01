package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.ForgotPasswordRequest
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityForgotPasswordBinding
import kotlinx.coroutines.launch

class ForgotPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityForgotPasswordBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        val country = SessionManager.selectedCountry
        binding.tvDialCode.text = country?.dialCode ?: "+91"

        binding.btnBack.setOnClickListener { finish() }

        binding.btnSendOtp.setOnClickListener {
            val mobile = binding.etMobileNumber.text.toString().trim()
            if (mobile.isEmpty()) {
                Toast.makeText(this, "Please enter your mobile number", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            binding.progressBar.visibility = View.VISIBLE
            binding.btnSendOtp.isEnabled = false

            lifecycleScope.launch {
                try {
                    val resp = ApiClient.api.forgotPassword(ForgotPasswordRequest(mobile))
                    binding.progressBar.visibility = View.GONE
                    binding.btnSendOtp.isEnabled = true

                    // [2026-12-01] Only go to the OTP screen when the server actually sent the OTP.
                    val body = resp.body()
                    if (!resp.isSuccessful || body?.status != true) {
                        Toast.makeText(this@ForgotPasswordActivity, body?.message ?: "Couldn't send the OTP. Please check the mobile number and try again.", Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    val intent = Intent(this@ForgotPasswordActivity, OtpActivity::class.java).apply {
                        putExtra("mobile", mobile)
                        putExtra("resetToken", resp.body()?.data?.firstOrNull()?.resetToken ?: "")
                    }
                    startActivity(intent)
                    finish()
                } catch (e: Exception) {
                    binding.progressBar.visibility = View.GONE
                    binding.btnSendOtp.isEnabled = true
                    // [2026-12-01] No more "mock_reset_token_123" pass-through: show the real network error.
                    Toast.makeText(this@ForgotPasswordActivity, "No internet connection or server not reachable. Please try again.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

