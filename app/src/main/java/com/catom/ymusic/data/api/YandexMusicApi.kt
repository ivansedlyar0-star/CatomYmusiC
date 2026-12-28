package com.catom.ymusic.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Document
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

class YandexMusicApi(
    private val tokenProvider: () -> String?
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun baseRequest(path: String): Request.Builder {
        val token = tokenProvider()
        val builder = Request.Builder()
            .url("$BASE_URL$path")
            .header("Accept", "application/json")
            .header("Accept-Language", "ru")
            .header("X-Yandex-Music-Client", CLIENT_HEADER)
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "OAuth $token")
        }
        return builder
    }

    private suspend fun executeString(request: Request): String = withContext(Dispatchers.IO) {
        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body.string()
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${body.take(240)}")
            }
            body
        }
    }

    suspend fun getAccountStatus(): UserAccount {
        val raw = executeString(baseRequest("/account/status").get().build())
        val env = json.decodeFromString<ApiEnvelope<AccountStatusDto>>(raw)
        val status = env.result ?: throw IOException(env.error?.message ?: "Empty account status")
        val acc = status.account ?: throw IOException("Account missing in response")
        if (acc.uid <= 0L) {
            throw IOException("Токен не даёт доступа к аккаунту")
        }
        return UserAccount(
            uid = acc.uid,
            login = acc.login,
            displayName = acc.fullName?.takeIf { it.isNotBlank() }
                ?: acc.displayName?.takeIf { it.isNotBlank() }
                ?: acc.login,
            hasPlus = status.plus?.hasPlus == true
        )
    }

    suspend fun getLikedTracks(uid: Long): List<Track> {
        val raw = executeString(baseRequest("/users/$uid/likes/tracks").get().build())
        val env = json.decodeFromString<ApiEnvelope<LikesTracksResultDto>>(raw)
        val ids = env.result?.library?.tracks?.map { it.id }.orEmpty()
        if (ids.isEmpty()) return emptyList()

        // Fetch full metadata in chunks of 100
        val allTracks = ArrayList<Track>(ids.size)
        for (chunk in ids.chunked(100)) {
            val form = FormBody.Builder()
                .add("track-ids", chunk.joinToString(","))
                .add("with-positions", "false")
                .build()
            val tracksRaw = executeString(baseRequest("/tracks").post(form).build())
            val tracksEnv = json.decodeFromString<ApiEnvelope<List<TrackDto>>>(tracksRaw)
            tracksEnv.result.orEmpty()
                .filter { it.available && !isNonMusic(it) }
                .map { dto -> dto.toDomain(liked = true) }
                .let { allTracks.addAll(it) }
        }
        return allTracks
    }

    suspend fun likeTrack(uid: Long, trackId: String) {
        val form = FormBody.Builder().add("track-ids", trackId).build()
        executeString(baseRequest("/users/$uid/likes/tracks/add-multiple").post(form).build())
    }

    suspend fun unlikeTrack(uid: Long, trackId: String) {
        val form = FormBody.Builder().add("track-ids", trackId).build()
        executeString(baseRequest("/users/$uid/likes/tracks/remove").post(form).build())
    }

    suspend fun dislikeTrack(uid: Long, trackId: String) {
        val form = FormBody.Builder().add("track-ids", trackId).build()
        runCatching {
            executeString(baseRequest("/users/$uid/dislikes/tracks/add-multiple").post(form).build())
        }
    }

    data class WaveBatch(
        val tracks: List<Track>,
        val batchId: String?,
        val radioSessionId: String?
    )

    suspend fun applyWaveSettings(preset: WavePreset): Boolean {
        if (preset.stationId != "user:onyourwave") return true
        val payload = RotorSettings2Body(
            moodEnergy = preset.moodEnergy ?: "all",
            diversity = preset.diversity ?: "default",
            language = preset.language ?: "any",
            type = "rotor"
        )
        val body = json.encodeToString(RotorSettings2Body.serializer(), payload)
            .toRequestBody("application/json".toMediaType())
        return runCatching {
            val resp = executeString(baseRequest("/rotor/station/${preset.stationId}/settings3").post(body).build())
            android.util.Log.i("CatomWave", "settings3 ${preset.id} -> ok (${resp.take(60)})")
            true
        }.getOrElse { err ->
            android.util.Log.w("CatomWave", "settings3 ${preset.id} failed: ${err.message}")
            false
        }
    }

    /**
     * Starts a fresh isolated Rotor radio session via POST /rotor/session/new using explicit seeds.
     * For non-FAVORITE waves, pulls multiple batches (plus an alternative sub-genre seed if needed),
     * strips seasonal holiday spam / already-liked / recently played tracks, and interleaves artists.
     */
    suspend fun startWaveSession(
        preset: WavePreset,
        likedIds: Set<String> = emptySet(),
        recentIds: Set<String> = emptySet()
    ): WaveBatch {
        val candidates = buildList {
            add(preset.seeds)
            if (preset.alternativeSeeds.isNotEmpty()) {
                addAll(preset.alternativeSeeds.shuffled().take(2))
            }
            addAll(preset.fallbackSeeds)
        }
        var lastError: Throwable? = null
        var chosenBatch: WaveBatch? = null

        for (seeds in candidates) {
            val res = runCatching {
                openRotorSession(seeds)
            }
            res.onSuccess { batch ->
                if (batch.tracks.isNotEmpty() && chosenBatch == null) {
                    chosenBatch = batch
                }
            }.onFailure { err ->
                lastError = err
                android.util.Log.w("CatomWave", "session/new ${preset.id} seeds=$seeds failed: ${err.message}")
            }
            if (chosenBatch != null) break
        }

        val initial = chosenBatch
        if (initial != null) {
            val rawPool = ArrayList<Track>(initial.tracks)
            val seenIds = rawPool.map { it.id }.toMutableSet()

            // Pull extra batches so filtering out liked/holiday tracks still yields a rich queue
            val targetRaw = if (preset == WavePreset.FAVORITE) 15 else 20
            var rounds = 0
            while (!initial.radioSessionId.isNullOrBlank() && rawPool.size < targetRaw && rounds < 3) {
                rounds++
                val next = fetchSessionTracksRaw(initial.radioSessionId, seenIds.toList())
                if (next.isEmpty()) break
                var added = 0
                next.forEach { t ->
                    if (seenIds.add(t.id)) {
                        rawPool.add(t)
                        added++
                    }
                }
                if (added == 0) break
            }

            var diversified = diversifyWaveTracks(rawPool, preset, likedIds, recentIds)
            // If a genre wave was still mostly seasonal/liked (e.g. December Jazz), mix in an alternative sub-genre
            if (preset != WavePreset.FAVORITE && diversified.size < 6 && preset.alternativeSeeds.isNotEmpty()) {
                for (altSeeds in preset.alternativeSeeds.shuffled().take(2)) {
                    val altBatch = runCatching { openRotorSession(altSeeds) }.getOrNull() ?: continue
                    altBatch.tracks.forEach { t ->
                        if (seenIds.add(t.id)) rawPool.add(t)
                    }
                    if (!altBatch.radioSessionId.isNullOrBlank()) {
                        fetchSessionTracksRaw(altBatch.radioSessionId, seenIds.toList()).forEach { t ->
                            if (seenIds.add(t.id)) rawPool.add(t)
                        }
                    }
                    diversified = diversifyWaveTracks(rawPool, preset, likedIds, recentIds)
                    if (diversified.size >= 8) break
                }
            }

            val droppedHoliday = rawPool.count { isHolidayTrack(it) }
            val droppedLiked = if (preset == WavePreset.FAVORITE) 0 else rawPool.count { it.isLiked || it.id in likedIds }
            val sample = diversified.take(4).joinToString(" | ") { "${it.artist} - ${it.title}" }
            android.util.Log.i(
                "CatomWave",
                "session/new ${preset.id} raw=${rawPool.size} holiday=$droppedHoliday liked=$droppedLiked final=${diversified.size} sample=[$sample]"
            )
            return initial.copy(tracks = diversified)
        }

        // Legacy fallback using JSON settings3 + station tracks
        applyWaveSettings(preset)
        val (legacyTracks, legacyBatch) = getWaveTracksLegacy(preset, null)
        if (legacyTracks.isNotEmpty()) {
            val diversified = diversifyWaveTracks(legacyTracks, preset, likedIds, recentIds)
            val sample = diversified.take(3).joinToString(" | ") { "${it.artist} - ${it.title}" }
            android.util.Log.i(
                "CatomWave",
                "legacy ${preset.id} station=${preset.stationId} count=${diversified.size} sample=[$sample]"
            )
            return WaveBatch(tracks = diversified, batchId = legacyBatch, radioSessionId = null)
        }
        throw lastError ?: IOException("Волна «${preset.title}» не вернула треки")
    }

    suspend fun getMoreWaveTracks(
        preset: WavePreset,
        radioSessionId: String?,
        playedIds: List<String>,
        likedIds: Set<String> = emptySet()
    ): WaveBatch {
        val rawPool = ArrayList<Track>()
        var lastBatchId: String? = null
        val queueTracker = playedIds.toMutableList()
        if (!radioSessionId.isNullOrBlank()) {
            repeat(2) {
                val res = runCatching {
                    val payload = RotorSessionTracksBody(queue = queueTracker.takeLast(30))
                    val body = json.encodeToString(RotorSessionTracksBody.serializer(), payload)
                        .toRequestBody("application/json".toMediaType())
                    val raw = executeString(baseRequest("/rotor/session/$radioSessionId/tracks").post(body).build())
                    val env = json.decodeFromString<ApiEnvelope<RotorSessionResultDto>>(raw)
                    val result = env.result ?: throw IOException(env.error?.message ?: "Empty session tracks")
                    lastBatchId = result.batchId
                    result.sequence.mapNotNull { item ->
                        item.track?.takeIf { it.available && !isNonMusic(it) }?.toDomain(liked = item.liked)
                    }
                }
                res.onSuccess { list ->
                    rawPool.addAll(list)
                    queueTracker.addAll(list.map { it.id })
                }.onFailure { err ->
                    android.util.Log.w("CatomWave", "session/tracks ${preset.id} failed: ${err.message}")
                }
                val filteredNow = diversifyWaveTracks(rawPool, preset, likedIds, playedIds.toSet())
                if (filteredNow.size >= 4) {
                    return WaveBatch(tracks = filteredNow, batchId = lastBatchId, radioSessionId = radioSessionId)
                }
            }
            if (rawPool.isNotEmpty()) {
                val filtered = diversifyWaveTracks(rawPool, preset, likedIds, playedIds.toSet())
                return WaveBatch(tracks = filtered, batchId = lastBatchId, radioSessionId = radioSessionId)
            }
        }
        val (legacyTracks, legacyBatch) = getWaveTracksLegacy(preset, playedIds.lastOrNull())
        return WaveBatch(
            tracks = diversifyWaveTracks(legacyTracks, preset, likedIds, playedIds.toSet()),
            batchId = legacyBatch,
            radioSessionId = radioSessionId
        )
    }

    /**
     * Queries Yandex Rotor's own favorite+moodEnergy feed so mood sorting in Favorites
     * combines Yandex audio embeddings with local genre/title/version heuristics.
     */
    suspend fun fetchFavoriteMoodTrackIds(mood: TrackMood, rounds: Int = 3): Set<String> {
        val moodKey = mood.rotorMoodEnergy ?: return emptySet()
        val seeds = listOf("user:onyourwave", "settingMoodEnergy:$moodKey", "settingDiversity:favorite")
        val session = runCatching { openRotorSession(seeds) }.getOrNull() ?: return emptySet()
        val ids = LinkedHashSet<String>()
        session.tracks.forEach { ids.add(it.id) }
        val sid = session.radioSessionId
        if (!sid.isNullOrBlank()) {
            repeat(rounds) {
                val more = fetchSessionTracksRaw(sid, ids.toList())
                if (more.isEmpty()) return@repeat
                more.forEach { ids.add(it.id) }
            }
        }
        android.util.Log.i("CatomWave", "favMood $moodKey fetched=${ids.size}")
        return ids
    }

    private suspend fun openRotorSession(seeds: List<String>): WaveBatch {
        val payload = RotorSessionNewBody(seeds = seeds, includeTracksInResponse = true)
        val body = json.encodeToString(RotorSessionNewBody.serializer(), payload)
            .toRequestBody("application/json".toMediaType())
        val raw = executeString(baseRequest("/rotor/session/new").post(body).build())
        val env = json.decodeFromString<ApiEnvelope<RotorSessionResultDto>>(raw)
        val session = env.result ?: throw IOException(env.error?.message ?: "Empty session")
        val tracks = session.sequence
            .mapNotNull { item -> item.track?.takeIf { it.available && !isNonMusic(it) }?.toDomain(liked = item.liked) }
        return WaveBatch(tracks = tracks, batchId = session.batchId, radioSessionId = session.radioSessionId)
    }

    private suspend fun fetchSessionTracksRaw(radioSessionId: String, queueIds: List<String>): List<Track> =
        runCatching {
            val payload = RotorSessionTracksBody(queue = queueIds.takeLast(30))
            val body = json.encodeToString(RotorSessionTracksBody.serializer(), payload)
                .toRequestBody("application/json".toMediaType())
            val raw = executeString(baseRequest("/rotor/session/$radioSessionId/tracks").post(body).build())
            val env = json.decodeFromString<ApiEnvelope<RotorSessionResultDto>>(raw)
            env.result?.sequence.orEmpty()
                .mapNotNull { item -> item.track?.takeIf { it.available && !isNonMusic(it) }?.toDomain(liked = item.liked) }
        }.getOrDefault(emptyList())

    /**
     * Builds an experimental vibe-matched radio session from user-selected reference tracks:
     * sends multi-track Rotor seeds (leveraging Yandex's audio embeddings for tempo/vocals/mood),
     * adds genre fallback if needed, and re-ranks returned candidates by genre, language/vocal cues,
     * and duration pacing closeness to the reference profile.
     */
    suspend fun startCustomWaveSession(wave: CustomWaveConfig): WaveBatch {
        val refs = wave.referenceTracks
        if (refs.isEmpty()) throw IOException("Добавьте хотя бы один эталонный трек")

        val refIds = refs.map { it.id }.toSet()
        val refGenres = refs.map { it.genre.lowercase() }.filter { it.isNotBlank() }.toSet()
        val dominantGenre = refs.map { it.genre.lowercase() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }?.key
        val avgDurationMs = refs.map { it.durationMs }.filter { it > 0L }.average().takeIf { !it.isNaN() } ?: 200_000.0
        val cyrillicCount = refs.count { containsCyrillic(it.title) || containsCyrillic(it.artist) }
        val preferCyrillic = cyrillicCount * 2 > refs.size
        val preferInstrumental = refs.count { looksInstrumental(it.title) } * 2 > refs.size

        val multiTrackSeeds = refs.take(4).map { "track:${it.id}" }
        val candidatesSeeds = buildList {
            add(multiTrackSeeds)
            if (refs.size > 1) add(listOf("track:${refs.first().id}"))
            if (!dominantGenre.isNullOrBlank()) add(listOf("genre:$dominantGenre"))
            add(listOf("user:onyourwave"))
        }

        var chosenBatch: WaveBatch? = null
        var lastError: Throwable? = null
        for (seeds in candidatesSeeds) {
            val res = runCatching {
                val payload = RotorSessionNewBody(seeds = seeds, includeTracksInResponse = true)
                val body = json.encodeToString(RotorSessionNewBody.serializer(), payload)
                    .toRequestBody("application/json".toMediaType())
                val raw = executeString(baseRequest("/rotor/session/new").post(body).build())
                val env = json.decodeFromString<ApiEnvelope<RotorSessionResultDto>>(raw)
                val session = env.result ?: throw IOException(env.error?.message ?: "Empty custom session")
                val tracks = session.sequence
                    .mapNotNull { item -> item.track?.takeIf { it.available && !isNonMusic(it) }?.toDomain(liked = item.liked) }
                WaveBatch(tracks, session.batchId, session.radioSessionId)
            }
            res.onSuccess { batch ->
                if (batch.tracks.isNotEmpty() && chosenBatch == null) {
                    chosenBatch = batch
                    android.util.Log.i(
                        "CatomWave",
                        "custom '${wave.name}' seeds=$seeds count=${batch.tracks.size}"
                    )
                }
            }.onFailure { err ->
                lastError = err
                android.util.Log.w("CatomWave", "custom '${wave.name}' seeds=$seeds failed: ${err.message}")
            }
            if (chosenBatch != null) break
        }

        val batch = chosenBatch ?: throw (lastError ?: IOException("Не удалось подобрать похожие треки"))
        // Pull a second small batch immediately when available so similarity ranking has more variety
        val pool = ArrayList<Track>(batch.tracks)
        if (!batch.radioSessionId.isNullOrBlank() && pool.size < 10) {
            runCatching {
                val more = getMoreWaveTracks(
                    WavePreset.MY_WAVE,
                    batch.radioSessionId,
                    pool.map { it.id } + refs.map { it.id }
                )
                val existing = pool.map { it.id }.toSet()
                pool.addAll(more.tracks.filter { it.id !in existing })
            }
        }

        val ranked = pool.sortedByDescending { cand ->
            var score = 0.0
            if (cand.id in refIds) score -= 5.0 // Prefer discovering fresh matching tracks first
            if (refGenres.isNotEmpty() && cand.genre.lowercase() in refGenres) score += 3.0
            val candCyr = containsCyrillic(cand.title) || containsCyrillic(cand.artist)
            if (preferCyrillic && candCyr) score += 1.6
            if (!preferCyrillic && !candCyr && !preferInstrumental) score += 0.8
            if (preferInstrumental && looksInstrumental(cand.title)) score += 2.0
            if (cand.durationMs > 0L) {
                val ratioDiff = kotlin.math.abs(cand.durationMs - avgDurationMs) / avgDurationMs
                score += (1.0 - ratioDiff).coerceIn(0.0, 1.0) * 1.5
            }
            score
        }
        val sample = ranked.take(3).joinToString(" | ") { "${it.artist} - ${it.title}" }
        android.util.Log.i("CatomWave", "custom '${wave.name}' ranked=${ranked.size} sample=[$sample]")
        return batch.copy(tracks = ranked)
    }

    suspend fun fetchTrackMetadata(ids: List<String>): List<Track> {
        if (ids.isEmpty()) return emptyList()
        return runCatching {
            val form = FormBody.Builder()
                .add("track-ids", ids.take(20).joinToString(","))
                .add("with-positions", "false")
                .build()
            val raw = executeString(baseRequest("/tracks").post(form).build())
            val env = json.decodeFromString<ApiEnvelope<List<TrackDto>>>(raw)
            env.result.orEmpty().map { it.toDomain(liked = false) }
        }.getOrDefault(emptyList())
    }

    private suspend fun getWaveTracksLegacy(
        preset: WavePreset,
        queueTrackId: String? = null
    ): Pair<List<Track>, String?> {
        val query = buildString {
            append("/rotor/station/${preset.stationId}/tracks?settings2=true")
            if (!queueTrackId.isNullOrBlank()) {
                append("&queue=$queueTrackId")
            }
        }
        val raw = executeString(baseRequest(query).get().build())
        val env = json.decodeFromString<ApiEnvelope<RotorTracksResultDto>>(raw)
        val result = env.result ?: throw IOException(env.error?.message ?: "Empty wave response")
        val tracks = result.sequence
            .mapNotNull { item -> item.track?.takeIf { it.available && !isNonMusic(it) }?.toDomain(liked = item.liked) }
        return tracks to result.batchId
    }

    suspend fun sendWaveFeedback(
        stationId: String,
        radioSessionId: String?,
        batchId: String?,
        type: String,
        trackId: String? = null,
        totalPlayedSeconds: Double? = null
    ) {
        val ts = Instant.now().toString()
        runCatching {
            if (!radioSessionId.isNullOrBlank()) {
                val payload = RotorSessionFeedbackBody(
                    event = RotorSessionEventDto(
                        type = type,
                        timestamp = ts,
                        trackId = trackId,
                        totalPlayedSeconds = totalPlayedSeconds
                    ),
                    batchId = batchId
                )
                val body = json.encodeToString(RotorSessionFeedbackBody.serializer(), payload)
                    .toRequestBody("application/json".toMediaType())
                executeString(baseRequest("/rotor/session/$radioSessionId/feedback").post(body).build())
            } else {
                val payload = RotorFeedbackBody(
                    type = type,
                    timestamp = ts,
                    trackId = trackId,
                    totalPlayedSeconds = totalPlayedSeconds
                )
                val path = buildString {
                    append("/rotor/station/$stationId/feedback")
                    if (!batchId.isNullOrBlank()) append("?batch-id=$batchId")
                }
                val body = json.encodeToString(RotorFeedbackBody.serializer(), payload)
                    .toRequestBody("application/json".toMediaType())
                executeString(baseRequest(path).post(body).build())
            }
        }
    }

    suspend fun searchTracks(query: String, page: Int = 0): List<Track> {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val raw = executeString(
            baseRequest("/search?text=$encoded&type=track&page=$page").get().build()
        )
        val env = json.decodeFromString<ApiEnvelope<SearchResultDto>>(raw)
        return env.result?.tracks?.results.orEmpty()
            .filter { it.available && !isNonMusic(it) }
            .map { it.toDomain(liked = false) }
    }

    suspend fun searchAll(query: String, page: Int = 0): GlobalSearchResults {
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val raw = executeString(
            baseRequest("/search?text=$encoded&type=all&page=$page").get().build()
        )
        val env = json.decodeFromString<ApiEnvelope<SearchResultDto>>(raw)
        val res = env.result ?: return GlobalSearchResults()
        return GlobalSearchResults(
            tracks = res.tracks?.results.orEmpty()
                .filter { it.available && !isNonMusic(it) }
                .map { it.toDomain(liked = false) },
            artists = res.artists?.results.orEmpty()
                .filter { it.id > 0L && it.name.isNotBlank() }
                .map { it.toSummary() },
            albums = res.albums?.results.orEmpty()
                .filter { it.id > 0L && it.title.isNotBlank() && !isNonMusicAlbum(it) }
                .map { it.toSummary() }
        )
    }

    suspend fun getArtistBriefInfo(artistId: Long): ArtistPageData {
        val raw = executeString(
            baseRequest("/artists/$artistId/brief-info?popular-tracks-count=20&albums-count=20").get().build()
        )
        val env = json.decodeFromString<ApiEnvelope<ArtistBriefInfoDto>>(raw)
        val result = env.result ?: throw IOException(env.error?.message ?: "Артист не найден")
        val artistDto = result.artist ?: throw IOException("Нет данных об артисте")
        val popular = result.popularTracks
            .filter { it.available && !isNonMusic(it) }
            .map { it.toDomain(liked = false) }
        val albums = result.albums
            .filter { it.id > 0L && it.title.isNotBlank() && !isNonMusicAlbum(it) }
            .map { it.toSummary(fallbackArtist = artistDto.name, fallbackArtistId = artistDto.id) }
        val similar = result.similarArtists
            .filter { it.id > 0L && it.name.isNotBlank() }
            .map { it.toSummary() }
        return ArtistPageData(
            artist = artistDto.toSummary(),
            popularTracks = popular,
            albums = albums,
            similarArtists = similar
        )
    }

    suspend fun getAlbumWithTracks(albumId: Long): AlbumPageData {
        val raw = executeString(
            baseRequest("/albums/$albumId/with-tracks").get().build()
        )
        val env = json.decodeFromString<ApiEnvelope<AlbumWithTracksDto>>(raw)
        val dto = env.result ?: throw IOException(env.error?.message ?: "Альбом не найден")
        val artistText = dto.artists.joinToString(", ") { it.name }.ifBlank { "Неизвестный исполнитель" }
        val primaryArtistId = dto.artists.firstOrNull { it.id > 0L }?.id
        val albumSummary = AlbumSummary(
            id = dto.id,
            title = dto.title.ifBlank { "Без названия" },
            artist = artistText,
            primaryArtistId = primaryArtistId,
            coverUri = dto.coverUri,
            genre = dto.genre.orEmpty(),
            year = dto.year,
            trackCount = dto.trackCount ?: dto.volumes.sumOf { it.size }
        )
        val tracks = dto.volumes.flatten()
            .filter { it.available }
            .map { t ->
                val domain = t.toDomain(liked = false)
                domain.copy(
                    albumTitle = domain.albumTitle.ifBlank { albumSummary.title },
                    albumId = domain.albumId ?: albumSummary.id.toString(),
                    primaryArtistId = domain.primaryArtistId ?: primaryArtistId,
                    genre = domain.genre.ifBlank { albumSummary.genre },
                    coverUri = domain.coverUri ?: albumSummary.coverUri
                )
            }
        return AlbumPageData(album = albumSummary, tracks = tracks)
    }

    /**
     * Fetches synchronized LRC lyrics (or plain TEXT fallback) for a track.
     */
    suspend fun getTrackLyrics(trackId: String): TrackLyrics {
        // 1. Try synced LRC
        val lrcRaw = fetchLyricsByFormat(trackId, "LRC")
        if (!lrcRaw.isNullOrBlank()) {
            val parsed = parseLrc(lrcRaw)
            if (parsed.lines.isNotEmpty()) return parsed
        }
        // 2. Fallback to plain TEXT
        val textRaw = fetchLyricsByFormat(trackId, "TEXT")
        if (!textRaw.isNullOrBlank()) {
            val plainLines = textRaw.lines()
                .map { it.trim() }
                .dropWhile { it.isBlank() }
                .dropLastWhile { it.isBlank() }
                .map { LyricLine(timeMs = null, text = it) }
            if (plainLines.isNotEmpty()) {
                return TrackLyrics(lines = plainLines, isSynced = false)
            }
        }
        // 3. Fallback to /tracks/{id}/supplement
        val supp = runCatching {
            val raw = executeString(baseRequest("/tracks/$trackId/supplement").get().build())
            val env = json.decodeFromString<ApiEnvelope<TrackSupplementDto>>(raw)
            env.result?.lyrics?.fullLyrics
        }.getOrNull()
        if (!supp.isNullOrBlank()) {
            val plainLines = supp.lines()
                .map { it.trim() }
                .dropWhile { it.isBlank() }
                .dropLastWhile { it.isBlank() }
                .map { LyricLine(timeMs = null, text = it) }
            if (plainLines.isNotEmpty()) {
                return TrackLyrics(lines = plainLines, isSynced = false)
            }
        }
        return TrackLyrics()
    }

    private suspend fun fetchLyricsByFormat(trackId: String, format: String): String? = runCatching {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val sign = hmacSha256Base64("$trackId$ts", LYRICS_SECRET)
        val encodedSign = java.net.URLEncoder.encode(sign, "UTF-8")
        val path = "/tracks/$trackId/lyrics?format=$format&timeStamp=$ts&sign=$encodedSign"
        val raw = executeString(baseRequest(path).get().build())
        val env = json.decodeFromString<ApiEnvelope<LyricsResultDto>>(raw)
        val url = env.result?.downloadUrl?.takeIf { it.isNotBlank() } ?: return@runCatching null
        executeString(
            Request.Builder()
                .url(url)
                .header("Accept", "text/plain")
                .header("X-Yandex-Music-Client", CLIENT_HEADER)
                .get()
                .build()
        )
    }.getOrNull()

    private fun hmacSha256Base64(message: String, secret: String): String {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(message.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
    }

    private fun parseLrc(raw: String): TrackLyrics {
        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val lines = ArrayList<LyricLine>()
        var hasTimestamp = false
        for (rawLine in raw.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val matches = regex.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip metadata tags like [ar:...], [ti:...]
                if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) {
                    lines.add(LyricLine(timeMs = null, text = trimmed))
                }
                continue
            }
            val lyricText = trimmed.replace(regex, "").trim()
            if (lyricText.isEmpty()) continue
            hasTimestamp = true
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = m.groupValues[3]
                val ms = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                lines.add(LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = lyricText))
            }
        }
        return if (hasTimestamp) {
            TrackLyrics(
                lines = lines.filter { it.timeMs != null }.sortedBy { it.timeMs ?: 0L },
                isSynced = true
            )
        } else {
            TrackLyrics(lines = lines, isSynced = false)
        }
    }

    suspend fun getDirectStreamUrl(trackId: String, quality: AudioQuality): String {
        val raw = executeString(baseRequest("/tracks/$trackId/download-info").get().build())
        val env = json.decodeFromString<ApiEnvelope<List<DownloadInfoDto>>>(raw)
        val options = env.result.orEmpty().filter { !it.preview && it.downloadInfoUrl.isNotBlank() }
        if (options.isEmpty()) {
            throw IOException("Нет доступного аудиопотока для трека $trackId")
        }

        val chosen = options
            .filter { it.codec.equals("mp3", ignoreCase = true) }
            .ifEmpty { options }
            .let { list ->
                val withinLimit = list.filter { it.bitrateInKbps <= quality.maxBitrate }
                if (withinLimit.isNotEmpty()) {
                    withinLimit.maxByOrNull { it.bitrateInKbps }!!
                } else {
                    list.minByOrNull { it.bitrateInKbps }!!
                }
            }

        val xmlRaw = executeString(
            Request.Builder()
                .url(chosen.downloadInfoUrl)
                .header("X-Yandex-Music-Client", CLIENT_HEADER)
                .get()
                .build()
        )
        return buildSignedDirectUrl(xmlRaw)
    }

    private fun buildSignedDirectUrl(xmlRaw: String): String {
        val doc: Document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = false }
            .newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlRaw.toByteArray(Charsets.UTF_8)))

        fun tag(name: String): String =
            doc.getElementsByTagName(name).item(0)?.textContent?.trim().orEmpty()

        val host = tag("host")
        val path = tag("path")
        val ts = tag("ts")
        val s = tag("s")
        if (host.isBlank() || path.isBlank() || ts.isBlank() || s.isBlank()) {
            throw IOException("Некорректный XML download-info")
        }

        val signInput = "$SIGN_SALT${path.removePrefix("/")}$s"
        val sign = md5Hex(signInput)
        return "https://$host/get-mp3/$sign/$ts$path"
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format("%02x", b))
            }
        }
    }

    private fun TrackDto.toDomain(liked: Boolean): Track {
        val album = albums.firstOrNull()
        val artistsText = artists.joinToString(", ") { it.name }.ifBlank { "Неизвестный исполнитель" }
        val primaryArtistId = artists.firstOrNull { it.id > 0L }?.id
        return Track(
            id = id,
            title = title?.takeIf { it.isNotBlank() } ?: "Без названия",
            artist = artistsText,
            version = version.orEmpty(),
            albumTitle = album?.title.orEmpty(),
            albumId = album?.id?.takeIf { it > 0L }?.toString(),
            primaryArtistId = primaryArtistId,
            trackType = type?.lowercase()?.ifBlank { "music" } ?: "music",
            genre = album?.genre.orEmpty(),
            durationMs = durationMs ?: 0L,
            coverUri = coverUri ?: album?.coverUri ?: ogImage,
            isLiked = liked,
            source = TrackSource.YANDEX
        )
    }

    private fun ArtistFullDto.toSummary(): ArtistSummary = ArtistSummary(
        id = id,
        name = name.ifBlank { "Исполнитель" },
        coverUri = cover?.uri ?: ogImage,
        genres = genres,
        trackCount = counts?.tracks ?: 0,
        albumCount = counts?.directAlbums ?: 0,
        likesCount = likesCount ?: 0L
    )

    private fun AlbumDto.toSummary(
        fallbackArtist: String = "",
        fallbackArtistId: Long? = null
    ): AlbumSummary = AlbumSummary(
        id = id,
        title = title.ifBlank { "Альбом" },
        artist = artists.joinToString(", ") { it.name }.ifBlank { fallbackArtist },
        primaryArtistId = artists.firstOrNull { it.id > 0L }?.id ?: fallbackArtistId,
        coverUri = coverUri,
        genre = genre.orEmpty(),
        year = year,
        trackCount = trackCount ?: 0
    )

    companion object {
        const val BASE_URL = "https://api.music.yandex.net"
        const val OAUTH_CLIENT_ID = "23cabbbdc6cd418abb4b39c32c41195d"
        const val OAUTH_AUTHORIZE_URL =
            "https://oauth.yandex.ru/authorize?response_type=token&client_id=$OAUTH_CLIENT_ID&force_confirm=yes"
        private const val CLIENT_HEADER = "YandexMusicAndroid/24023621"
        private const val SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA"
        private const val LYRICS_SECRET = "p93jhgh689SBReK6ghtw62"

        private val HOLIDAY_TOKENS = listOf(
            "christmas", "xmas", "x-mas", "jingle", "santa", "silent night",
            "winter wonderland", "let it snow", "feliz navidad", "white christmas",
            "last christmas", "sleigh", "mistletoe", "rudolph", "frosty the snowman",
            "joy to the world", "merry", "deck the halls", "silver bells", "holy night",
            "carol", "noel", "рождеств", "новогодн", "новый год", "с новым годом",
            "снегуроч", "ёлочк", "елочк", "дед мороз", "jingle bells"
        )

        private val FUN_GENRES = setOf(
            "pop", "dance", "disco", "funk", "reggae", "kpop", "jpop", "eurodance",
            "house", "tropical", "latin", "ska", "europop", "electropop", "synthpop"
        )
        private val ENERGETIC_GENRES = setOf(
            "rock", "allrock", "rusrock", "metal", "classicmetal", "alternativemetal",
            "powermetal", "thrashmetal", "numetal", "hardcore", "punk", "poppunk",
            "hardrock", "electronics", "electronic", "techno", "dnb", "drumandbass",
            "dubstep", "edm", "trance", "rap", "rusrap", "foreignrap", "hiphop", "phonk",
            "industrial", "breakbeat"
        )
        private val CALM_GENRES = setOf(
            "ambient", "lofi", "jazz", "smoothjazz", "vocaljazz", "classical", "newage",
            "chill", "downtempo", "acoustic", "folk", "rusfolk", "bossa", "soul", "rnb",
            "indie", "lounge", "easy", "dreampop", "soundtrack", "filmscores"
        )
        private val SAD_GENRES = setOf(
            "blues", "postpunk", "shoegaze", "emo", "grunge", "ballad", "gothic",
            "darkwave", "sad", "bard", "author"
        )
        private val INSTRUMENTAL_GENRES = setOf(
            "classical", "ambient", "instrumental", "soundtrack", "filmscores",
            "lofi", "newage", "meditation", "videogame"
        )

        fun containsCyrillic(text: String): Boolean =
            text.any { it in '\u0400'..'\u04FF' }

        fun looksInstrumental(title: String): Boolean {
            val lower = title.lowercase()
            return listOf(
                "instrumental", "инструментал", "ambient", "lofi", "lo-fi",
                "beat", "ost", "theme", "piano", "без слов", "минус", "score"
            ).any { lower.contains(it) }
        }

        private val NON_MUSIC_TYPES = setOf(
            "audiobook", "podcast", "podcast-episode", "fairy-tale", "lecture",
            "radio-play", "show", "education", "poetry", "news"
        )
        private val NON_MUSIC_META_TYPES = setOf(
            "audiobook", "podcast", "fairy-tale", "lecture", "show", "education"
        )
        private val NON_MUSIC_GENRE_TOKENS = listOf(
            "audiobook", "podcast", "fairytale", "fairy-tale", "lecture",
            "nonfiction", "fiction", "аудиокниг", "подкаст", "сказк", "лекци"
        )

        fun isNonMusicAlbum(album: AlbumDto): Boolean {
            val meta = album.metaType?.lowercase()?.trim().orEmpty()
            if (meta.isNotEmpty() && meta in NON_MUSIC_META_TYPES) return true
            val genre = album.genre?.lowercase()?.trim().orEmpty()
            if (genre.isNotEmpty() && NON_MUSIC_GENRE_TOKENS.any { genre.contains(it) }) return true
            return false
        }

        fun isNonMusic(dto: TrackDto): Boolean {
            val trackType = dto.type?.lowercase()?.trim().orEmpty()
            if (trackType.isNotEmpty() && trackType != "music") {
                if (trackType in NON_MUSIC_TYPES ||
                    trackType.contains("book") ||
                    trackType.contains("podcast") ||
                    trackType.contains("tale") ||
                    trackType.contains("lecture")
                ) {
                    return true
                }
            }
            val album = dto.albums.firstOrNull()
            if (album != null && isNonMusicAlbum(album)) return true
            // Safety fallback for untagged long-form audiobooks/podcasts (e.g. 80:44 chapters)
            val dur = dto.durationMs ?: 0L
            if (dur >= 30L * 60L * 1000L) return true
            return false
        }

        fun isHolidayTrack(track: Track): Boolean {
            val haystack = "${track.title} ${track.albumTitle} ${track.artist} ${track.version}".lowercase()
            return HOLIDAY_TOKENS.any { haystack.contains(it) }
        }

        fun matchesMood(
            track: Track,
            mood: TrackMood,
            rotorMoodIds: Set<String> = emptySet()
        ): Boolean {
            if (mood == TrackMood.ALL) return true
            if (track.id in rotorMoodIds) return true
            val genre = track.genre.lowercase()
            val text = "${track.title} ${track.version} ${track.albumTitle}".lowercase()
            return when (mood) {
                TrackMood.ALL -> true
                TrackMood.FUN -> genre in FUN_GENRES || listOf(
                    "happy", "party", "fun", "summer", "dance", "sped up", "nightcore",
                    "disco", "sun", "smile", "весел", "лето", "танц", "диск", "праздник", "позитив"
                ).any { text.contains(it) }
                TrackMood.ENERGETIC -> (genre in ENERGETIC_GENRES && !text.contains("slowed")) || listOf(
                    "remix", "boost", "hard", "fast", "rage", "power", "fire", "rush",
                    "speed", "phonk", "metal", "rock", "edit", "драйв", "рок", "метал", "бас", "огонь", "гром"
                ).any { text.contains(it) }
                TrackMood.CALM -> genre in CALM_GENRES || listOf(
                    "slowed", "reverb", "calm", "chill", "soft", "sleep", "night", "rain",
                    "lofi", "lo-fi", "ambient", "acoustic", "piano", "dream", "peace", "bossa",
                    "тихо", "спокой", "ночь", "дожд", "сон", "вечер", "акустик", "релакс"
                ).any { text.contains(it) }
                TrackMood.SAD -> genre in SAD_GENRES || listOf(
                    "sad", "cry", "tears", "alone", "lonely", "broken", "pain", "sorry",
                    "miss", "gone", "dark", "depress", "heartbreak", "hurt", "ballad", "grave",
                    "груст", "слез", "слёз", "боль", "одиноч", "пустот", "прощай", "печал", "тоск", "потер", "разбит"
                ).any { text.contains(it) }
                TrackMood.INSTRUMENTAL -> genre in INSTRUMENTAL_GENRES || looksInstrumental("${track.title} ${track.version}")
            }
        }

        /**
         * Filters out holiday spam, already-liked tracks (except on FAVORITE), and recently played tracks,
         * then round-robins by primary artist so consecutive tracks always feel varied.
         */
        fun diversifyWaveTracks(
            raw: List<Track>,
            preset: WavePreset,
            likedIds: Set<String>,
            recentIds: Set<String>
        ): List<Track> {
            val deduped = LinkedHashMap<String, Track>()
            raw.forEach { t -> if (t.id !in deduped) deduped[t.id] = t }
            val all = deduped.values.toList()
            if (all.isEmpty()) return emptyList()

            if (preset == WavePreset.FAVORITE) {
                return spreadByArtist(all.shuffled())
            }

            val nonHoliday = all.filterNot { isHolidayTrack(it) }
            val stage1 = if (nonHoliday.size >= 3) nonHoliday else all

            val nonLiked = stage1.filter { !it.isLiked && it.id !in likedIds }
            val nonRecentFresh = nonLiked.filter { it.id !in recentIds }

            val ordered = when {
                nonRecentFresh.size >= 4 -> spreadByArtist(nonRecentFresh.shuffled())
                nonLiked.isNotEmpty() -> {
                    val freshPart = spreadByArtist(nonRecentFresh.shuffled())
                    val olderPart = spreadByArtist(nonLiked.filter { it.id in recentIds }.shuffled())
                    freshPart + olderPart
                }
                else -> spreadByArtist(stage1.shuffled())
            }
            return ordered
        }

        private fun spreadByArtist(tracks: List<Track>): List<Track> {
            if (tracks.size <= 2) return tracks
            val buckets = LinkedHashMap<String, ArrayDeque<Track>>()
            tracks.forEach { t ->
                val primary = t.artist.substringBefore(",").trim().lowercase().ifBlank { t.id }
                buckets.getOrPut(primary) { ArrayDeque() }.addLast(t)
            }
            val result = ArrayList<Track>(tracks.size)
            while (buckets.isNotEmpty()) {
                val it = buckets.entries.iterator()
                while (it.hasNext()) {
                    val entry = it.next()
                    result.add(entry.value.removeFirst())
                    if (entry.value.isEmpty()) it.remove()
                }
            }
            return result
        }
    }
}
