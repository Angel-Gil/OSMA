package com.osma.app.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.repository.MusicRepository
import com.osma.app.domain.model.CollectionSummary
import com.osma.app.domain.model.HomeAndListHelper
import com.osma.app.domain.model.HomeChip
import com.osma.app.domain.model.HomeLayoutPreferences
import com.osma.app.domain.model.HomeShelf
import com.osma.app.domain.model.SpeedDialItem
import com.osma.app.domain.model.SpeedDialItemType
import com.osma.app.domain.model.TopicTrackHelper
import com.osma.app.domain.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

    private var lastHeroIds: Set<String> = emptySet()
    private var lastShelfTrackIds: Set<String> = emptySet()
    private var lastCollectionIds: Set<String> = emptySet()
    private val usedChipParams = LinkedHashSet<String>()
    private val usedRadioSeedIds = LinkedHashSet<String>()

    init {
        loadHome(chipParams = null, isExplicitRefresh = false)
    }

    fun loadHome(chipParams: String?, isExplicitRefresh: Boolean = false) {
        val nextChip = if (!isExplicitRefresh && chipParams == _uiState.value.selectedChipParams && chipParams != null) {
            null
        } else {
            chipParams
        }
        viewModelScope.launch {
            if (nextChip == null && isExplicitRefresh) {
                val current = _uiState.value
                lastHeroIds = current.heroTracks.mapTo(mutableSetOf()) { it.id }
                lastShelfTrackIds = current.allShelves.flatMap { it.tracks }.mapTo(mutableSetOf()) { it.id }
                lastCollectionIds = current.allShelves.flatMap { it.collections }.mapTo(mutableSetOf()) { it.browseId }
            }
            _uiState.update { it.copy(isLoading = true, selectedChipParams = nextChip, errorMessage = null) }
            try {
                val random = Random(System.nanoTime())
                val knownChips = _uiState.value.chips
                val signedIn = repository.isSignedIn()

                if (nextChip == null) {
                    val chipsToExplore = if (knownChips.isNotEmpty() && (!signedIn || isExplicitRefresh)) {
                        pickNextChips(knownChips, if (isExplicitRefresh) 2 else 1, random)
                    } else {
                        emptyList()
                    }
                    val (feed, radioTracks, discoveryShelves) = coroutineScope {
                        val baseDeferred = async(Dispatchers.IO) { repository.getHomeFeed(null) }
                        val radioDeferred = async(Dispatchers.IO) { fetchFreshLocalRadioTracks(random) }
                        val discoveryDeferred = chipsToExplore.map { chip ->
                            async(Dispatchers.IO) {
                                runCatching { repository.getHomeFeed(chip.params).shelves }.getOrDefault(emptyList())
                            }
                        }
                        Triple(
                            baseDeferred.await(),
                            radioDeferred.await(),
                            discoveryDeferred.awaitAll().flatten()
                        )
                    }

                    val preferTopic = sessionStore.isPreferTopicAudioEnabled()
                    val mergedShelves = if (discoveryShelves.isNotEmpty() || radioTracks.isNotEmpty() || lastShelfTrackIds.isNotEmpty()) {
                        TopicTrackHelper.mergeDiverseShelves(
                            baseShelves = feed.shelves,
                            discoveryShelves = discoveryShelves,
                            radioTracks = radioTracks,
                            excludeTrackIds = lastShelfTrackIds,
                            excludeCollectionIds = lastCollectionIds,
                            random = random,
                            preferTopic = preferTopic
                        )
                    } else {
                        diversifyShelves(feed.shelves, random)
                    }
                    val nextHero = buildHeroTracks(mergedShelves, radioTracks, random, lastHeroIds)
                    recordDisplayedIds(nextHero, mergedShelves)

                    _uiState.update { current ->
                        current.copy(
                            chips = feed.chips.ifEmpty { current.chips },
                            allShelves = mergedShelves,
                            shelves = HomeAndListHelper.applyHomeLayout(mergedShelves, current.layoutPreferences),
                            heroTracks = nextHero,
                            errorMessage = null
                        )
                    }
                    // En el arranque inicial aún no conocíamos los chips; mezcla 1 chip rotado sin bloquear el primer pintado.
                    if (knownChips.isEmpty() && feed.chips.isNotEmpty() && !signedIn) {
                        launch {
                            enrichAnonymousHomeWithChip(
                                baseShelves = feed.shelves,
                                availableChips = feed.chips,
                                radioTracks = radioTracks,
                                random = random
                            )
                        }
                    }
                    launch { upgradeNonTopicHeroTracks() }
                } else {
                    val feed = repository.getHomeFeed(nextChip)
                    val diversifiedShelves = diversifyShelves(feed.shelves, random)
                    val initialHero = buildHeroTracks(diversifiedShelves, emptyList(), random, emptySet())
                    _uiState.update { current ->
                        current.copy(
                            chips = feed.chips.ifEmpty { current.chips },
                            allShelves = diversifiedShelves,
                            shelves = HomeAndListHelper.applyHomeLayout(diversifiedShelves, current.layoutPreferences),
                            heroTracks = initialHero,
                            errorMessage = null
                        )
                    }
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

    private suspend fun enrichAnonymousHomeWithChip(
        baseShelves: List<HomeShelf>,
        availableChips: List<HomeChip>,
        radioTracks: List<Track>,
        random: Random
    ) {
        val chip = pickNextChips(availableChips, 1, random).firstOrNull() ?: return
        val extraShelves = withContext(Dispatchers.IO) {
            runCatching { repository.getHomeFeed(chip.params).shelves }.getOrDefault(emptyList())
        }
        if (extraShelves.isEmpty()) return
        val preferTopic = sessionStore.isPreferTopicAudioEnabled()
        val merged = TopicTrackHelper.mergeDiverseShelves(
            baseShelves = baseShelves,
            discoveryShelves = extraShelves,
            radioTracks = radioTracks,
            excludeTrackIds = lastShelfTrackIds,
            excludeCollectionIds = lastCollectionIds,
            random = random,
            preferTopic = preferTopic
        )
        val nextHero = buildHeroTracks(merged, radioTracks, random, lastHeroIds)
        _uiState.update { current ->
            if (current.selectedChipParams != null) return@update current
            recordDisplayedIds(nextHero, merged)
            current.copy(
                allShelves = merged,
                shelves = HomeAndListHelper.applyHomeLayout(merged, current.layoutPreferences),
                heroTracks = nextHero
            )
        }
        upgradeNonTopicHeroTracks()
    }

    private fun pickNextChips(chips: List<HomeChip>, count: Int, random: Random): List<HomeChip> {
        if (chips.isEmpty() || count <= 0) return emptyList()
        val available = chips.filterNot { it.params in usedChipParams }
        val pool = if (available.isNotEmpty()) available else {
            usedChipParams.clear()
            chips
        }
        val selected = pool.shuffled(random).take(count)
        selected.forEach { usedChipParams.add(it.params) }
        return selected
    }

    private suspend fun fetchFreshLocalRadioTracks(random: Random): List<Track> = withContext(Dispatchers.IO) {
        val candidates = (
            repository.getHistory() +
                repository.getLocalLikes() +
                repository.getLocalPlaylists().flatMap { it.tracks }
            ).distinctBy { it.id }
        if (candidates.isEmpty()) return@withContext emptyList()
        val unused = candidates.filterNot { it.id in usedRadioSeedIds }
        val pool = if (unused.isNotEmpty()) unused else {
            usedRadioSeedIds.clear()
            candidates
        }
        val seeds = pool.shuffled(random).take(2)
        seeds.forEach { usedRadioSeedIds.add(it.id) }
        val seedIds = seeds.mapTo(mutableSetOf()) { it.id }
        coroutineScope {
            seeds.map { seed ->
                async {
                    runCatching { repository.getRadioQueue(seed.id) }
                        .getOrDefault(emptyList())
                        .filterNot { it.id in seedIds }
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }
    }

    private fun recordDisplayedIds(hero: List<Track>, shelves: List<HomeShelf>) {
        lastHeroIds = hero.mapTo(mutableSetOf()) { it.id }
        lastShelfTrackIds = shelves.flatMap { it.tracks }.mapTo(mutableSetOf()) { it.id }
        lastCollectionIds = shelves.flatMap { it.collections }.mapTo(mutableSetOf()) { it.browseId }
    }

    // Reemplaza en segundo plano pistas de video en Selección rápida por su versión Topic si existe.
    private suspend fun upgradeNonTopicHeroTracks() {
        if (!sessionStore.isPreferTopicAudioEnabled()) return
        val candidates = _uiState.value.heroTracks.filterNot { it.isTopicAudio }
        if (candidates.isEmpty()) return
        val upgrades = withContext(Dispatchers.IO) {
            val resolvedMap = mutableMapOf<String, Track>()
            for (track in candidates) {
                val upgraded = runCatching { repository.resolveTopicTrack(track) }.getOrDefault(track)
                if (upgraded.id != track.id && upgraded.isTopicAudio) {
                    resolvedMap[track.id] = upgraded
                }
            }
            resolvedMap
        }
        if (upgrades.isEmpty()) return
        _uiState.update { current ->
            if (current.selectedChipParams != null) return@update current
            val seenIds = mutableSetOf<String>()
            val updatedHero = current.heroTracks
                .map { upgrades[it.id] ?: it }
                .filter { seenIds.add(it.id) }
            current.copy(heroTracks = updatedHero)
        }
    }

    private fun diversifyShelves(shelves: List<HomeShelf>, random: Random): List<HomeShelf> {
        val preferTopic = sessionStore.isPreferTopicAudioEnabled()
        return shelves.map { shelf ->
            shelf.copy(
                tracks = TopicTrackHelper.prioritizeTopicTracks(shelf.tracks, random, preferTopic),
                collections = shelf.collections.shuffled(random)
            )
        }
    }

    // Prioriza pistas oficiales Topic en Selección rápida excluyendo las recién mostradas.
    private fun buildHeroTracks(
        shelves: List<HomeShelf>,
        extraSeeds: List<Track>,
        random: Random,
        excludeIds: Set<String>
    ): List<Track> = TopicTrackHelper.buildQuickPicksHero(
        shelves = shelves,
        extraSeeds = extraSeeds,
        random = random,
        preferTopic = sessionStore.isPreferTopicAudioEnabled(),
        excludeIds = excludeIds
    )

    fun retry() {
        loadHome(chipParams = null, isExplicitRefresh = true)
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
