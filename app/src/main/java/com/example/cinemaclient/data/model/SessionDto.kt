package com.example.cinemaclient.data.model

import com.google.gson.annotations.SerializedName

data class SessionDto(
    val id: Long,
    val movieTitle: String,
    val hallName: String,
    val cinemaName: String? = null,
    val startTime: String,
    val price: Long,
    val format: String,
    val duration: Int? = null
)

data class SessionSeatsResponse(
    val sessionId: Long,
    val movieId: Long,
    val movieTitle: String,
    val hallId: Long,
    val hallName: String,
    val cinemaName: String? = null,
    val startTime: String,
    val basePrice: Long,
    val format: String,
    val totalRows: Int,
    val totalSeats: Int,
    val seats: List<SeatDto>
)

data class SeatDto(
    val id: Long,
    val rowNumber: Int,
    val seatNumber: Int,
    val seatType: String,
    val price: Long,
    @SerializedName(value = "isAvailable", alternate = ["available"])
    val isAvailable: Boolean,
    val layoutRow: Int? = null,
    val layoutColumn: Int? = null
)
