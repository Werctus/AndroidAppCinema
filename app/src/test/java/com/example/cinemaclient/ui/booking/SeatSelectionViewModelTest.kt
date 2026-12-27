package com.example.cinemaclient.ui.booking

import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.TestCardPaymentRequest

import androidx.lifecycle.SavedStateHandle
import com.example.cinemaclient.MainDispatcherRule
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SeatDto
import com.example.cinemaclient.data.model.SeatInfo
import com.example.cinemaclient.data.model.SessionSeatsResponse
import com.example.cinemaclient.data.model.TicketInfo
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.BookingRepository
import io.mockk.coEvery
import io.mockk.coVerify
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

    private val seatStandardFree = SeatDto(101L, 1, 1, "STANDARD", 350L, true)
    private val seatStandardOccupied = SeatDto(102L, 1, 2, "STANDARD", 350L, false)
    private val seatVipFree = SeatDto(103L, 2, 1, "VIP", 525L, true)

    private val sampleSessionSeats = SessionSeatsResponse(
        sessionId = 10L,
        movieId = 1L,
        movieTitle = "Интерстеллар",
        hallId = 1L,
        hallName = "Зал 1",
        startTime = "2026-12-10T19:00:00",
        basePrice = 350L,
        format = "2D",
        totalRows = 2,
        totalSeats = 3,
        seats = listOf(seatStandardFree, seatStandardOccupied, seatVipFree)
    )

    @Test
    fun `toggleSeat selects available seats and ignores occupied seats`() = runTest {
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository, SavedStateHandle())
        viewModel.loadSeats(10L)

        viewModel.toggleSeat(seatStandardOccupied) // Занятое место не должно добавиться
        viewModel.toggleSeat(seatStandardFree)
        viewModel.toggleSeat(seatVipFree)

        val state = viewModel.uiState.value as SeatSelectionUiState.Success
        assertEquals(setOf(101L, 103L), state.selectedSeatIds)
        assertEquals(875L, state.totalPrice)
    }

    @Test
    fun `test card payment returns a confirmed ticket`() = runTest {
        val pendingBooking = BookingResponse(
            id = 55L,
            status = "PENDING",
            totalAmount = 350L,
            seats = listOf(SeatInfo(1, 1, 350L)),
            paymentMethod = BookingPaymentMethod.TEST_CARD
        )
        val confirmedBooking = pendingBooking.copy(
            status = "CONFIRMED",
            ticket = TicketInfo(1L, "KINO-20261210-ABCD", "qr-token-123")
        )

        coEvery { authRepository.getToken() } returns "jwt-token-123"
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)
        val payment = TestCardPaymentRequest(16, 12, 2099)
        coEvery { bookingRepository.createBooking(10L, listOf(101L), BookingPaymentMethod.TEST_CARD) } returns Result.success(pendingBooking)
        coEvery { bookingRepository.payWithTestCard(55L, payment) } returns Result.success(confirmedBooking)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository, SavedStateHandle())
        viewModel.loadSeats(10L)
        viewModel.toggleSeat(seatStandardFree)
        viewModel.createBooking(BookingPaymentMethod.TEST_CARD)

        assertTrue(viewModel.bookingFlowState.value is BookingFlowState.PendingPayment)

        viewModel.payWithTestCard(55L, payment)
        val finalFlow = viewModel.bookingFlowState.value
        assertTrue(finalFlow is BookingFlowState.ConfirmedTicket)
        assertEquals("KINO-20261210-ABCD", (finalFlow as BookingFlowState.ConfirmedTicket).booking.ticket?.ticketNumber)
    }

    @Test
    fun `createBooking when guest sets AuthRequired state`() = runTest {
        coEvery { authRepository.getToken() } returns null
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)

        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository, SavedStateHandle())
        viewModel.loadSeats(10L)
        viewModel.toggleSeat(seatStandardFree)
        viewModel.createBooking()

        assertTrue(viewModel.bookingFlowState.value is BookingFlowState.AuthRequired)
    }

    @Test
    fun `successful sign in resumes booking the original seats after recreation`() = runTest {
        val savedState = SavedStateHandle()
        coEvery { authRepository.getToken() } returnsMany listOf(null, "signed-in-token")
        coEvery { bookingRepository.getSessionSeats(10L) } returns Result.success(sampleSessionSeats)
        val booking = BookingResponse(
            id = 56L, status = "PENDING", totalAmount = 875L,
            seats = listOf(SeatInfo(1, 1, 350L), SeatInfo(2, 1, 525L))
        )
        coEvery { bookingRepository.createBooking(10L, listOf(101L, 103L)) } returns Result.success(booking)

        val guest = SeatSelectionViewModel(bookingRepository, authRepository, savedState)
        guest.openSession(10L)
        guest.toggleSeat(seatStandardFree)
        guest.toggleSeat(seatVipFree)
        guest.createBooking()
        assertEquals(BookingFlowState.AuthRequired, guest.bookingFlowState.value)
        guest.beginSignIn()

        val restored = SeatSelectionViewModel(bookingRepository, authRepository, savedState)
        restored.openSession(10L)
        restored.onSignInResult(signedIn = true)

        coVerify(exactly = 1) { bookingRepository.createBooking(10L, listOf(101L, 103L)) }
        assertEquals(BookingFlowState.PendingPayment(booking), restored.bookingFlowState.value)
    }

    @Test
    fun `signing in keeps available selections without booking a smaller group silently`() = runTest {
        val savedState = SavedStateHandle()
        val unavailable = sampleSessionSeats.copy(seats = listOf(
            seatStandardFree, seatStandardOccupied, seatVipFree.copy(isAvailable = false)
        ))
        coEvery { authRepository.getToken() } returns null
        coEvery { bookingRepository.getSessionSeats(10L) } returnsMany listOf(
            Result.success(sampleSessionSeats), Result.success(unavailable)
        )
        val viewModel = SeatSelectionViewModel(bookingRepository, authRepository, savedState)
        viewModel.openSession(10L)
        viewModel.toggleSeat(seatStandardFree)
        viewModel.toggleSeat(seatVipFree)
        viewModel.createBooking()
        viewModel.beginSignIn()

        val restored = SeatSelectionViewModel(bookingRepository, authRepository, savedState)
        restored.openSession(10L)
        restored.onSignInResult(signedIn = true)

        coVerify(exactly = 0) { bookingRepository.createBooking(any(), any(), any()) }
        assertEquals(setOf(101L), (restored.uiState.value as SeatSelectionUiState.Success).selectedSeatIds)
        assertTrue(restored.bookingFlowState.value is BookingFlowState.Error)
    }
}
