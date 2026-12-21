package com.example.cinemacashier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.LocalDate

internal data class CashierState(
    val cinemaName: String? = null,
    val signingIn: Boolean = false,
    val loginError: String? = null,
    val date: LocalDate? = null,
    val schedule: Schedule? = null,
    val refreshing: Boolean = false,
    val scheduleError: String? = null,
    val scannerOpen: Boolean = false,
    val checkingIn: Boolean = false,
    val admission: Admission? = null,
    val scanError: String? = null
)

internal class CashierViewModel : ViewModel() {
    private val current = MutableStateFlow(CashierState())
    val state = current.asStateFlow()
    private var session: CashierSession? = null
    private var scheduleJob: Job? = null

    fun signIn(email: String, password: String) {
        if (current.value.signingIn) return
        current.update { it.copy(signingIn = true, loginError = null) }
        viewModelScope.launch {
            try {
                val api = CashierApi.connect()
                val user = api.login(Login(email.trim(), password)).requireCashier()
                val authenticated = CashierSession(api, user)
                session = authenticated
                current.value = CashierState(cinemaName = authenticated.cinemaName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                current.value = CashierState(loginError = error.userMessage())
            }
        }
    }

    fun signOut() {
        session = null
        scheduleJob?.cancel()
        current.value = CashierState()
    }

    fun selectDay(offset: Long) {
        val displayedDate = current.value.date ?: current.value.schedule?.date?.let(LocalDate::parse)
            ?: LocalDate.now()
        scheduleJob?.cancel()
        current.update { it.copy(date = displayedDate.plusDays(offset), schedule = null, scheduleError = null) }
        refresh()
    }

    fun refresh() {
        val active = session ?: return
        if (scheduleJob?.isActive == true) return
        val date = current.value.date
        current.update { it.copy(refreshing = true) }
        scheduleJob = viewModelScope.launch {
            try {
                val schedule = active.schedule(date)
                if (session === active) {
                    current.update {
                        it.copy(cinemaName = schedule.cinemaName, schedule = schedule, refreshing = false,
                            scheduleError = null)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (session !== active) return@launch
                if (isAccessLost(error)) endSession(error)
                else current.update { it.copy(refreshing = false, scheduleError = error.userMessage()) }
            }
        }
    }

    fun openScanner() {
        current.update { it.copy(scannerOpen = true, admission = null, scanError = null) }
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

    private fun endSession(error: Exception) {
        signOut()
        current.update { it.copy(loginError = error.userMessage()) }
    }
}
