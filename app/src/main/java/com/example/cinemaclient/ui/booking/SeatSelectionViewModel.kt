package com.example.cinemaclient.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SeatDto
import com.example.cinemaclient.data.model.SessionSeatsResponse
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SeatSelectionUiState {
    object Loading : SeatSelectionUiState
    data class Success(
        val data: SessionSeatsResponse,
        val selectedSeatIds: Set<Long> = emptySet(),
        val isSubmitting: Boolean = false
    ) : SeatSelectionUiState {
        val selectedSeats: List<SeatDto>
            get() = data.seats.filter { it.id in selectedSeatIds }

        val totalPrice: Double
            get() = selectedSeats.sumOf { it.price }
    }
    data class Error(val message: String) : SeatSelectionUiState
}

sealed interface BookingFlowState {
    object Idle : BookingFlowState
    object AuthRequired : BookingFlowState
    data class PendingPayment(val booking: BookingResponse) : BookingFlowState
    data class ConfirmedTicket(val booking: BookingResponse) : BookingFlowState
    data class Error(val message: String) : BookingFlowState
}

@HiltViewModel
class SeatSelectionViewModel @Inject constructor(
    private val bookingRepository: BookingRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<SeatSelectionUiState>(SeatSelectionUiState.Loading)
    val uiState: StateFlow<SeatSelectionUiState> = _uiState.asStateFlow()

    private val _bookingFlowState = MutableStateFlow<BookingFlowState>(BookingFlowState.Idle)
    val bookingFlowState: StateFlow<BookingFlowState> = _bookingFlowState.asStateFlow()

    private var currentSessionId: Long = -1L

    fun loadSeats(sessionId: Long) {
        currentSessionId = sessionId
        viewModelScope.launch {
            _uiState.value = SeatSelectionUiState.Loading
            bookingRepository.getSessionSeats(sessionId)
                .onSuccess { response ->
                    _uiState.value = SeatSelectionUiState.Success(data = response)
                }
                .onFailure { e ->
                    _uiState.value = SeatSelectionUiState.Error(
                        e.toUserFriendlyMessage("Не удалось загрузить схему зала")
                    )
                }
        }
    }

    fun toggleSeat(seat: SeatDto) {
        if (!seat.isAvailable) return
        val current = _uiState.value as? SeatSelectionUiState.Success ?: return
        if (current.isSubmitting) return

        val updatedIds = if (seat.id in current.selectedSeatIds) {
            current.selectedSeatIds - seat.id
        } else {
            current.selectedSeatIds + seat.id
        }
        _uiState.value = current.copy(selectedSeatIds = updatedIds)
    }

    fun createBooking() {
        val current = _uiState.value as? SeatSelectionUiState.Success ?: return
        if (current.selectedSeatIds.isEmpty() || current.isSubmitting) return

        viewModelScope.launch {
            val token = authRepository.getToken()
            if (token.isNullOrBlank()) {
                _bookingFlowState.value = BookingFlowState.AuthRequired
                return@launch
            }

            _uiState.value = current.copy(isSubmitting = true)
            bookingRepository.createBooking(currentSessionId, current.selectedSeatIds.toList())
                .onSuccess { booking ->
                    _bookingFlowState.value = BookingFlowState.PendingPayment(booking)
                    // Обновляем схему зала, чтобы забронированные места стали занятыми
                    loadSeats(currentSessionId)
                }
                .onFailure { e ->
                    _uiState.value = current.copy(isSubmitting = false)
                    _bookingFlowState.value = BookingFlowState.Error(
                        e.toUserFriendlyMessage("Ошибка при создании брони")
                    )
                }
        }
    }

    fun confirmPayment(bookingId: Long) {
        viewModelScope.launch {
            bookingRepository.confirmBooking(bookingId)
                .onSuccess { confirmedBooking ->
                    _bookingFlowState.value = BookingFlowState.ConfirmedTicket(confirmedBooking)
                }
                .onFailure { e ->
                    _bookingFlowState.value = BookingFlowState.Error(
                        e.toUserFriendlyMessage("Ошибка подтверждения оплаты")
                    )
                }
        }
    }

    fun resetBookingFlow() {
        _bookingFlowState.value = BookingFlowState.Idle
    }
}
