package com.example.cinemaclient.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.local.UserProfileLocal
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.TestCardPaymentRequest
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ProfileUiState {
    object Loading : ProfileUiState
    data class Success(
        val profile: UserProfileLocal,
        val bookings: List<BookingResponse>,
        val actionMessage: String? = null,
        val updatingBookingId: Long? = null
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
        if ((_uiState.value as? ProfileUiState.Success)?.updatingBookingId != null) return
        viewModelScope.launch {
            _uiState.value = ProfileUiState.Loading
            val profile = authRepository.refreshUserProfile()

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

    fun payWithTestCard(bookingId: Long, payment: TestCardPaymentRequest) {
        val current = _uiState.value as? ProfileUiState.Success ?: return
        if (current.updatingBookingId != null) return
        _uiState.value = current.copy(updatingBookingId = bookingId)
        viewModelScope.launch {
            bookingRepository.payWithTestCard(bookingId, payment)
                .onSuccess { updatedBooking ->
                    _uiState.update { state ->
                        if (state !is ProfileUiState.Success) state
                        else state.copy(
                            bookings = state.bookings.map { if (it.id == bookingId) updatedBooking else it },
                            updatingBookingId = null,
                            actionMessage = "Оплата подтверждена. Билет готов."
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.value = current.copy(actionMessage = e.toUserFriendlyMessage("Не удалось подтвердить оплату"))
                }
        }
    }

    fun loadBookingTicket(bookingId: Long) {
        val current = _uiState.value as? ProfileUiState.Success ?: return
        if (current.updatingBookingId != null) return
        _uiState.value = current.copy(updatingBookingId = bookingId, actionMessage = null)
        viewModelScope.launch {
            bookingRepository.getBookingTicket(bookingId)
                .onSuccess { ticket ->
                    _uiState.update { state ->
                        if (state !is ProfileUiState.Success) state
                        else state.copy(
                            bookings = state.bookings.map { if (it.id == bookingId) it.copy(ticket = ticket) else it },
                            updatingBookingId = null
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.value = current.copy(actionMessage = e.toUserFriendlyMessage("Не удалось получить QR-код"))
                }
        }
    }

    fun cancelBooking(bookingId: Long, bookedSeatIds: List<Long>) {
        val current = _uiState.value as? ProfileUiState.Success ?: return
        if (bookedSeatIds.isEmpty() || current.updatingBookingId != null) return
        _uiState.value = current.copy(updatingBookingId = bookingId, actionMessage = null)

        viewModelScope.launch {
            bookingRepository.cancelBookedSeats(bookingId, bookedSeatIds)
                .onSuccess { updatedBooking ->
                    _uiState.update { state ->
                        if (state !is ProfileUiState.Success) state
                        else state.copy(
                            bookings = state.bookings.map { if (it.id == bookingId) updatedBooking else it },
                            updatingBookingId = null,
                            actionMessage = if (updatedBooking.status == "CANCELLED") {
                                "Бронирование #$bookingId отменено"
                            } else {
                                "Выбранные места отменены"
                            }
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { state ->
                        if (state is ProfileUiState.Success) state.copy(updatingBookingId = null) else state
                    }
                    loadProfileAndBookings(e.toUserFriendlyMessage("Ошибка отмены выбранных мест"))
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
