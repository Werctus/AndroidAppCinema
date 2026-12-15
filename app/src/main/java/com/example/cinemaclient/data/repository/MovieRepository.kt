package com.example.cinemaclient.data.repository

import com.example.cinemaclient.data.api.CinemaApi
import com.example.cinemaclient.data.model.CinemaDto
import com.example.cinemaclient.data.model.GenreDto
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.model.RatingRequest
import com.example.cinemaclient.data.model.RatingResponse
import com.example.cinemaclient.data.model.SessionDto
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MovieRepository @Inject constructor(
    private val api: CinemaApi
) {
    suspend fun getMovies(): Result<List<MovieDto>> {
        return try {
            Result.success(api.getMovies())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMovieById(movieId: Long): Result<MovieDto> {
        return try {
            Result.success(api.getMovieById(movieId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMovieSessions(movieId: Long, date: String? = null): Result<List<SessionDto>> {
        return try {
            Result.success(api.getSessions(movieId, date))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchMovies(query: String): Result<List<MovieDto>> {
        return try {
            Result.success(api.searchMovies(query))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getGenres(): Result<List<GenreDto>> {
        return try {
            Result.success(api.getGenres())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rateMovie(movieId: Long, score: Int): Result<RatingResponse> {
        return try {
            Result.success(api.rateMovie(movieId, RatingRequest(score)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMyMovieRating(movieId: Long): Result<RatingResponse> {
        return try {
            Result.success(api.getMyMovieRating(movieId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCinemas(): Result<List<CinemaDto>> {
        return try {
            Result.success(api.getCinemas())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
