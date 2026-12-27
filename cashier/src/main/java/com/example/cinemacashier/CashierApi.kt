package com.example.cinemacashier

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal data class Login(val email: String, val password: String)
internal data class Refresh(val refreshToken: String)
internal data class TicketCode(val code: String)
internal data class Credentials(
    val token: String,
    val refreshToken: String,
    val role: String,
    val cashierCinemaName: String?
)
internal data class Schedule(val cinemaName: String, val date: String, val showtimes: List<Showtime>)
internal data class Showtime(
    val sessionId: Long,
    val movieTitle: String,
    val hallName: String,
    val startsAt: String,
    val admitted: Long,
    val booked: Long,
    val capacity: Int
)
internal data class Seat(val rowNumber: Int, val seatNumber: Int)
internal data class BoxOfficeBooking(
    val id: Long,
    val status: String,
    val movieTitle: String,
    val hallName: String,
    val sessionStartTime: String,
    val totalAmount: Long,
    val seats: List<Seat>
)
internal enum class AdmissionStatus { ADMITTED, ALREADY_ADMITTED }
internal data class Admission(val status: AdmissionStatus, val showtime: Showtime, val seats: List<Seat>)

internal interface CashierApi {
    @POST("api/auth/login")
    suspend fun login(@Body input: Login): Credentials

    @POST("api/auth/refresh")
    suspend fun refresh(@Body input: Refresh): Credentials

    @GET("api/cashier/schedule")
    suspend fun schedule(@Header("Authorization") token: String, @Query("date") date: String?): Schedule

    @POST("api/cashier/tickets/check-in")
    suspend fun checkIn(@Header("Authorization") token: String, @Body input: TicketCode): Admission

    @GET("api/cashier/bookings/{id}/box-office")
    suspend fun boxOfficeBooking(@Header("Authorization") token: String, @Path("id") id: Long): BoxOfficeBooking

    @POST("api/cashier/bookings/{id}/box-office")
    suspend fun confirmBoxOfficePayment(@Header("Authorization") token: String, @Path("id") id: Long): BoxOfficeBooking

    companion object {
        fun connect(): CashierApi {
            val url = BuildConfig.SERVER_URL.toHttpUrlOrNull()
                ?: throw CashierMessage("Адрес сервера не настроен в сборке")
            if (!BuildConfig.DEBUG && !url.isHttps) {
                throw CashierMessage("Для связи с сервером требуется HTTPS")
            }
            val client = OkHttpClient.Builder()
                .callTimeout(12, TimeUnit.SECONDS)
                .followRedirects(false)
                .build()
            return Retrofit.Builder()
                .baseUrl(url)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(CashierApi::class.java)
        }
    }
}

internal class CashierSession(
    private val api: CashierApi,
    private var credentials: Credentials,
    private val onRefresh: suspend (CashierSession, Credentials) -> Unit
) {
    private val requests = Mutex()
    val cinemaName: String get() = credentials.cashierCinemaName.orEmpty()

    suspend fun schedule(date: LocalDate?): Schedule = authorized { api.schedule(it, date?.toString()) }

    suspend fun checkIn(code: String): Admission = authorized { api.checkIn(it, TicketCode(code)) }

    suspend fun boxOfficeBooking(id: Long): BoxOfficeBooking = authorized { api.boxOfficeBooking(it, id) }

    suspend fun confirmBoxOfficePayment(id: Long): BoxOfficeBooking = authorized { api.confirmBoxOfficePayment(it, id) }

    private suspend fun <T> authorized(call: suspend (String) -> T): T = requests.withLock {
        try {
            call("Bearer ${credentials.token}")
        } catch (error: HttpException) {
            if (error.code() != 401) throw error
            // Finishing a token rotation must outlive a cancelled schedule request.
            withContext(NonCancellable) {
                credentials = refreshCredentials()
                onRefresh(this@CashierSession, credentials)
            }
            call("Bearer ${credentials.token}")
        }
    }

    private suspend fun refreshCredentials(): Credentials {
        return try {
            api.refresh(Refresh(credentials.refreshToken)).requireCashier()
        } catch (error: HttpException) {
            if (error.code() in setOf(400, 401, 403, 409)) {
                throw CashierMessage("Сессия истекла. Войдите снова.")
            }
            throw error
        }
    }
}

internal class CashierMessage(message: String) : Exception(message)

internal fun Credentials.requireCashier(): Credentials {
    if (role != "CASHIER" || cashierCinemaName.isNullOrBlank()) {
        throw CashierMessage("Войдите с учётной записью кассира, назначенного в кинотеатр")
    }
    if (token.isNullOrBlank() || refreshToken.isNullOrBlank()) {
        throw CashierMessage("Сервер не вернул данные для входа. Войдите снова.")
    }
    return this
}

internal fun Exception.userMessage(): String = when (this) {
    is CashierMessage -> message.orEmpty()
    is IOException -> "Нет связи с сервером. Проверьте подключение и повторите попытку."
    is HttpException -> when (code()) {
        401 -> "Не удалось войти или сессия истекла"
        403 -> "Нет доступа к кассе этого кинотеатра"
        404 -> "Обновите сервер, чтобы открыть кассу"
        in 400..499 -> runCatching {
            JSONObject(response()?.errorBody()?.string().orEmpty()).optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Сервер отклонил запрос"
        else -> "Сервер временно недоступен"
    }
    else -> "Не удалось обработать ответ сервера"
}
