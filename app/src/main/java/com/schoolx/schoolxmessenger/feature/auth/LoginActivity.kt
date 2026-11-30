package com.schoolx.schoolxmessenger.feature.auth

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.schoolx.schoolxmessenger.R
import com.schoolx.schoolxmessenger.core.service.AuthNavigator
import com.schoolx.schoolxmessenger.core.service.SessionManager
import com.schoolx.schoolxmessenger.databinding.ActivityLoginBinding
import com.schoolx.schoolxmessenger.feature.parentside.ParentMainActivity
import com.schoolx.schoolxmessenger.feature.schoolside.SchoolMainActivity
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: LoginViewModel by viewModels()
    private var isPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        com.schoolx.schoolxmessenger.core.utils.StatusBarUtils.initStatusBar(this, binding.topBar, lightStatusBar = true)

        setupCountryInfo()
        setupSavedCredentials()
        setupListeners()
        setupValidation()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        setupCountryInfo()
    }

    private fun setupCountryInfo() {
        val country = SessionManager.selectedCountry
        val dial = country?.dialCode ?: "+91"
        binding.countryCodePrefix.text = dial

        val reqLen = country?.mobileNumberLength ?: 10
        binding.phoneEditText.hint = country?.mobileNoHint ?: "$reqLen Digit Mobile Number"
        binding.phoneEditText.filters = arrayOf(android.text.InputFilter.LengthFilter(reqLen))
    }

    private fun setupSavedCredentials() {
        val savedMobile = SessionManager.savedMobileNumber
        val savedPass = SessionManager.savedPassword
        if (!savedMobile.isNullOrEmpty()) {
            binding.phoneEditText.setText(savedMobile)
        }
        if (!savedPass.isNullOrEmpty()) {
            binding.passwordEditText.setText(savedPass)
        }
    }

    private fun setupListeners() {
        binding.backButton.setOnClickListener {
            finish()
        }

        binding.countryCodePrefix.setOnClickListener {
            startActivity(Intent(this, CountryListActivity::class.java))
        }

        binding.togglePasswordButton.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            if (isPasswordVisible) {
                binding.passwordEditText.transformationMethod = HideReturnsTransformationMethod.getInstance()
                binding.togglePasswordButton.setImageResource(R.drawable.ic_eye_off)
            } else {
                binding.passwordEditText.transformationMethod = PasswordTransformationMethod.getInstance()
                binding.togglePasswordButton.setImageResource(R.drawable.ic_eye)
            }
            binding.passwordEditText.setSelection(binding.passwordEditText.text.length)
        }

        binding.tvForgotPassword.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java))
        }

        binding.continueButton.setOnClickListener {
            val mobile = binding.phoneEditText.text.toString().trim()
            val pass = binding.passwordEditText.text.toString().trim()
            viewModel.login(mobile, pass)
        }
    }

    private fun updateValidationState() {
        val mobile = binding.phoneEditText.text.toString().trim()
        val pass = binding.passwordEditText.text.toString()

        val hasLength = pass.length >= 4
        val hasUpper = pass.any { it.isUpperCase() }
        val hasDigit = pass.any { it.isDigit() }

        val activeColor = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.present_green)))
        val inactiveColor = ColorStateList.valueOf(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(getColor(R.color.statusDotInactive)))

        binding.lengthDot.imageTintList = if (hasLength) activeColor else inactiveColor
        binding.uppercaseDot.imageTintList = if (hasUpper) activeColor else inactiveColor
        binding.numberDot.imageTintList = if (hasDigit) activeColor else inactiveColor

        val requiredLength = SessionManager.selectedCountry?.mobileNumberLength ?: 10
        val isMobileValid = mobile.length == requiredLength
        val ready = isMobileValid && hasLength
        binding.continueButton.isEnabled = ready
        binding.continueButton.alpha = if (ready) 1.0f else 0.5f
    }

    private fun setupValidation() {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                updateValidationState()
            }
            override fun afterTextChanged(s: Editable?) {}
        }

        binding.phoneEditText.addTextChangedListener(watcher)
        binding.passwordEditText.addTextChangedListener(watcher)
        updateValidationState()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                when (state) {
                    is LoginUiState.Idle -> {
                        binding.progressBar.visibility = View.GONE
                        updateValidationState()
                    }
                    is LoginUiState.Loading -> {
                        binding.progressBar.visibility = View.VISIBLE
                        binding.continueButton.isEnabled = false
                        binding.continueButton.alpha = 0.7f
                    }
                    is LoginUiState.Success -> {
                        binding.progressBar.visibility = View.GONE
                        updateValidationState()
                        navigateAfterLogin()
                    }
                    is LoginUiState.Error -> {
                        binding.progressBar.visibility = View.GONE
                        updateValidationState()
                        androidx.appcompat.app.AlertDialog.Builder(this@LoginActivity)
                            .setTitle("Login Failed")
                            .setMessage(state.message)
                            .setPositiveButton("OK", null)
                            .show()
                        viewModel.resetState()
                    }
                }
            }
        }
    }

    private fun navigateAfterLogin() {
        val mobile = binding.phoneEditText.text.toString().trim()
        val intent = Intent(this, OtpActivity::class.java).apply {
            putExtra("mobile", mobile)
            putExtra("is_from_login", true)
        }
        startActivity(intent)
        finish()
    }
}
