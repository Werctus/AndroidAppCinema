package com.example.cinemaclient.ui.booking

import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.BookingResponse
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private const val ONLINE_PAYMENT_WINDOW_MINUTES = 15L
private val deadlineFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.ROOT)

internal fun BookingResponse.paymentDeadlineLabel(): String? {
    if (!status.equals("PENDING", ignoreCase = true)) return null

    val deadline = parseBookingTime(expiresAt) ?: legacyPaymentDeadline()
    return deadline?.let { "Оплатить до ${it.format(deadlineFormat)}" }
}

private fun BookingResponse.legacyPaymentDeadline(): LocalDateTime? {
    val sessionStart = parseBookingTime(sessionStartTime)
    return when (paymentMethod) {
        BookingPaymentMethod.BOX_OFFICE -> sessionStart
        BookingPaymentMethod.TEST_CARD -> {
            val onlineDeadline = parseBookingTime(createdAt)?.plusMinutes(ONLINE_PAYMENT_WINDOW_MINUTES)
                ?: return null
            if (sessionStart != null && sessionStart.isBefore(onlineDeadline)) sessionStart else onlineDeadline
        }
        null -> null
    }
}

private fun parseBookingTime(value: String?): LocalDateTime? {
    if (value.isNullOrBlank()) return null
    return try {
        LocalDateTime.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }
}
