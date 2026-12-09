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
        BookingResponse(1L, "CONFIRMED", "2026-12-08T12:00:00", 350.0, "Интерстеллар", "Зал 1", "2026-12-10T19:00:00", listOf(SeatInfo(1, 1, 350.0)))
    )

    @Test
    fun `loadProfileAndBookings loads user profile and booking history`() = runTest {
        coEvery { authRepository.getUserProfile() } returns sampleProfile
        coEvery { bookingRepository.getMyBookings() } returns Result.success(sampleBookings)

        val viewModel = ProfileViewModel(authRepository, bookingRepository)
        val state = viewModel.uiState.value

        assertTrue(state is ProfileUiState.Success)
        val success = state as ProfileUiState.Success
        assertEquals("user@test.com", success.profile.email)
        assertEquals(1, success.bookings.size)
    }

    @Test
    fun `cancelBooking calls repository and reloads list`() = runTest {
        coEvery { authRepository.getUserProfile() } returns sampleProfile
        coEvery { bookingRepository.getMyBookings() } returns Result.success(sampleBookings)
        coEvery { bookingRepository.cancelBooking(1L) } returns Result.success(Unit)

        val viewModel = ProfileViewModel(authRepository, bookingRepository)
        viewModel.cancelBooking(1L)

        coVerify(exactly = 1) { bookingRepository.cancelBooking(1L) }
        val state = viewModel.uiState.value as ProfileUiState.Success
        assertEquals("Бронирование #1 отменено", state.actionMessage)
    }
}
