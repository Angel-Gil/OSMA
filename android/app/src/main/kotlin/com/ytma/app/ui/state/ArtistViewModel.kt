package com.ytma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.ArtistDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArtistUiState(
    val isLoading: Boolean = true,
    val detail: ArtistDetail? = null,
    val errorMessage: String? = null
)

class ArtistViewModel(
    private val browseId: String,
    private val repository: MusicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArtistUiState())
    val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun retry() = load()

    private fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val detail = repository.getArtistDetail(browseId)
                _uiState.update { it.copy(detail = detail, errorMessage = null) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo cargar el artista")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    class Factory(
        private val browseId: String,
        private val repository: MusicRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ArtistViewModel(browseId, repository) as T
    }
}
