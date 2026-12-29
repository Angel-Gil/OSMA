package com.osma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.FollowedYoutubeChannel
import com.osma.app.domain.model.HomeChip
import com.osma.app.domain.model.YoutubeLocalTasteEngine
import com.osma.app.domain.model.YoutubeVideo
import com.osma.app.domain.model.YoutubeWatchRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class YoutubeHomeUiState(
    val isLoading: Boolean = false,
    val chips: List<HomeChip> = emptyList(),
    val selectedChipParams: String? = null,
    val allVideos: List<YoutubeVideo> = emptyList(),
    val videos: List<YoutubeVideo> = emptyList(),
    val continueWatching: List<YoutubeWatchRecord> = emptyList(),
    val followedChannels: List<FollowedYoutubeChannel> = emptyList(),
    val showFollowingOnly: Boolean = false,
    val errorMessage: String? = null
)

data class YoutubeSearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    val videos: List<YoutubeVideo> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val hasSearched: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Estado aislado para OSMA Video. Integra motor local de recomendación (`YoutubeLocalTasteEngine`),
 * historial de progreso ("Continuar viendo") y canales seguidos sin salir del dispositivo.
 */
class YoutubeViewModel(
    private val repository: MusicRepository,
    private val sessionStore: SecureSessionStore
) : ViewModel() {

    private val _homeState = MutableStateFlow(
        YoutubeHomeUiState(
            continueWatching = sessionStore.getYoutubeWatchHistory().filter { it.canResume }.take(12),
            followedChannels = sessionStore.getFollowedYoutubeChannels()
        )
    )
    val homeState: StateFlow<YoutubeHomeUiState> = _homeState.asStateFlow()

    private val _searchState = MutableStateFlow(
        YoutubeSearchUiState(recentSearches = sessionStore.getYoutubeRecentSearches())
    )
    val searchState: StateFlow<YoutubeSearchUiState> = _searchState.asStateFlow()

    private val _relatedVideos = MutableStateFlow<List<YoutubeVideo>>(emptyList())
    val relatedVideos: StateFlow<List<YoutubeVideo>> = _relatedVideos.asStateFlow()

    private var hasLoadedHome = false
    private var relatedJob: Job? = null
    private var activeRelatedVideoId: String? = null

    fun ensureHomeLoaded() {
        refreshLocalLists()
        if (hasLoadedHome || _homeState.value.isLoading) return
        loadHome(null)
    }

    fun loadHome(chipParams: String?) {
        val nextChip = if (chipParams == _homeState.value.selectedChipParams && chipParams != null) {
            null
        } else {
            chipParams
        }
        viewModelScope.launch {
            _homeState.update {
                it.copy(
                    isLoading = true,
                    selectedChipParams = nextChip,
                    showFollowingOnly = false,
                    errorMessage = null
                )
            }
            try {
                val feed = repository.getYoutubeHome(nextChip)
                hasLoadedHome = true
                val signedIn = repository.isSignedIn()
                val history = sessionStore.getYoutubeWatchHistory()
                val followedNames = sessionStore.getFollowedYoutubeChannels().mapTo(mutableSetOf()) { it.name }
                val baseRanked = if (nextChip == null && !signedIn) {
                    YoutubeLocalTasteEngine.diversifyAndRank(
                        primaryFeed = feed.videos,
                        relatedFromHistory = emptyList(),
                        searchCandidates = emptyList(),
                        watchedHistory = history,
                        followedChannelNames = followedNames
                    )
                } else {
                    feed.videos.distinctBy { it.id }
                }
                _homeState.update { current ->
                    current.copy(
                        chips = feed.chips.ifEmpty { current.chips },
                        allVideos = baseRanked,
                        videos = baseRanked,
                        continueWatching = history.filter { it.canResume }.take(12),
                        followedChannels = sessionStore.getFollowedYoutubeChannels(),
                        errorMessage = null
                    )
                }
                if (nextChip == null && !signedIn) {
                    launch { enrichHomeWithLocalTaste(feed.videos) }
                }
            } catch (error: Exception) {
                _homeState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo cargar OSMA Video")
                }
            } finally {
                _homeState.update { it.copy(isLoading = false) }
            }
        }
    }

    private suspend fun enrichHomeWithLocalTaste(primaryFeed: List<YoutubeVideo>) {
        val (relatedSeeds, searchSeeds) = withContext(Dispatchers.IO) {
            val history = sessionStore.getYoutubeWatchHistory()
            val recentWatchIds = history.take(2).map { it.video.id }
            val related = recentWatchIds.flatMap { vid ->
                runCatching { repository.getYoutubeRelated(vid) }.getOrDefault(emptyList()).take(6)
            }
            val recentQuery = sessionStore.getYoutubeRecentSearches().firstOrNull()
            val fromSearch = if (!recentQuery.isNullOrBlank()) {
                runCatching { repository.searchYoutube(recentQuery) }.getOrDefault(emptyList()).take(8)
            } else {
                emptyList()
            }
            related to fromSearch
        }
        if (relatedSeeds.isEmpty() && searchSeeds.isEmpty()) return
        val history = sessionStore.getYoutubeWatchHistory()
        val followedNames = sessionStore.getFollowedYoutubeChannels().mapTo(mutableSetOf()) { it.name }
        val ranked = YoutubeLocalTasteEngine.diversifyAndRank(
            primaryFeed = primaryFeed,
            relatedFromHistory = relatedSeeds,
            searchCandidates = searchSeeds,
            watchedHistory = history,
            followedChannelNames = followedNames
        )
        _homeState.update { current ->
            if (current.selectedChipParams != null || current.showFollowingOnly) return@update current
            current.copy(allVideos = ranked, videos = ranked)
        }
    }

    fun toggleFollowingFilter() {
        val current = _homeState.value
        val nextShow = !current.showFollowingOnly
        if (!nextShow) {
            _homeState.update { it.copy(showFollowingOnly = false, videos = it.allVideos) }
            return
        }
        val channels = sessionStore.getFollowedYoutubeChannels()
        if (channels.isEmpty()) return
        viewModelScope.launch {
            _homeState.update { it.copy(showFollowingOnly = true, isLoading = true, errorMessage = null) }
            val fetched = withContext(Dispatchers.IO) {
                channels.take(4).flatMap { ch ->
                    runCatching { repository.searchYoutube(ch.name) }.getOrDefault(emptyList()).take(5)
                }.distinctBy { it.id }
            }
            _homeState.update { state ->
                if (!state.showFollowingOnly) return@update state.copy(isLoading = false)
                val fallback = state.allVideos.filter { video ->
                    channels.any { it.name.equals(video.channelName, ignoreCase = true) }
                }
                state.copy(
                    videos = fetched.ifEmpty { fallback },
                    isLoading = false
                )
            }
        }
    }

    fun toggleFollowChannel(channelName: String, channelId: String?, avatarUrl: String?): Boolean {
        val nowFollowed = sessionStore.toggleFollowYoutubeChannel(
            FollowedYoutubeChannel(name = channelName, channelId = channelId, avatarUrl = avatarUrl)
        )
        _homeState.update { it.copy(followedChannels = sessionStore.getFollowedYoutubeChannels()) }
        return nowFollowed
    }

    fun isChannelFollowed(channelName: String): Boolean =
        _homeState.value.followedChannels.any { it.name.equals(channelName, ignoreCase = true) }

    fun recordWatchProgress(video: YoutubeVideo, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L && positionMs < 5_000L) return
        sessionStore.upsertYoutubeWatchProgress(video, positionMs, durationMs)
        _homeState.update {
            it.copy(continueWatching = sessionStore.getYoutubeWatchHistory().filter { rec -> rec.canResume }.take(12))
        }
    }

    fun getResumePositionMs(videoId: String): Long = sessionStore.getYoutubeResumePositionMs(videoId)

    fun onSearchQueryChange(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun submitSearch(rawQuery: String = _searchState.value.query) {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return
        sessionStore.addYoutubeRecentSearch(clean)
        viewModelScope.launch {
            _searchState.update {
                it.copy(
                    query = clean,
                    isLoading = true,
                    hasSearched = true,
                    recentSearches = sessionStore.getYoutubeRecentSearches(),
                    errorMessage = null
                )
            }
            try {
                val results = repository.searchYoutube(clean)
                _searchState.update { it.copy(videos = results, errorMessage = null) }
            } catch (error: Exception) {
                _searchState.update {
                    it.copy(errorMessage = error.message ?: "No se pudo buscar en YouTube")
                }
            } finally {
                _searchState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun clearSearch() {
        _searchState.update {
            YoutubeSearchUiState(recentSearches = sessionStore.getYoutubeRecentSearches())
        }
    }

    fun loadRelated(videoId: String) {
        relatedJob?.cancel()
        activeRelatedVideoId = videoId
        _relatedVideos.value = emptyList()
        relatedJob = viewModelScope.launch {
            val items = runCatching { repository.getYoutubeRelated(videoId) }.getOrDefault(emptyList())
            if (activeRelatedVideoId == videoId) {
                _relatedVideos.value = items
            }
        }
    }

    fun clearLocalVideoData() {
        sessionStore.clearYoutubeWatchHistory()
        sessionStore.clearYoutubeRecentSearches()
        sessionStore.clearFollowedYoutubeChannels()
        hasLoadedHome = false
        _homeState.update {
            it.copy(
                continueWatching = emptyList(),
                followedChannels = emptyList(),
                showFollowingOnly = false
            )
        }
        _searchState.update { it.copy(recentSearches = emptyList()) }
    }

    private fun refreshLocalLists() {
        _homeState.update {
            it.copy(
                continueWatching = sessionStore.getYoutubeWatchHistory().filter { rec -> rec.canResume }.take(12),
                followedChannels = sessionStore.getFollowedYoutubeChannels()
            )
        }
        _searchState.update { it.copy(recentSearches = sessionStore.getYoutubeRecentSearches()) }
    }

    class Factory(
        private val repository: MusicRepository,
        private val sessionStore: SecureSessionStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            YoutubeViewModel(repository, sessionStore) as T
    }
}
