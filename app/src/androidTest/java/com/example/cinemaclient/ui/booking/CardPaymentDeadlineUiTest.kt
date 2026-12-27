package com.example.cinemaclient.ui.booking

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.cinema.shared.ui.CinemaTheme
import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.data.model.BookingResponse
import org.junit.Rule
import org.junit.Test

class CardPaymentDeadlineUiTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun cardPaymentShowsDeadlineFromOlderApiResponse() {
        val booking = BookingResponse(
            id = 1L,
            status = "PENDING",
            createdAt = "2026-12-27T19:17:00",
            sessionStartTime = "2026-12-29T15:00:00",
            totalAmount = 250L,
            seats = emptyList(),
            paymentMethod = BookingPaymentMethod.TEST_CARD
        )

        composeTestRule.setContent {
            CinemaTheme {
                TestCardPaymentDialog(booking, paying = false, paymentError = null, onDismiss = {}, onPay = {})
            }
        }

        composeTestRule.onNodeWithText("Оплатить до 27.12.2026 19:32").assertIsDisplayed()
    }
}
