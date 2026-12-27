package com.example.cinemacashier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.cinema.shared.ui.ScheduleDateStrip
import com.example.cinema.shared.ui.ScheduleDateTile
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val russian = Locale.forLanguageTag("ru")
private val monthFormat = DateTimeFormatter.ofPattern("LLLL", russian)
private val weekdayFormat = DateTimeFormatter.ofPattern("EE", russian)
private val fullDateFormat = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", russian)

@Composable
internal fun CashierDateStrip(
    today: LocalDate,
    selectedDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit
) {
    val dates = remember(today) {
        List(CASHIER_SCHEDULE_DAYS) { today.plusDays(it.toLong()) }
    }
    val row = key(today) {
        rememberLazyListState(initialFirstVisibleItemIndex = dates.indexOf(selectedDate).coerceAtLeast(0))
    }
    val month = dates.getOrElse(row.firstVisibleItemIndex) { today }
        .format(monthFormat).replaceFirstChar { it.titlecase(russian) }

    ScheduleDateStrip(month) {
        LazyRow(
            state = row,
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(dates, key = { it.toString() }) { date ->
                ScheduleDateTile(
                    weekday = date.format(weekdayFormat).lowercase(russian).take(2),
                    dayOfMonth = date.dayOfMonth.toString(),
                    selected = date == selectedDate,
                    onClick = { onDateSelected(date) },
                    dateDescription = date.format(fullDateFormat)
                )
            }
        }
    }
}
