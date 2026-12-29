package com.osma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.CollectionDetail
import com.osma.app.domain.model.SmartPlaylistBuilder
import com.osma.app.domain.model.SmartPlaylistKind
import com.osma.app.media.AudioOfflineStore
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
    private val repository: MusicRepository,
    private val offlineStore: AudioOfflineStore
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
        if (browseId.startsWith(PlaybackConstants.SMART_PLAYLIST_PREFIX)) {
            loadSmartPlaylist(browseId)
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

    private fun loadSmartPlaylist(browseId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isLocalPlaylist = false, errorMessage = null) }
            val kind = SmartPlaylistKind.fromBrowseId(browseId)
            if (kind == null) {
                _uiState.update {
                    it.copy(isLoading = false, detail = null, errorMessage = "Lista inteligente no encontrada")
                }
                return@launch
            }
            val detail = withContext(Dispatchers.IO) {
                val downloaded = offlineStore.downloadedTracks.value
                val tracks = when (kind) {
                    SmartPlaylistKind.MOST_PLAYED -> SmartPlaylistBuilder.buildMostPlayed(
                        recap = repository.getRecapSummary(null),
                        historyTracks = repository.getHistory()
                    )
                    SmartPlaylistKind.RECENT_DOWNLOADS -> SmartPlaylistBuilder.buildRecentDownloads(downloaded)
                    SmartPlaylistKind.NOT_PLAYED_30_DAYS -> SmartPlaylistBuilder.buildForgotten30Days(
                        likedTracks = repository.getLocalLikes(),
                        localPlaylists = repository.getLocalPlaylists(),
                        downloadedTracks = downloaded,
                        recent30DayRecap = repository.getRecapSummary(30)
                    )
                }
                CollectionDetail(
                    summary = SmartPlaylistBuilder.toCollectionSummary(kind, tracks),
                    description = kind.subtitleEs,
                    tracks = tracks
                )
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLocalPlaylist = false,
                    detail = detail,
                    errorMessage = null
                )
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val offlineStore: AudioOfflineStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CollectionViewModel(repository, offlineStore) as T
    }
}
