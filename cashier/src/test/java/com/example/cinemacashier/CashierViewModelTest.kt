package com.example.cinemacashier

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CashierViewModelTest {
    private val first = Credentials("first-access", "first-refresh", "CASHIER", "Test cinema")
    private val rotated = Credentials("new-access", "new-refresh", "CASHIER", "Test cinema")
    private var currentDay = LocalDate.of(2030, 1, 1)
    private val today = Schedule("Test cinema", currentDay.toString(), emptyList())

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun restoresSignInAndClearsItOnLogout() = runTest {
        val store = MemorySessionStore()
        val api = TestApi()
        val original = createModel(store, api)
        advanceUntilIdle()

        original.signIn("cashier@example.test", "example-password")
        advanceUntilIdle()
        assertEquals(first, store.saved)

        val reopened = createModel(store, api)
        advanceUntilIdle()
        reopened.refresh()
        advanceUntilIdle()
        assertEquals(today, reopened.state.value.schedule)
        assertEquals(1, api.loginCount)

        reopened.signOut()
        advanceUntilIdle()
        val signedOut = createModel(store, api)
        advanceUntilIdle()
        assertNull(store.saved)
        assertNull(signedOut.state.value.cinemaName)
    }

    @Test
    fun loadsExactlyTheSelectedCalendarDate() = runTest {
        val store = MemorySessionStore(first)
        val api = TestApi()
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        advanceUntilIdle()
        assertEquals(currentDay, model.state.value.date)

        val day = currentDay.plusDays(13)
        model.selectDay(day)
        assertEquals(day, model.state.value.date)
        assertNull(model.state.value.schedule)
        advanceUntilIdle()
        assertEquals(day.toString(), model.state.value.schedule?.date)

        model.selectDay(day)
        model.selectDay(day.plusDays(1))
        model.selectDay(currentDay.minusDays(1))
        advanceUntilIdle()
        assertEquals(day, model.state.value.date)
        assertEquals(listOf(today.date, day.toString()), api.scheduleDates)
    }

    @Test
    fun rollsTheWindowForwardAfterMidnight() = runTest {
        val store = MemorySessionStore(first)
        val api = TestApi()
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        advanceUntilIdle()

        currentDay = currentDay.plusDays(1)
        model.refresh()
        advanceUntilIdle()

        assertEquals(currentDay, model.state.value.today)
        assertEquals(currentDay, model.state.value.date)
        assertEquals(listOf(today.date, currentDay.toString()), api.scheduleDates)
    }

    @Test
    fun savesRotatedTokensForTheNextLaunch() = runTest {
        val store = MemorySessionStore(first)
        val api = TestApi().apply { acceptedToken = rotated.token }
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        advanceUntilIdle()

        assertEquals(listOf(first.refreshToken), api.refreshTokens)
        assertEquals(rotated, store.saved)
        assertEquals(today, model.state.value.schedule)

        val reopened = createModel(store, api)
        advanceUntilIdle()
        reopened.refresh()
        advanceUntilIdle()
        assertEquals(today, reopened.state.value.schedule)
        assertEquals(listOf(first.refreshToken), api.refreshTokens)
    }

    @Test
    fun clearsTheSessionWhenTheServerRejectsTheRefreshToken() = runTest {
        val store = MemorySessionStore(first)
        val api = TestApi().apply {
            acceptedToken = rotated.token
            rotate = { throw httpError(409) }
        }
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        advanceUntilIdle()

        assertNull(store.saved)
        assertNull(model.state.value.cinemaName)
        assertNotNull(model.state.value.loginError)
    }

    @Test
    fun keepsTheSessionIfTheNetworkDropsDuringRefresh() = runTest {
        val store = MemorySessionStore(first)
        val api = TestApi().apply {
            acceptedToken = rotated.token
            rotate = { throw IOException("Offline") }
        }
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        advanceUntilIdle()

        assertEquals(first, store.saved)
        assertEquals(first.cashierCinemaName, model.state.value.cinemaName)
        assertNotNull(model.state.value.scheduleError)
    }

    @Test
    fun aLateRefreshCannotUndoLogout() = runTest {
        val store = MemorySessionStore(first)
        val response = CompletableDeferred<Credentials>()
        val api = TestApi().apply {
            acceptedToken = rotated.token
            rotate = { response.await() }
        }
        val model = createModel(store, api)
        advanceUntilIdle()
        model.refresh()
        runCurrent()
        assertEquals(listOf(first.refreshToken), api.refreshTokens)

        model.signOut()
        response.complete(rotated)
        advanceUntilIdle()
        assertNull(store.saved)
        assertNull(model.state.value.cinemaName)
    }

    private fun createModel(store: MemorySessionStore, api: TestApi): CashierViewModel =
        CashierViewModel(store, currentDate = { currentDay }, connect = { api })

    private fun httpError(status: Int): HttpException =
        HttpException(Response.error<Any>(status, "".toResponseBody()))

    private class MemorySessionStore(var saved: Credentials? = null) : CashierSessionStore {
        override suspend fun load(): Credentials? = saved
        override suspend fun save(credentials: Credentials) { saved = credentials }
        override suspend fun clear() { saved = null }
    }

    private inner class TestApi : CashierApi {
        override suspend fun boxOfficeBooking(token: String, id: Long): BoxOfficeBooking = error("Unexpected booking lookup")
        override suspend fun confirmBoxOfficePayment(token: String, id: Long): BoxOfficeBooking = error("Unexpected payment")

        var loginCount = 0
        val refreshTokens = mutableListOf<String>()
        val scheduleDates = mutableListOf<String?>()
        var acceptedToken = first.token
        var rotate: suspend () -> Credentials = { rotated }

        override suspend fun login(input: Login): Credentials {
            loginCount++
            return first
        }

        override suspend fun refresh(input: Refresh): Credentials {
            refreshTokens.add(input.refreshToken)
            return rotate()
        }

        override suspend fun schedule(token: String, date: String?): Schedule {
            if (token != "Bearer $acceptedToken") throw httpError(401)
            scheduleDates.add(date)
            return date?.let { today.copy(date = it) } ?: today
        }

        override suspend fun checkIn(token: String, input: TicketCode): Admission =
            error("Unexpected check-in")
    }
}
