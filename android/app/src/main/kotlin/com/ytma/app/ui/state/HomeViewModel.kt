package com.ytma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.CollectionSummary
import com.ytma.app.domain.model.HomeAndListHelper
import com.ytma.app.domain.model.HomeChip
import com.ytma.app.domain.model.HomeLayoutPreferences
import com.ytma.app.domain.model.HomeShelf
import com.ytma.app.domain.model.SpeedDialItem
import com.ytma.app.domain.model.SpeedDialItemType
import com.ytma.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class HomeUiState(
    val isLoading: Boolean = false,
    val chips: List<HomeChip> = emptyList(),
    val selectedChipParams: String? = null,
    val allShelves: List<HomeShelf> = emptyList(),
    val shelves: List<HomeShelf> = emptyList(),
    val heroTracks: List<Track> = emptyList(),
    val speedDialItems: List<SpeedDialItem> = emptyList(),
    val layoutPreferences: HomeLayoutPreferences = HomeLayoutPreferences(),
    val errorMessage: String? = null
)

class HomeViewModel(
    private val repository: MusicRepository,
    private val sessionStore: SecureSessionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            isLoading = true,
            speedDialItems = sessionStore.getSpeedDialItems(),
            layoutPreferences = sessionStore.getHomeLayoutPreferences()
        )
    )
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
                val random = Random(System.nanoTime())
                val diversifiedShelves = diversifyShelves(feed.shelves, random)
                val initialHero = buildHeroTracks(diversifiedShelves, emptyList(), random)
                _uiState.update { current ->
                    current.copy(
                        chips = feed.chips.ifEmpty { current.chips },
                        allShelves = diversifiedShelves,
                        shelves = HomeAndListHelper.applyHomeLayout(diversifiedShelves, current.layoutPreferences),
                        heroTracks = initialHero,
                        errorMessage = null
                    )
                }
                if (nextChip == null) {
                    launch { enrichHeroWithLocalSeed(diversifiedShelves, random) }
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

    private suspend fun enrichHeroWithLocalSeed(shelves: List<HomeShelf>, random: Random) {
        val radioSeeds = withContext(Dispatchers.IO) {
            val candidates = (repository.getHistory() + repository.getLocalLikes()).distinctBy { it.id }
            val seed = candidates.randomOrNull(random) ?: return@withContext emptyList()
            runCatching { repository.getRadioQueue(seed.id) }
                .getOrDefault(emptyList())
                .filterNot { it.id == seed.id }
        }
        if (radioSeeds.isEmpty()) return
        _uiState.update { current ->
            if (current.selectedChipParams != null) return@update current
            current.copy(heroTracks = buildHeroTracks(shelves, radioSeeds, random))
        }
    }

    private fun diversifyShelves(shelves: List<HomeShelf>, random: Random): List<HomeShelf> =
        shelves.map { shelf ->
            shelf.copy(
                tracks = shelf.tracks.shuffled(random),
                collections = shelf.collections.shuffled(random)
            )
        }

    // Mezcla hasta 3 pistas relacionadas del historial/favoritos con pistas variadas del feed.
    private fun buildHeroTracks(
        shelves: List<HomeShelf>,
        extraSeeds: List<Track>,
        random: Random
    ): List<Track> {
        val fromSeeds = extraSeeds.distinctBy { it.id }.shuffled(random).take(3)
        val seedIds = fromSeeds.mapTo(mutableSetOf()) { it.id }
        val fromFeed = shelves
            .flatMap { it.tracks }
            .distinctBy { it.id }
            .filterNot { it.id in seedIds }
            .shuffled(random)
            .take((6 - fromSeeds.size).coerceAtLeast(0))
        return (fromSeeds + fromFeed).shuffled(random).take(6)
    }

    fun retry() {
        loadHome(chipParams = null)
    }

    fun isPinned(id: String): Boolean = _uiState.value.speedDialItems.any { it.id == id }

    fun togglePinTrack(track: Track) {
        val itemId = "track_${track.id}"
        if (isPinned(itemId)) {
            unpinSpeedDialItem(itemId)
        } else {
            pinSpeedDialItem(
                SpeedDialItem(
                    id = itemId,
                    type = SpeedDialItemType.TRACK,
                    title = track.title,
                    subtitle = track.artistDisplay,
                    artworkUrl = track.highResArtworkUrl,
                    track = track
                )
            )
        }
    }

    fun togglePinCollection(collection: CollectionSummary) {
        val itemId = "col_${collection.browseId}"
        if (isPinned(itemId)) {
            unpinSpeedDialItem(itemId)
        } else {
            pinSpeedDialItem(
                SpeedDialItem(
                    id = itemId,
                    type = SpeedDialItemType.COLLECTION,
                    title = collection.title,
                    subtitle = collection.subtitle,
                    artworkUrl = collection.artworkFor(480).primaryUrl,
                    collection = collection
                )
            )
        }
    }

    fun pinSpeedDialItem(item: SpeedDialItem) {
        val updated = (listOf(item) + _uiState.value.speedDialItems.filterNot { it.id == item.id }).take(18)
        sessionStore.saveSpeedDialItems(updated)
        _uiState.update { it.copy(speedDialItems = updated) }
    }

    fun unpinSpeedDialItem(id: String) {
        val updated = _uiState.value.speedDialItems.filterNot { it.id == id }
        sessionStore.saveSpeedDialItems(updated)
        _uiState.update { it.copy(speedDialItems = updated) }
    }

    fun toggleShelfVisibility(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val currentPrefs = _uiState.value.layoutPreferences
        val nextHidden = if (clean in currentPrefs.hiddenShelfTitles) {
            currentPrefs.hiddenShelfTitles - clean
        } else {
            currentPrefs.hiddenShelfTitles + clean
        }
        updateLayoutPrefs(currentPrefs.copy(hiddenShelfTitles = nextHidden))
    }

    fun moveShelf(title: String, delta: Int) {
        val allTitles = orderedShelfTitles()
        val index = allTitles.indexOf(title)
        if (index < 0) return
        val targetIndex = (index + delta).coerceIn(0, allTitles.lastIndex)
        if (index == targetIndex) return
        val mutable = allTitles.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(targetIndex, moved)
        updateLayoutPrefs(_uiState.value.layoutPreferences.copy(shelfOrder = mutable))
    }

    fun orderedShelfTitles(): List<String> {
        val available = _uiState.value.allShelves.map { it.title }.filter { it.isNotBlank() }.distinct()
        val savedOrder = _uiState.value.layoutPreferences.shelfOrder.filter { it in available }
        return savedOrder + available.filterNot { it in savedOrder }
    }

    fun resetHomeLayout() {
        updateLayoutPrefs(HomeLayoutPreferences())
    }

    private fun updateLayoutPrefs(prefs: HomeLayoutPreferences) {
        sessionStore.saveHomeLayoutPreferences(prefs)
        _uiState.update { current ->
            current.copy(
                layoutPreferences = prefs,
                shelves = HomeAndListHelper.applyHomeLayout(current.allShelves, prefs)
            )
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val sessionStore: SecureSessionStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(repository, sessionStore) as T
    }
}
