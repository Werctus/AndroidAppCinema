package com.example.cinemaclient.data.repository

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.model.BookingRequest
import com.example.cinemaclient.data.model.SessionSeatsResponse
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingRepositoryTest {

    private val api: CinemaApi = mockk()
    private val repository = BookingRepository(api)

    @Test
    fun `getSessionSeats returns success result when api succeeds`() = runTest {
        val expected = SessionSeatsResponse(1L, 2L, "Фильм", 3L, "Зал 1", startTime = "2026-12-10T18:00:00", basePrice = 300.0, format = "2D", totalRows = 5, totalSeats = 50, seats = emptyList())
        coEvery { api.getSessionSeats(1L) } returns expected

        val result = repository.getSessionSeats(1L)

        assertTrue(result.isSuccess)
        assertEquals(expected, result.getOrNull())
    }

    @Test
    fun `createBooking returns failure result when api throws exception`() = runTest {
        coEvery { api.createBooking(BookingRequest(1L, listOf(10L))) } throws RuntimeException("Места заняты")

        val result = repository.createBooking(1L, listOf(10L))

        assertTrue(result.isFailure)
        assertEquals("Места заняты", result.exceptionOrNull()?.message)
    }
}
