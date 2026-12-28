package com.catom.ymusic.data.demo

import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.data.api.WavePreset

/**
 * Sample catalog used strictly in UI preview mode when the user has not signed in yet.
 * Lets the interface, island carousel, haptics, and theme modes be verified without credentials.
 */
object SampleCatalog {
    val tracks: List<Track> = listOf(
        Track(
            id = "demo_1",
            title = "Ночной проспект",
            artist = "Демо-превью · CatomYmusiC",
            albumTitle = "Тестовая волна",
            durationMs = 234_000L,
            isLiked = true,
            source = TrackSource.DEMO,
            demoAccentHex = 0xFF28363D,
            demoSecondaryHex = 0xFFE05A2B
        ),
        Track(
            id = "demo_2",
            title = "Стеклянный сигнал",
            artist = "Демо-превью · CatomYmusiC",
            albumTitle = "Монолит",
            durationMs = 198_000L,
            isLiked = true,
            source = TrackSource.DEMO,
            demoAccentHex = 0xFF2D333B,
            demoSecondaryHex = 0xFF5A9BD5
        ),
        Track(
            id = "demo_3",
            title = "Тихий перегон",
            artist = "Демо-превью · CatomYmusiC",
            albumTitle = "Утренний свет",
            durationMs = 262_000L,
            isLiked = false,
            source = TrackSource.DEMO,
            demoAccentHex = 0xFF2A342E,
            demoSecondaryHex = 0xFF5A9B78
        ),
        Track(
            id = "demo_4",
            title = "Медный винил",
            artist = "Демо-превью · CatomYmusiC",
            albumTitle = "Кассета II",
            durationMs = 215_000L,
            isLiked = true,
            source = TrackSource.DEMO,
            demoAccentHex = 0xFF3A2D28,
            demoSecondaryHex = 0xFFD98A4E
        ),
        Track(
            id = "demo_5",
            title = "Режим тишины",
            artist = "Демо-превью · CatomYmusiC",
            albumTitle = "Без слов",
            durationMs = 289_000L,
            isLiked = false,
            source = TrackSource.DEMO,
            demoAccentHex = 0xFF25262B,
            demoSecondaryHex = 0xFF9EA4B0
        )
    )

    fun tracksForWave(preset: WavePreset): List<Track> {
        val shift = preset.ordinal % tracks.size
        return tracks.drop(shift) + tracks.take(shift)
    }
}
