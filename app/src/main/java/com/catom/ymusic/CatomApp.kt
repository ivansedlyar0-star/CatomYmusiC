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
import com.catom.ymusic.ui.haptics.HapticsEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
    lateinit var hapticsEngine: HapticsEngine
        private set
    lateinit var playbackController: PlaybackController
        private set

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
            }
        )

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

    fun isNetworkLikelyAvailable(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
