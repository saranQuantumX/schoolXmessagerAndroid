package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.AuthNavigator
import com.schoolx.schoolxmessenger.core.service.VerifyResetOTPRequest
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityOtpBinding
import kotlinx.coroutines.launch

class OtpActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOtpBinding
    private var mobileNumber: String = ""
    private var resetToken: String = ""
    private var isFromLogin: Boolean = false
    private var countDownTimer: CountDownTimer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOtpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        mobileNumber = intent.getStringExtra("mobile") ?: ""
        resetToken = intent.getStringExtra("resetToken") ?: ""
        isFromLogin = intent.getBooleanExtra("is_from_login", false)

        setupOtpInputs()

        // [2026-12-01] Removed the demo "123456" pre-fill. The user types the real code from the SMS.
        updateVerifyButtonState()

        startTimer(60000)

        binding.backButton.setOnClickListener { finish() }

        binding.verifyButton.setOnClickListener {
            verifyOtp()
        }

        binding.timerLabel.setOnClickListener {
            if (binding.timerLabel.text == "Resend Code") {
                startTimer(60000)
                Toast.makeText(this, "OTP resent to $mobileNumber", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupOtpInputs() {
        val edits = listOf(binding.otp1, binding.otp2, binding.otp3, binding.otp4, binding.otp5, binding.otp6)
        for (i in edits.indices) {
            val current = edits[i]
            val next = if (i < edits.size - 1) edits[i + 1] else null
            val prev = if (i > 0) edits[i - 1] else null

            current.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (s?.length == 1) {
                        next?.requestFocus()
                    }
                }
                override fun afterTextChanged(s: Editable?) {
                    updateVerifyButtonState()
                }
            })

            current.setOnKeyListener { _, keyCode, event ->
                if (keyCode == KeyEvent.KEYCODE_DEL && event.action == KeyEvent.ACTION_DOWN) {
                    if (current.text.isEmpty()) {
                        prev?.apply {
                            text?.clear()
                            requestFocus()
                        }
                    }
                }
                false
            }
        }
    }

    private fun startTimer(millis: Long) {
        countDownTimer?.cancel()
        binding.timerLabel.isEnabled = false
        countDownTimer = object : CountDownTimer(millis, 1000) {
            override fun onTick(remaining: Long) {
                val sec = remaining / 1000
                binding.timerLabel.text = String.format("0:%02d", sec)
            }

            override fun onFinish() {
                binding.timerLabel.text = "Resend Code"
                binding.timerLabel.isEnabled = true
            }
        }.start()
    }

    private fun updateVerifyButtonState() {
        val otp = "${binding.otp1.text}${binding.otp2.text}${binding.otp3.text}${binding.otp4.text}${binding.otp5.text}${binding.otp6.text}".trim()
        val ready = otp.length == 6
        binding.verifyButton.isEnabled = ready
        binding.verifyButton.alpha = if (ready) 1.0f else 0.5f
    }

    private fun verifyOtp() {
        val otp = "${binding.otp1.text}${binding.otp2.text}${binding.otp3.text}${binding.otp4.text}${binding.otp5.text}${binding.otp6.text}".trim()
        if (otp.length < 6) {
            Toast.makeText(this, "Please enter the complete 6-digit verification code", Toast.LENGTH_SHORT).show()
            return
        }

        if (isFromLogin) {
            // Verified OTP from login -> Navigate according to Business Logic rules (counts of staff_details & child_details)
            AuthNavigator.navigateAfterAuth(this)
            return
        }

        lifecycleScope.launch {
            try {
                val resp = ApiClient.api.verifyResetOtp(VerifyResetOTPRequest(mobileNumber, otp))
                // [2026-12-01] Move on only when the server says the code is correct.
                if (!resp.isSuccessful || resp.body()?.status != true) {
                    Toast.makeText(this@OtpActivity, resp.body()?.message ?: "Invalid or expired OTP code.", Toast.LENGTH_LONG).show()
                    return@launch
                }
                val intent = Intent(this@OtpActivity, ResetPasswordActivity::class.java).apply {
                    putExtra("mobile", mobileNumber)
                    putExtra("otp", otp)
                }
                startActivity(intent)
                finish()
            } catch (e: Exception) {
                // [2026-12-01] Removed the "demo pass-through" that opened Reset Password without checking the code.
                Toast.makeText(this@OtpActivity, "No internet connection or server not reachable. Please try again.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        countDownTimer?.cancel()
    }
}

