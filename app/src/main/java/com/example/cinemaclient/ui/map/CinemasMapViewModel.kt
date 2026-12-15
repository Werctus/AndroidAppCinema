package com.example.cinemaclient.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cinemaclient.data.model.CinemaDto
import com.example.cinemaclient.data.repository.MovieRepository
import com.example.cinemaclient.util.toUserFriendlyMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface CinemasMapUiState {
    object Loading : CinemasMapUiState
    data class Success(val cinemas: List<CinemaDto>) : CinemasMapUiState
    data class Error(val message: String) : CinemasMapUiState
}

@HiltViewModel
class CinemasMapViewModel @Inject constructor(
    private val movieRepository: MovieRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CinemasMapUiState>(CinemasMapUiState.Loading)
    val uiState: StateFlow<CinemasMapUiState> = _uiState.asStateFlow()

    init {
        loadCinemas()
    }

    fun loadCinemas() {
        viewModelScope.launch {
            _uiState.value = CinemasMapUiState.Loading
            movieRepository.getCinemas()
                .onSuccess { _uiState.value = CinemasMapUiState.Success(it) }
                .onFailure { _uiState.value = CinemasMapUiState.Error(it.toUserFriendlyMessage("Ошибка загрузки кинотеатров")) }
        }
    }
}
