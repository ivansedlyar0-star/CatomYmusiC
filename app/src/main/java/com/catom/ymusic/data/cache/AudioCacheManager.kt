package com.catom.ymusic.data.cache

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.SimpleCache
import com.catom.ymusic.data.api.AudioQuality
import com.catom.ymusic.data.api.SavedTrackMeta
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.data.api.YandexMusicApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.TreeSet

@OptIn(UnstableApi::class)
class AudioCacheManager(
    context: Context,
    initialMaxSizeMb: Int
) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.filesDir, "audio_stream_cache").apply { mkdirs() }
    private val offlineDir = File(appContext.filesDir, "offline_tracks").apply { mkdirs() }
    private val metaFile = File(appContext.filesDir, "offline_meta.json")
    private val likedMetaFile = File(appContext.filesDir, "liked_tracks_cache.json")
    private val dbProvider = StandaloneDatabaseProvider(appContext)
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var maxBytes: Long = limitMbToBytes(initialMaxSizeMb)

    val simpleCache: SimpleCache by lazy {
        SimpleCache(
            cacheDir,
            DynamicLruCacheEvictor { maxBytes },
            dbProvider
        )
    }

    private val _cacheUsageBytes = MutableStateFlow(0L)
    val cacheUsageBytes: StateFlow<Long> = _cacheUsageBytes.asStateFlow()

    private val _cachedTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val cachedTrackIds: StateFlow<Set<String>> = _cachedTrackIds.asStateFlow()

    private val _offlineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>> = _offlineTracks.asStateFlow()

    init {
        refreshStatsSync()
    }

    fun updateLimitMb(limitMb: Int) {
        maxBytes = limitMbToBytes(limitMb)
    }

    private fun limitMbToBytes(limitMb: Int): Long =
        if (limitMb <= UNLIMITED_CACHE_LIMIT_MB) UNLIMITED_BYTES
        else limitMb.coerceAtLeast(128).toLong() * 1024L * 1024L

    fun getOfflineFile(trackId: String): File = File(offlineDir, "${safeName(trackId)}.mp3")

    fun isTrackDownloaded(trackId: String): Boolean {
        val f = getOfflineFile(trackId)
        return f.exists() && f.length() > 16_384L
    }

    fun isTrackCached(track: Track): Boolean {
        if (isTrackDownloaded(track.id)) return true
        return runCatching {
            val cachedBytes = simpleCache.getCachedBytes(track.cacheKey, 0L, Long.MAX_VALUE)
            cachedBytes > 64_000L
        }.getOrDefault(false)
    }

    suspend fun downloadTrack(
        track: Track,
        api: YandexMusicApi,
        quality: AudioQuality
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = getOfflineFile(track.id)
            if (target.exists() && target.length() > 16_384L) {
                recordMeta(track)
                refreshStatsSync()
                return@runCatching target
            }
            val url = api.getDirectStreamUrl(track.id, quality)
            val tmp = File(offlineDir, "${safeName(track.id)}.tmp")
            api.httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val input = resp.body.byteStream()
                FileOutputStream(tmp).use { out -> input.copyTo(out) }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            recordMeta(track)
            refreshStatsSync()
            target
        }
    }

    suspend fun removeOfflineTrack(trackId: String) = withContext(Dispatchers.IO) {
        getOfflineFile(trackId).delete()
        val current = loadMetas().filterNot { it.id == trackId }
        saveMetas(current)
        refreshStatsSync()
    }

    suspend fun refreshStats() = withContext(Dispatchers.IO) {
        refreshStatsSync()
    }

    private fun refreshStatsSync() {
        val streamSize = runCatching { simpleCache.cacheSpace }.getOrDefault(dirSize(cacheDir))
        val offlineSize = dirSize(offlineDir)
        _cacheUsageBytes.value = streamSize + offlineSize

        val metas = loadMetas()
        val downloaded = metas.filter { isTrackDownloaded(it.id) }
        _offlineTracks.value = downloaded.map { meta ->
            Track(
                id = meta.id,
                title = meta.title,
                artist = meta.artist,
                albumTitle = meta.albumTitle,
                durationMs = meta.durationMs,
                coverUri = meta.coverUri,
                localUri = "file://${getOfflineFile(meta.id).absolutePath}",
                isCached = true,
                source = TrackSource.YANDEX
            )
        }
        _cachedTrackIds.value = downloaded.map { it.id }.toSet()
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        runCatching {
            simpleCache.keys.toList().forEach { key ->
                simpleCache.removeResource(key)
            }
        }
        offlineDir.listFiles()?.forEach { it.delete() }
        saveMetas(emptyList())
        refreshStatsSync()
    }

    fun loadCachedLikedTracks(): List<Track> {
        val metas = loadMetaList(likedMetaFile)
        if (metas.isEmpty()) return emptyList()
        val cachedIds = _cachedTrackIds.value
        return metas.map { meta ->
            val downloaded = isTrackDownloaded(meta.id)
            Track(
                id = meta.id,
                title = meta.title,
                artist = meta.artist,
                albumTitle = meta.albumTitle,
                durationMs = meta.durationMs,
                coverUri = meta.coverUri,
                localUri = if (downloaded) "file://${getOfflineFile(meta.id).absolutePath}" else null,
                isCached = downloaded || meta.id in cachedIds,
                isLiked = true,
                source = TrackSource.YANDEX
            )
        }
    }

    suspend fun saveCachedLikedTracks(tracks: List<Track>) = withContext(Dispatchers.IO) {
        val metas = tracks
            .filter { it.source == TrackSource.YANDEX }
            .map { track ->
                SavedTrackMeta(
                    id = track.id,
                    title = track.title,
                    artist = track.artist,
                    albumTitle = track.albumTitle,
                    durationMs = track.durationMs,
                    coverUri = track.coverUri
                )
            }
        saveMetaList(likedMetaFile, metas)
    }

    private fun recordMeta(track: Track) {
        val list = loadMetas().filterNot { it.id == track.id }.toMutableList()
        list.add(
            0,
            SavedTrackMeta(
                id = track.id,
                title = track.title,
                artist = track.artist,
                albumTitle = track.albumTitle,
                durationMs = track.durationMs,
                coverUri = track.coverUri
            )
        )
        saveMetas(list)
    }

    private fun loadMetas(): List<SavedTrackMeta> = loadMetaList(metaFile)

    private fun saveMetas(items: List<SavedTrackMeta>) = saveMetaList(metaFile, items)

    private fun loadMetaList(file: File): List<SavedTrackMeta> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedTrackMeta>>(file.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveMetaList(file: File, items: List<SavedTrackMeta>) {
        runCatching { file.writeText(json.encodeToString(items)) }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun safeName(id: String): String = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    companion object {
        const val UNLIMITED_CACHE_LIMIT_MB = 0
        const val UNLIMITED_BYTES = Long.MAX_VALUE
    }
}

/**
 * Runtime-adjustable LRU evictor for Media3 SimpleCache.
 * When maxBytesProvider() returns UNLIMITED_BYTES (Long.MAX_VALUE), eviction is skipped entirely.
 */
@OptIn(UnstableApi::class)
private class DynamicLruCacheEvictor(
    private val maxBytesProvider: () -> Long
) : CacheEvictor {
    private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
        val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
        if (delta == 0L) lhs.compareTo(rhs) else if (delta < 0L) -1 else 1
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        // No-op; spans are registered via onSpanAdded during initialization
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.add(span)
        currentSize += span.length
        evictCache(cache, 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        leastRecentlyUsed.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val maxBytes = maxBytesProvider()
        if (maxBytes == Long.MAX_VALUE || maxBytes <= 0L) return
        while (currentSize + requiredSpace > maxBytes && leastRecentlyUsed.isNotEmpty()) {
            cache.removeSpan(leastRecentlyUsed.first())
        }
    }
}
