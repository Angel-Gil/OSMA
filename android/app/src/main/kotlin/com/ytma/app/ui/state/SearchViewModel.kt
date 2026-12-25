package com.ytma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.SearchFilter
import com.ytma.app.domain.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val selectedFilter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val tracks: List<Track> = emptyList(),
    val collections: List<CollectionSummary> = emptyList(),
    val hasSearched: Boolean = false,
    val errorMessage: String? = null
)

class SearchViewModel(
    private val repository: MusicRepository,
    private val sessionStore: SecureSessionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SearchUiState(recentSearches = sessionStore.getRecentSearches())
    )
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var suggestionJob: Job? = null

    fun onQueryChange(newQuery: String) {
        _uiState.update { it.copy(query = newQuery) }
        suggestionJob?.cancel()
        val clean = newQuery.trim()
        if (clean.length < 2) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(250L)
            runCatching { repository.searchSuggestions(clean) }
                .onSuccess { list ->
                    if (_uiState.value.query.trim().equals(clean, ignoreCase = true)) {
                        _uiState.update { it.copy(suggestions = list) }
                    }
                }
        }
    }

    fun selectFilter(filter: SearchFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
        if (_uiState.value.query.trim().isNotEmpty() && _uiState.value.hasSearched) {
            submitSearch()
        }
    }

    fun applySuggestion(text: String) {
        _uiState.update { it.copy(query = text, suggestions = emptyList()) }
        submitSearch()
    }

    fun removeRecent(text: String) {
        sessionStore.removeRecentSearch(text)
        _uiState.update { it.copy(recentSearches = sessionStore.getRecentSearches()) }
    }

    fun clearRecents() {
        sessionStore.clearRecentSearches()
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun clearQuery() {
        suggestionJob?.cancel()
        _uiState.value = SearchUiState(recentSearches = sessionStore.getRecentSearches())
    }

    fun submitSearch() {
        val cleanQuery = _uiState.value.query.trim()
        if (cleanQuery.isEmpty()) return
        suggestionJob?.cancel()
        sessionStore.addRecentSearch(cleanQuery)
        val filter = _uiState.value.selectedFilter

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    hasSearched = true,
                    suggestions = emptyList(),
                    recentSearches = sessionStore.getRecentSearches(),
                    errorMessage = null
                )
            }
            try {
                val results = repository.searchFiltered(cleanQuery, filter)
                _uiState.update {
                    it.copy(
                        tracks = results.tracks,
                        collections = results.collections,
                        errorMessage = null
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo completar la búsqueda")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val sessionStore: SecureSessionStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SearchViewModel(repository, sessionStore) as T
    }
}
