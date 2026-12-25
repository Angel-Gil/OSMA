package com.ytma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.HomeChip
import com.ytma.app.domain.model.HomeShelf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = false,
    val chips: List<HomeChip> = emptyList(),
    val selectedChipParams: String? = null,
    val shelves: List<HomeShelf> = emptyList(),
    val errorMessage: String? = null
)

class HomeViewModel(
    private val repository: MusicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = true))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        loadHome(chipParams = null)
    }

    fun loadHome(chipParams: String?) {
        val nextChip = if (chipParams == _uiState.value.selectedChipParams && chipParams != null) {
            null
        } else {
            chipParams
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, selectedChipParams = nextChip, errorMessage = null) }
            try {
                val feed = repository.getHomeFeed(nextChip)
                _uiState.update { current ->
                    current.copy(
                        chips = feed.chips.ifEmpty { current.chips },
                        shelves = feed.shelves,
                        errorMessage = null
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo cargar el inicio")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun retry() {
        loadHome(chipParams = null)
    }

    class Factory(private val repository: MusicRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(repository) as T
    }
}
