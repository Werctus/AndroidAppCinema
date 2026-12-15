package com.example.cinemaclient.ui.movie

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.model.MovieDto
import com.example.cinemaclient.data.model.SessionDto
import com.example.cinemaclient.data.repository.AuthRepository
import com.example.cinemaclient.data.repository.MovieRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

data class DateOption(
    val apiDate: String?, // null = Все дни, иначе yyyy-MM-dd
    val label: String
)

sealed interface MovieDetailUiState {
    object Loading : MovieDetailUiState
    data class Success(
        val movie: MovieDto,
        val allSessions: List<SessionDto>,
        val filteredSessions: List<SessionDto>,
        val selectedDate: String? = null,
        val selectedFormat: String? = null,
        val isSessionsLoading: Boolean = false,
        val userScore: Int? = null,
        val ratingMessage: String? = null
    ) : MovieDetailUiState
    data class Error(val message: String) : MovieDetailUiState
}

@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    private val movieRepository: MovieRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<MovieDetailUiState>(MovieDetailUiState.Loading)
    val uiState: StateFlow<MovieDetailUiState> = _uiState.asStateFlow()

    val dateOptions: List<DateOption> = buildDateOptions()

    private var currentMovieId: Long = -1L

    fun loadMovieDetails(movieId: Long) {
        currentMovieId = movieId
        viewModelScope.launch {
            _uiState.value = MovieDetailUiState.Loading

            val movieResult = movieRepository.getMovieById(movieId)
            val sessionsResult = movieRepository.getMovieSessions(movieId, date = null)

            movieResult.onSuccess { movie ->
                val sessions = sessionsResult.getOrDefault(emptyList())
                val token = authRepository.getToken()
                val myRating = if (!token.isNullOrBlank()) {
                    movieRepository.getMyMovieRating(movieId).getOrNull()
                } else null

                _uiState.value = MovieDetailUiState.Success(
                    movie = movie.copy(
                        averageRating = myRating?.averageRating ?: movie.averageRating,
                        ratingCount = myRating?.ratingCount ?: movie.ratingCount
                    ),
                    allSessions = sessions,
                    filteredSessions = sessions,
                    userScore = myRating?.userScore
                )
            }.onFailure { e ->
                _uiState.value = MovieDetailUiState.Error(
                    e.message ?: "Не удалось загрузить информацию о фильме"
                )
            }
        }
    }

    fun onDateSelected(apiDate: String?) {
        val current = _uiState.value as? MovieDetailUiState.Success ?: return
        if (current.selectedDate == apiDate) return

        viewModelScope.launch {
            _uiState.value = current.copy(selectedDate = apiDate, isSessionsLoading = true)
            movieRepository.getMovieSessions(currentMovieId, date = apiDate)
                .onSuccess { sessions ->
                    val updated = current.copy(
                        allSessions = sessions,
                        selectedDate = apiDate,
                        isSessionsLoading = false
                    )
                    _uiState.value = applyFormatFilter(updated)
                }
                .onFailure {
                    _uiState.value = current.copy(selectedDate = apiDate, isSessionsLoading = false)
                }
        }
    }

    fun onFormatSelected(format: String?) {
        val current = _uiState.value as? MovieDetailUiState.Success ?: return
        val newFormat = if (current.selectedFormat == format) null else format
        _uiState.value = applyFormatFilter(current.copy(selectedFormat = newFormat))
    }

    fun rateMovie(score: Int) {
        val current = _uiState.value as? MovieDetailUiState.Success ?: return
        viewModelScope.launch {
            val token = authRepository.getToken()
            if (token.isNullOrBlank()) {
                _uiState.value = current.copy(ratingMessage = "Войдите в аккаунт, чтобы поставить оценку")
                return@launch
            }

            movieRepository.rateMovie(currentMovieId, score)
                .onSuccess { resp ->
                    val latest = _uiState.value as? MovieDetailUiState.Success ?: return@onSuccess
                    _uiState.value = latest.copy(
                        movie = latest.movie.copy(
                            averageRating = resp.averageRating,
                            ratingCount = resp.ratingCount
                        ),
                        userScore = resp.userScore,
                        ratingMessage = "Ваша оценка ($score/5) сохранена"
                    )
                }
                .onFailure { e ->
                    val latest = _uiState.value as? MovieDetailUiState.Success ?: return@onFailure
                    _uiState.value = latest.copy(ratingMessage = e.message ?: "Ошибка сохранения оценки")
                }
        }
    }

    fun clearRatingMessage() {
        val current = _uiState.value as? MovieDetailUiState.Success ?: return
        _uiState.value = current.copy(ratingMessage = null)
    }

    private fun applyFormatFilter(state: MovieDetailUiState.Success): MovieDetailUiState.Success {
        val filtered = if (state.selectedFormat == null) {
            state.allSessions
        } else {
            state.allSessions.filter { it.format.equals(state.selectedFormat, ignoreCase = true) }
        }
        return state.copy(filteredSessions = filtered)
    }

    private fun buildDateOptions(): List<DateOption> {
        val list = mutableListOf(DateOption(null, "Все дни"))
        val apiFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val displayFormat = SimpleDateFormat("dd.MM (E)", Locale("ru"))
        val calendar = Calendar.getInstance()

        for (i in 0 until 7) {
            val apiDate = apiFormat.format(calendar.time)
            val label = when (i) {
                0 -> "Сегодня"
                1 -> "Завтра"
                else -> displayFormat.format(calendar.time)
            }
            list.add(DateOption(apiDate, label))
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return list
    }
}
