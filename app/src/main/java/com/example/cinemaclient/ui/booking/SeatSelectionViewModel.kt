package com.example.cinemaclient.ui.booking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SeatDto
import com.example.cinemaclient.data.model.SessionSeatsResponse
import com.example.cinemaclient.data.model.TestCardPaymentRequest
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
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

        val totalPrice: Long
            get() = selectedSeats.sumOf { it.price }
    }
    data class Error(val message: String) : SeatSelectionUiState
}

sealed interface BookingFlowState {
    object Idle : BookingFlowState
    object AuthRequired : BookingFlowState
    data class PendingPayment(
        val booking: BookingResponse,
        val paying: Boolean = false,
        val paymentError: String? = null
    ) : BookingFlowState
    data class ConfirmedTicket(val booking: BookingResponse) : BookingFlowState
    data class Error(val message: String) : BookingFlowState
}

@HiltViewModel
class SeatSelectionViewModel @Inject constructor(
    private val bookingRepository: BookingRepository,
    private val authRepository: AuthRepository,
    private val savedState: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow<SeatSelectionUiState>(SeatSelectionUiState.Loading)
    val uiState: StateFlow<SeatSelectionUiState> = _uiState.asStateFlow()

    private val _bookingFlowState = MutableStateFlow<BookingFlowState>(BookingFlowState.Idle)
    val bookingFlowState: StateFlow<BookingFlowState> = _bookingFlowState.asStateFlow()

    private var currentSessionId: Long = -1L
    private var seatLoad: Job? = null

    fun openSession(sessionId: Long) {
        if (currentSessionId != sessionId) loadSeats(sessionId)
    }

    fun loadSeats(sessionId: Long) {
        if ((_uiState.value as? SeatSelectionUiState.Success)?.isSubmitting == true) return
        loadSeats(sessionId, resumeSelection = null)
    }

    fun beginSignIn() {
        savedState["signInSeats"] = savedState.get<LongArray>("selectedSeats")
        resetBookingFlow()
    }

    fun onSignInResult(signedIn: Boolean) {
        val originalSelection = savedState.remove<LongArray>("signInSeats")?.toSet().orEmpty()
        if (signedIn && originalSelection.isNotEmpty() && currentSessionId != -1L) {
            loadSeats(currentSessionId, resumeSelection = originalSelection)
        }
    }

    private fun loadSeats(sessionId: Long, resumeSelection: Set<Long>?) {
        if (savedState.get<Long>("seatSessionId") != sessionId) {
            savedState["seatSessionId"] = sessionId
            savedState.remove<LongArray>("selectedSeats")
            savedState.remove<LongArray>("signInSeats")
        }
        currentSessionId = sessionId
        val requested = resumeSelection ?: savedState.get<LongArray>("selectedSeats")?.toSet().orEmpty()
        seatLoad?.cancel()
        seatLoad = viewModelScope.launch {
            _uiState.value = SeatSelectionUiState.Loading
            val seats = bookingRepository.getSessionSeats(sessionId)
            ensureActive()
            seats
                .onSuccess { response ->
                    val available = response.seats.filter { it.isAvailable && it.id in requested }
                        .map(SeatDto::id).toSet()
                    savedState["selectedSeats"] = available.toLongArray()
                    _uiState.value = SeatSelectionUiState.Success(response, selectedSeatIds = available)
                    if (resumeSelection != null && available != requested) {
                        _bookingFlowState.value = BookingFlowState.Error(
                            "Некоторые выбранные места уже заняты. Проверьте выбор и забронируйте снова."
                        )
                    } else if (resumeSelection != null) {
                        createBooking(savedState.get<BookingPaymentMethod>("paymentMethod") ?: BookingPaymentMethod.BOX_OFFICE)
                    }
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
        savedState["selectedSeats"] = updatedIds.toLongArray()
        _uiState.value = current.copy(selectedSeatIds = updatedIds)
    }

    fun createBooking(paymentMethod: BookingPaymentMethod = BookingPaymentMethod.BOX_OFFICE) {
        val current = _uiState.value as? SeatSelectionUiState.Success ?: return
        if (current.selectedSeatIds.isEmpty() || current.isSubmitting) return

        val sessionId = currentSessionId
        savedState["paymentMethod"] = paymentMethod
        _uiState.value = current.copy(isSubmitting = true)
        viewModelScope.launch {
            val token = authRepository.getToken()
            if (token.isNullOrBlank()) {
                _uiState.value = current
                _bookingFlowState.value = BookingFlowState.AuthRequired
                return@launch
            }

            bookingRepository.createBooking(sessionId, current.selectedSeatIds.toList(), paymentMethod)
                .onSuccess { booking ->
                    savedState.remove<LongArray>("selectedSeats")
                    _bookingFlowState.value = BookingFlowState.PendingPayment(booking)
                    loadSeats(sessionId, resumeSelection = null)
                }
                .onFailure { e ->
                    _uiState.value = current
                    _bookingFlowState.value = if (e is HttpException && e.code() == 401) {
                        BookingFlowState.AuthRequired
                    } else {
                        BookingFlowState.Error(e.toUserFriendlyMessage("Ошибка при создании брони"))
                    }
                }
        }
    }

    fun payWithTestCard(bookingId: Long, payment: TestCardPaymentRequest) {
        val pending = _bookingFlowState.value as? BookingFlowState.PendingPayment ?: return
        if (pending.paying || pending.booking.id != bookingId) return
        _bookingFlowState.value = pending.copy(paying = true, paymentError = null)
        viewModelScope.launch {
            bookingRepository.payWithTestCard(bookingId, payment)
                .onSuccess { confirmedBooking ->
                    _bookingFlowState.value = BookingFlowState.ConfirmedTicket(confirmedBooking)
                }
                .onFailure { e ->
                    _bookingFlowState.value = pending.copy(
                        paymentError = e.toUserFriendlyMessage("Не удалось подтвердить оплату")
                    )
                }
        }
    }

    fun resetBookingFlow() {
        if ((_bookingFlowState.value as? BookingFlowState.PendingPayment)?.paying == true) return
        _bookingFlowState.value = BookingFlowState.Idle
    }
}
