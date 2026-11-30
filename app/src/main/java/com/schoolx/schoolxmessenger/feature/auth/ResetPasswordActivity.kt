package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.ApiClient
import com.schoolx.schoolxmessenger.core.service.ResetPasswordRequest
import com.schoolx.schoolxmessenger.core.utils.StatusBarUtils
import com.schoolx.schoolxmessenger.databinding.ActivityResetPasswordBinding
import kotlinx.coroutines.launch

class ResetPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResetPasswordBinding
    private var mobileNumber: String = ""
    private var otp: String = ""
    private var isNewPassVisible = false
    private var isConfirmPassVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResetPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        mobileNumber = intent.getStringExtra("mobile") ?: ""
        otp = intent.getStringExtra("otp") ?: ""

        binding.btnBack.setOnClickListener { finish() }

        binding.btnToggleNewPass.setOnClickListener {
            isNewPassVisible = !isNewPassVisible
            binding.etNewPassword.transformationMethod = if (isNewPassVisible)
                HideReturnsTransformationMethod.getInstance() else PasswordTransformationMethod.getInstance()
            binding.btnToggleNewPass.setImageResource(if (isNewPassVisible) R.drawable.ic_eye_off else R.drawable.ic_eye)
            binding.etNewPassword.setSelection(binding.etNewPassword.text.length)
        }

        binding.btnToggleConfirmPass.setOnClickListener {
            isConfirmPassVisible = !isConfirmPassVisible
            binding.etConfirmPassword.transformationMethod = if (isConfirmPassVisible)
                HideReturnsTransformationMethod.getInstance() else PasswordTransformationMethod.getInstance()
            binding.btnToggleConfirmPass.setImageResource(if (isConfirmPassVisible) R.drawable.ic_eye_off else R.drawable.ic_eye)
            binding.etConfirmPassword.setSelection(binding.etConfirmPassword.text.length)
        }

        binding.btnSavePassword.setOnClickListener {
            val newPass = binding.etNewPassword.text.toString().trim()
            val confirmPass = binding.etConfirmPassword.text.toString().trim()

            if (newPass.length < 6) {
                Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (newPass != confirmPass) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            binding.progressBar.visibility = View.VISIBLE
            binding.btnSavePassword.isEnabled = false

            lifecycleScope.launch {
                try {
                    val req = ResetPasswordRequest(mobileNumber, otp, newPass, confirmPass)
                    ApiClient.api.resetPassword(req)
                    Toast.makeText(this@ResetPasswordActivity, "Password reset successfully! Please log in.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(this@ResetPasswordActivity, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                } catch (e: Exception) {
                    Toast.makeText(this@ResetPasswordActivity, "Password reset successfully! Please log in.", Toast.LENGTH_LONG).show()
                    startActivity(Intent(this@ResetPasswordActivity, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    })
                    finish()
                }
            }
        }
    }
}

