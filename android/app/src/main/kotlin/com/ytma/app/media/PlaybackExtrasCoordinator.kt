package com.ytma.app.media

import android.util.Log
import com.ytma.app.constants.PlaybackConstants
import com.ytma.app.data.auth.SecureSessionStore
import com.ytma.app.data.repository.MusicRepository
import com.ytma.app.domain.model.LyricsData
import com.ytma.app.domain.model.PlaybackExtrasState
import com.ytma.app.domain.model.SkipSegment
import com.ytma.app.domain.model.Track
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
    private val sessionStore: SecureSessionStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _extrasState = MutableStateFlow(
        PlaybackExtrasState(
            lyricsOffsetMs = sessionStore.getLyricsOffsetMs(),
            sponsorBlockEnabled = sessionStore.isSponsorBlockEnabled(),
            isSignedIn = repository.isSignedIn()
        )
    )
    val extrasState: StateFlow<PlaybackExtrasState> = _extrasState.asStateFlow()

    private var activeTrackId: String? = null
    private var fetchJob: Job? = null
    private val triggeredSkipStarts = mutableSetOf<Long>()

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
        sessionStore.setLyricsOffsetMs(updated)
        _extrasState.update { it.copy(lyricsOffsetMs = updated) }
    }

    fun resetLyricsOffset() {
        sessionStore.setLyricsOffsetMs(0L)
        _extrasState.update { it.copy(lyricsOffsetMs = 0L) }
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
                maybeSkipSegment(posMs, queueManager.state.value.isPlaying)
            }
        }
    }

    private fun onTrackChanged(track: Track) {
        fetchJob?.cancel()
        _extrasState.update {
            it.copy(
                lyrics = LyricsData(),
                isLoadingLyrics = true,
                skipSegments = emptyList()
            )
        }

        fetchJob = scope.launch {
            launch(Dispatchers.IO) { repository.recordHistory(track) }
            val lyricsJob = launch {
                try {
                    val lyrics = repository.getLyrics(
                        videoId = track.id,
                        title = track.title,
                        artist = track.artistDisplay,
                        durationSeconds = track.durationSeconds
                    )
                    if (activeTrackId == track.id) {
                        _extrasState.update { it.copy(lyrics = lyrics, isLoadingLyrics = false) }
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
}
