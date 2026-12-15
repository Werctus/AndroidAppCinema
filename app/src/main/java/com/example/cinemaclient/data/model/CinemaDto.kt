package com.example.cinemaclient.data.model

data class CinemaDto(
    val id: Long,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val phone: String? = null
)
