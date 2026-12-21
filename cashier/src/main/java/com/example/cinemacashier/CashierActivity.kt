package com.example.cinemacashier

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class CashierActivity : ComponentActivity() {
    private val model: CashierViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            MaterialTheme(colorScheme = cashierColors) {
                CashierScreen(model)
            }
        }
    }
}

private val cashierColors = darkColorScheme(
    primary = Color(0xFFFFD186),
    onPrimary = Color(0xFF36230B),
    secondary = Color(0xFFA3E2C5),
    background = Color(0xFF141320),
    surface = Color(0xFF141320),
    surfaceContainer = Color(0xFF211F30),
    surfaceContainerHigh = Color(0xFF2C293E),
    onSurface = Color(0xFFF6F1FF),
    onSurfaceVariant = Color(0xFFC7C1D5),
    error = Color(0xFFFFB4AB)
)

private val russian = Locale.forLanguageTag("ru")
private val dateFormat = DateTimeFormatter.ofPattern("d MMMM", russian)
private val showtimeFormat = DateTimeFormatter.ofPattern("d MMMM · HH:mm", russian)

@Composable
private fun CashierScreen(model: CashierViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(state.cinemaName, lifecycle) {
        if (state.cinemaName != null) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    model.refresh()
                    delay(5_000)
                }
            }
        }
    }

    when {
        state.cinemaName == null -> LoginScreen(state, model::signIn)
        state.scannerOpen -> ScannerScreen(state, model)
        else -> ScheduleScreen(state, model)
    }
}

@Composable
private fun LoginScreen(state: CashierState, onSignIn: (String, String) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val canSignIn = email.isNotBlank() && password.isNotBlank() && !state.signingIn
    val submit = {
        if (canSignIn) {
            onSignIn(email, password)
            password = ""
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(36.dp))
        Text("Кинокасса", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)
        Text("Войдите в учётную запись кассира", color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), singleLine = true,
            enabled = !state.signingIn, label = { Text("Электронная почта") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
            enabled = !state.signingIn, label = { Text("Пароль") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }))
        state.loginError?.let { StatusMessage(it, error = true) }
        Button(submit, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = canSignIn) {
            Text(if (state.signingIn) "Выполняется вход…" else "Войти")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleScreen(state: CashierState, model: CashierViewModel) {
    val date = state.date ?: state.schedule?.date?.let(LocalDate::parse)
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(state.cinemaName.orEmpty()) },
                actions = { TextButton(onClick = model::signOut) { Text("Выйти") } })
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                .safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Button(model::openScanner, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Сканировать QR")
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("Загрузка залов", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { model.selectDay(-1) }) { Text("Назад") }
                    Text(date?.format(dateFormat) ?: "Сегодня", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { model.selectDay(1) }) { Text("Далее") }
                }
                if (state.refreshing && state.schedule == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.scheduleError?.let {
                    StatusMessage(if (state.schedule == null) it else "$it Данные могли устареть.", error = true)
                    TextButton(onClick = model::refresh) { Text("Обновить") }
                }
                if (state.schedule?.showtimes?.isNotEmpty() == true) {
                    Text("Допущено / Забронировано / Вместимость",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (state.schedule != null) {
                    StatusMessage("На этот день сеансов нет")
                }
            }
            LazyColumn(contentPadding = PaddingValues(20.dp, 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.schedule?.showtimes.orEmpty(), key = { it.sessionId }) { ShowtimeCard(it) }
            }
        }
    }
}

@Composable
private fun ShowtimeCard(showtime: Showtime) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(showtime.movieTitle, style = MaterialTheme.typography.titleLarge)
            Text(showtime.subtitle(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${showtime.admitted}/${showtime.booked}/${showtime.capacity}",
                style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerScreen(state: CashierState, model: CashierViewModel) {
    BackHandler { model.closeScanner() }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Проверка билета") },
                navigationIcon = {
                    TextButton(onClick = model::closeScanner, enabled = !state.checkingIn) { Text("Назад") }
                })
        }
    ) { insets ->
        Column(
            Modifier.fillMaxSize().padding(insets).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val admission = state.admission
            val scanError = state.scanError
            when {
                state.checkingIn -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    StatusMessage("Проверяем билет…")
                }
                admission != null -> {
                    val accepted = admission.status == AdmissionStatus.ADMITTED
                    Text(if (accepted) "Вход подтверждён" else "Билет уже использован",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        color = if (accepted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    ShowtimeCard(admission.showtime)
                    Text("Места", style = MaterialTheme.typography.titleMedium)
                    admission.seats.groupBy(Seat::rowNumber).forEach { (row, seats) ->
                        Text("Ряд $row · ${seats.joinToString(", ") { it.seatNumber.toString() }}")
                    }
                    Button(model::openScanner, Modifier.fillMaxWidth()) { Text("Следующий билет") }
                }
                scanError != null -> {
                    StatusMessage(scanError, error = true)
                    Button(model::openScanner, Modifier.fillMaxWidth()) { Text("Сканировать снова") }
                }
                else -> ScanInput(model::scan)
            }
        }
    }
}

@Composable
private fun ScanInput(onCode: (String) -> Unit) {
    var manualCode by remember { mutableStateOf("") }
    Text("Наведите камеру на QR-код билета")
    Box(Modifier.fillMaxWidth().height(240.dp)
        .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))) {
        TicketCamera(onCode, Modifier.fillMaxSize())
    }
    OutlinedTextField(manualCode, { manualCode = it.take(200) }, Modifier.fillMaxWidth(),
        singleLine = true, label = { Text("Или вставьте код билета") })
    TextButton(onClick = { onCode(manualCode) }, enabled = manualCode.isNotBlank()) { Text("Проверить код") }
}

@Composable
internal fun StatusMessage(text: String, error: Boolean = false) {
    Text(text, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

private fun Showtime.subtitle(): String {
    val start = LocalDateTime.parse(startsAt).format(showtimeFormat)
    return "$start · $hallName"
}
