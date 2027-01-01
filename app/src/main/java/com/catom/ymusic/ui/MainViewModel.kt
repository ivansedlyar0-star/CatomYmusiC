package com.catom.ymusic.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.catom.ymusic.CatomApp
import com.catom.ymusic.data.api.AccentPreset
import com.catom.ymusic.data.api.AlbumPageData
import com.catom.ymusic.data.api.ArtistPageData
import com.catom.ymusic.data.api.AudioQuality
import com.catom.ymusic.data.api.DesignStyle
import com.catom.ymusic.data.api.FavoritesViewMode
import com.catom.ymusic.data.api.GlobalSearchResults
import com.catom.ymusic.data.api.HapticStrength
import com.catom.ymusic.data.api.ThemeMode
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackMood
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.data.api.UserAccount
import com.catom.ymusic.data.api.WavePreset
import com.catom.ymusic.data.cache.YandexCacheStatus
import com.catom.ymusic.data.demo.SampleCatalog
import com.catom.ymusic.data.prefs.EqPreset
import com.catom.ymusic.ui.components.MainTab
import com.catom.ymusic.ui.screens.BulkDownloadState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

sealed interface DetailRoute {
    data class Artist(val artistId: Long, val name: String = "") : DetailRoute
    data class Album(val albumId: Long, val title: String = "") : DetailRoute
}

