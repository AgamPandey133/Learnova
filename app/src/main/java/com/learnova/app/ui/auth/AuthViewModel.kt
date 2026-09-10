package com.learnova.app.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.learnova.app.data.model.OnboardingRequest
import com.learnova.app.data.model.UserDto
import com.learnova.app.data.repository.LearnovaRepository
import com.learnova.app.util.ApiResult
import kotlinx.coroutines.launch
import java.io.File

class AuthViewModel : ViewModel() {

    private val _authState = MutableLiveData<AuthState>(AuthState.Idle)
    val authState: LiveData<AuthState> = _authState

    private val _resetStatus = MutableLiveData<String?>()
    val resetStatus: LiveData<String?> = _resetStatus

    fun checkSession() {
        _authState.value = AuthState.Checking
        viewModelScope.launch {
            when (val res = LearnovaRepository.fetchMe()) {
                is ApiResult.Success -> _authState.value = AuthState.Authenticated(res.data)
                is ApiResult.Error -> _authState.value = AuthState.Unauthenticated
            }
        }
    }

    fun login(email: String, password: String) {
        _authState.value = AuthState.Loading
        viewModelScope.launch {
            when (val res = LearnovaRepository.login(email, password)) {
                is ApiResult.Success -> _authState.value = AuthState.Authenticated(res.data)
                is ApiResult.Error -> _authState.value = AuthState.Error(res.message)
            }
        }
    }

    fun signup(fullName: String, email: String, password: String, role: String) {
        _authState.value = AuthState.Loading
        viewModelScope.launch {
            when (val res = LearnovaRepository.signup(fullName, email, password, role)) {
                is ApiResult.Success -> _authState.value = AuthState.Authenticated(res.data)
                is ApiResult.Error -> _authState.value = AuthState.Error(res.message)
            }
        }
    }

    fun forgotPassword(email: String) {
        _resetStatus.value = "Sending reset request..."
        viewModelScope.launch {
            when (val res = LearnovaRepository.forgotPassword(email)) {
                is ApiResult.Success -> {
                    val extra = res.data.devLink?.let { "\nDev Link: $it" } ?: ""
                    _resetStatus.value = (res.data.message ?: "Reset link generated!") + extra
                }
                is ApiResult.Error -> _resetStatus.value = "Error: ${res.message}"
            }
        }
    }

    fun resetPassword(token: String, email: String, newPassword: String) {
        _resetStatus.value = "Updating password..."
        viewModelScope.launch {
            when (val res = LearnovaRepository.resetPassword(token, email, newPassword)) {
                is ApiResult.Success -> _resetStatus.value = res.data.message ?: "Password updated! You can now sign in."
                is ApiResult.Error -> _resetStatus.value = "Error: ${res.message}"
            }
        }
    }

    fun completeOnboarding(req: OnboardingRequest, imageFile: File? = null) {
        _authState.value = AuthState.Loading
        viewModelScope.launch {
            var finalPic = req.profilePic
            if (imageFile != null) {
                when (val uploadRes = LearnovaRepository.uploadImage(imageFile)) {
                    is ApiResult.Success -> finalPic = uploadRes.data.imageUrl
                    is ApiResult.Error -> {
                        _authState.value = AuthState.Error("Image upload failed: ${uploadRes.message}")
                        return@launch
                    }
                }
            }
            when (val res = LearnovaRepository.completeOnboarding(req.copy(profilePic = finalPic))) {
                is ApiResult.Success -> _authState.value = AuthState.Authenticated(res.data)
                is ApiResult.Error -> _authState.value = AuthState.Error(res.message)
            }
        }
    }

    sealed class AuthState {
        object Idle : AuthState()
        object Checking : AuthState()
        object Loading : AuthState()
        object Unauthenticated : AuthState()
        data class Authenticated(val user: UserDto) : AuthState()
        data class Error(val message: String) : AuthState()
    }
}
