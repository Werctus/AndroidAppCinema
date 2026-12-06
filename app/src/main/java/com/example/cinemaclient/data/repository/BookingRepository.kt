package com.example.cinemaclient.data.repository

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.model.BookingRequest
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.SessionSeatsResponse
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BookingRepository @Inject constructor(
    private val api: CinemaApi
) {
    suspend fun getSessionSeats(sessionId: Long): Result<SessionSeatsResponse> {
        return try {
            Result.success(api.getSessionSeats(sessionId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createBooking(sessionId: Long, seatIds: List<Long>): Result<BookingResponse> {
        return try {
            Result.success(api.createBooking(BookingRequest(sessionId, seatIds)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmBooking(bookingId: Long): Result<BookingResponse> {
        return try {
            Result.success(api.confirmBooking(bookingId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMyBookings(): Result<List<BookingResponse>> {
        return try {
            Result.success(api.getMyBookings())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelBooking(bookingId: Long): Result<Unit> {
        return try {
            api.cancelBooking(bookingId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
