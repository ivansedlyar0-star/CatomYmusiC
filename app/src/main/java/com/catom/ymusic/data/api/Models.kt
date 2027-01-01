package com.catom.ymusic.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class DesignStyle(val label: String, val subtitle: String) {
    LIQUID_GLASS(
        label = "Liquid Glass",
        subtitle = "Стекло, глубина и цвет обложки"
    ),
    UNSLOP(
        label = "Unslop",
        subtitle = "Чистый графит, сетка и спокойный хром"
    )
}

enum class ThemeMode(val label: String) {
    SYSTEM("Системная"),
    DARK("Тёмная"),
    LIGHT("Светлая")
}

enum class AccentPreset(val label: String, val colorHex: Long) {
    EMBER("Янтарь", 0xFFE05A2B),
    COBALT("Кобальт", 0xFF3B82F6),
    SAGE("Шалфей", 0xFF4F9A76),
    GRAPHITE("Графит", 0xFFEDEDED)
}

enum class HapticStrength(val label: String, val scale: Float) {
    SOFT("Мягко", 0.55f),
    MEDIUM("Средне", 0.8f),
    CRISP("Чётко", 1.0f),
    MAX("Макс.", 1.0f)
}

enum class AudioQuality(val label: String, val maxBitrate: Int) {
    HIGH("Высокое · 320 кбит/с", 320),
    MEDIUM("Среднее · 192 кбит/с", 192),
    LOW("Экономия · 64 кбит/с", 64)
}

enum class FavoritesViewMode(val label: String) {
    LIST("Список"),
    REVOLVER_VERTICAL("Барабан ↕"),
    REVOLVER_HORIZONTAL("Барабан ↔"),
    RHYTHIA_GRID("Плитка")
}

enum class Revolver3dMode(val label: String) {
    CARDS_TABLE("Стол"),
    CARDS_FAN("Веер"),
    POLYHEDRON("Многогранник")
}

enum class WaveSetMode(val label: String, val subtitle: String) {
    YANDEX("Яндекс Музыка", "Оригинальные настроения"),
    CLASSIC("Классический", "Жанры и кураторские волны"),
    EXPERIMENTAL("Эксперимент", "Классический + ваши волны")
}

@Serializable
data class CustomWaveTrackRef(
    val id: String,
    val title: String,
    val artist: String,
    val albumId: String? = null,
    val coverUri: String? = null,
    val durationMs: Long = 0L,
    val genre: String = ""
)

@Serializable
data class CustomWaveConfig(
    val id: String,
    val name: String,
    val referenceTracks: List<CustomWaveTrackRef>,
    val detectedGenre: String = "",
    val detectedVibeLabel: String = "",
    val createdAtMs: Long = 0L
)

data class WaveOption(
    val id: String,
    val title: String,
    val caption: String,
    val preset: WavePreset? = null,
    val customWave: CustomWaveConfig? = null
) {
    companion object {
        fun fromPreset(preset: WavePreset) = WaveOption(
            id = "preset:${preset.id}",
            title = preset.title,
            caption = preset.caption,
            preset = preset
        )

        fun fromCustom(wave: CustomWaveConfig) = WaveOption(
            id = "custom:${wave.id}",
            title = wave.name,
            caption = wave.detectedVibeLabel.ifBlank { "${wave.referenceTracks.size} этал." },
            customWave = wave
        )

        fun forMode(mode: WaveSetMode, customWaves: List<CustomWaveConfig>): List<WaveOption> =
            when (mode) {
                WaveSetMode.YANDEX -> WavePreset.yandexPresets.map { fromPreset(it) }
                WaveSetMode.CLASSIC -> WavePreset.classicPresets.map { fromPreset(it) }
                WaveSetMode.EXPERIMENTAL ->
                    customWaves.map { fromCustom(it) } + WavePreset.classicPresets.map { fromPreset(it) }
            }
    }
}

enum class TrackMood(val label: String, val rotorMoodEnergy: String? = null) {
    ALL("Все"),
    FUN("Весёлое", "fun"),
    ENERGETIC("Энергичное", "active"),
    CALM("Спокойное", "calm"),
    SAD("Грустное", "sad"),
    INSTRUMENTAL("Без слов")
}