data class MainUiState(
    val showAuthScreen: Boolean = true,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val account: UserAccount? = null,
    val selectedTab: MainTab = MainTab.WAVE,
    val islandExpanded: Boolean = false,
    val isSearchOpen: Boolean = false,
    val isSoundLabOpen: Boolean = false,
    val detailStack: List<DetailRoute> = emptyList(),
    val pendingWaveOptionId: String = "preset:${WavePreset.MY_WAVE.id}",
    val isWaveLoading: Boolean = false,
    val isLikesLoading: Boolean = false,
    val isMoodBoostLoading: Boolean = false,
    val likedTracks: List<Track> = emptyList(),
    val favoriteMoodIds: Map<TrackMood, Set<String>> = emptyMap(),
    val localTracks: List<Track> = emptyList(),
    val downloadingIds: Set<String> = emptySet(),
    val bulkDownload: BulkDownloadState = BulkDownloadState(),
    val yandexCacheStatus: YandexCacheStatus = YandexCacheStatus(false, false, "")
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as CatomApp
    val settings = app.settingsStore.state
    val playback = app.playbackController.state
    val soundLab = app.soundLabState
    val eqBandsInfo = app.equalizerManager.bands
    val eqAttached = app.equalizerManager.isAttached
    val cacheUsageBytes = app.audioCacheManager.cacheUsageBytes
    val cachedIds = app.audioCacheManager.cachedTrackIds
    val offlineTracks = app.audioCacheManager.offlineTracks
    val haptics = app.hapticsEngine

    private var bulkDownloadJob: Job? = null
    private val recentWaveIds = ArrayDeque<String>()
    private val moodFetchInFlight = HashSet<TrackMood>()
    private val lyricsCache = HashMap<String, com.catom.ymusic.data.api.TrackLyrics>()
    private val _ui = MutableStateFlow(MainUiState())
    val ui: StateFlow<MainUiState> = _ui.asStateFlow()

    init {
        app.playbackController.connect()
        val ymStatus = app.localLibraryScanner.inspectYandexMusicCache()
        val existingToken = app.tokenStorage.getToken()
        val existingAccount = app.tokenStorage.getAccount()
        val lastSourceId = settings.value.lastPlaybackSourceId
        val lastPreset = resolveLastPreset(lastSourceId)

        when {
            !existingToken.isNullOrBlank() -> {
                val cachedLikes = app.audioCacheManager.loadCachedLikedTracks()
                if (cachedLikes.isNotEmpty()) {
                    app.playbackController.syncLikedIds(cachedLikes.map { it.id }.toSet())
                }
                _ui.value = MainUiState(
                    showAuthScreen = false,
                    account = existingAccount,
                    pendingWaveOptionId = lastSourceId,
                    likedTracks = cachedLikes,
                    yandexCacheStatus = ymStatus
                )
                refreshAccountAndData(lastSourceId)
            }
            settings.value.demoMode -> {
                val demoLikes = SampleCatalog.tracks.filter { it.isLiked }
                app.playbackController.syncLikedIds(demoLikes.map { it.id }.toSet())
                _ui.value = MainUiState(
                    showAuthScreen = false,
                    account = null,
                    pendingWaveOptionId = lastSourceId,
                    likedTracks = demoLikes,
                    yandexCacheStatus = ymStatus
                )
                if (lastSourceId == SOURCE_FAVORITES && demoLikes.isNotEmpty()) {
                    val idx = settings.value.lastTrackId?.let { id -> demoLikes.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                    app.playbackController.setQueueAndPlay(
                        tracks = demoLikes,
                        startIndex = idx,
                        sourceTitleOverride = TITLE_FAVORITES,
                        sourceOptionIdOverride = SOURCE_FAVORITES,
                        autoPlay = false
                    )
                } else {
                    app.playbackController.setQueueAndPlay(
                        tracks = SampleCatalog.tracksForWave(lastPreset),
                        startIndex = 0,
                        wave = lastPreset,
                        autoPlay = false
                    )
                }
            }
            else -> {
                _ui.value = MainUiState(
                    showAuthScreen = true,
                    pendingWaveOptionId = lastSourceId,
                    yandexCacheStatus = ymStatus
                )
            }
        }
        viewModelScope.launch {
            if (settings.value.safTreeUris.isNotEmpty()) {
                val safTracks = app.localLibraryScanner.scanSafFolders(settings.value.safTreeUris)
                mergeLocalTracks(safTracks)
            }
        }
    }

    private fun resolveLastPreset(sourceId: String): WavePreset {
        val presetId = sourceId.removePrefix("preset:").takeIf { sourceId.startsWith("preset:") }
            ?: settings.value.lastWavePresetId
        return WavePreset.entries.find { it.id == presetId } ?: WavePreset.MY_WAVE
    }

    private fun recordRecentWaveIds(tracks: List<Track>) {
        tracks.forEach { t ->
            recentWaveIds.remove(t.id)
            recentWaveIds.addLast(t.id)
        }
        while (recentWaveIds.size > 180) {
            recentWaveIds.removeFirst()
        }
    }

    fun submitToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) {
            _ui.value = _ui.value.copy(authError = "Токен пуст")
            return
        }
        _ui.value = _ui.value.copy(isAuthLoading = true, authError = null)
        viewModelScope.launch {
            app.tokenStorage.saveToken(clean)
            runCatching {
                app.yandexApi.getAccountStatus()
            }.onSuccess { acc ->
                app.tokenStorage.saveAccount(acc)
                app.settingsStore.setDemoMode(false)
                val lastPreset = WavePreset.entries.find { it.id == settings.value.lastWavePresetId }
                    ?: WavePreset.MY_WAVE
                _ui.value = _ui.value.copy(
                    isAuthLoading = false,
                    authError = null,
                    showAuthScreen = false,
                    account = acc,
                    pendingWaveOptionId = "preset:${lastPreset.id}",
                    selectedTab = MainTab.WAVE
                )
                loadLikedTracks(acc.uid)
                loadWave(lastPreset, autoPlay = false)
            }.onFailure { err ->
                app.tokenStorage.clear()
                _ui.value = _ui.value.copy(
                    isAuthLoading = false,
                    authError = "Не удалось войти: ${err.message ?: "проверьте токен и сеть"}"
                )
            }
        }
    }

    fun enterPreviewMode() {
        app.settingsStore.setDemoMode(true)
        val lastPreset = WavePreset.entries.find { it.id == settings.value.lastWavePresetId }
            ?: WavePreset.MY_WAVE
        val demoLikes = SampleCatalog.tracks.filter { it.isLiked }
        app.playbackController.syncLikedIds(demoLikes.map { it.id }.toSet())
        _ui.value = _ui.value.copy(
            showAuthScreen = false,
            authError = null,
            selectedTab = MainTab.WAVE,
            pendingWaveOptionId = "preset:${lastPreset.id}",
            likedTracks = demoLikes
        )
        app.playbackController.setQueueAndPlay(
            tracks = SampleCatalog.tracksForWave(lastPreset),
            startIndex = 0,
            wave = lastPreset,
            autoPlay = false
        )
    }

    fun openAuth() {
        _ui.value = _ui.value.copy(showAuthScreen = true, islandExpanded = false, authError = null)
    }

    fun dismissAuthError() {
        _ui.value = _ui.value.copy(authError = null)
    }

    fun signOut() {
        cancelDownloadAll()
        app.tokenStorage.clear()
        app.settingsStore.setDemoMode(false)
        app.playbackController.syncLikedIds(emptySet())
        app.playbackController.stopAndClear()
        _ui.value = _ui.value.copy(
            showAuthScreen = true,
            account = null,
            likedTracks = emptyList(),
            islandExpanded = false,
            isSearchOpen = false,
            detailStack = emptyList(),
            selectedTab = MainTab.WAVE
        )
    }

    fun selectTab(tab: MainTab) {
        if (_ui.value.islandExpanded) {
            setIslandExpanded(false)
        }
        _ui.value = _ui.value.copy(
            selectedTab = tab,
            isSearchOpen = false,
            isSoundLabOpen = false,
            detailStack = emptyList()
        )
    }

    fun openSearch() {
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            isSoundLabOpen = false,
            isSearchOpen = true
        )
    }

    fun closeSearch() {
        _ui.value = _ui.value.copy(isSearchOpen = false)
    }

    fun openSoundLab() {
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            isSearchOpen = false,
            isSoundLabOpen = true
        )
    }

    fun closeSoundLab() {
        _ui.value = _ui.value.copy(isSoundLabOpen = false)
    }

    fun openArtist(artistId: Long, name: String = "") {
        if (artistId <= 0L) return
        val top = _ui.value.detailStack.lastOrNull()
        if (top is DetailRoute.Artist && top.artistId == artistId) return
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            detailStack = _ui.value.detailStack + DetailRoute.Artist(artistId, name)
        )
    }

    fun openAlbum(albumId: Long, title: String = "") {
        if (albumId <= 0L) return
        val top = _ui.value.detailStack.lastOrNull()
        if (top is DetailRoute.Album && top.albumId == albumId) return
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            detailStack = _ui.value.detailStack + DetailRoute.Album(albumId, title)
        )
    }

    fun openCurrentTrackAlbum() {
        val track = playback.value.currentTrack ?: return
        if (track.source != TrackSource.YANDEX) return
        val existingAlbumId = track.albumId?.toLongOrNull()
        if (existingAlbumId != null && existingAlbumId > 0L) {
            openAlbum(existingAlbumId, track.albumTitle.ifBlank { track.title })
            return
        }
        // Fallback: resolve albumId from track metadata (e.g. offline/cached track)
        if (app.tokenStorage.getToken().isNullOrBlank()) return
        viewModelScope.launch {
            val meta = app.yandexApi.fetchTrackMetadata(listOf(track.id)).firstOrNull()
            val resolvedAlbum = meta?.albumId?.toLongOrNull()
            if (resolvedAlbum != null && resolvedAlbum > 0L) {
                openAlbum(resolvedAlbum, meta.albumTitle.ifBlank { track.title })
            } else {
                openCurrentTrackArtist()
            }
        }
    }

    fun openCurrentTrackArtist() {
        val track = playback.value.currentTrack ?: return
        if (track.source != TrackSource.YANDEX) return
        val existingArtistId = track.primaryArtistId
        if (existingArtistId != null && existingArtistId > 0L) {
            openArtist(existingArtistId, track.artist.substringBefore(",").trim())
            return
        }
        // Fallback: resolve artistId via search or track metadata (e.g. offline/cached track)
        if (app.tokenStorage.getToken().isNullOrBlank()) return
        val primaryName = track.artist.substringBefore(",").trim()
        viewModelScope.launch {
            val meta = app.yandexApi.fetchTrackMetadata(listOf(track.id)).firstOrNull()
            val metaArtistId = meta?.primaryArtistId
            if (metaArtistId != null && metaArtistId > 0L) {
                openArtist(metaArtistId, primaryName)
                return@launch
            }
            if (primaryName.isNotBlank()) {
                val found = runCatching { app.yandexApi.searchAll(primaryName) }.getOrNull()
                val match = found?.artists?.firstOrNull {
                    it.name.equals(primaryName, ignoreCase = true)
                } ?: found?.artists?.firstOrNull()
                if (match != null) {
                    openArtist(match.id, match.name)
                }
            }
        }
    }

    fun popDetail() {
        val stack = _ui.value.detailStack
        if (stack.isNotEmpty()) {
            _ui.value = _ui.value.copy(detailStack = stack.dropLast(1))
        }
    }

    fun handleBack(): Boolean {
        val cur = _ui.value
        return when {
            cur.islandExpanded -> {
                setIslandExpanded(false)
                true
            }
            cur.detailStack.isNotEmpty() -> {
                popDetail()
                true
            }
            cur.isSoundLabOpen -> {
                closeSoundLab()
                true
            }
            cur.isSearchOpen -> {
                closeSearch()
                true
            }
            else -> false
        }
    }

    suspend fun searchGlobal(query: String): GlobalSearchResults {
        val clean = query.trim()
        if (clean.length < 2) return GlobalSearchResults()
        return if (app.tokenStorage.getToken().isNullOrBlank()) {
            val matched = SampleCatalog.tracks.filter {
                it.title.contains(clean, ignoreCase = true) ||
                    it.artist.contains(clean, ignoreCase = true) ||
                    it.albumTitle.contains(clean, ignoreCase = true)
            }
            GlobalSearchResults(tracks = matched)
        } else {
            runCatching { app.yandexApi.searchAll(clean) }.getOrDefault(GlobalSearchResults())
        }
    }

    suspend fun loadArtistPage(artistId: Long): Result<ArtistPageData> =
        runCatching { app.yandexApi.getArtistBriefInfo(artistId) }

    suspend fun loadAlbumPage(albumId: Long): Result<AlbumPageData> =
        runCatching { app.yandexApi.getAlbumWithTracks(albumId) }

    suspend fun loadTrackLyrics(track: Track): com.catom.ymusic.data.api.TrackLyrics {
        lyricsCache[track.id]?.let { return it }
        if (track.source != TrackSource.YANDEX || app.tokenStorage.getToken().isNullOrBlank()) {
            return com.catom.ymusic.data.api.TrackLyrics()
        }
        val fetched = runCatching { app.yandexApi.getTrackLyrics(track.id) }
            .getOrDefault(com.catom.ymusic.data.api.TrackLyrics())
        if (fetched.lines.isNotEmpty()) {
            lyricsCache[track.id] = fetched
        }
        return fetched
    }

    fun setPendingWave(option: com.catom.ymusic.data.api.WaveOption) {
        _ui.value = _ui.value.copy(pendingWaveOptionId = option.id)
    }

    /**
     * Opens or closes the Dynamic Island.
     * Closing without tapping a wave card MUST NOT switch the active wave!
     */
    fun setIslandExpanded(expanded: Boolean) {
        val current = _ui.value
        val activeId = playback.value.activeWaveOptionId
        _ui.value = current.copy(
            islandExpanded = expanded,
            pendingWaveOptionId = activeId
        )
    }

    /**
     * Explicit wave confirmation triggered ONLY when the user taps a wave card.
     */
    fun confirmWaveSelection(option: com.catom.ymusic.data.api.WaveOption) {
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            pendingWaveOptionId = option.id
        )
        val custom = option.customWave
        if (custom != null) {
            playCustomWave(custom, autoPlay = true)
            return
        }
        val preset = option.preset ?: WavePreset.MY_WAVE
        app.settingsStore.setLastWavePreset(preset)
        if (_ui.value.account == null && app.tokenStorage.getToken().isNullOrBlank()) {
            val demoTracks = SampleCatalog.tracksForWave(preset)
            app.playbackController.setQueueAndPlay(
                tracks = demoTracks,
                startIndex = 0,
                wave = preset,
                customWave = null,
                autoPlay = true
            )
            return
        }
        loadWave(preset, autoPlay = true)
    }

    fun playCustomWave(wave: com.catom.ymusic.data.api.CustomWaveConfig, autoPlay: Boolean = true) {
        app.settingsStore.setLastPlaybackSource("custom:${wave.id}")
        _ui.value = _ui.value.copy(
            islandExpanded = false,
            pendingWaveOptionId = "custom:${wave.id}",
            selectedTab = MainTab.WAVE,
            isWaveLoading = true
        )
        if (_ui.value.account == null && app.tokenStorage.getToken().isNullOrBlank()) {
            val demoTracks = SampleCatalog.tracks.shuffled()
            _ui.value = _ui.value.copy(isWaveLoading = false)
            app.playbackController.setQueueAndPlay(
                tracks = demoTracks,
                startIndex = 0,
                wave = WavePreset.MY_WAVE,
                customWave = wave,
                sourceTitleOverride = null,
                sourceOptionIdOverride = null,
                autoPlay = autoPlay
            )
            return
        }
        viewModelScope.launch {
            runCatching {
                app.yandexApi.startCustomWaveSession(wave)
            }.onSuccess { batch ->
                val cached = app.audioCacheManager.cachedTrackIds.value
                val likedIds = _ui.value.likedTracks.map { it.id }.toSet()
                val enriched = batch.tracks.map {
                    it.copy(
                        isCached = it.id in cached,
                        isLiked = it.isLiked || it.id in likedIds
                    )
                }
                _ui.value = _ui.value.copy(isWaveLoading = false)
                if (enriched.isNotEmpty()) {
                    recordRecentWaveIds(enriched)
                    app.playbackController.setQueueAndPlay(
                        tracks = enriched,
                        startIndex = 0,
                        wave = WavePreset.MY_WAVE,
                        customWave = wave,
                        sourceTitleOverride = null,
                        sourceOptionIdOverride = null,
                        batchId = batch.batchId,
                        radioSessionId = batch.radioSessionId,
                        autoPlay = autoPlay
                    )
                }
            }.onFailure { err ->
                android.util.Log.e("CatomWave", "playCustomWave '${wave.name}' failed: ${err.message}")
                _ui.value = _ui.value.copy(isWaveLoading = false)
                if (!app.isNetworkLikelyAvailable()) {
                    app.switchWaveToOfflineTracks(autoPlay)
                }
            }
        }
    }

    suspend fun searchYandexTracksForWave(query: String): List<Track> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return if (app.tokenStorage.getToken().isNullOrBlank()) {
            SampleCatalog.tracks.filter {
                it.title.contains(clean, ignoreCase = true) ||
                    it.artist.contains(clean, ignoreCase = true)
            }
        } else {
            runCatching { app.yandexApi.searchTracks(clean) }.getOrDefault(emptyList())
        }
    }

    fun saveCustomWave(
        existingId: String?,
        name: String,
        refs: List<com.catom.ymusic.data.api.CustomWaveTrackRef>
    ) {
        val cleanName = name.trim().ifBlank { "Своя волна" }
        if (refs.isEmpty()) return
        viewModelScope.launch {
            // Enrich reference tracks with album genre metadata when signed in
            val enrichedRefs = if (!app.tokenStorage.getToken().isNullOrBlank()) {
                val metaById = app.yandexApi.fetchTrackMetadata(refs.map { it.id }).associateBy { it.id }
                refs.map { r ->
                    val meta = metaById[r.id]
                    r.copy(
                        genre = r.genre.ifBlank { meta?.genre.orEmpty() },
                        albumId = r.albumId ?: meta?.albumId,
                        durationMs = if (r.durationMs > 0L) r.durationMs else meta?.durationMs ?: 0L,
                        coverUri = r.coverUri ?: meta?.coverUri
                    )
                }
            } else refs

            val domGenre = enrichedRefs.map { it.genre.lowercase() }
                .filter { it.isNotBlank() }
                .groupingBy { it }.eachCount()
                .maxByOrNull { it.value }?.key.orEmpty()
            val cyrCount = enrichedRefs.count {
                com.catom.ymusic.data.api.YandexMusicApi.containsCyrillic(it.title) ||
                    com.catom.ymusic.data.api.YandexMusicApi.containsCyrillic(it.artist)
            }
            val instCount = enrichedRefs.count {
                com.catom.ymusic.data.api.YandexMusicApi.looksInstrumental(it.title)
            }
            val avgMs = enrichedRefs.map { it.durationMs }.filter { it > 0L }.average()
            val vibeParts = buildList {
                if (domGenre.isNotBlank()) add(domGenre)
                if (instCount * 2 > enrichedRefs.size) add("без слов")
                else if (cyrCount * 2 > enrichedRefs.size) add("рус.")
                if (!avgMs.isNaN() && avgMs > 0) {
                    val totalSec = (avgMs / 1000).toInt()
                    add("~${totalSec / 60}:${String.format("%02d", totalSec % 60)}")
                }
            }
            val wave = com.catom.ymusic.data.api.CustomWaveConfig(
                id = existingId ?: java.util.UUID.randomUUID().toString(),
                name = cleanName,
                referenceTracks = enrichedRefs,
                detectedGenre = domGenre,
                detectedVibeLabel = vibeParts.joinToString(" · ").ifBlank { "${enrichedRefs.size} этал." },
                createdAtMs = System.currentTimeMillis()
            )
            app.settingsStore.upsertCustomWave(wave)
        }
    }

    fun deleteCustomWave(id: String) {
        app.settingsStore.deleteCustomWave(id)
        if (settings.value.lastPlaybackSourceId == "custom:$id") {
            app.settingsStore.setLastWavePreset(WavePreset.MY_WAVE)
        }
        if (playback.value.activeCustomWave?.id == id) {
            app.playbackController.setQueueAndPlay(
                tracks = playback.value.queue,
                startIndex = playback.value.currentIndex.coerceAtLeast(0),
                wave = WavePreset.MY_WAVE,
                customWave = null,
                sourceTitleOverride = null,
                sourceOptionIdOverride = null,
                autoPlay = playback.value.isPlaying
            )
        }
    }

    private fun refreshAccountAndData(sourceIdToRestore: String) {
        viewModelScope.launch {
            runCatching { app.yandexApi.getAccountStatus() }
                .onSuccess { acc ->
                    app.tokenStorage.saveAccount(acc)
                    _ui.value = _ui.value.copy(account = acc)
                    // Load likes FIRST so likedIds filtering and Favorites restore are both exact
                    val liked = fetchLikedTracksInternal(acc.uid)
                    if (playback.value.currentTrack == null) {
                        restorePlaybackSource(sourceIdToRestore, liked)
                    }
                }
                .onFailure {
                    if (playback.value.currentTrack == null) {
                        restorePlaybackSource(sourceIdToRestore, _ui.value.likedTracks)
                    }
                }
        }
    }

    private fun restorePlaybackSource(sourceId: String, liked: List<Track>) {
        val lastTrackId = settings.value.lastTrackId
        when {
            sourceId == SOURCE_FAVORITES && liked.isNotEmpty() -> {
                val startIdx = lastTrackId?.let { id -> liked.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                app.playbackController.setQueueAndPlay(
                    tracks = liked,
                    startIndex = startIdx,
                    wave = WavePreset.FAVORITE,
                    customWave = null,
                    sourceTitleOverride = TITLE_FAVORITES,
                    sourceOptionIdOverride = SOURCE_FAVORITES,
                    autoPlay = false
                )
            }
            sourceId == SOURCE_OFFLINE -> {
                val ids = HashSet<String>()
                val combined = (offlineTracks.value + _ui.value.localTracks).filter { ids.add(it.id) }
                if (combined.isNotEmpty()) {
                    val startIdx = lastTrackId?.let { id -> combined.indexOfFirst { it.id == id } }?.takeIf { it >= 0 } ?: 0
                    app.playbackController.setQueueAndPlay(
                        tracks = combined,
                        startIndex = startIdx,
                        sourceTitleOverride = TITLE_OFFLINE,
                        sourceOptionIdOverride = SOURCE_OFFLINE,
                        autoPlay = false
                    )
                } else {
                    loadWave(WavePreset.MY_WAVE, autoPlay = false)
                }
            }
            sourceId.startsWith("custom:") -> {
                val customId = sourceId.removePrefix("custom:")
                val custom = settings.value.customWaves.find { it.id == customId }
                if (custom != null) {
                    playCustomWave(custom, autoPlay = false)
                } else {
                    loadWave(WavePreset.MY_WAVE, autoPlay = false)
                }
            }
            else -> {
                loadWave(resolveLastPreset(sourceId), autoPlay = false)
            }
        }
    }

    private fun loadWave(preset: WavePreset, autoPlay: Boolean) {
        if (app.tokenStorage.getToken().isNullOrBlank()) return
        _ui.value = _ui.value.copy(isWaveLoading = true)
        viewModelScope.launch {
            val likedList = _ui.value.likedTracks
            val likedIds = likedList.map { it.id }.toSet()
            runCatching {
                app.yandexApi.startWaveSession(
                    preset = preset,
                    likedIds = likedIds,
                    recentIds = recentWaveIds.toSet()
                )
            }.onSuccess { batch ->
                val cached = app.audioCacheManager.cachedTrackIds.value
                val seen = LinkedHashSet<String>()
                val combined = ArrayList<Track>()
                for (t in batch.tracks) {
                    if (seen.add(t.id)) {
                        combined.add(
                            t.copy(
                                isCached = t.id in cached,
                                isLiked = t.isLiked || t.id in likedIds
                            )
                        )
                    }
                }
                // Yandex sometimes seeds only 1..5 tracks for diversity=favorite — pad smoothly with user likes
                val padLikes = if (preset == WavePreset.FAVORITE && combined.size < 12) {
                    if (likedList.isNotEmpty()) {
                        likedList
                    } else {
                        _ui.value.account?.uid?.let { uid ->
                            runCatching { app.yandexApi.getLikedTracks(uid) }.getOrNull()
                        }.orEmpty()
                    }
                } else {
                    emptyList()
                }
                if (padLikes.isNotEmpty()) {
                    padLikes.shuffled().forEach { fav ->
                        if (combined.size < 40 && seen.add(fav.id)) {
                            combined.add(fav.copy(isCached = fav.id in cached, isLiked = true))
                        }
                    }
                }
                _ui.value = _ui.value.copy(isWaveLoading = false)
                if (combined.isNotEmpty()) {
                    recordRecentWaveIds(combined)
                    app.playbackController.setQueueAndPlay(
                        tracks = combined,
                        startIndex = 0,
                        wave = preset,
                        customWave = null,
                        sourceTitleOverride = null,
                        sourceOptionIdOverride = null,
                        batchId = batch.batchId,
                        radioSessionId = batch.radioSessionId,
                        autoPlay = autoPlay
                    )
                    app.appScope.launch {
                        app.yandexApi.sendWaveFeedback(
                            stationId = preset.stationId,
                            radioSessionId = batch.radioSessionId,
                            batchId = batch.batchId,
                            type = "radioStarted"
                        )
                    }
                }
            }.onFailure { err ->
                android.util.Log.e("CatomWave", "loadWave ${preset.id} failed: ${err.message}")
                val cachedFavs = if (preset == WavePreset.FAVORITE) {
                    _ui.value.likedTracks.filter { it.isCached }.shuffled().take(40)
                } else emptyList()
                _ui.value = _ui.value.copy(isWaveLoading = false)
                if (cachedFavs.isNotEmpty()) {
                    app.playbackController.setQueueAndPlay(
                        tracks = cachedFavs,
                        startIndex = 0,
                        wave = preset,
                        customWave = null,
                        sourceTitleOverride = null,
                        sourceOptionIdOverride = null,
                        autoPlay = autoPlay
                    )
                } else if (!app.isNetworkLikelyAvailable()) {
                    app.switchWaveToOfflineTracks(autoPlay)
                }
            }
        }
    }

    fun refreshLikes() {
        val uid = _ui.value.account?.uid ?: return
        loadLikedTracks(uid)
    }

    private fun loadLikedTracks(uid: Long) {
        viewModelScope.launch {
            fetchLikedTracksInternal(uid)
        }
    }

    private suspend fun fetchLikedTracksInternal(uid: Long): List<Track> {
        _ui.value = _ui.value.copy(isLikesLoading = true)
        return runCatching { app.yandexApi.getLikedTracks(uid) }
            .map { list ->
                val cached = app.audioCacheManager.cachedTrackIds.value
                val enriched = list.map {
                    it.copy(isCached = it.id in cached, isLiked = true)
                }
                val likedIds = enriched.map { it.id }.toSet()
                app.playbackController.syncLikedIds(likedIds)
                app.audioCacheManager.saveCachedLikedTracks(enriched)
                _ui.value = _ui.value.copy(
                    isLikesLoading = false,
                    likedTracks = enriched
                )
                enriched
            }
            .getOrElse {
                _ui.value = _ui.value.copy(isLikesLoading = false)
                _ui.value.likedTracks
            }
    }

    fun loadFavoriteMoodHint(mood: TrackMood) {
        if (mood == TrackMood.ALL || mood.rotorMoodEnergy == null) return
        if (app.tokenStorage.getToken().isNullOrBlank()) return
        if (mood in _ui.value.favoriteMoodIds || !moodFetchInFlight.add(mood)) return
        _ui.value = _ui.value.copy(isMoodBoostLoading = true)
        viewModelScope.launch {
            val fetched = runCatching {
                app.yandexApi.fetchFavoriteMoodTrackIds(mood, rounds = 3)
            }.getOrDefault(emptySet())
            moodFetchInFlight.remove(mood)
            val updated = _ui.value.favoriteMoodIds.toMutableMap().apply {
                put(mood, fetched)
            }
            _ui.value = _ui.value.copy(
                favoriteMoodIds = updated,
                isMoodBoostLoading = moodFetchInFlight.isNotEmpty()
            )
        }
    }

    fun togglePlayPause() = app.playbackController.togglePlayPause()
    fun nextTrack() = app.playbackController.next()
    fun previousTrack() = app.playbackController.previous()
    fun seekTo(posMs: Long) = app.playbackController.seekTo(posMs)
    fun toggleShuffle() = app.playbackController.toggleShuffle()

    fun dislikeCurrentTrack() {
        val track = playback.value.currentTrack ?: return
        if (track.source == TrackSource.YANDEX) {
            val uid = _ui.value.account?.uid
            if (uid != null) {
                viewModelScope.launch {
                    app.yandexApi.dislikeTrack(uid, track.id)
                }
            }
        }
        // Remove from liked locally if it was liked
        if (track.isLiked) {
            app.playbackController.updateTrackLikeState(track.id, false)
            _ui.value = _ui.value.copy(
                likedTracks = _ui.value.likedTracks.filterNot { it.id == track.id }
            )
        }
        app.playbackController.next(skipFeedbackType = "dislike")
    }

    fun playFromList(
        tracks: List<Track>,
        index: Int,
        sourceTitle: String = TITLE_FAVORITES,
        sourceOptionId: String = SOURCE_FAVORITES
    ) {
        val likedIds = _ui.value.likedTracks.map { it.id }.toSet()
        app.playbackController.syncLikedIds(likedIds)
        val synced = tracks.map { it.copy(isLiked = it.isLiked || it.id in likedIds) }
        val targetId = synced.getOrNull(index.coerceIn(0, (synced.size - 1).coerceAtLeast(0)))?.id
        app.settingsStore.setLastPlaybackSource(sourceOptionId, targetId)
        app.playbackController.setQueueAndPlay(
            tracks = synced,
            startIndex = index,
            customWave = null,
            sourceTitleOverride = sourceTitle,
            sourceOptionIdOverride = sourceOptionId,
            batchId = null,
            radioSessionId = null,
            autoPlay = true
        )
        _ui.value = _ui.value.copy(
            selectedTab = MainTab.WAVE,
            islandExpanded = false,
            isSearchOpen = false,
            detailStack = emptyList(),
            pendingWaveOptionId = sourceOptionId
        )
    }

    fun toggleCurrentLike() {
        val track = playback.value.currentTrack ?: return
        toggleLike(track)
    }

    fun toggleLike(track: Track) {
        val newLiked = !track.isLiked
        app.playbackController.updateTrackLikeState(track.id, newLiked)

        val updatedLikes = if (newLiked) {
            val added = track.copy(isLiked = true)
            if (_ui.value.likedTracks.any { it.id == track.id }) {
                _ui.value.likedTracks.map { if (it.id == track.id) added else it }
            } else {
                listOf(added) + _ui.value.likedTracks
            }
        } else {
            _ui.value.likedTracks.filterNot { it.id == track.id }
        }
        app.playbackController.syncLikedIds(updatedLikes.map { it.id }.toSet())
        _ui.value = _ui.value.copy(likedTracks = updatedLikes)
        if (!app.tokenStorage.getToken().isNullOrBlank()) {
            app.appScope.launch { app.audioCacheManager.saveCachedLikedTracks(updatedLikes) }
        }

        if (track.source == TrackSource.YANDEX) {
            val uid = _ui.value.account?.uid ?: return
            val pb = playback.value
            viewModelScope.launch {
                runCatching {
                    if (newLiked) {
                        app.yandexApi.likeTrack(uid, track.id)
                        if (!pb.isCollectionPlayback) {
                            app.yandexApi.sendWaveFeedback(
                                stationId = pb.activeWave.stationId,
                                radioSessionId = pb.radioSessionId,
                                batchId = pb.batchId,
                                type = "like",
                                trackId = track.id
                            )
                        }
                    } else {
                        app.yandexApi.unlikeTrack(uid, track.id)
                        if (!pb.isCollectionPlayback) {
                            app.yandexApi.sendWaveFeedback(
                                stationId = pb.activeWave.stationId,
                                radioSessionId = pb.radioSessionId,
                                batchId = pb.batchId,
                                type = "unlike",
                                trackId = track.id
                            )
                        }
                    }
                }
            }
        }
    }

    fun downloadTrack(track: Track) {
        if (track.source != TrackSource.YANDEX) return
        if (track.id in _ui.value.downloadingIds) return
        _ui.value = _ui.value.copy(downloadingIds = _ui.value.downloadingIds + track.id)
        viewModelScope.launch {
            app.audioCacheManager.downloadTrack(
                track = track,
                api = app.yandexApi,
                quality = settings.value.audioQuality
            )
            _ui.value = _ui.value.copy(downloadingIds = _ui.value.downloadingIds - track.id)
        }
    }

    fun downloadAllTracks(tracks: List<Track>) {
        if (bulkDownloadJob?.isActive == true) return
        val cached = app.audioCacheManager.cachedTrackIds.value
        val toDownload = tracks.filter {
            it.source == TrackSource.YANDEX && it.id !in cached
        }
        if (toDownload.isEmpty()) return

        _ui.value = _ui.value.copy(
            bulkDownload = BulkDownloadState(active = true, done = 0, total = toDownload.size)
        )
        bulkDownloadJob = viewModelScope.launch {
            val gate = Semaphore(2)
            var doneCount = 0
            try {
                toDownload.map { track ->
                    async {
                        gate.withPermit {
                            _ui.value = _ui.value.copy(
                                downloadingIds = _ui.value.downloadingIds + track.id
                            )
                            app.audioCacheManager.downloadTrack(
                                track = track,
                                api = app.yandexApi,
                                quality = settings.value.audioQuality
                            )
                            doneCount++
                            _ui.value = _ui.value.copy(
                                downloadingIds = _ui.value.downloadingIds - track.id,
                                bulkDownload = BulkDownloadState(
                                    active = true,
                                    done = doneCount,
                                    total = toDownload.size
                                )
                            )
                        }
                    }
                }.awaitAll()
            } finally {
                _ui.value = _ui.value.copy(
                    bulkDownload = BulkDownloadState(active = false, done = 0, total = 0)
                )
            }
        }
    }

    fun cancelDownloadAll() {
        bulkDownloadJob?.cancel()
        bulkDownloadJob = null
        _ui.value = _ui.value.copy(
            bulkDownload = BulkDownloadState(),
            downloadingIds = emptySet()
        )
    }

    fun clearCache() {
        viewModelScope.launch { app.audioCacheManager.clearAllCache() }
    }

    fun scanMediaStore() {
        viewModelScope.launch {
            val found = app.localLibraryScanner.scanMediaStoreAudio()
            mergeLocalTracks(found)
        }
    }

    fun addSafFolder(uri: Uri) {
        app.settingsStore.addSafTreeUri(uri.toString())
        viewModelScope.launch {
            val found = app.localLibraryScanner.scanSafFolders(setOf(uri.toString()))
            mergeLocalTracks(found)
        }
    }

    private fun mergeLocalTracks(newTracks: List<Track>) {
        val map = LinkedHashMap<String, Track>()
        _ui.value.localTracks.forEach { map[it.id] = it }
        newTracks.forEach { map[it.id] = it }
        _ui.value = _ui.value.copy(localTracks = map.values.toList())
    }

    // Settings mutations
    fun setDesignStyle(style: DesignStyle) = app.settingsStore.setDesignStyle(style)
    fun setThemeMode(mode: ThemeMode) = app.settingsStore.setThemeMode(mode)
    fun setDynamicColor(enabled: Boolean) = app.settingsStore.setDynamicColor(enabled)
    fun setAccentPreset(accent: AccentPreset) = app.settingsStore.setAccentPreset(accent)
    fun setVinylMode(enabled: Boolean) = app.settingsStore.setVinylMode(enabled)
    fun setRevolverVisibleCount(count: Int) = app.settingsStore.setRevolverVisibleCount(count)
    fun setRevolverArc(arc: Float) = app.settingsStore.setRevolverArc(arc)
    fun setRevolverDensity(density: Float) = app.settingsStore.setRevolverDensity(density)
    fun setRevolverSpeed(speed: Float) = app.settingsStore.setRevolverSpeed(speed)
    fun setRevolverGlide(glide: Float) = app.settingsStore.setRevolverGlide(glide)
    fun setRevolver3dMode(mode: com.catom.ymusic.data.api.Revolver3dMode) = app.settingsStore.setRevolver3dMode(mode)
    fun setWaveSetMode(mode: com.catom.ymusic.data.api.WaveSetMode) = app.settingsStore.setWaveSetMode(mode)
    fun setIslandAutoCutout(auto: Boolean) = app.settingsStore.setIslandAutoCutout(auto)
    fun setIslandOffsetYDp(offset: Float) = app.settingsStore.setIslandOffsetYDp(offset)
    fun setIslandWidthDp(width: Float) = app.settingsStore.setIslandWidthDp(width)
    fun setIslandHeightDp(height: Float) = app.settingsStore.setIslandHeightDp(height)
    fun setHideStatusBar(hide: Boolean) = app.settingsStore.setHideStatusBar(hide)
    fun resetIslandGeometry() = app.settingsStore.resetIslandGeometry()
    fun setFavoritesViewMode(mode: FavoritesViewMode) = app.settingsStore.setFavoritesViewMode(mode)
    fun setEqEnabled(enabled: Boolean) = app.settingsStore.setEqEnabled(enabled)
    fun applyEqPreset(preset: EqPreset) = app.settingsStore.applyEqPreset(preset)
    fun setEqBand(idx: Int, value: Float) = app.settingsStore.setEqBand(idx, value)
    fun setBassBoost(value: Float) = app.settingsStore.setBassBoost(value)
    fun setHapticsRevolver(enabled: Boolean) = app.settingsStore.setHapticsRevolver(enabled)
    fun setHapticsDock(enabled: Boolean) = app.settingsStore.setHapticsDock(enabled)
    fun setHapticStrength(strength: HapticStrength) = app.settingsStore.setHapticStrength(strength)
    fun setAudioQuality(quality: AudioQuality) = app.settingsStore.setAudioQuality(quality)
    fun setCacheLimitMb(limitMb: Int) = app.settingsStore.setCacheLimitMb(limitMb)
    fun setLyricsTextScale(scale: Float) = app.settingsStore.setLyricsTextScale(scale)
    fun setLyricsOffsetMs(offsetMs: Long) = app.settingsStore.setLyricsOffsetMs(offsetMs)
    fun applySoundLabPreset(preset: com.catom.ymusic.playback.SoundLabPreset) = app.applySoundLabPreset(preset)
    fun updateSoundLab(transform: (com.catom.ymusic.playback.SoundLabConfig) -> com.catom.ymusic.playback.SoundLabConfig) =
        app.updateSoundLab(transform)
    fun resetSoundLab() = app.resetSoundLab()
    fun setSoundLabPersist(persist: Boolean) = app.setSoundLabPersist(persist)

    companion object {
        const val SOURCE_FAVORITES = "collection:favorites"
        const val SOURCE_OFFLINE = "collection:offline"
        const val TITLE_FAVORITES = "Любимые треки"
        const val TITLE_OFFLINE = "Офлайн и файлы"
    }
}
