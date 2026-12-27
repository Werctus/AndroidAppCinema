package com.example.cinemaclient.data.model

enum class BookingPaymentMethod { BOX_OFFICE, TEST_CARD }

data class BookingRequest(
    val sessionId: Long,
    val seatIds: List<Long>,
    val paymentMethod: BookingPaymentMethod = BookingPaymentMethod.BOX_OFFICE
)

data class TestCardPaymentRequest(val cardNumberLength: Int, val expiryMonth: Int, val expiryYear: Int)

data class CancelBookedSeatsRequest(val bookedSeatIds: List<Long>)

data class BookingResponse(
    val id: Long,
    val status: String,
    val createdAt: String? = null,
    val totalAmount: Long,
    val movieTitle: String? = null,
    val hallName: String? = null,
    val sessionStartTime: String? = null,
    val seats: List<SeatInfo>,
    val ticket: TicketInfo? = null,
    val paymentMethod: BookingPaymentMethod? = null,
    val expiresAt: String? = null
)

data class SeatInfo(
    val rowNumber: Int,
    val seatNumber: Int,
    val price: Long,
    val bookedSeatId: Long? = null
)

data class TicketInfo(
    val id: Long,
    val ticketNumber: String,
    val qrCode: String,
    val createdAt: String? = null,
    val admittedAt: String? = null
)
