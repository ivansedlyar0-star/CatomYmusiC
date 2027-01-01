package com.catom.ymusic.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.data.api.WavePreset
import com.catom.ymusic.data.cache.AudioCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class PlaybackState(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isShuffled: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val activeWave: WavePreset = WavePreset.MY_WAVE,
    val activeCustomWave: com.catom.ymusic.data.api.CustomWaveConfig? = null,
    val sourceTitleOverride: String? = null,
    val sourceOptionIdOverride: String? = null,
    val batchId: String? = null,
    val radioSessionId: String? = null,
    val errorMessage: String? = null
) {
    val isCollectionPlayback: Boolean
        get() = sourceOptionIdOverride != null
    val activeWaveTitle: String
        get() = sourceTitleOverride ?: activeCustomWave?.name ?: activeWave.title
    val activeWaveOptionId: String
        get() = sourceOptionIdOverride ?: activeCustomWave?.let { "custom:${it.id}" } ?: "preset:${activeWave.id}"
}

class PlaybackController(
    private val context: Context,
    private val cacheManager: AudioCacheManager,
    private val onNeedMoreWaveTracks: suspend (WavePreset, String?, List<String>, Set<String>) -> Triple<List<Track>, String?, String?>,
    private val onWaveFeedback: (stationId: String, radioSessionId: String?, batchId: String?, type: String, trackId: String?, playedSec: Double) -> Unit,
    private val onCurrentTrackChanged: (String) -> Unit = {},
    private val isNetworkAvailable: () -> Boolean = { true },
    private val onSwitchWaveToOffline: (autoPlay: Boolean) -> Boolean = { false }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var tickerJob: Job? = null
    private var prefetchInFlight = false
    private var demoPlaying = false
    private var likedIdsSnapshot: Set<String> = emptySet()

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun connect() {
        if (controller != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                mc.shuffleModeEnabled = _state.value.isShuffled
                mc.setPlaybackParameters(
                    PlaybackParameters(_state.value.playbackSpeed, _state.value.playbackPitch)
                )
                attachListener(mc)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun attachListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val current = _state.value.currentTrack
                if (current?.source != TrackSource.DEMO) {
                    _state.value = _state.value.copy(isPlaying = isPlaying, errorMessage = null)
                    updateTicker()
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.value = _state.value.copy(isShuffled = shuffleModeEnabled)
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                val current = _state.value.currentTrack
                if (current?.source != TrackSource.DEMO) {
                    _state.value = _state.value.copy(
                        positionMs = mc.currentPosition.coerceAtLeast(0L)
                    )
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val current = _state.value.currentTrack
                if (current?.source != TrackSource.DEMO) {
                    _state.value = _state.value.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = mc.duration.takeIf { it > 0 } ?: current?.durationMs ?: 0L
                    )
                    if (playbackState == Player.STATE_ENDED) {
                        scope.launch { cacheManager.refreshStats() }
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previous = _state.value.currentTrack
                val idx = mc.currentMediaItemIndex
                val queue = _state.value.queue
                if (previous != null && previous.source == TrackSource.YANDEX && !_state.value.isCollectionPlayback && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    onWaveFeedback(
                        _state.value.activeWave.stationId,
                        _state.value.radioSessionId,
                        _state.value.batchId,
                        "trackFinished",
                        previous.id,
                        (_state.value.positionMs / 1000.0)
                    )
                }
                if (idx in queue.indices) {
                    val raw = queue[idx]
                    val synced = raw.withLikedState(likedIdsSnapshot)
                    _state.value = _state.value.copy(
                        currentIndex = idx,
                        currentTrack = synced,
                        durationMs = mc.duration.takeIf { it > 0 } ?: synced.durationMs,
                        positionMs = 0L,
                        errorMessage = null
                    )
                    onCurrentTrackChanged(synced.id)
                    if (synced.source == TrackSource.YANDEX && !_state.value.isCollectionPlayback) {
                        onWaveFeedback(
                            _state.value.activeWave.stationId,
                            _state.value.radioSessionId,
                            _state.value.batchId,
                            "trackStarted",
                            synced.id,
                            0.0
                        )
                    }
                    maybePrefetchMoreWave(idx, queue)
                    scope.launch { cacheManager.refreshStats() }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!_state.value.isCollectionPlayback && !isNetworkAvailable()) {
                    if (onSwitchWaveToOffline(true)) return
                }
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Не удалось воспроизвести: ${error.localizedMessage ?: error.errorCodeName}"
                )
            }
        })
    }

    fun setQueueAndPlay(
        tracks: List<Track>,
        startIndex: Int = 0,
        wave: WavePreset = _state.value.activeWave,
        customWave: com.catom.ymusic.data.api.CustomWaveConfig? = null,
        sourceTitleOverride: String? = null,
        sourceOptionIdOverride: String? = null,
        batchId: String? = null,
        radioSessionId: String? = null,
        autoPlay: Boolean = true
    ) {
        if (tracks.isEmpty()) return
        val syncedQueue = tracks.map { it.withLikedState(likedIdsSnapshot) }
        val safeIdx = startIndex.coerceIn(0, syncedQueue.lastIndex)
        val track = syncedQueue[safeIdx]
        _state.value = _state.value.copy(
            queue = syncedQueue,
            currentIndex = safeIdx,
            currentTrack = track,
            activeWave = wave,
            activeCustomWave = customWave,
            sourceTitleOverride = sourceTitleOverride,
            sourceOptionIdOverride = sourceOptionIdOverride,
            batchId = batchId,
            radioSessionId = radioSessionId,
            positionMs = if (track.source == TrackSource.DEMO) 92_000L.coerceAtMost(track.durationMs) else 0L,
            durationMs = track.durationMs,
            errorMessage = null,
            isBuffering = track.source != TrackSource.DEMO && autoPlay,
            isPlaying = autoPlay && track.source == TrackSource.DEMO
        )
        onCurrentTrackChanged(track.id)

        if (track.source == TrackSource.DEMO) {
            controller?.pause()
            demoPlaying = autoPlay
            updateTicker()
            return
        }

        demoPlaying = false
        val mc = controller
        if (mc == null) {
            connect()
            scope.launch {
                repeat(20) {
                    delay(100)
                    controller?.let { ready ->
                        applyQueueToPlayer(ready, syncedQueue, safeIdx, autoPlay)
                        return@launch
                    }
                }
                _state.value = _state.value.copy(
                    isBuffering = false,
                    errorMessage = "Сервис воспроизведения не успел запуститься"
                )
            }
            return
        }
        applyQueueToPlayer(mc, syncedQueue, safeIdx, autoPlay)
    }

    private fun applyQueueToPlayer(
        mc: MediaController,
        tracks: List<Track>,
        startIndex: Int,
        autoPlay: Boolean
    ) {
        val items = tracks.map { it.toMediaItem() }
        mc.setMediaItems(items, startIndex, 0L)
        mc.shuffleModeEnabled = _state.value.isShuffled
        mc.setPlaybackParameters(
            PlaybackParameters(_state.value.playbackSpeed, _state.value.playbackPitch)
        )
        mc.prepare()
        if (autoPlay) mc.play() else mc.pause()
        updateTicker()
    }

    fun setSpeedAndPitch(speed: Float, pitch: Float) {
        val safeSpeed = speed.coerceIn(0.55f, 1.55f)
        val safePitch = pitch.coerceIn(0.55f, 1.65f)
        val mc = controller
        val livePos = if (mc != null && _state.value.currentTrack?.source != TrackSource.DEMO) {
            mc.currentPosition.coerceAtLeast(0L)
        } else {
            _state.value.positionMs
        }
        _state.value = _state.value.copy(
            playbackSpeed = safeSpeed,
            playbackPitch = safePitch,
            positionMs = livePos
        )
        mc?.setPlaybackParameters(PlaybackParameters(safeSpeed, safePitch))
    }

    fun toggleShuffle() {
        val next = !_state.value.isShuffled
        _state.value = _state.value.copy(isShuffled = next)
        controller?.shuffleModeEnabled = next
    }

    fun togglePlayPause() {
        val track = _state.value.currentTrack ?: return
        if (track.source == TrackSource.DEMO) {
            demoPlaying = !demoPlaying
            _state.value = _state.value.copy(isPlaying = demoPlaying)
            updateTicker()
            return
        }
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            mc.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val track = _state.value.currentTrack ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        if (track.source == TrackSource.DEMO) {
            _state.value = _state.value.copy(positionMs = clamped)
            return
        }
        controller?.seekTo(clamped)
        _state.value = _state.value.copy(positionMs = clamped)
    }

    fun next(skipFeedbackType: String = "skip") {
        val s = _state.value
        if (s.queue.isEmpty()) return
        val current = s.currentTrack
        if (current?.source == TrackSource.DEMO) {
            val nextIdx = if (s.isShuffled && s.queue.size > 1) {
                s.queue.indices.filter { it != s.currentIndex }.random()
            } else {
                (s.currentIndex + 1) % s.queue.size
            }
            setQueueAndPlay(
                tracks = s.queue,
                startIndex = nextIdx,
                wave = s.activeWave,
                customWave = s.activeCustomWave,
                sourceTitleOverride = s.sourceTitleOverride,
                sourceOptionIdOverride = s.sourceOptionIdOverride,
                autoPlay = demoPlaying
            )
            return
        }
        if (current?.source == TrackSource.YANDEX && !s.isCollectionPlayback) {
            onWaveFeedback(
                s.activeWave.stationId,
                s.radioSessionId,
                s.batchId,
                skipFeedbackType,
                current.id,
                (s.positionMs / 1000.0)
            )
        }
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
        } else if (s.queue.size > 1) {
            mc.seekToDefaultPosition(0)
        }
        mc.play()
    }

    fun previous() {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (s.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        val current = s.currentTrack
        if (current?.source == TrackSource.DEMO) {
            val prevIdx = if (s.currentIndex <= 0) s.queue.lastIndex else s.currentIndex - 1
            setQueueAndPlay(
                tracks = s.queue,
                startIndex = prevIdx,
                wave = s.activeWave,
                customWave = s.activeCustomWave,
                sourceTitleOverride = s.sourceTitleOverride,
                sourceOptionIdOverride = s.sourceOptionIdOverride,
                autoPlay = demoPlaying
            )
            return
        }
        val mc = controller ?: return
        if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
            mc.play()
        } else {
            seekTo(0L)
        }
    }

    /**
     * Single source of truth for liked state so switching between Favorites, Offline, and Wave
     * never forgets that a track is already liked.
     */
    fun syncLikedIds(likedIds: Set<String>) {
        likedIdsSnapshot = likedIds
        val s = _state.value
        val updatedQueue = s.queue.map { it.copy(isLiked = it.id in likedIds) }
        val updatedCurrent = s.currentTrack?.let { it.copy(isLiked = it.id in likedIds) }
        _state.value = s.copy(queue = updatedQueue, currentTrack = updatedCurrent)
    }

    fun updateTrackLikeState(trackId: String, liked: Boolean) {
        likedIdsSnapshot = if (liked) likedIdsSnapshot + trackId else likedIdsSnapshot - trackId
        val s = _state.value
        val updatedQueue = s.queue.map { if (it.id == trackId) it.copy(isLiked = liked) else it }
        val updatedCurrent = s.currentTrack?.let { if (it.id == trackId) it.copy(isLiked = liked) else it }
        _state.value = s.copy(queue = updatedQueue, currentTrack = updatedCurrent)
    }

    fun updateCachedFlags(cachedIds: Set<String>) {
        val s = _state.value
        val updatedQueue = s.queue.map {
            if (it.source == TrackSource.YANDEX) it.copy(isCached = it.id in cachedIds) else it
        }
        val updatedCurrent = s.currentTrack?.let {
            if (it.source == TrackSource.YANDEX) it.copy(isCached = it.id in cachedIds) else it
        }
        _state.value = s.copy(queue = updatedQueue, currentTrack = updatedCurrent)
    }

    fun stopAndClear() {
        demoPlaying = false
        tickerJob?.cancel()
        controller?.stop()
        controller?.clearMediaItems()
        _state.value = PlaybackState()
    }

    private fun maybePrefetchMoreWave(currentIdx: Int, queue: List<Track>) {
        if (_state.value.isCollectionPlayback) return
        val current = queue.getOrNull(currentIdx) ?: return
        if (current.source != TrackSource.YANDEX) return
        if (prefetchInFlight) return
        if (queue.size - currentIdx > 3) return
        prefetchInFlight = true
        val wave = _state.value.activeWave
        val sessionId = _state.value.radioSessionId
        val playedIds = queue.map { it.id }
        val likedSnapshot = likedIdsSnapshot
        scope.launch {
            val result = runCatching {
                onNeedMoreWaveTracks(wave, sessionId, playedIds, likedSnapshot)
            }
            val (more, newBatch, newSession) = result.getOrElse { Triple(emptyList(), null, sessionId) }
            val existingIds = _state.value.queue.map { it.id }.toSet()
            val unique = more
                .filter { it.id !in existingIds }
                .map { it.withLikedState(likedIdsSnapshot) }
            if (unique.isNotEmpty() && !_state.value.isCollectionPlayback) {
                _state.value = _state.value.copy(
                    queue = _state.value.queue + unique,
                    batchId = newBatch ?: _state.value.batchId,
                    radioSessionId = newSession ?: _state.value.radioSessionId
                )
                controller?.addMediaItems(unique.map { it.toMediaItem() })
            } else if (more.isEmpty() && !_state.value.isCollectionPlayback && !isNetworkAvailable()) {
                val hasCachedAhead = _state.value.queue
                    .drop((_state.value.currentIndex + 1).coerceAtLeast(0))
                    .any { cacheManager.isTrackCached(it) }
                if (!hasCachedAhead) {
                    val offlineUnique = cacheManager.offlineTracks.value
                        .filter { it.id !in existingIds }
                        .map { it.withLikedState(likedIdsSnapshot) }
                        .shuffled()
                    if (offlineUnique.isNotEmpty()) {
                        _state.value = _state.value.copy(queue = _state.value.queue + offlineUnique)
                        controller?.addMediaItems(offlineUnique.map { it.toMediaItem() })
                    }
                }
            }
            prefetchInFlight = false
        }
    }

    private fun updateTicker() {
        tickerJob?.cancel()
        if (!_state.value.isPlaying) return
        tickerJob = scope.launch {
            while (isActive) {
                val cur = _state.value
                if (cur.currentTrack?.source == TrackSource.DEMO) {
                    if (demoPlaying) {
                        val delta = (65f * cur.playbackSpeed).roundToLong().coerceAtLeast(20L)
                        val nextPos = cur.positionMs + delta
                        if (cur.durationMs > 0L && nextPos >= cur.durationMs) {
                            next()
                        } else {
                            _state.value = cur.copy(positionMs = nextPos)
                        }
                    }
                } else {
                    val mc = controller
                    if (mc != null && mc.isPlaying) {
                        _state.value = cur.copy(
                            positionMs = mc.currentPosition.coerceAtLeast(0L),
                            durationMs = mc.duration.takeIf { it > 0 } ?: cur.durationMs
                        )
                    }
                }
                delay(65L)
            }
        }
    }

    private fun Track.withLikedState(ids: Set<String>): Track =
        if (ids.isEmpty()) this else copy(isLiked = isLiked || id in ids)

    private fun Track.toMediaItem(): MediaItem {
        val uri = when {
            !localUri.isNullOrBlank() -> Uri.parse(localUri)
            else -> PlaybackService.trackUri(id)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(albumTitle)
            .apply {
                coverUrl(600)?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setCustomCacheKey(cacheKey)
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        tickerJob?.cancel()
        controller?.release()
        controller = null
    }
}
