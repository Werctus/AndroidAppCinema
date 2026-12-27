package com.example.cinemacashier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.time.LocalDate

internal const val CASHIER_SCHEDULE_DAYS = 14

internal data class BoxOfficeState(
    val booking: BoxOfficeBooking? = null,
    val busy: Boolean = false,
    val error: String? = null
)

private fun LocalDate.isInScheduleWindow(today: LocalDate): Boolean =
    !isBefore(today) && isBefore(today.plusDays(CASHIER_SCHEDULE_DAYS.toLong()))

internal data class CashierState(
    val cinemaName: String? = null,
    val loadingSession: Boolean = false,
    val signingIn: Boolean = false,
    val loginError: String? = null,
    val today: LocalDate = LocalDate.now(),
    val date: LocalDate = today,
    val schedule: Schedule? = null,
    val refreshing: Boolean = false,
    val scheduleError: String? = null,
    val scannerOpen: Boolean = false,
    val checkingIn: Boolean = false,
    val admission: Admission? = null,
    val scanError: String? = null,
    val boxOffice: BoxOfficeState? = null
)

internal class CashierViewModel(
    private val sessionStore: CashierSessionStore,
    private val currentDate: () -> LocalDate = LocalDate::now,
    private val connect: () -> CashierApi = { CashierApi.connect() }
) : ViewModel() {
    private val current = MutableStateFlow(CashierState(loadingSession = true))
    val state = current.asStateFlow()
    private var session: CashierSession? = null
    private var scheduleJob: Job? = null
    private val sessionWrites = Mutex()

    init {
        viewModelScope.launch {
            try {
                val saved = sessionStore.load()
                if (saved == null) {
                    current.value = CashierState()
                } else {
                    startSession(connect(), saved.requireCashier())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                current.value = CashierState(loginError = error.userMessage())
            }
        }
    }

    fun signIn(email: String, password: String) {
        if (current.value.loadingSession || current.value.signingIn || session != null) return
        current.update { it.copy(signingIn = true, loginError = null) }
        viewModelScope.launch {
            try {
                val api = connect()
                val user = api.login(Login(email.trim(), password)).requireCashier()
                sessionStore.save(user)
                startSession(api, user)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                current.value = CashierState(loginError = error.userMessage())
            }
        }
    }

    fun signOut() {
        if (session != null) endSession()
    }

    private fun startSession(api: CashierApi, credentials: Credentials) {
        val active = CashierSession(api, credentials) { refreshedSession, refreshed ->
            sessionWrites.withLock {
                if (session === refreshedSession) sessionStore.save(refreshed)
            }
        }
        session = active
        current.value = CashierState(cinemaName = active.cinemaName, today = currentDate())
    }

    fun selectDay(date: LocalDate) {
        val today = currentDate()
        if (!date.isInScheduleWindow(today) || date == current.value.date) return
        scheduleJob?.cancel()
        current.update { it.copy(today = today, date = date, schedule = null, scheduleError = null) }
        refresh()
    }

    fun refresh() {
        val active = session ?: return
        if (scheduleJob?.isActive == true) return
        val today = currentDate()
        val date = current.value.date.takeIf { it.isInScheduleWindow(today) } ?: today
        current.update { state ->
            state.copy(
                today = today,
                date = date,
                schedule = state.schedule.takeIf { state.date == date },
                scheduleError = state.scheduleError.takeIf { state.date == date },
                refreshing = true
            )
        }
        scheduleJob = viewModelScope.launch {
            try {
                val schedule = active.schedule(date)
                if (session === active && current.value.date == date) {
                    current.update {
                        it.copy(cinemaName = schedule.cinemaName, schedule = schedule, refreshing = false,
                            scheduleError = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session !== active || current.value.date != date) return@launch
                if (isAccessLost(error)) endSession(error)
                else current.update { it.copy(refreshing = false, scheduleError = error.userMessage()) }
            }
        }
    }

    fun openScanner() {
        current.update { it.copy(scannerOpen = true, admission = null, scanError = null) }
    }

    fun openBoxOffice() {
        current.update { it.copy(boxOffice = BoxOfficeState()) }
    }

    fun closeBoxOffice() {
        if (current.value.boxOffice?.busy != true) current.update { it.copy(boxOffice = null) }
    }

    fun findBoxOfficeBooking(id: Long) = runBoxOfficeAction { it.boxOfficeBooking(id) }

    fun confirmBoxOfficePayment() {
        val booking = current.value.boxOffice?.booking ?: return
        if (booking.status == "PENDING") {
            runBoxOfficeAction { it.confirmBoxOfficePayment(booking.id) }
        }
    }

    private fun runBoxOfficeAction(action: suspend (CashierSession) -> BoxOfficeBooking) {
        val active = session ?: return
        val box = current.value.boxOffice ?: return
        if (box.busy) return
        current.update { it.copy(boxOffice = box.copy(busy = true, error = null)) }
        viewModelScope.launch {
            try {
                val booking = action(active)
                if (session === active) {
                    current.update { it.copy(boxOffice = BoxOfficeState(booking = booking)) }
                    refresh()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session !== active) return@launch
                if (error is CashierMessage || error is HttpException && error.code() == 401) {
                    endSession(error)
                } else {
                    current.update { it.copy(boxOffice = box.copy(error = error.userMessage())) }
                }
            }
        }
    }

    fun closeScanner() {
        if (!current.value.checkingIn) {
            current.update { it.copy(scannerOpen = false, admission = null, scanError = null) }
        }
    }

    fun scan(code: String) {
        val active = session ?: return
        val before = current.value
        if (!before.scannerOpen || before.checkingIn || before.admission != null || before.scanError != null) return
        current.update { it.copy(checkingIn = true) }
        viewModelScope.launch {
            try {
                val result = active.checkIn(code.trim())
                if (session !== active) return@launch
                scheduleJob?.cancel()
                current.update { state ->
                    val updatedSchedule = state.schedule?.let { schedule ->
                        schedule.copy(showtimes = schedule.showtimes.map { row ->
                            if (row.sessionId == result.showtime.sessionId) result.showtime else row
                        })
                    }
                    state.copy(checkingIn = false, admission = result, schedule = updatedSchedule)
                }
                refresh()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session !== active) return@launch
                if (isAccessLost(error)) endSession(error)
                else current.update { it.copy(checkingIn = false, scanError = error.userMessage()) }
            }
        }
    }

    private fun isAccessLost(error: Exception): Boolean =
        error is CashierMessage || error is HttpException && error.code() in listOf(401, 403)

    private fun endSession(error: Exception? = null) {
        session = null
        scheduleJob?.cancel()
        current.value = CashierState(loadingSession = true)
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    sessionWrites.withLock { sessionStore.clear() }
                }
                current.value = CashierState(loginError = error?.userMessage())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                current.value = CashierState(loginError = "Не удалось удалить сохранённый вход")
            }
        }
    }
}