enum class WavePreset(
    val id: String,
    val title: String,
    val caption: String,
    val stationId: String = "user:onyourwave",
    val moodEnergy: String? = null,
    val diversity: String? = null,
    val language: String? = null,
    val seeds: List<String> = listOf("user:onyourwave"),
    val alternativeSeeds: List<List<String>> = emptyList(),
    val fallbackSeeds: List<List<String>> = emptyList()
) {
    MY_WAVE(
        id = "my_wave",
        title = "Моя волна",
        caption = "Под ваш вкус",
        moodEnergy = "all",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave"))
    ),
    ENERGETIC(
        id = "energetic",
        title = "Энергичное",
        caption = "Драйв и темп",
        moodEnergy = "active",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingMoodEnergy:active", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave", "settingMoodEnergy:active"))
    ),
    FUN(
        id = "fun",
        title = "Бодрое",
        caption = "Легко и светло",
        moodEnergy = "fun",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingMoodEnergy:fun", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave", "settingMoodEnergy:fun"))
    ),
    CALM(
        id = "calm",
        title = "Спокойное",
        caption = "Тихий ритм",
        moodEnergy = "calm",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingMoodEnergy:calm", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave", "settingMoodEnergy:calm"))
    ),
    SAD(
        id = "sad",
        title = "Грустное",
        caption = "Тихий вечер",
        moodEnergy = "sad",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingMoodEnergy:sad", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave", "settingMoodEnergy:sad"))
    ),
    FAVORITE(
        id = "favorite",
        title = "Любимое",
        caption = "Только ваши лайки",
        moodEnergy = "all",
        diversity = "favorite",
        language = "any",
        seeds = listOf("user:onyourwave", "settingDiversity:favorite")
    ),
    DISCOVER(
        id = "discover",
        title = "Открытия",
        caption = "Новые имена",
        moodEnergy = "all",
        diversity = "discover",
        language = "any",
        seeds = listOf("user:onyourwave", "settingDiversity:discover")
    ),
    POPULAR(
        id = "popular",
        title = "Популярное",
        caption = "Сейчас в топе",
        moodEnergy = "all",
        diversity = "popular",
        language = "any",
        seeds = listOf("user:onyourwave", "settingDiversity:popular")
    ),
    RUSSIAN(
        id = "russian",
        title = "На русском",
        caption = "Родная сцена",
        moodEnergy = "all",
        diversity = "discover",
        language = "russian",
        seeds = listOf("user:onyourwave", "settingLanguage:russian", "settingDiversity:discover"),
        fallbackSeeds = listOf(listOf("user:onyourwave", "settingLanguage:russian"))
    ),
    INSTRUMENTAL(
        id = "instrumental",
        title = "Без слов",
        caption = "Фон и фокус",
        moodEnergy = "all",
        diversity = "discover",
        language = "without-words",
        seeds = listOf("user:onyourwave", "settingLanguage:without-words", "settingDiversity:discover"),
        alternativeSeeds = listOf(
            listOf("genre:instrumental"),
            listOf("genre:ambient"),
            listOf("genre:classical")
        ),
        fallbackSeeds = listOf(
            listOf("user:onyourwave", "settingLanguage:without-words"),
            listOf("genre:instrumental"),
            listOf("genre:electronics")
        )
    ),

    // Extended classic curated wave deck
    NIGHT_DRIVE(
        id = "night_drive",
        title = "Ночной город",
        caption = "Атмосфера и бас",
        stationId = "genre:electronics",
        seeds = listOf("genre:electronics"),
        alternativeSeeds = listOf(
            listOf("genre:synthpop"),
            listOf("genre:house"),
            listOf("genre:downtempo"),
            listOf("genre:ambient")
        ),
        fallbackSeeds = listOf(listOf("genre:electronic"), listOf("user:onyourwave", "settingMoodEnergy:active"))
    ),
    ROCK_ENERGY(
        id = "rock_energy",
        title = "Рок-волна",
        caption = "Гитары и драйв",
        stationId = "genre:rock",
        seeds = listOf("genre:rock"),
        alternativeSeeds = listOf(
            listOf("genre:altrock"),
            listOf("genre:hardrock"),
            listOf("genre:punk"),
            listOf("genre:postpunk")
        )
    ),
    INDIE_VIBE(
        id = "indie_vibe",
        title = "Инди",
        caption = "Свободный звук",
        stationId = "genre:indie",
        seeds = listOf("genre:indie"),
        alternativeSeeds = listOf(
            listOf("genre:indierock"),
            listOf("genre:dreampop"),
            listOf("genre:folk")
        )
    ),
    METAL(
        id = "metal",
        title = "Тяжёлое",
        caption = "Метал и напор",
        stationId = "genre:metal",
        seeds = listOf("genre:metal"),
        alternativeSeeds = listOf(
            listOf("genre:alternativemetal"),
            listOf("genre:powermetal"),
            listOf("genre:numetal"),
            listOf("genre:hardcore")
        )
    ),
    LOFI_FOCUS(
        id = "lofi_focus",
        title = "Фокус",
        caption = "Спокойно, без слов",
        moodEnergy = "calm",
        diversity = "discover",
        language = "without-words",
        seeds = listOf("user:onyourwave", "settingMoodEnergy:calm", "settingLanguage:without-words", "settingDiversity:discover"),
        alternativeSeeds = listOf(
            listOf("genre:ambient"),
            listOf("genre:lofi"),
            listOf("genre:newage")
        ),
        fallbackSeeds = listOf(
            listOf("user:onyourwave", "settingMoodEnergy:calm", "settingLanguage:without-words"),
            listOf("genre:ambient"),
            listOf("user:onyourwave", "settingMoodEnergy:calm")
        )
    ),
    JAZZ_EVENING(
        id = "jazz_evening",
        title = "Джаз",
        caption = "Тёплый вечер",
        stationId = "genre:jazz",
        seeds = listOf("genre:jazz"),
        alternativeSeeds = listOf(
            listOf("genre:smoothjazz"),
            listOf("genre:vocaljazz"),
            listOf("genre:blues"),
            listOf("genre:soul")
        ),
        fallbackSeeds = listOf(listOf("genre:jazz"), listOf("genre:blues"))
    );

    companion object {
        val yandexPresets: List<WavePreset> = listOf(
            MY_WAVE, FAVORITE, ENERGETIC, FUN, CALM, SAD, DISCOVER, POPULAR, RUSSIAN, INSTRUMENTAL
        )
        val classicPresets: List<WavePreset> = listOf(
            MY_WAVE, FAVORITE, NIGHT_DRIVE, ROCK_ENERGY, INDIE_VIBE, METAL, LOFI_FOCUS, JAZZ_EVENING,
            DISCOVER, INSTRUMENTAL
        )

        fun forMode(mode: WaveSetMode): List<WavePreset> = when (mode) {
            WaveSetMode.YANDEX -> yandexPresets
            WaveSetMode.CLASSIC -> classicPresets
            WaveSetMode.EXPERIMENTAL -> classicPresets
        }
    }
}

