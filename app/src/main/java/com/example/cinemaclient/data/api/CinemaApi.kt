package com.example.cinemaclient.data.api

import com.example.cinemaclient.data.model.*
import retrofit2.http.*

interface CinemaApi {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): UserResponse

    @POST("api/auth/refresh")
    suspend fun refresh(@Body request: RefreshTokenRequest): AuthResponse

    @POST("api/auth/logout-all")
    suspend fun logoutOtherDevices(): AuthResponse

    @GET("api/auth/me")
    suspend fun getMe(): UserResponse

    @GET("api/public/movies")
    suspend fun getMovies(): List<MovieDto>

    @GET("api/public/movies/search")
    suspend fun searchMovies(@Query("query") query: String): List<MovieDto>

    @GET("api/public/movies/genres")
    suspend fun getGenres(): List<GenreDto>

    @GET("api/public/movies/{id}")
    suspend fun getMovieById(@Path("id") movieId: Long): MovieDto

    @POST("api/movies/{id}/rating")
    suspend fun rateMovie(
        @Path("id") movieId: Long,
        @Body request: RatingRequest
    ): RatingResponse

    @GET("api/movies/{id}/rating/my")
    suspend fun getMyMovieRating(@Path("id") movieId: Long): RatingResponse

    @GET("api/public/cinemas")
    suspend fun getCinemas(): List<CinemaDto>

    @GET("api/public/movies/{id}/sessions")
    suspend fun getSessions(
        @Path("id") movieId: Long,
        @Query("date") date: String? = null
    ): List<SessionDto>

    @GET("api/public/sessions/{id}/seats")
    suspend fun getSessionSeats(
        @Path("id") sessionId: Long
    ): SessionSeatsResponse

    @POST("api/bookings")
    suspend fun createBooking(
        @Body request: BookingRequest
    ): BookingResponse

    @POST("api/bookings/{id}/test-payment")
    suspend fun payWithTestCard(
        @Path("id") bookingId: Long,
        @Body payment: TestCardPaymentRequest
    ): BookingResponse

    @GET("api/bookings/my")
    suspend fun getMyBookings(): List<BookingResponse>

    @DELETE("api/bookings/{id}")
    suspend fun cancelBooking(
        @Path("id") bookingId: Long
    )

    @POST("api/bookings/{id}/seats/cancel")
    suspend fun cancelBookedSeats(
        @Path("id") bookingId: Long,
        @Body request: CancelBookedSeatsRequest
    ): BookingResponse

    @GET("api/bookings/{id}/ticket")
    suspend fun getTicket(
        @Path("id") bookingId: Long
    ): TicketInfo
}
