package com.catom.ymusic.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.catom.ymusic.CatomApp
import com.catom.ymusic.MainActivity
import kotlinx.coroutines.runBlocking
import java.io.IOException

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private lateinit var player: ExoPlayer

    override fun onCreate() {
        super.onCreate()
        val app = application as CatomApp

        val httpFactory = OkHttpDataSource.Factory(app.yandexApi.httpClient)
        val upstreamFactory = DefaultDataSource.Factory(this, httpFactory)

        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(app.audioCacheManager.simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val resolvingFactory = ResolvingDataSource.Factory(
            cacheDataSourceFactory,
            object : ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                    val uri = dataSpec.uri
                    if (uri.scheme == SCHEME_CATOM && uri.host == "track") {
                        val trackId = uri.lastPathSegment
                            ?: throw IOException("Missing track id in $uri")

                        // Prefer explicitly downloaded offline file if present.
                        val offline = app.audioCacheManager.getOfflineFile(trackId)
                        if (offline.exists() && offline.length() > 16_384L) {
                            return dataSpec.buildUpon()
                                .setUri(Uri.fromFile(offline))
                                .setKey("ym_track_$trackId")
                                .build()
                        }

                        // If already cached inside SimpleCache, keep the key so it plays offline.
                        val key = "ym_track_$trackId"
                        val cachedBytes = runCatching {
                            app.audioCacheManager.simpleCache.getCachedBytes(key, 0L, Long.MAX_VALUE)
                        }.getOrDefault(0L)
                        if (cachedBytes > 64_000L && !app.isNetworkLikelyAvailable()) {
                            return dataSpec.buildUpon().setKey(key).build()
                        }

                        val quality = app.settingsStore.state.value.audioQuality
                        val directUrl = runBlocking {
                            app.yandexApi.getDirectStreamUrl(trackId, quality)
                        }
                        return dataSpec.buildUpon()
                            .setUri(Uri.parse(directUrl))
                            .setKey(key)
                            .build()
                    }
                    return dataSpec
                }
            }
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setAudioProcessorChain(SoundLabAudioProcessorChain(app.soundLabProcessor))
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(false)
                .build()
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val sl = app.soundLabState.value
        player.playbackParameters = PlaybackParameters(sl.speed, sl.effectivePitch)

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                app.equalizerManager.attachToSession(audioSessionId, app.settingsStore.state.value)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.audioSessionId > 0) {
                    app.equalizerManager.attachToSession(
                        player.audioSessionId,
                        app.settingsStore.state.value
                    )
                }
            }
        })

        if (player.audioSessionId > 0) {
            app.equalizerManager.attachToSession(player.audioSessionId, app.settingsStore.state.value)
        }

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val SCHEME_CATOM = "catom"
        fun trackUri(trackId: String): Uri = Uri.parse("$SCHEME_CATOM://track/$trackId")
    }
}
