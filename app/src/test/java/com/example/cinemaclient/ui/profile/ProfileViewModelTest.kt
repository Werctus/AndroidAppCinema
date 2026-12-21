package com.example.cinemaclient.ui.profile

import com.example.cinemaclient.MainDispatcherRule
import com.example.cinemaclient.data.local.UserProfileLocal
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SeatInfo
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
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val bookingRepository: BookingRepository = mockk()

    private val sampleProfile = UserProfileLocal("user@test.com", "Максим", "Волков", "USER")
    private val sampleBookings = listOf(
        BookingResponse(
            id = 1L, status = "CONFIRMED", totalAmount = 700.0,
            seats = listOf(SeatInfo(1, 1, 350.0, 11L), SeatInfo(1, 2, 350.0, 12L))
        )
    )

    @Test
    fun `loadProfileAndBookings loads user profile and booking history`() = runTest {
        coEvery { authRepository.refreshUserProfile() } returns sampleProfile
        coEvery { bookingRepository.getMyBookings() } returns Result.success(sampleBookings)

        val viewModel = ProfileViewModel(authRepository, bookingRepository)
        val state = viewModel.uiState.value

        assertTrue(state is ProfileUiState.Success)
        val success = state as ProfileUiState.Success
        assertEquals("user@test.com", success.profile.email)
        assertEquals(1, success.bookings.size)
    }

    @Test
    fun `cancelBooking sends only the selected seats and shows the updated booking`() = runTest {
        coEvery { authRepository.refreshUserProfile() } returns sampleProfile
        coEvery { bookingRepository.getMyBookings() } returns Result.success(sampleBookings)
        val updated = sampleBookings.single().let { it.copy(totalAmount = 350.0, seats = it.seats.drop(1)) }
        coEvery { bookingRepository.cancelBookedSeats(1L, listOf(11L)) } returns Result.success(updated)

        val viewModel = ProfileViewModel(authRepository, bookingRepository)
        viewModel.cancelBooking(1L, listOf(11L))

        coVerify(exactly = 1) { bookingRepository.cancelBookedSeats(1L, listOf(11L)) }
        val state = viewModel.uiState.value as ProfileUiState.Success
        assertEquals(listOf(updated), state.bookings)
        assertEquals("Выбранные места отменены", state.actionMessage)
    }
}
