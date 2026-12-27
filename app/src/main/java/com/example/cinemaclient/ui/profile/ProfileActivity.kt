package com.example.cinemaclient.ui.profile

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.cinemaclient.data.model.BookingResponse
import com.example.cinemaclient.data.model.BookingPaymentMethod
import com.example.cinemaclient.ui.auth.LoginActivity
import com.example.cinemaclient.ui.booking.TestCardPaymentDialog
import com.example.cinemaclient.ui.booking.paymentDeadlineLabel
import com.example.cinemaclient.ui.booking.qrPayload
import com.example.cinemaclient.ui.booking.rememberTicketQrDownload
import com.example.cinemaclient.ui.management.StaffPanelActivity
import com.example.cinemaclient.ui.management.canManageCinema
import com.example.cinema.shared.ui.CinemaTheme
import com.example.cinemaclient.util.QrCodeHelper
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class ProfileActivity : ComponentActivity() {

    private val viewModel: ProfileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CinemaTheme {
                ProfileScreen(
                    viewModel = viewModel,
                    onBackClick = { finish() },
                    onLoggedOut = {
                        val intent = Intent(this, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        startActivity(intent)
                        finish()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onBackClick: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val downloadTicket = rememberTicketQrDownload()

    var selectedTicketBookingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var bookingToCancelId by rememberSaveable { mutableStateOf<Long?>(null) }
    var bookingToPayId by rememberSaveable { mutableStateOf<Long?>(null) }

    val successState = uiState as? ProfileUiState.Success
    LaunchedEffect(successState?.actionMessage) {
        successState?.actionMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Личный кабинет", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadProfileAndBookings() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is ProfileUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                is ProfileUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.loadProfileAndBookings() }) {
                            Text("Повторить")
                        }
                    }
                }

                is ProfileUiState.Success -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(56.dp),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Person,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(16.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = state.profile.email?.takeIf { it.isNotBlank() } ?: "Пользователь",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = formatRoleRu(state.profile.role),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    IconButton(onClick = { viewModel.logout(onLoggedOut) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                            contentDescription = "Выйти",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::logoutOtherDevices,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Text("Выйти на других устройствах", textAlign = TextAlign.Center)
                                }
                                if (canManageCinema(state.profile.role)) {
                                    Button(
                                        onClick = {
                                            context.startActivity(Intent(context, StaffPanelActivity::class.java))
                                        },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    ) {
                                        Text("Панель управления", textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "История бронирований",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        if (state.bookings.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ConfirmationNumber,
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "У вас пока нет бронирований",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(state.bookings, key = { it.id }) { booking ->
                                BookingHistoryCard(
                                    booking = booking,
                                    onShowQr = {
                                        selectedTicketBookingId = booking.id
                                        if (booking.ticket == null) viewModel.loadBookingTicket(booking.id)
                                    },
                                    onPayNow = { bookingToPayId = booking.id },
                                    onCancel = { bookingToCancelId = booking.id },
                                    isUpdating = state.updatingBookingId != null
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Диалог показа QR-кода билета
    successState?.bookings?.firstOrNull {
        it.id == selectedTicketBookingId && it.ticket != null && (it.status == "PENDING" || it.status == "CONFIRMED")
    }?.let { booking ->
        val ticket = booking.ticket
        val unpaid = booking.status == "PENDING"
        val qrBitmap = remember(ticket?.qrCode) {
            ticket?.let {
                QrCodeHelper.generateQrBitmap(it.qrPayload(), 480)
            }
        }

        AlertDialog(
            onDismissRequest = { selectedTicketBookingId = null },
            title = { Text(if (unpaid) "QR брони №${booking.id}" else "Билет №${booking.id}") },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (unpaid) Text("Бронь ожидает оплаты. Покажите этот QR-код кассиру.")
                    if (!booking.movieTitle.isNullOrBlank()) {
                        Text(
                            text = booking.movieTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (ticket != null) {
                        Text(
                            text = ticket.ticketNumber,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR-код билета",
                            modifier = Modifier.size(200.dp)
                        )
                    }
                    Text(
                        text = "Места: " + booking.seats.joinToString(", ") { "Р${it.rowNumber}-М${it.seatNumber}" },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            },
            dismissButton = {
                if (ticket != null) {
                    TextButton(onClick = { downloadTicket(ticket) }) { Text("Скачать QR-код") }
                }
            },
            confirmButton = {
                Button(onClick = { selectedTicketBookingId = null }) {
                    Text("Закрыть")
                }
            }
        )
    }

    successState?.bookings?.firstOrNull { it.id == bookingToPayId && it.status == "PENDING" }?.let { booking ->
        TestCardPaymentDialog(
            booking = booking,
            paying = successState.updatingBookingId == booking.id,
            paymentError = null,
            onDismiss = { bookingToPayId = null },
            onPay = { viewModel.payWithTestCard(booking.id, it) }
        )
    }

    successState?.bookings?.firstOrNull { it.id == bookingToCancelId }?.let { booking ->
        CancelBookedSeatsDialog(
            booking = booking,
            onDismiss = { bookingToCancelId = null },
            onConfirm = { bookedSeatIds ->
                bookingToCancelId = null
                viewModel.cancelBooking(booking.id, bookedSeatIds)
            }
        )
    }
}

@Composable
private fun CancelBookedSeatsDialog(
    booking: BookingResponse,
    onDismiss: () -> Unit,
    onConfirm: (List<Long>) -> Unit
) {
    val seats = booking.seats
    var selected by rememberSaveable(booking.id) { mutableStateOf(longArrayOf()) }
    val selectedIds = seats.mapNotNull { it.bookedSeatId?.takeIf { id -> id in selected } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Какие места отменить?") },
        text = {
            Column {
                Text("Бронь #${booking.id}")
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(seats) { seat ->
                        val id = seat.bookedSeatId
                        val checked = id != null && id in selected
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .toggleable(
                                    value = checked,
                                    enabled = id != null,
                                    role = Role.Checkbox,
                                    onValueChange = { select ->
                                        if (id != null) {
                                            selected = if (select) selected + id
                                            else selected.filterNot { it == id }.toLongArray()
                                        }
                                    }
                                )
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null, enabled = id != null)
                            Text("Ряд ${seat.rowNumber}, место ${seat.seatNumber}")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedIds) },
                enabled = selectedIds.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Отменить выбранные")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Назад") }
        }
    )
}

@Composable
private fun BookingHistoryCard(
    booking: BookingResponse,
    onShowQr: () -> Unit,
    onPayNow: () -> Unit,
    onCancel: () -> Unit,
    isUpdating: Boolean
) {
    val (statusLabel, statusBg, statusFg) = when (booking.status.uppercase()) {
        "CONFIRMED" -> Triple("Оплачено", Color(0xFFE8F5E9), Color(0xFF2E7D32))
        "PENDING" -> Triple("Ожидает оплаты", Color(0xFFFFF3E0), Color(0xFFE65100))
        "CANCELLED" -> Triple("Отменено", Color(0xFFFFEBEE), Color(0xFFC62828))
        "EXPIRED" -> Triple("Истекло", Color(0xFFEEEEEE), Color(0xFF616161))
        else -> Triple(booking.status, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = booking.movieTitle ?: "Бронь #${booking.id}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = statusLabel,
                        color = statusFg,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val sessionInfo = buildString {
                booking.hallName?.let { append(it) }
                booking.sessionStartTime?.let {
                    if (isNotEmpty()) append(" • ")
                    append(formatDateTime(it))
                }
            }
            if (sessionInfo.isNotEmpty()) {
                Text(
                    text = sessionInfo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            Text(
                text = "Места: " + booking.seats.joinToString(", ") { "Ряд ${it.rowNumber}, М${it.seatNumber}" },
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Сумма: ${booking.totalAmount} ₽",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            val isPending = booking.status.equals("PENDING", ignoreCase = true)
            val isConfirmed = booking.status.equals("CONFIRMED", ignoreCase = true)
            val isCardPayment = booking.paymentMethod == BookingPaymentMethod.TEST_CARD

            if (isPending) {
                booking.paymentDeadlineLabel()?.let { label ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (!isCardPayment) {
                    Text("Оплата на кассе · Бронь №${booking.id}", style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedButton(onClick = onShowQr, enabled = !isUpdating) { Text("Показать QR брони") }
            }

            if (isPending || isConfirmed) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isConfirmed) {
                        Button(
                            onClick = onShowQr,
                            enabled = !isUpdating,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("QR-билет")
                        }
                    }
                    if (isPending) {
                        Button(
                            onClick = onPayNow,
                            enabled = !isUpdating,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Оплатить картой")
                        }
                    }
                    if (booking.ticket?.admittedAt == null && booking.seats.any { it.bookedSeatId != null }) {
                        OutlinedButton(onClick = onCancel, enabled = !isUpdating) {
                            Text("Отменить места")
                        }
                    }
                }
            }
        }
    }
}

private fun formatRoleRu(role: String?): String {
    return when (role?.uppercase()) {
        "ADMIN" -> "Администратор"
        "MANAGER" -> "Менеджер"
        "CASHIER" -> "Кассир"
        "USER", null, "" -> "Пользователь"
        else -> role
    }
}

private fun formatDateTime(iso: String): String {
    return if (iso.length >= 16 && iso.contains('T')) {
        val parts = iso.substring(0, 10).split("-")
        val date = if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else iso.substring(0, 10)
        "$date ${iso.substring(11, 16)}"
    } else {
        iso
    }
}
