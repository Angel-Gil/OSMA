package com.ytma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.CollectionDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CollectionUiState(
    val isLoading: Boolean = false,
    val detail: CollectionDetail? = null,
    val isLocalPlaylist: Boolean = false,
    val errorMessage: String? = null
)

class CollectionViewModel(
    private val repository: MusicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CollectionUiState())
    val uiState: StateFlow<CollectionUiState> = _uiState.asStateFlow()

    private var loadedBrowseId: String? = null

    fun loadCollection(browseId: String, force: Boolean = false) {
        if (!force && loadedBrowseId == browseId && _uiState.value.detail != null) return
        loadedBrowseId = browseId

        if (browseId.startsWith(PlaybackConstants.LOCAL_PLAYLIST_PREFIX)) {
            loadLocalPlaylist(browseId.removePrefix(PlaybackConstants.LOCAL_PLAYLIST_PREFIX))
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isLocalPlaylist = false, errorMessage = null) }
            try {
                val detail = repository.getCollection(browseId)
                _uiState.update { it.copy(detail = detail, errorMessage = null) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo cargar la colección")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun removeTrackFromLocalPlaylist(videoId: String) {
        val currentId = loadedBrowseId?.takeIf {
            it.startsWith(PlaybackConstants.LOCAL_PLAYLIST_PREFIX)
        }?.removePrefix(PlaybackConstants.LOCAL_PLAYLIST_PREFIX) ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.removeTrackFromLocalPlaylist(currentId, videoId) }
            loadLocalPlaylist(currentId)
        }
    }

    fun deleteLocalPlaylist(onDeleted: () -> Unit) {
        val currentId = loadedBrowseId?.takeIf {
            it.startsWith(PlaybackConstants.LOCAL_PLAYLIST_PREFIX)
        }?.removePrefix(PlaybackConstants.LOCAL_PLAYLIST_PREFIX) ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.deleteLocalPlaylist(currentId) }
            onDeleted()
        }
    }

    private fun loadLocalPlaylist(playlistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isLocalPlaylist = true, errorMessage = null) }
            val playlist = withContext(Dispatchers.IO) { repository.getLocalPlaylist(playlistId) }
            val detail = playlist?.let {
                CollectionDetail(
                    summary = it.toCollectionSummary(),
                    description = null,
                    tracks = it.tracks
                )
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLocalPlaylist = true,
                    detail = detail,
                    errorMessage = if (detail == null) "Lista local no encontrada" else null
                )
            }
        }
    }

    class Factory(private val repository: MusicRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CollectionViewModel(repository) as T
    }
}
