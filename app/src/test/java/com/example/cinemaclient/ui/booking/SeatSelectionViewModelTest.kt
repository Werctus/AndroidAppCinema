package com.example.cinemaclient.ui.booking

import com.example.cinemaclient.MainDispatcherRule
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SeatDto
import com.example.cinemaclient.data.model.SeatInfo
import com.example.cinemaclient.data.model.SessionSeatsResponse
import com.example.cinemaclient.data.model.TicketInfo
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeatSelectionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val bookingRepository: BookingRepository = mockk()
    private val authRepository: AuthRepository = mockk()

    private val seatStandardFree = SeatDto(101L, 1, 1, "STANDARD", 350.0, true)
    private val seatStandardOccupied = SeatDto(102L, 1, 2, "STANDARD", 350.0, false)
    private val seatVipFree = SeatDto(103L, 2, 1, "VIP", 525.0, true)

    private val sampleSessionSeats = SessionSeatsResponse(
        sessionId = 10L,
        movieId = 1L,
        movieTitle = "Интерстеллар",
        hallId = 1L,
        hallName = "Зал 1",
        startTime = "2026-12-10T19:00:00",
        basePrice = 350.0,
        format = "2D",
        totalRows = 2,
        totalSeats = 3,
        seats = listOf(seatStandardFree, seatStandardOccupied, seatVipFree)
    )

    @Test
    fun `toggleSeat selects available seats and ignores occupied seats`() = runTest {
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository)
        viewModel.loadSeats(10L)

        viewModel.toggleSeat(seatStandardOccupied) // Занятое место не должно добавиться
        viewModel.toggleSeat(seatStandardFree)
        viewModel.toggleSeat(seatVipFree)

        val state = viewModel.uiState.value as SeatSelectionUiState.Success
        assertEquals(setOf(101L, 103L), state.selectedSeatIds)
        assertEquals(875.0, state.totalPrice, 0.01)
    }

    @Test
    fun `createBooking and confirmPayment transition flow to ConfirmedTicket`() = runTest {
        val pendingBooking = BookingResponse(
            id = 55L,
            status = "PENDING",
            totalAmount = 350.0,
            seats = listOf(SeatInfo(1, 1, 350.0))
        )
        val confirmedBooking = pendingBooking.copy(
            status = "CONFIRMED",
            ticket = TicketInfo(1L, "KINO-20261210-ABCD", "qr-token-123")
        )

        coEvery { authRepository.getToken() } returns "jwt-token-123"
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)
        coEvery { bookingRepository.createBooking(10L, listOf(101L)) } returns Result.success(pendingBooking)
        coEvery { bookingRepository.confirmBooking(55L) } returns Result.success(confirmedBooking)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository)
        viewModel.loadSeats(10L)
        viewModel.toggleSeat(seatStandardFree)
        viewModel.createBooking()

        assertTrue(viewModel.bookingFlowState.value is BookingFlowState.PendingPayment)

        viewModel.confirmPayment(55L)
        val finalFlow = viewModel.bookingFlowState.value
        assertTrue(finalFlow is BookingFlowState.ConfirmedTicket)
        assertEquals("KINO-20261210-ABCD", (finalFlow as BookingFlowState.ConfirmedTicket).booking.ticket?.ticketNumber)
    }

    @Test
    fun `createBooking when guest sets AuthRequired state`() = runTest {
        coEvery { authRepository.getToken() } returns null
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository)
        viewModel.loadSeats(10L)
        viewModel.toggleSeat(seatStandardFree)
        viewModel.createBooking()

        assertTrue(viewModel.bookingFlowState.value is BookingFlowState.AuthRequired)
    }
}