enum class TrackSource {
    YANDEX,
    LOCAL_DEVICE,
    DEMO
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val version: String = "",
    val albumTitle: String = "",
    val albumId: String? = null,
    val primaryArtistId: Long? = null,
    val trackType: String = "music",
    val genre: String = "",
    val durationMs: Long = 0L,
    val coverUri: String? = null,
    val localUri: String? = null,
    val isLiked: Boolean = false,
    val isCached: Boolean = false,
    val source: TrackSource = TrackSource.YANDEX,
    val demoAccentHex: Long = 0xFF3A4F41,
    val demoSecondaryHex: Long = 0xFFE05A2B
) {
    fun coverUrl(size: Int = 600): String? {
        val raw = coverUri ?: return null
        if (raw.startsWith("http")) {
            return raw.replace("%%", "${size}x${size}")
        }
        return "https://${raw.replace("%%", "${size}x${size}")}"
    }

    val cacheKey: String
        get() = "ym_track_$id"
}

data class UserAccount(
    val uid: Long,
    val login: String,
    val displayName: String,
    val hasPlus: Boolean
)

// --- Yandex Music API DTOs ---

@Serializable
data class ApiEnvelope<T>(
    val result: T? = null,
    val error: ApiError? = null
)

@Serializable
data class ApiError(
    val name: String? = null,
    val message: String? = null
)

