package com.example.cinemaclient.ui.booking

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import com.example.cinema.shared.ui.CinemaTheme
import com.example.cinemaclient.data.model.SeatDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BookingSeatMapUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun largeHallFitsThenZoomsAndStillAcceptsSeatTaps() {
        val seats = List(750) { index ->
            SeatDto(
                id = index.toLong() + 1,
                rowNumber = index / 30 + 1,
                seatNumber = index % 30 + 1,
                seatType = "STANDARD",
                price = 300,
                isAvailable = true
            )
        }
        val selected = mutableStateOf(emptySet<Long>())
        compose.setContent {
            CinemaTheme {
                BookingSeatMap(
                    seats = seats,
                    selectedSeatIds = selected.value,
                    onSeatClick = { seat -> selected.value = setOf(seat.id) },
                    modifier = Modifier.size(300.dp, 260.dp).testTag("seat-map")
                )
            }
        }

        val map = compose.onNodeWithTag("seat-map")
        val firstSeat = compose.onNodeWithContentDescription("Ряд 1, место 1").assertIsDisplayed()
        val lastSeat = compose.onNodeWithContentDescription("Ряд 25, место 30").assertIsDisplayed()
        val centerSeat = compose.onNodeWithContentDescription("Ряд 12, место 15").assertIsNotSelected()
        val fittedWidth = centerSeat.fetchSemanticsNode().boundsInRoot.width
        val anchor = centerSeat.fetchSemanticsNode().boundsInRoot.center - map.fetchSemanticsNode().boundsInRoot.topLeft
        val narrow = Offset(30f, 0f)
        val wide = Offset(135f, 0f)
        map.performTouchInput { pinch(anchor - narrow, anchor - wide, anchor + narrow, anchor + wide) }

        assertTrue(centerSeat.fetchSemanticsNode().boundsInRoot.width > fittedWidth * 1.5f)
        assertTrue(selected.value.isEmpty())
        centerSeat.performTouchInput { click() }
        centerSeat.assertIsSelected()

        map.performTouchInput { pinch(anchor - wide, anchor - narrow / 2f, anchor + wide, anchor + narrow / 2f) }
        assertEquals(fittedWidth, centerSeat.fetchSemanticsNode().boundsInRoot.width, 1.5f)
        firstSeat.assertIsDisplayed()
        lastSeat.assertIsDisplayed()
        centerSeat.assertIsSelected()
    }
}
