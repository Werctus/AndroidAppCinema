package com.example.cinemaclient.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LoginUiState {
    object Idle : LoginUiState
    object Loading : LoginUiState
    data class Success(val token: String) : LoginUiState
    data class Error(val message: String) : LoginUiState
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _loginState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _loginState.value = LoginUiState.Loading

            authRepository.login(email.trim(), password)
                .onSuccess { response ->
                    _loginState.value = LoginUiState.Success(response.token)
                }
                .onFailure { exception ->
                    _loginState.value = LoginUiState.Error(
                        exception.toUserFriendlyMessage("Неверный email или пароль")
                    )
                }
        }
    }

    fun register(email: String, password: String, firstName: String?, lastName: String?) {
        viewModelScope.launch {
            _loginState.value = LoginUiState.Loading

            authRepository.register(
                email = email.trim(),
                password = password,
                firstName = firstName?.trim()?.takeIf { it.isNotEmpty() },
                lastName = lastName?.trim()?.takeIf { it.isNotEmpty() }
            ).onSuccess {
                // После успешной регистрации сразу выполняем вход
                login(email, password)
            }.onFailure { exception ->
                _loginState.value = LoginUiState.Error(
                    exception.toUserFriendlyMessage("Ошибка при регистрации")
                )
            }
        }
    }

    fun resetState() {
        _loginState.value = LoginUiState.Idle
    }
}