@Serializable
data class AccountStatusDto(
    val account: AccountDto? = null,
    val plus: PlusDto? = null
)

@Serializable
data class AccountDto(
    val uid: Long = 0,
    val login: String = "",
    val displayName: String? = null,
    val fullName: String? = null
)

@Serializable
data class PlusDto(
    val hasPlus: Boolean = false
)

@Serializable
data class LikesTracksResultDto(
    val library: LibraryDto? = null
)

@Serializable
data class LibraryDto(
    val uid: Long = 0,
    val revision: Long = 0,
    val tracks: List<ShortTrackDto> = emptyList()
)

@Serializable
data class ShortTrackDto(
    val id: String,
    val albumId: String? = null,
    val timestamp: String? = null
)

@Serializable
data class TrackDto(
    val id: String,
    val title: String? = null,
    val version: String? = null,
    val type: String? = null,
    val artists: List<ArtistDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val durationMs: Long? = null,
    val coverUri: String? = null,
    val ogImage: String? = null,
    val available: Boolean = true
)

@Serializable
data class ArtistDto(
    val id: Long = 0,
    val name: String = ""
)

@Serializable
data class AlbumDto(
    val id: Long = 0,
    val title: String = "",
    val coverUri: String? = null,
    val genre: String? = null,
    val metaType: String? = null,
    val year: Int? = null,
    val trackCount: Int? = null,
    val artists: List<ArtistDto> = emptyList()
)

@Serializable
data class RotorTracksResultDto(
    val id: RotorStationIdDto? = null,
    val sequence: List<RotorSequenceItemDto> = emptyList(),
    val batchId: String? = null
)

@Serializable
data class RotorStationIdDto(
    val type: String = "",
    val tag: String = ""
)

@Serializable
data class RotorSequenceItemDto(
    val type: String = "track",
    val track: TrackDto? = null,
    val liked: Boolean = false
)

@Serializable
data class DownloadInfoDto(
    val codec: String = "",
    val gain: Boolean = false,
    val preview: Boolean = false,
    val downloadInfoUrl: String = "",
    val direct: Boolean = false,
    val bitrateInKbps: Int = 0
)

@Serializable
data class RotorFeedbackBody(
    val type: String,
    val timestamp: String,
    val trackId: String? = null,
    val totalPlayedSeconds: Double? = null
)

@Serializable
data class RotorSettings2Body(
    val moodEnergy: String? = null,
    val diversity: String? = null,
    val language: String? = null,
    val type: String = "rotor"
)

@Serializable
data class RotorSessionNewBody(
    val seeds: List<String>,
    val includeTracksInResponse: Boolean = true
)

@Serializable
data class RotorSessionTracksBody(
    val queue: List<String> = emptyList()
)

@Serializable
data class RotorSessionResultDto(
    val radioSessionId: String? = null,
    val batchId: String? = null,
    val sequence: List<RotorSequenceItemDto> = emptyList(),
    val terminated: Boolean = false
)

@Serializable
data class RotorSessionEventDto(
    val type: String,
    val timestamp: String,
    val trackId: String? = null,
    val totalPlayedSeconds: Double? = null
)

@Serializable
data class RotorSessionFeedbackBody(
    val event: RotorSessionEventDto,
    val batchId: String? = null
)

@Serializable
data class SearchResultDto(
    val tracks: SearchTracksBlockDto? = null,
    val artists: SearchArtistsBlockDto? = null,
    val albums: SearchAlbumsBlockDto? = null
)

