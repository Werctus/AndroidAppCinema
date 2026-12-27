package com.example.cinemaclient.data.repository

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.BookingRequest
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.CancelBookedSeatsRequest
import com.example.cinemaclient.data.model.SessionSeatsResponse
import com.example.cinemaclient.data.model.TestCardPaymentRequest
import com.example.cinemaclient.data.model.TicketInfo
import kotlinx.coroutines.CancellationException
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

    suspend fun createBooking(
        sessionId: Long,
        seatIds: List<Long>,
        paymentMethod: BookingPaymentMethod = BookingPaymentMethod.BOX_OFFICE
    ): Result<BookingResponse> {
        return try {
            Result.success(api.createBooking(BookingRequest(sessionId, seatIds, paymentMethod)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun payWithTestCard(bookingId: Long, payment: TestCardPaymentRequest): Result<BookingResponse> {
        return try {
            Result.success(api.payWithTestCard(bookingId, payment))
        } catch (cancelled: CancellationException) {
            throw cancelled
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

    suspend fun getBookingTicket(bookingId: Long): Result<TicketInfo> {
        return try {
            Result.success(api.getTicket(bookingId))
        } catch (cancelled: CancellationException) {
            throw cancelled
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

    suspend fun cancelBookedSeats(bookingId: Long, bookedSeatIds: List<Long>): Result<BookingResponse> {
        return try {
            Result.success(api.cancelBookedSeats(bookingId, CancelBookedSeatsRequest(bookedSeatIds)))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
