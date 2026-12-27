package com.example.cinemaclient.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.TestCardPaymentRequest
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

/** A coursework payment simulator. Only the test number's length and expiry leave the form. */
@Composable
internal fun TestCardPaymentDialog(
    booking: BookingResponse,
    paying: Boolean,
    paymentError: String?,
    onDismiss: () -> Unit,
    onPay: (TestCardPaymentRequest) -> Unit
) {
    var number by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    val displayAmount = remember(booking.totalAmount) {
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("ru-RU")).apply {
            maximumFractionDigits = 0
        }.format(booking.totalAmount)
    }
    AlertDialog(
        onDismissRequest = { if (!paying) onDismiss() },
        title = { Text("Оплата картой") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("К оплате: " + displayAmount)
                booking.paymentDeadlineLabel()?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it.filter { digit -> digit in '0'..'9' }.take(16) },
                    label = { Text("Номер карты") },
                    placeholder = { Text("0000000000000000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !paying
                )
                OutlinedTextField(
                    value = expiry,
                    onValueChange = {
                        val digits = it.filter { digit -> digit in '0'..'9' }.take(4)
                        expiry = if (digits.length > 2) digits.take(2) + "/" + digits.drop(2) else digits
                    },
                    label = { Text("Срок действия (ММ/ГГ)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !paying
                )
                (inputError ?: paymentError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                enabled = !paying,
                onClick = {
                    val month = expiry.take(2).toIntOrNull()
                    val year = expiry.takeLast(2).toIntOrNull()?.plus(2000)
                    val now = Calendar.getInstance()
                    val currentYear = now.get(Calendar.YEAR)
                    val currentMonth = now.get(Calendar.MONTH) + 1
                    inputError = when {
                        number.length != 16 -> "Номер карты должен содержать 16 цифр"
                        expiry.length != 5 || month == null || month !in 1..12 || year == null ->
                            "Укажите срок действия в формате ММ/ГГ"
                        year < currentYear || (year == currentYear && month < currentMonth) ->
                            "Срок действия карты истёк"
                        else -> {
                            onPay(TestCardPaymentRequest(number.length, month, year))
                            null
                        }
                    }
                }
            ) { Text(if (paying) "Подтверждение…" else "Оплатить") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !paying) { Text("Позже") } }
    )
}
