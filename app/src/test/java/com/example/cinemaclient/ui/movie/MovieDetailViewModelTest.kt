package com.example.cinemaclient.ui.movie

import com.example.cinemaclient.MainDispatcherRule
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.model.SessionDto
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.MovieRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MovieDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val movieRepository: MovieRepository = mockk()
    private val authRepository: AuthRepository = mockk(relaxed = true)

    private val sampleMovie = MovieDto(
        1L, "Интерстеллар", 169, "12+", "2026-11-01", "2026-12-31", "Космос", null, genres = listOf("Фантастика")
    )
    private val sampleSessions = listOf(
        SessionDto(10L, "Интерстеллар", "Зал 1", startTime = "2026-12-10T14:00:00", price = 350L, format = "2D", duration = 169),
        SessionDto(11L, "Интерстеллар", "Зал IMAX", startTime = "2026-12-10T19:00:00", price = 600L, format = "IMAX", duration = 169)
    )

    @Before
    fun stubCinemaLookup() {
        coEvery { movieRepository.getCinemas() } returns Result.success(emptyList())
    }

    @Test
    fun `loadMovieDetails loads movie and sessions`() = runTest {
        coEvery { movieRepository.getMovieById(1L) } returns Result.success(sampleMovie)
        coEvery { movieRepository.getMovieSessions(1L, null) } returns Result.success(sampleSessions)

        val viewModel = MovieDetailViewModel(movieRepository, authRepository)
        viewModel.loadMovieDetails(1L)

        val state = viewModel.uiState.value
        assertTrue(state is MovieDetailUiState.Success)
        val success = state as MovieDetailUiState.Success
        assertEquals("Интерстеллар", success.movie.title)
        assertEquals(2, success.filteredSessions.size)
    }

    @Test
    fun `onFormatSelected filters sessions by format`() = runTest {
        coEvery { movieRepository.getMovieById(1L) } returns Result.success(sampleMovie)
        coEvery { movieRepository.getMovieSessions(1L, null) } returns Result.success(sampleSessions)

        val viewModel = MovieDetailViewModel(movieRepository, authRepository)
        viewModel.loadMovieDetails(1L)
        viewModel.onFormatSelected("IMAX")

        val state = viewModel.uiState.value as MovieDetailUiState.Success
        assertEquals(1, state.filteredSessions.size)
        assertEquals("IMAX", state.filteredSessions.first().format)
    }

    @Test
    fun `onDateSelected fetches sessions for chosen date`() = runTest {
        coEvery { movieRepository.getMovieById(1L) } returns Result.success(sampleMovie)
        coEvery { movieRepository.getMovieSessions(1L, null) } returns Result.success(sampleSessions)
        coEvery { movieRepository.getMovieSessions(1L, "2026-12-10") } returns Result.success(listOf(sampleSessions[0]))

        val viewModel = MovieDetailViewModel(movieRepository, authRepository)
        viewModel.loadMovieDetails(1L)
        viewModel.onDateSelected("2026-12-10")

        coVerify(exactly = 1) { movieRepository.getMovieSessions(1L, "2026-12-10") }
        val state = viewModel.uiState.value as MovieDetailUiState.Success
        assertEquals("2026-12-10", state.selectedDate)
        assertEquals(1, state.filteredSessions.size)
    }
}
