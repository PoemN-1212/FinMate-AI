package com.example.pjmobile.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.pjmobile.data.local.AppPreferences
import com.example.pjmobile.data.local.PreferencesManager
import com.example.pjmobile.data.remote.SupabaseException
import com.example.pjmobile.data.repository.AuthRepository
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.domain.model.AuthValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val forgotEmail: String = "",
    val forgotQuestion: String? = null,
    val resetSucceeded: Boolean = false,
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    preferencesManager: PreferencesManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<AppPreferences> = preferencesManager.state

    fun clearMessages() {
        authRepository.clearUnauthenticatedError()
        _uiState.value = _uiState.value.copy(errorMessage = null, infoMessage = null)
    }

    fun login(email: String, password: String, rememberMe: Boolean) {
        val cleanEmail = email.trim()
        if (!AuthValidator.isValidEmail(cleanEmail)) {
            _uiState.value = _uiState.value.copy(errorMessage = "Vui lòng nhập email hợp lệ.")
            return
        }
        if (password.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Vui lòng nhập mật khẩu.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            try {
                authRepository.login(cleanEmail, password, rememberMe)
                _uiState.value = AuthUiState()
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun demoLogin(rememberMe: Boolean) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            try {
                authRepository.demoLogin(rememberMe)
                _uiState.value = AuthUiState()
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun register(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String,
        securityQuestion: String,
        securityAnswer: String,
        rememberMe: Boolean,
    ) {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        val cleanAnswer = securityAnswer.trim()

        val err = when {
            cleanName.length < 2 -> "Họ tên phải có ít nhất 2 ký tự."
            !AuthValidator.isValidEmail(cleanEmail) -> "Địa chỉ email không hợp lệ."
            password.length < 6 -> "Mật khẩu phải có ít nhất 6 ký tự."
            password != confirmPassword -> "Mật khẩu xác nhận không khớp."
            securityQuestion.isBlank() -> "Vui lòng chọn câu hỏi bảo mật."
            cleanAnswer.length < 2 -> "Câu trả lời bảo mật phải có ít nhất 2 ký tự."
            else -> null
        }
        if (err != null) {
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null, infoMessage = null)
            try {
                authRepository.register(
                    fullName = cleanName,
                    email = cleanEmail,
                    password = password,
                    securityQuestion = securityQuestion,
                    securityAnswer = cleanAnswer,
                    rememberMe = rememberMe,
                )
                _uiState.value = AuthUiState()
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun resetForgotFlow() {
        _uiState.value = _uiState.value.copy(
            forgotEmail = "",
            forgotQuestion = null,
            resetSucceeded = false,
            errorMessage = null,
            infoMessage = null,
        )
    }

    fun lookupSecurityQuestion(email: String) {
        val cleanEmail = email.trim()
        if (!AuthValidator.isValidEmail(cleanEmail)) {
            _uiState.value = _uiState.value.copy(errorMessage = "Vui lòng nhập email đã đăng ký.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val q = authRepository.fetchSecurityQuestion(cleanEmail)
                _uiState.value = _uiState.value.copy(isLoading = false, forgotEmail = cleanEmail, forgotQuestion = q)
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun resetPassword(answer: String, newPassword: String, confirmPassword: String) {
        val err = when {
            answer.trim().isEmpty() -> "Vui lòng nhập câu trả lời bảo mật."
            newPassword.length < 6 -> "Mật khẩu mới phải có ít nhất 6 ký tự."
            newPassword != confirmPassword -> "Mật khẩu xác nhận không khớp."
            else -> null
        }
        if (err != null) {
            _uiState.value = _uiState.value.copy(errorMessage = err)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                authRepository.resetPassword(_uiState.value.forgotEmail, answer, newPassword)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    resetSucceeded = true,
                    infoMessage = "Đặt lại mật khẩu thành công! Bạn có thể đăng nhập bằng mật khẩu mới.",
                )
            } catch (e: SupabaseException) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AuthViewModel(
                    authRepository = container.authRepository,
                    preferencesManager = container.preferencesManager,
                )
            }
        }
    }
}
