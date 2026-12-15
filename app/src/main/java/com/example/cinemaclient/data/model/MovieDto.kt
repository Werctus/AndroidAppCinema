package com.example.cinemaclient.data.model

data class MovieDto(
    val id: Long,
    val title: String,
    val duration: Int,
    val ageRating: String?,
    val releaseDate: String? = null,
    val endDate: String? = null,
    val description: String? = null,
    val posterUrl: String?,
    val trailerUrl: String? = null,
    val averageRating: Double? = null,
    val ratingCount: Long? = null,
    val genres: List<String>?
)

data class RatingRequest(
    val score: Int
)

data class RatingResponse(
    val averageRating: Double?,
    val ratingCount: Long,
    val userScore: Int?
)

data class GenreDto(
    val id: Long,
    val name: String
)