@Serializable
data class SearchTracksBlockDto(
    val results: List<TrackDto> = emptyList()
)

@Serializable
data class SearchArtistsBlockDto(
    val results: List<ArtistFullDto> = emptyList()
)

@Serializable
data class SearchAlbumsBlockDto(
    val results: List<AlbumDto> = emptyList()
)

@Serializable
data class CoverDto(
    val uri: String? = null,
    val prefix: String? = null,
    val type: String? = null
)

@Serializable
data class ArtistCountsDto(
    val tracks: Int = 0,
    val directAlbums: Int = 0,
    val alsoAlbums: Int = 0
)

@Serializable
data class ArtistFullDto(
    val id: Long = 0,
    val name: String = "",
    val cover: CoverDto? = null,
    val ogImage: String? = null,
    val genres: List<String> = emptyList(),
    val counts: ArtistCountsDto? = null,
    val likesCount: Long? = null
)

@Serializable
data class ArtistBriefInfoDto(
    val artist: ArtistFullDto? = null,
    val popularTracks: List<TrackDto> = emptyList(),
    val albums: List<AlbumDto> = emptyList(),
    val alsoAlbums: List<AlbumDto> = emptyList(),
    val similarArtists: List<ArtistFullDto> = emptyList()
)

@Serializable
data class AlbumWithTracksDto(
    val id: Long = 0,
    val title: String = "",
    val coverUri: String? = null,
    val genre: String? = null,
    val metaType: String? = null,
    val year: Int? = null,
    val trackCount: Int? = null,
    val artists: List<ArtistDto> = emptyList(),
    val volumes: List<List<TrackDto>> = emptyList()
)

// Domain models for Search, Artist & Album screens
data class ArtistSummary(
    val id: Long,
    val name: String,
    val coverUri: String? = null,
    val genres: List<String> = emptyList(),
    val trackCount: Int = 0,
    val albumCount: Int = 0,
    val likesCount: Long = 0L
) {
    fun coverUrl(size: Int = 400): String? {
        val raw = coverUri ?: return null
        if (raw.startsWith("http")) return raw.replace("%%", "${size}x${size}")
        return "https://${raw.replace("%%", "${size}x${size}")}"
    }
}

data class AlbumSummary(
    val id: Long,
    val title: String,
    val artist: String = "",
    val primaryArtistId: Long? = null,
    val coverUri: String? = null,
    val genre: String = "",
    val year: Int? = null,
    val trackCount: Int = 0
) {
    fun coverUrl(size: Int = 400): String? {
        val raw = coverUri ?: return null
        if (raw.startsWith("http")) return raw.replace("%%", "${size}x${size}")
        return "https://${raw.replace("%%", "${size}x${size}")}"
    }
}

data class ArtistPageData(
    val artist: ArtistSummary,
    val popularTracks: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val similarArtists: List<ArtistSummary> = emptyList()
)

data class AlbumPageData(
    val album: AlbumSummary,
    val tracks: List<Track> = emptyList()
)

data class GlobalSearchResults(
    val tracks: List<Track> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val albums: List<AlbumSummary> = emptyList()
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty()
}

@Serializable
data class LyricsResultDto(
    val downloadUrl: String? = null,
    val lyricId: Long? = null,
    val hasRights: Boolean = true,
    val textLanguage: String? = null
)

@Serializable
data class TrackSupplementDto(
    val lyrics: SupplementLyricsDto? = null
)

@Serializable
data class SupplementLyricsDto(
    val fullLyrics: String? = null
)

data class LyricLine(
    val timeMs: Long? = null,
    val text: String
)

data class TrackLyrics(
    val lines: List<LyricLine> = emptyList(),
    val isSynced: Boolean = false
)

@Serializable
data class SavedTrackMeta(
    @SerialName("id") val id: String,
    @SerialName("title") val title: String,
    @SerialName("artist") val artist: String,
    @SerialName("albumTitle") val albumTitle: String = "",
    @SerialName("durationMs") val durationMs: Long = 0L,
    @SerialName("coverUri") val coverUri: String? = null
)
