package com.example.cinemaclient.ui.booking

import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.BookingResponse
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookingPaymentDeadlineTest {
    private val cardBooking = Gson().fromJson(
        """
        {
          "id": 1,
          "status": "PENDING",
          "paymentMethod": "TEST_CARD",
          "createdAt": "2026-12-27T23:50:00.123456",
          "sessionStartTime": "2026-12-28T13:00:00",
          "totalAmount": 250,
          "seats": []
        }
        """.trimIndent(),
        BookingResponse::class.java
    )

    @Test
    fun usesServerDeadlineWhenProvided() {
        val booking = cardBooking.copy(expiresAt = "2026-12-28T00:02:00")

        assertEquals("Оплатить до 28.12.2026 00:02", booking.paymentDeadlineLabel())
    }

    @Test
    fun derivesCardDeadlineFromLegacyResponseAcrossMidnight() {
        assertEquals("Оплатить до 28.12.2026 00:05", cardBooking.paymentDeadlineLabel())
    }

    @Test
    fun cardDeadlineIsCappedAtShowtime() {
        val booking = cardBooking.copy(sessionStartTime = "2026-12-27T23:54:00")

        assertEquals("Оплатить до 27.12.2026 23:54", booking.paymentDeadlineLabel())
    }

    @Test
    fun boxOfficeDeadlineIsShowtime() {
        val booking = cardBooking.copy(paymentMethod = BookingPaymentMethod.BOX_OFFICE)

        assertEquals("Оплатить до 28.12.2026 13:00", booking.paymentDeadlineLabel())
    }

    @Test
    fun hidesDeadlineForNonPendingBookingOrUnknownCardDeadline() {
        assertNull(cardBooking.copy(status = "CONFIRMED", expiresAt = "2026-12-28T00:05:00").paymentDeadlineLabel())
        assertNull(cardBooking.copy(status = "EXPIRED").paymentDeadlineLabel())
        assertNull(cardBooking.copy(createdAt = null).paymentDeadlineLabel())
    }
}
