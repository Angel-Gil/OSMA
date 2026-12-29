package com.osma.app.media

import android.util.Log
import com.osma.app.constants.PlaybackConstants
import com.osma.app.data.auth.SecureSessionStore
import com.osma.app.data.lyrics.LyricsTranslator
import com.osma.app.data.repository.MusicRepository
import com.osma.app.data.scrobble.ListenBrainzProtocol
import com.osma.app.data.scrobble.ListenBrainzScrobbler
import com.osma.app.domain.model.LyricsAlignmentPref
import com.osma.app.domain.model.LyricsData
import com.osma.app.domain.model.LyricsFontSizePref
import com.osma.app.domain.model.LyricsFontWeightPref
import com.osma.app.domain.model.PlaybackExtrasState
import com.osma.app.domain.model.SkipSegment
import com.osma.app.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordina historial local, letras karaoke, SponsorBlock y Me gusta para la pista activa.
 */
class PlaybackExtrasCoordinator(
    private val repository: MusicRepository,
    private val queueManager: QueuePlaybackManager,
    private val sessionStore: SecureSessionStore,
    private val networkMonitor: NetworkMonitor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _extrasState = MutableStateFlow(
        PlaybackExtrasState(
            lyricsOffsetMs = sessionStore.getLyricsOffsetMs(),
            lyricsAppearance = sessionStore.getLyricsAppearanceConfig(),
            sponsorBlockEnabled = sessionStore.isSponsorBlockEnabled(),
            isSignedIn = repository.isSignedIn()
        )
    )
    val extrasState: StateFlow<PlaybackExtrasState> = _extrasState.asStateFlow()

    private var activeTrackId: String? = null
    private var fetchJob: Job? = null
    private var prewarmLyricsJob: Job? = null
    private var translateJob: Job? = null
    private val lyricsCache = object : LinkedHashMap<String, LyricsData>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricsData>?): Boolean =
            size > MAX_LYRICS_CACHE_ENTRIES
    }
    private val triggeredSkipStarts = mutableSetOf<Long>()
    private var scrobbledTrackId: String? = null
    private var accumulatedPlayMs: Long = 0L
    private var lastScrobbleTickMs: Long = 0L
    private var trackStartedEpochSec: Long = 0L

    init {
        loadLocalLikes()
        observePlayback()
    }

    fun refreshAuthState() {
        _extrasState.update { it.copy(isSignedIn = repository.isSignedIn()) }
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        sessionStore.setSponsorBlockEnabled(enabled)
        _extrasState.update { it.copy(sponsorBlockEnabled = enabled) }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val updated = (_extrasState.value.lyricsOffsetMs + deltaMs).coerceIn(-5000L, 5000L)
        val trackId = activeTrackId
        if (_extrasState.value.isPerTrackLyricsOffset && trackId != null) {
            sessionStore.setTrackLyricsOffsetMs(trackId, updated)
        } else {
            sessionStore.setLyricsOffsetMs(updated)
        }
        _extrasState.update { it.copy(lyricsOffsetMs = updated) }
    }

    fun resetLyricsOffset() {
        val trackId = activeTrackId
        if (_extrasState.value.isPerTrackLyricsOffset && trackId != null) {
            sessionStore.setTrackLyricsOffsetMs(trackId, 0L)
        } else {
            sessionStore.setLyricsOffsetMs(0L)
        }
        _extrasState.update { it.copy(lyricsOffsetMs = 0L) }
    }

    fun setPerTrackLyricsOffsetMode(perTrack: Boolean) {
        val trackId = activeTrackId ?: return
        if (perTrack) {
            val currentOffset = _extrasState.value.lyricsOffsetMs
            sessionStore.setTrackLyricsOffsetMs(trackId, currentOffset)
            _extrasState.update { it.copy(isPerTrackLyricsOffset = true) }
        } else {
            sessionStore.removeTrackLyricsOffsetMs(trackId)
            val globalOffset = sessionStore.getLyricsOffsetMs()
            _extrasState.update { it.copy(isPerTrackLyricsOffset = false, lyricsOffsetMs = globalOffset) }
        }
    }

    fun setLyricsFontSize(size: LyricsFontSizePref) {
        val updated = _extrasState.value.lyricsAppearance.copy(fontSize = size)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated) }
    }

    fun setLyricsFontWeight(weight: LyricsFontWeightPref) {
        val updated = _extrasState.value.lyricsAppearance.copy(fontWeight = weight)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated) }
    }

    fun setLyricsAlignment(alignment: LyricsAlignmentPref) {
        val updated = _extrasState.value.lyricsAppearance.copy(alignment = alignment)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated) }
    }

    fun setLyricsRomanizationEnabled(enabled: Boolean) {
        val updated = _extrasState.value.lyricsAppearance.copy(showRomanization = enabled)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated) }
    }

    fun setLyricsTranslationEnabled(enabled: Boolean) {
        val updated = _extrasState.value.lyricsAppearance.copy(showTranslation = enabled)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated) }
        if (enabled) {
            triggerLyricsTranslation()
        } else {
            translateJob?.cancel()
            _extrasState.update { it.copy(isTranslatingLyrics = false) }
        }
    }

    fun setLyricsTranslationLang(lang: String) {
        val updated = _extrasState.value.lyricsAppearance.copy(translationTargetLang = lang)
        sessionStore.saveLyricsAppearanceConfig(updated)
        _extrasState.update { it.copy(lyricsAppearance = updated, translatedLines = emptyList()) }
        if (updated.showTranslation) {
            triggerLyricsTranslation()
        }
    }

    private fun triggerLyricsTranslation() {
        val trackId = activeTrackId ?: return
        val lines = _extrasState.value.lyrics.lines.map { it.text }
        if (lines.isEmpty()) return
        val targetLang = _extrasState.value.lyricsAppearance.translationTargetLang
        translateJob?.cancel()
        translateJob = scope.launch {
            _extrasState.update { it.copy(isTranslatingLyrics = true) }
            val result = LyricsTranslator.translateLines(trackId, lines, targetLang)
            if (activeTrackId == trackId) {
                _extrasState.update { it.copy(translatedLines = result, isTranslatingLyrics = false) }
            }
        }
    }

    /**
     * Guarda Me gusta siempre en biblioteca local (sin cuenta); si ademas hay sesion de Google,
     * sincroniza con YouTube Music en segundo plano sin bloquear ni revertir el estado local.
     */
    fun toggleLike(track: Track) {
        scope.launch(Dispatchers.IO) {
            val isNowLiked = repository.toggleLocalLike(track)
            _extrasState.update { current ->
                val updated = if (isNowLiked) {
                    current.likedTrackIds + track.id
                } else {
                    current.likedTrackIds - track.id
                }
                current.copy(
                    likedTrackIds = updated,
                    skipNotice = if (isNowLiked) "Guardada en Favoritos" else "Quitada de Favoritos"
                )
            }
            if (repository.isSignedIn()) {
                runCatching { repository.setTrackLike(track.id, isNowLiked) }
                    .onFailure { error ->
                        Log.w(PlaybackConstants.LOG_TAG, "No se pudo sincronizar Me gusta en la nube", error)
                    }
            }
        }
    }

    private fun loadLocalLikes() {
        scope.launch(Dispatchers.IO) {
            val ids = runCatching { repository.getLocalLikes().map { it.id }.toSet() }
                .getOrDefault(emptySet())
            _extrasState.update { it.copy(likedTrackIds = ids) }
        }
    }

    fun clearNotice() {
        _extrasState.update { it.copy(skipNotice = null) }
    }

    fun release() {
        fetchJob?.cancel()
        prewarmLyricsJob?.cancel()
        translateJob?.cancel()
        scope.cancel()
    }

    private fun observePlayback() {
        scope.launch {
            queueManager.state.collect { playback ->
                val track = playback.currentTrack
                if (track == null) {
                    activeTrackId = null
                    return@collect
                }
                if (track.id != activeTrackId) {
                    activeTrackId = track.id
                    triggeredSkipStarts.clear()
                    onTrackChanged(track)
                }
            }
        }
        scope.launch {
            queueManager.positionMs.collect { posMs ->
                val playback = queueManager.state.value
                maybeSkipSegment(posMs, playback.isPlaying)
                playback.currentTrack?.let { maybeSubmitListenBrainzScrobble(it, playback.isPlaying, playback.durationMs) }
            }
        }
    }

    private fun onTrackChanged(track: Track) {
        fetchJob?.cancel()
        prewarmLyricsJob?.cancel()
        translateJob?.cancel()
        scrobbledTrackId = null
        accumulatedPlayMs = 0L
        lastScrobbleTickMs = System.currentTimeMillis()
        trackStartedEpochSec = lastScrobbleTickMs / 1000L
        if (sessionStore.isListenBrainzEnabled()) {
            val token = sessionStore.loadListenBrainzToken()
            if (!token.isNullOrBlank()) {
                scope.launch(Dispatchers.IO) {
                    ListenBrainzScrobbler.submitPlayingNow(token, track)
                }
            }
        }
        val perTrackOffset = sessionStore.getTrackLyricsOffsetMs(track.id)
        _extrasState.update {
            it.copy(
                lyrics = LyricsData(),
                isLoadingLyrics = true,
                lyricsOffsetMs = perTrackOffset ?: sessionStore.getLyricsOffsetMs(),
                isPerTrackLyricsOffset = perTrackOffset != null,
                translatedLines = emptyList(),
                isTranslatingLyrics = false,
                skipSegments = emptyList()
            )
        }

        fetchJob = scope.launch {
            launch(Dispatchers.IO) { repository.recordHistory(track) }
            val lyricsJob = launch {
                try {
                    val cachedLyrics = synchronized(lyricsCache) { lyricsCache[track.id] }
                    val lyrics = cachedLyrics ?: repository.getLyrics(
                        videoId = track.id,
                        title = track.title,
                        artist = track.artistDisplay,
                        durationSeconds = track.durationSeconds
                    ).also { fetched ->
                        if (fetched.lines.isNotEmpty()) {
                            synchronized(lyricsCache) { lyricsCache[track.id] = fetched }
                        }
                    }
                    if (activeTrackId == track.id) {
                        _extrasState.update { it.copy(lyrics = lyrics, isLoadingLyrics = false) }
                        if (_extrasState.value.lyricsAppearance.showTranslation && lyrics.lines.isNotEmpty()) {
                            triggerLyricsTranslation()
                        }
                    }
                } catch (error: Exception) {
                    Log.w(PlaybackConstants.LOG_TAG, "Error cargando letras", error)
                    if (activeTrackId == track.id) {
                        _extrasState.update { it.copy(isLoadingLyrics = false) }
                    }
                }
            }
            val sponsorJob = launch {
                val segments: List<SkipSegment> = runCatching {
                    repository.getSkipSegments(track.id, track.durationSeconds)
                }.getOrDefault(emptyList())
                if (activeTrackId == track.id) {
                    _extrasState.update { it.copy(skipSegments = segments) }
                }
            }
            lyricsJob.join()
            sponsorJob.join()
            scheduleUpcomingLyricsPrewarm(track.id)
        }
    }

    private fun scheduleUpcomingLyricsPrewarm(expectedActiveId: String) {
        val count = networkMonitor.bandwidthProfile.value.prewarmArtworkAndLyricsCount
        if (count <= 0) return
        val snapshot = queueManager.state.value
        if (snapshot.currentIndex < 0) return
        val upcoming = snapshot.queue
            .drop(snapshot.currentIndex + 1)
            .take(count)
            .filterNot { DeviceAudioScanner.isDeviceTrack(it.id) }
        if (upcoming.isEmpty()) return
        prewarmLyricsJob?.cancel()
        prewarmLyricsJob = scope.launch(Dispatchers.IO) {
            for (nextTrack in upcoming) {
                if (activeTrackId != expectedActiveId) break
                val alreadyCached = synchronized(lyricsCache) { lyricsCache.containsKey(nextTrack.id) }
                if (alreadyCached) continue
                runCatching {
                    repository.getLyrics(
                        videoId = nextTrack.id,
                        title = nextTrack.title,
                        artist = nextTrack.artistDisplay,
                        durationSeconds = nextTrack.durationSeconds
                    )
                }.getOrNull()?.let { fetched ->
                    if (fetched.lines.isNotEmpty()) {
                        synchronized(lyricsCache) { lyricsCache[nextTrack.id] = fetched }
                    }
                }
            }
        }
    }

    private fun maybeSkipSegment(positionMs: Long, isPlaying: Boolean) {
        val current = _extrasState.value
        if (!isPlaying || !current.sponsorBlockEnabled || current.skipSegments.isEmpty()) return
        val match = current.skipSegments.firstOrNull { segment ->
            segment.startMs !in triggeredSkipStarts &&
                positionMs in segment.startMs until (segment.endMs - 300L)
        } ?: return

        triggeredSkipStarts.add(match.startMs)
        queueManager.seekTo(match.endMs)
        _extrasState.update { it.copy(skipNotice = "SponsorBlock: segmento omitido") }
    }

    private fun maybeSubmitListenBrainzScrobble(track: Track, isPlaying: Boolean, durationMs: Long) {
        val now = System.currentTimeMillis()
        val delta = if (lastScrobbleTickMs > 0L) (now - lastScrobbleTickMs).coerceIn(0L, 2_000L) else 0L
        lastScrobbleTickMs = now
        if (!isPlaying || scrobbledTrackId == track.id || !sessionStore.isListenBrainzEnabled()) return
        accumulatedPlayMs += delta
        if (!ListenBrainzProtocol.shouldScrobble(accumulatedPlayMs, durationMs)) return
        val token = sessionStore.loadListenBrainzToken() ?: return
        scrobbledTrackId = track.id
        val startedAt = trackStartedEpochSec.takeIf { it > 0L } ?: (now / 1000L)
        scope.launch(Dispatchers.IO) {
            ListenBrainzScrobbler.submitListen(token, track, startedAt)
        }
    }

    companion object {
        private const val MAX_LYRICS_CACHE_ENTRIES = 16
    }
}
