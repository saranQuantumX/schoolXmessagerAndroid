package com.schoolx.schoolxmessenger.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.schoolx.schoolxmessenger.core.repository.SchoolXRepository
import com.schoolx.schoolxmessenger.core.service.LoginData
import com.schoolx.schoolxmessenger.core.service.SessionManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class LoginUiState {
    object Idle : LoginUiState()
    object Loading : LoginUiState()
    data class Success(val data: LoginData) : LoginUiState()
    data class Error(val message: String) : LoginUiState()
}

class LoginViewModel(
    private val repository: SchoolXRepository = SchoolXRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun login(mobile: String, pass: String) {
        val trimmedMobile = mobile.trim()
        val trimmedPass = pass.trim()

        if (trimmedMobile.isEmpty()) {
            _uiState.value = LoginUiState.Error("Please enter your mobile number")
            return
        }

        val requiredLength = SessionManager.selectedCountry?.mobileNumberLength ?: 10
        if (trimmedMobile.length < requiredLength) {
            _uiState.value = LoginUiState.Error("Mobile number must be at least $requiredLength digits")
            return
        }

        if (trimmedPass.isEmpty()) {
            _uiState.value = LoginUiState.Error("Please enter your password")
            return
        }

        _uiState.value = LoginUiState.Loading
        viewModelScope.launch {
            val result = repository.login(trimmedMobile, trimmedPass)
            result.fold(
                onSuccess = { data ->
                    _uiState.value = LoginUiState.Success(data)
                },
                onFailure = { error ->
                    _uiState.value = LoginUiState.Error(error.message ?: "Authentication failed")
                }
            )
        }
    }

    fun resetState() {
        _uiState.value = LoginUiState.Idle
    }
}

