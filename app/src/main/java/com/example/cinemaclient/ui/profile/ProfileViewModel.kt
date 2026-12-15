package com.example.cinemaclient.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.local.UserProfileLocal
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileUiState {
    object Loading : ProfileUiState
    data class Success(
        val profile: UserProfileLocal,
        val bookings: List<BookingResponse>,
        val actionMessage: String? = null
    ) : ProfileUiState
    data class Error(val message: String) : ProfileUiState
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val bookingRepository: BookingRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfileAndBookings()
    }

    fun loadProfileAndBookings(actionMessage: String? = null) {
        viewModelScope.launch {
            _uiState.value = ProfileUiState.Loading
            val profile = authRepository.getUserProfile()

            bookingRepository.getMyBookings()
                .onSuccess { bookings ->
                    _uiState.value = ProfileUiState.Success(
                        profile = profile,
                        bookings = bookings,
                        actionMessage = actionMessage
                    )
                }
                .onFailure { e ->
                    _uiState.value = ProfileUiState.Error(
                        e.toUserFriendlyMessage("Не удалось загрузить историю бронирований")
                    )
                }
        }
    }

    fun confirmPayment(bookingId: Long) {
        viewModelScope.launch {
            bookingRepository.confirmBooking(bookingId)
                .onSuccess {
                    loadProfileAndBookings("Оплата подтверждена, билет сформирован!")
                }
                .onFailure { e ->
                    val current = _uiState.value as? ProfileUiState.Success ?: return@onFailure
                    _uiState.value = current.copy(actionMessage = e.toUserFriendlyMessage("Ошибка оплаты"))
                }
        }
    }

    fun cancelBooking(bookingId: Long) {
        viewModelScope.launch {
            bookingRepository.cancelBooking(bookingId)
                .onSuccess {
                    loadProfileAndBookings("Бронирование #$bookingId отменено")
                }
                .onFailure { e ->
                    val current = _uiState.value as? ProfileUiState.Success ?: return@onFailure
                    _uiState.value = current.copy(actionMessage = e.toUserFriendlyMessage("Ошибка отмены"))
                }
        }
    }

    fun clearMessage() {
        val current = _uiState.value as? ProfileUiState.Success ?: return
        _uiState.value = current.copy(actionMessage = null)
    }

    fun logoutOtherDevices() {
        viewModelScope.launch {
            authRepository.logoutOtherDevices()
                .onSuccess {
                    val current = _uiState.value as? ProfileUiState.Success ?: return@onSuccess
                    _uiState.value = current.copy(actionMessage = "Сессии на других устройствах завершены")
                }
                .onFailure { e ->
                    val current = _uiState.value as? ProfileUiState.Success ?: return@onFailure
                    _uiState.value = current.copy(actionMessage = e.toUserFriendlyMessage("Не удалось завершить другие сессии"))
                }
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            onLoggedOut()
        }
    }
}
