package com.catom.ymusic

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.catom.ymusic.data.api.YandexMusicApi
import com.catom.ymusic.data.auth.TokenStorage
import com.catom.ymusic.data.cache.AudioCacheManager
import com.catom.ymusic.data.cache.LocalLibraryScanner
import com.catom.ymusic.data.prefs.SettingsStore
import com.catom.ymusic.playback.EqualizerManager
import com.catom.ymusic.playback.PlaybackController
import com.catom.ymusic.playback.SoundLabAudioProcessor
import com.catom.ymusic.playback.SoundLabConfig
import com.catom.ymusic.playback.SoundLabPreset
import com.catom.ymusic.ui.haptics.HapticsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CatomApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var tokenStorage: TokenStorage
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var yandexApi: YandexMusicApi
        private set
    lateinit var audioCacheManager: AudioCacheManager
        private set
    lateinit var localLibraryScanner: LocalLibraryScanner
        private set
    lateinit var equalizerManager: EqualizerManager
        private set
    lateinit var soundLabProcessor: SoundLabAudioProcessor
        private set
    lateinit var hapticsEngine: HapticsEngine
        private set
    lateinit var playbackController: PlaybackController
        private set

    private val _soundLabState = MutableStateFlow(SoundLabConfig())
    val soundLabState: StateFlow<SoundLabConfig> = _soundLabState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        tokenStorage = TokenStorage(this)
        settingsStore = SettingsStore(this)
        yandexApi = YandexMusicApi { tokenStorage.getToken() }
        audioCacheManager = AudioCacheManager(
            context = this,
            initialMaxSizeMb = settingsStore.state.value.cacheLimitMb
        )
        localLibraryScanner = LocalLibraryScanner(this)
        equalizerManager = EqualizerManager()
        soundLabProcessor = SoundLabAudioProcessor()
        hapticsEngine = HapticsEngine(this) { settingsStore.state.value }
        playbackController = PlaybackController(
            context = this,
            cacheManager = audioCacheManager,
            onNeedMoreWaveTracks = { preset, radioSessionId, playedIds, likedIds ->
                if (tokenStorage.getToken().isNullOrBlank()) {
                    Triple(emptyList(), null, radioSessionId)
                } else {
                    val batch = yandexApi.getMoreWaveTracks(preset, radioSessionId, playedIds, likedIds)
                    Triple(batch.tracks, batch.batchId, batch.radioSessionId)
                }
            },
            onWaveFeedback = { stationId, radioSessionId, batchId, type, trackId, playedSec ->
                if (!tokenStorage.getToken().isNullOrBlank()) {
                    appScope.launch {
                        yandexApi.sendWaveFeedback(stationId, radioSessionId, batchId, type, trackId, playedSec)
                    }
                }
            },
            onCurrentTrackChanged = { trackId ->
                settingsStore.setLastTrackId(trackId)
            },
            isNetworkAvailable = { isNetworkLikelyAvailable() },
            onSwitchWaveToOffline = { autoPlay -> switchWaveToOfflineTracks(autoPlay) }
        )

        registerWaveOfflineFallbackCallback()

        val initialSettings = settingsStore.state.value
        val initialSoundLab = if (initialSettings.soundLabPersist) {
            initialSettings.soundLabSavedConfig
        } else {
            SoundLabConfig()
        }
        applySoundLabInternal(initialSoundLab, persist = false)

        appScope.launch {
            settingsStore.state.collect { settings ->
                audioCacheManager.updateLimitMb(settings.cacheLimitMb)
                equalizerManager.applySettings(settings)
            }
        }

        appScope.launch {
            audioCacheManager.cachedTrackIds.collect { cachedIds ->
                playbackController.updateCachedFlags(cachedIds)
            }
        }
    }

    fun switchWaveToOfflineTracks(autoPlay: Boolean): Boolean {
        val offline = audioCacheManager.offlineTracks.value
        if (offline.isEmpty()) return false
        playbackController.setQueueAndPlay(
            tracks = offline.shuffled(),
            startIndex = 0,
            sourceTitleOverride = "Офлайн",
            sourceOptionIdOverride = "collection:offline",
            autoPlay = autoPlay
        )
        return true
    }

    private fun registerWaveOfflineFallbackCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: android.net.Network) {
                    appScope.launch(Dispatchers.Main) {
                        if (isNetworkLikelyAvailable()) return@launch
                        val pb = playbackController.state.value
                        val cur = pb.currentTrack ?: return@launch
                        if (!pb.isCollectionPlayback && cur.source == com.catom.ymusic.data.api.TrackSource.YANDEX) {
                            if (!audioCacheManager.isTrackCached(cur)) {
                                switchWaveToOfflineTracks(autoPlay = pb.isPlaying || pb.isBuffering)
                            }
                        }
                    }
                }
            })
        }
    }

    fun updateSoundLab(transform: (SoundLabConfig) -> SoundLabConfig) {
        val raw = transform(_soundLabState.value)
        val matched = SoundLabPreset.BUILT_IN.firstOrNull { raw.matchesPreset(it) }?.id ?: "custom"
        applySoundLabInternal(raw.copy(activePresetId = matched), persist = settingsStore.state.value.soundLabPersist)
    }

    fun applySoundLabPreset(preset: SoundLabPreset) {
        applySoundLabInternal(
            preset.config.copy(activePresetId = preset.id),
            persist = settingsStore.state.value.soundLabPersist
        )
    }

    fun resetSoundLab() {
        applySoundLabInternal(SoundLabConfig(), persist = settingsStore.state.value.soundLabPersist)
    }

    fun setSoundLabPersist(persist: Boolean) {
        settingsStore.setSoundLabPersist(persist)
        if (persist) {
            settingsStore.setSoundLabSavedConfig(_soundLabState.value)
        }
    }

    private fun applySoundLabInternal(config: SoundLabConfig, persist: Boolean) {
        _soundLabState.value = config
        soundLabProcessor.updateConfig(config)
        playbackController.setSpeedAndPitch(config.speed, config.effectivePitch)
        if (persist) {
            settingsStore.setSoundLabSavedConfig(config)
        }
    }

    fun isNetworkLikelyAvailable(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
