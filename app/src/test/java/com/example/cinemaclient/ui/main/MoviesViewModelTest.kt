package com.example.cinemaclient.ui.main

import com.example.cinemaclient.MainDispatcherRule
import com.example.cinemaclient.data.model.GenreDto
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.MovieRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MoviesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val movieRepository: MovieRepository = mockk()
    private val authRepository: AuthRepository = mockk(relaxed = true)

    private val sampleMovies = listOf(
        MovieDto(1L, "Интерстеллар", 169, "12+", "2026-11-01", "2026-12-31", "Фантастика", null, genres = listOf("Фантастика", "Драма")),
        MovieDto(2L, "Джокер", 122, "18+", "2026-11-05", "2026-12-20", "Триллер", null, genres = listOf("Драма", "Триллер"))
    )
    private val sampleGenres = listOf(
        GenreDto(1L, "Фантастика"),
        GenreDto(2L, "Драма"),
        GenreDto(3L, "Триллер")
    )

    @Test
    fun `loadCatalog loads movies and genres successfully`() = runTest {
        coEvery { movieRepository.getMovies() } returns Result.success(sampleMovies)
        coEvery { movieRepository.getGenres() } returns Result.success(sampleGenres)

        val viewModel = MoviesViewModel(movieRepository, authRepository)
        val state = viewModel.uiState.value

        assertTrue(state is MoviesUiState.Success)
        val success = state as MoviesUiState.Success
        assertEquals(2, success.filteredMovies.size)
        assertEquals(3, success.genres.size)
    }

    @Test
    fun `onSearchQueryChange filters movies case-insensitively`() = runTest {
        coEvery { movieRepository.getMovies() } returns Result.success(sampleMovies)
        coEvery { movieRepository.getGenres() } returns Result.success(sampleGenres)

        val viewModel = MoviesViewModel(movieRepository, authRepository)
        viewModel.onSearchQueryChange("интер")

        val state = viewModel.uiState.value as MoviesUiState.Success
        assertEquals(1, state.filteredMovies.size)
        assertEquals("Интерстеллар", state.filteredMovies.first().title)
    }

    @Test
    fun `onGenreSelected filters movies and toggles off on second click`() = runTest {
        coEvery { movieRepository.getMovies() } returns Result.success(sampleMovies)
        coEvery { movieRepository.getGenres() } returns Result.success(sampleGenres)

        val viewModel = MoviesViewModel(movieRepository, authRepository)
        viewModel.onGenreSelected("Триллер")

        var state = viewModel.uiState.value as MoviesUiState.Success
        assertEquals(1, state.filteredMovies.size)
        assertEquals("Джокер", state.filteredMovies.first().title)

        // Повторное нажатие сбрасывает фильтр
        viewModel.onGenreSelected("Триллер")
        state = viewModel.uiState.value as MoviesUiState.Success
        assertNull(state.selectedGenre)
        assertEquals(2, state.filteredMovies.size)
    }

    @Test
    fun `loadCatalog sets Error state when repository fails`() = runTest {
        coEvery { movieRepository.getMovies() } returns Result.failure(RuntimeException("Нет сети"))
        coEvery { movieRepository.getGenres() } returns Result.success(emptyList())

        val viewModel = MoviesViewModel(movieRepository, authRepository)
        val state = viewModel.uiState.value

        assertTrue(state is MoviesUiState.Error)
        assertEquals("Нет сети", (state as MoviesUiState.Error).message)
    }
}
