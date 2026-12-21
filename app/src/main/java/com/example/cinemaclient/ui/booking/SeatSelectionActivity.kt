package com.example.cinemaclient.ui.booking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cinemaclient.data.model.SeatDto
import com.example.cinemaclient.ui.auth.LoginActivity
import com.example.cinemaclient.ui.theme.CinemaClientTheme
import com.example.cinemaclient.util.QrCodeHelper
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class SeatSelectionActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SESSION_ID = "extra_session_id"
    }

    private val viewModel: SeatSelectionViewModel by viewModels()
    private val signIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.onSignInResult(result.resultCode == RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
        if (sessionId == -1L) {
            finish()
            return
        }

        viewModel.openSession(sessionId)

        setContent {
            CinemaClientTheme {
                SeatSelectionScreen(
                    viewModel = viewModel,
                    sessionId = sessionId,
                    onBackClick = { finish() },
                    onLoginRequired = {
                        signIn.launch(Intent(this, LoginActivity::class.java).apply {
                            putExtra(LoginActivity.EXTRA_RETURN_SIGN_IN_RESULT, true)
                        })
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeatSelectionScreen(
    viewModel: SeatSelectionViewModel,
    sessionId: Long,
    onBackClick: () -> Unit,
    onLoginRequired: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val bookingFlowState by viewModel.bookingFlowState.collectAsState()

    val successState = uiState as? SeatSelectionUiState.Success

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = successState?.data?.movieTitle ?: "Выбор мест",
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (successState != null) {
                            val time = if (successState.data.startTime.length >= 16)
                                successState.data.startTime.substring(11, 16)
                            else successState.data.startTime
                            Text(
                                text = "${successState.data.hallName} • $time • ${successState.data.format}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.loadSeats(sessionId) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        },
        bottomBar = {
            if (successState != null && successState.selectedSeatIds.isNotEmpty()) {
                Surface(
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Выбрано мест: ${successState.selectedSeats.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${successState.totalPrice.toInt()} ₽",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Button(
                            onClick = { viewModel.createBooking() },
                            enabled = !successState.isSubmitting,
                            modifier = Modifier.height(48.dp)
                        ) {
                            if (successState.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("Забронировать")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = uiState) {
                is SeatSelectionUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                is SeatSelectionUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(state.message, color = MaterialTheme.colorScheme.error)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.loadSeats(sessionId) }) {
                            Text("Повторить")
                        }
                    }
                }

                is SeatSelectionUiState.Success -> {
                    val seatsByRow = remember(state.data.seats) {
                        state.data.seats.groupBy { it.rowNumber }.toSortedMap()
                    }

                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Экран кинотеатра
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp, vertical = 12.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Э К Р А Н",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Легенда
                        SeatLegendRow()

                        Spacer(modifier = Modifier.height(8.dp))

                        if (seatsByRow.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Схема мест для этого зала не настроена")
                            }
                        } else {
                            // Сетка мест с горизонтальным скроллом для широких залов
                            val horizontalScrollState = rememberScrollState()
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(horizontalScrollState),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(seatsByRow.entries.toList(), key = { it.key }) { (rowNum, rowSeats) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Р$rowNum",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.width(28.dp),
                                            textAlign = TextAlign.End
                                        )
                                        rowSeats.sortedBy { it.seatNumber }.forEach { seat ->
                                            SeatItem(
                                                seat = seat,
                                                isSelected = seat.id in state.selectedSeatIds,
                                                onClick = { viewModel.toggleSeat(seat) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Диалоги оплаты и показа билета с QR-кодом
    when (val flow = bookingFlowState) {
        is BookingFlowState.AuthRequired -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetBookingFlow() },
                title = { Text("Требуется авторизация") },
                text = {
                    Text("Гости могут просматривать афишу и свободные места. Чтобы забронировать билеты, войдите или зарегистрируйтесь.")
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.beginSignIn()
                        onLoginRequired()
                    }) {
                        Text("Войти")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.resetBookingFlow() }) {
                        Text("Отмена")
                    }
                }
            )
        }

        is BookingFlowState.PendingPayment -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetBookingFlow() },
                title = { Text("Бронь #${flow.booking.id} создана") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Мест выбрано: ${flow.booking.seats.size}")
                        Text(
                            text = "К оплате: ${flow.booking.totalAmount.toInt()} ₽",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Бронь удерживается 15 минут. Вы можете оплатить её прямо сейчас и получить QR-билет.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.confirmPayment(flow.booking.id) }) {
                        Text("Оплатить сейчас")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.resetBookingFlow() }) {
                        Text("Оплатить позже")
                    }
                }
            )
        }

        is BookingFlowState.ConfirmedTicket -> {
            val ticket = flow.booking.ticket
            val qrBitmap = remember(ticket?.qrCode) {
                ticket?.let {
                    QrCodeHelper.generateQrBitmap("TICKET:${it.ticketNumber}|QR:${it.qrCode}", 480)
                }
            }

            AlertDialog(
                onDismissRequest = {
                    viewModel.resetBookingFlow()
                    onBackClick()
                },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(40.dp)
                    )
                },
                title = { Text("Билет оплачен!") },
                text = {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (ticket != null) {
                            Text(
                                text = ticket.ticketNumber,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "QR-код билета",
                                modifier = Modifier.size(180.dp)
                            )
                        }
                        Text(
                            text = "Покажите этот QR-код контролёру при входе в зал.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.resetBookingFlow()
                            onBackClick()
                        }
                    ) {
                        Text("Готово")
                    }
                }
            )
        }

        is BookingFlowState.Error -> {
            AlertDialog(
                onDismissRequest = { viewModel.resetBookingFlow() },
                title = { Text("Ошибка") },
                text = { Text(flow.message) },
                confirmButton = {
                    TextButton(onClick = { viewModel.resetBookingFlow() }) {
                        Text("ОК")
                    }
                }
            )
        }

        BookingFlowState.Idle -> {}
    }
}

@Composable
private fun SeatLegendRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        LegendItem(color = MaterialTheme.colorScheme.surface, borderColor = MaterialTheme.colorScheme.primary, label = "Свободно")
        LegendItem(color = Color(0xFFFFF8E1), borderColor = Color(0xFFFFB300), label = "VIP")
        LegendItem(color = MaterialTheme.colorScheme.primary, borderColor = MaterialTheme.colorScheme.primary, label = "Выбрано")
        LegendItem(color = MaterialTheme.colorScheme.surfaceVariant, borderColor = Color.Transparent, label = "Занято")
    }
}

@Composable
private fun LegendItem(color: Color, borderColor: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
                .border(1.dp, borderColor, RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SeatItem(
    seat: SeatDto,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isVip = seat.seatType.equals("VIP", ignoreCase = true)

    val backgroundColor = when {
        !seat.isAvailable -> MaterialTheme.colorScheme.surfaceVariant
        isSelected -> MaterialTheme.colorScheme.primary
        isVip -> Color(0xFFFFF8E1)
        else -> MaterialTheme.colorScheme.surface
    }

    val contentColor = when {
        !seat.isAvailable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isVip -> Color(0xFF8D6E00)
        else -> MaterialTheme.colorScheme.onSurface
    }

    val borderStroke = when {
        !seat.isAvailable -> null
        isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        isVip -> BorderStroke(1.5.dp, Color(0xFFFFB300))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }

    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = seat.isAvailable, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        border = borderStroke
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = if (seat.isAvailable) seat.seatNumber.toString() else "✕",
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = if (isSelected || isVip) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
