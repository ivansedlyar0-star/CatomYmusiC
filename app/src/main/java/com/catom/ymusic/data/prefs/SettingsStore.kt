package com.catom.ymusic.data.prefs

import android.content.Context
import com.catom.ymusic.data.api.AccentPreset
import com.catom.ymusic.data.api.AudioQuality
import com.catom.ymusic.data.api.DesignStyle
import com.catom.ymusic.data.api.FavoritesViewMode
import com.catom.ymusic.data.api.HapticStrength
import com.catom.ymusic.data.api.Revolver3dMode
import com.catom.ymusic.data.api.ThemeMode
import com.catom.ymusic.data.api.WavePreset
import com.catom.ymusic.data.api.WaveSetMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqPreset(
    val id: String,
    val label: String,
    val gainsFraction: List<Float>,
    val bassBoost: Float = 0f
) {
    companion object {
        val BUILT_IN = listOf(
            EqPreset("flat", "Ровно", listOf(0f, 0f, 0f, 0f, 0f), 0f),
            EqPreset("bass", "Бас", listOf(0.65f, 0.35f, 0f, 0.1f, 0.2f), 0.55f),
            EqPreset("rock", "Рок", listOf(0.45f, 0.2f, -0.15f, 0.35f, 0.5f), 0.25f),
            EqPreset("vocal", "Вокал", listOf(-0.15f, 0.1f, 0.5f, 0.35f, 0.05f), 0f),
            EqPreset("electro", "Электро", listOf(0.5f, 0.15f, -0.1f, 0.3f, 0.55f), 0.4f),
            EqPreset("jazz", "Джаз", listOf(0.2f, 0.1f, 0.25f, 0.2f, 0.3f), 0.15f)
        )
    }
}

data class AppSettings(
    val designStyle: DesignStyle = DesignStyle.LIQUID_GLASS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accentPreset: AccentPreset = AccentPreset.EMBER,
    val hapticsRevolver: Boolean = true,
    val hapticsDock: Boolean = true,
    val hapticStrength: HapticStrength = HapticStrength.CRISP,
    val audioQuality: AudioQuality = AudioQuality.HIGH,
    val cacheLimitMb: Int = 1024,
    val eqEnabled: Boolean = false,
    val eqPresetId: String = "flat",
    val eqBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val bassBoost: Float = 0f,
    val lastWavePresetId: String = WavePreset.MY_WAVE.id,
    val lastPlaybackSourceId: String = "preset:${WavePreset.MY_WAVE.id}",
    val lastTrackId: String? = null,
    val safTreeUris: Set<String> = emptySet(),
    val demoMode: Boolean = false,
    val revolverVisibleCount: Int = 5,
    val revolverArc: Float = 0.55f,
    val revolverDensity: Float = 0.50f,
    val revolverSpeed: Float = 1.0f,
    val revolverGlide: Float = 0.55f,
    val revolver3dMode: Revolver3dMode = Revolver3dMode.POLYHEDRON,
    val waveSetMode: WaveSetMode = WaveSetMode.YANDEX,
    val islandAutoCutout: Boolean = true,
    val islandOffsetYDp: Float = 0f,
    val islandWidthDp: Float = 122f,
    val islandHeightDp: Float = 26f,
    val hideStatusBar: Boolean = false,
    val customWaves: List<com.catom.ymusic.data.api.CustomWaveConfig> = emptyList(),
    val vinylMode: Boolean = false,
    val favoritesViewMode: FavoritesViewMode = FavoritesViewMode.LIST,
    val lyricsTextScale: Float = 1.15f,
    val lyricsOffsetMs: Long = 0L,
    val soundLabPersist: Boolean = false,
    val soundLabSavedConfig: com.catom.ymusic.playback.SoundLabConfig = com.catom.ymusic.playback.SoundLabConfig()
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun load(): AppSettings {
        val design = prefs.getString("design_style", DesignStyle.LIQUID_GLASS.name)
            ?.let { runCatching { DesignStyle.valueOf(it) }.getOrNull() }
            ?: DesignStyle.LIQUID_GLASS
        val theme = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val accent = prefs.getString("accent_preset", AccentPreset.EMBER.name)
            ?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
            ?: AccentPreset.EMBER
        val haptic = prefs.getString("haptic_strength", HapticStrength.CRISP.name)
            ?.let { runCatching { HapticStrength.valueOf(it) }.getOrNull() }
            ?: HapticStrength.CRISP
        val quality = prefs.getString("audio_quality", AudioQuality.HIGH.name)
            ?.let { runCatching { AudioQuality.valueOf(it) }.getOrNull() }
            ?: AudioQuality.HIGH
        val favMode = prefs.getString("favorites_view_mode", FavoritesViewMode.LIST.name)
            ?.let { runCatching { FavoritesViewMode.valueOf(it) }.getOrNull() }
            ?: FavoritesViewMode.LIST
        val rev3dRaw = prefs.getString("revolver_3d_mode", Revolver3dMode.POLYHEDRON.name)
        val rev3d = when (rev3dRaw) {
            "FLAT", "CARDS_TABLE" -> Revolver3dMode.CARDS_TABLE
            "CARDS_FAN" -> Revolver3dMode.CARDS_FAN
            "CYLINDER", "CUBE", "POLYHEDRON" -> Revolver3dMode.POLYHEDRON
            else -> Revolver3dMode.POLYHEDRON
        }
        val waveSet = prefs.getString("wave_set_mode", WaveSetMode.YANDEX.name)
            ?.let { runCatching { WaveSetMode.valueOf(it) }.getOrNull() }
            ?: WaveSetMode.YANDEX
        val bandsRaw = prefs.getString("eq_bands", "0,0,0,0,0").orEmpty()
        val bands = bandsRaw.split(",")
            .mapNotNull { it.toFloatOrNull() }
            .ifEmpty { listOf(0f, 0f, 0f, 0f, 0f) }
        val customWavesJson = prefs.getString("custom_waves_json", "[]") ?: "[]"
        val customWaves = runCatching {
            json.decodeFromString<List<com.catom.ymusic.data.api.CustomWaveConfig>>(customWavesJson)
        }.getOrDefault(emptyList())
        val soundLabJson = prefs.getString("sound_lab_json", null)
        val soundLabConfig = if (!soundLabJson.isNullOrBlank()) {
            runCatching {
                json.decodeFromString(com.catom.ymusic.playback.SoundLabConfig.serializer(), soundLabJson)
            }.getOrDefault(com.catom.ymusic.playback.SoundLabConfig())
        } else {
            com.catom.ymusic.playback.SoundLabConfig()
        }

        return AppSettings(
            designStyle = design,
            themeMode = theme,
            dynamicColor = prefs.getBoolean("dynamic_color", true),
            accentPreset = accent,
            hapticsRevolver = prefs.getBoolean("haptics_revolver", true),
            hapticsDock = prefs.getBoolean("haptics_dock", true),
            hapticStrength = haptic,
            audioQuality = quality,
            cacheLimitMb = prefs.getInt("cache_limit_mb", 1024),
            eqEnabled = prefs.getBoolean("eq_enabled", false),
            eqPresetId = prefs.getString("eq_preset_id", "flat") ?: "flat",
            eqBands = bands,
            bassBoost = prefs.getFloat("bass_boost", 0f),
            lastWavePresetId = prefs.getString("last_wave_preset", WavePreset.MY_WAVE.id)
                ?: WavePreset.MY_WAVE.id,
            lastPlaybackSourceId = prefs.getString("last_playback_source_id", null)
                ?: "preset:${prefs.getString("last_wave_preset", WavePreset.MY_WAVE.id) ?: WavePreset.MY_WAVE.id}",
            lastTrackId = prefs.getString("last_track_id", null)?.takeIf { it.isNotBlank() },
            safTreeUris = prefs.getStringSet("saf_tree_uris", emptySet())?.toSet().orEmpty(),
            demoMode = prefs.getBoolean("demo_mode", false),
            revolverVisibleCount = prefs.getInt("revolver_visible_count", 5).coerceIn(3, 10),
            revolverArc = prefs.getFloat("revolver_arc", 0.55f).coerceIn(0f, 1f),
            revolverDensity = prefs.getFloat("revolver_density", 0.5f).coerceIn(0f, 1f),
            revolverSpeed = prefs.getFloat("revolver_speed", 1.0f).coerceIn(0.4f, 1.8f),
            revolverGlide = prefs.getFloat("revolver_glide", 0.55f).coerceIn(0f, 1f),
            revolver3dMode = rev3d,
            waveSetMode = waveSet,
            islandAutoCutout = prefs.getBoolean("island_auto_cutout", true),
            islandOffsetYDp = prefs.getFloat("island_offset_y_dp", 0f).coerceIn(-20f, 36f),
            islandWidthDp = prefs.getFloat("island_width_dp", 122f).coerceIn(88f, 178f),
            islandHeightDp = prefs.getFloat("island_height_dp", 26f).coerceIn(20f, 44f),
            hideStatusBar = prefs.getBoolean("hide_status_bar", false),
            customWaves = customWaves,
            vinylMode = prefs.getBoolean("vinyl_mode", false),
            favoritesViewMode = favMode,
            lyricsTextScale = prefs.getFloat("lyrics_text_scale", 1.15f).coerceIn(0.8f, 1.85f),
            lyricsOffsetMs = prefs.getLong("lyrics_offset_ms", 0L).coerceIn(-1500L, 1500L),
            soundLabPersist = prefs.getBoolean("sound_lab_persist", false),
            soundLabSavedConfig = soundLabConfig
        )
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        _state.value = next
        val wavesJson = runCatching {
            json.encodeToString(
                kotlinx.serialization.builtins.ListSerializer(
                    com.catom.ymusic.data.api.CustomWaveConfig.serializer()
                ),
                next.customWaves
            )
        }.getOrDefault("[]")
        val soundLabJson = runCatching {
            json.encodeToString(
                com.catom.ymusic.playback.SoundLabConfig.serializer(),
                next.soundLabSavedConfig
            )
        }.getOrDefault("{}")
        prefs.edit()
            .putString("design_style", next.designStyle.name)
            .putString("theme_mode", next.themeMode.name)
            .putBoolean("dynamic_color", next.dynamicColor)
            .putString("accent_preset", next.accentPreset.name)
            .putBoolean("haptics_revolver", next.hapticsRevolver)
            .putBoolean("haptics_dock", next.hapticsDock)
            .putString("haptic_strength", next.hapticStrength.name)
            .putString("audio_quality", next.audioQuality.name)
            .putInt("cache_limit_mb", next.cacheLimitMb)
            .putBoolean("eq_enabled", next.eqEnabled)
            .putString("eq_preset_id", next.eqPresetId)
            .putString("eq_bands", next.eqBands.joinToString(","))
            .putFloat("bass_boost", next.bassBoost)
            .putString("last_wave_preset", next.lastWavePresetId)
            .putString("last_playback_source_id", next.lastPlaybackSourceId)
            .putString("last_track_id", next.lastTrackId)
            .putStringSet("saf_tree_uris", next.safTreeUris)
            .putBoolean("demo_mode", next.demoMode)
            .putInt("revolver_visible_count", next.revolverVisibleCount)
            .putFloat("revolver_arc", next.revolverArc)
            .putFloat("revolver_density", next.revolverDensity)
            .putFloat("revolver_speed", next.revolverSpeed)
            .putFloat("revolver_glide", next.revolverGlide)
            .putString("revolver_3d_mode", next.revolver3dMode.name)
            .putString("wave_set_mode", next.waveSetMode.name)
            .putBoolean("island_auto_cutout", next.islandAutoCutout)
            .putFloat("island_offset_y_dp", next.islandOffsetYDp)
            .putFloat("island_width_dp", next.islandWidthDp)
            .putFloat("island_height_dp", next.islandHeightDp)
            .putBoolean("hide_status_bar", next.hideStatusBar)
            .putString("custom_waves_json", wavesJson)
            .putBoolean("vinyl_mode", next.vinylMode)
            .putString("favorites_view_mode", next.favoritesViewMode.name)
            .putFloat("lyrics_text_scale", next.lyricsTextScale)
            .putLong("lyrics_offset_ms", next.lyricsOffsetMs)
            .putBoolean("sound_lab_persist", next.soundLabPersist)
            .putString("sound_lab_json", soundLabJson)
            .apply()
    }

    fun setDesignStyle(style: DesignStyle) = update { it.copy(designStyle = style) }
    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }
    fun setDynamicColor(enabled: Boolean) = update { it.copy(dynamicColor = enabled) }
    fun setAccentPreset(accent: AccentPreset) = update { it.copy(accentPreset = accent) }
    fun setHapticsRevolver(enabled: Boolean) = update { it.copy(hapticsRevolver = enabled) }
    fun setHapticsDock(enabled: Boolean) = update { it.copy(hapticsDock = enabled) }
    fun setHapticStrength(strength: HapticStrength) = update { it.copy(hapticStrength = strength) }
    fun setAudioQuality(quality: AudioQuality) = update { it.copy(audioQuality = quality) }
    fun setCacheLimitMb(limitMb: Int) = update { it.copy(cacheLimitMb = limitMb) }
    fun setLastWavePreset(preset: WavePreset) = update {
        it.copy(
            lastWavePresetId = preset.id,
            lastPlaybackSourceId = "preset:${preset.id}"
        )
    }
    fun setLastPlaybackSource(sourceId: String, trackId: String? = null) = update {
        it.copy(
            lastPlaybackSourceId = sourceId,
            lastTrackId = trackId ?: it.lastTrackId
        )
    }
    fun setLastTrackId(trackId: String?) = update { it.copy(lastTrackId = trackId) }
    fun setDemoMode(enabled: Boolean) = update { it.copy(demoMode = enabled) }
    fun setRevolverVisibleCount(count: Int) = update { it.copy(revolverVisibleCount = count.coerceIn(3, 10)) }
    fun setRevolverArc(arc: Float) = update { it.copy(revolverArc = arc.coerceIn(0f, 1f)) }
    fun setRevolverDensity(density: Float) = update { it.copy(revolverDensity = density.coerceIn(0f, 1f)) }
    fun setRevolverSpeed(speed: Float) = update { it.copy(revolverSpeed = speed.coerceIn(0.4f, 1.8f)) }
    fun setRevolverGlide(glide: Float) = update { it.copy(revolverGlide = glide.coerceIn(0f, 1f)) }
    fun setRevolver3dMode(mode: Revolver3dMode) = update { it.copy(revolver3dMode = mode) }
    fun setWaveSetMode(mode: WaveSetMode) = update { it.copy(waveSetMode = mode) }
    fun setIslandAutoCutout(auto: Boolean) = update { it.copy(islandAutoCutout = auto) }
    fun setIslandOffsetYDp(offset: Float) = update { it.copy(islandOffsetYDp = offset.coerceIn(-20f, 36f)) }
    fun setIslandWidthDp(width: Float) = update { it.copy(islandWidthDp = width.coerceIn(88f, 178f)) }
    fun setIslandHeightDp(height: Float) = update { it.copy(islandHeightDp = height.coerceIn(20f, 44f)) }
    fun setHideStatusBar(hide: Boolean) = update { it.copy(hideStatusBar = hide) }
    fun resetIslandGeometry() = update {
        it.copy(islandAutoCutout = true, islandOffsetYDp = 0f, islandWidthDp = 122f, islandHeightDp = 26f)
    }
    fun upsertCustomWave(wave: com.catom.ymusic.data.api.CustomWaveConfig) = update { cur ->
        val existingIdx = cur.customWaves.indexOfFirst { it.id == wave.id }
        val updated = if (existingIdx >= 0) {
            cur.customWaves.toMutableList().apply { set(existingIdx, wave) }
        } else {
            listOf(wave) + cur.customWaves
        }
        cur.copy(customWaves = updated, waveSetMode = WaveSetMode.EXPERIMENTAL)
    }
    fun deleteCustomWave(id: String) = update { cur ->
        cur.copy(customWaves = cur.customWaves.filterNot { it.id == id })
    }
    fun setVinylMode(enabled: Boolean) = update { it.copy(vinylMode = enabled) }
    fun setFavoritesViewMode(mode: FavoritesViewMode) = update { it.copy(favoritesViewMode = mode) }
    fun setLyricsTextScale(scale: Float) = update { it.copy(lyricsTextScale = scale.coerceIn(0.8f, 1.85f)) }
    fun setLyricsOffsetMs(offsetMs: Long) = update { it.copy(lyricsOffsetMs = offsetMs.coerceIn(-1500L, 1500L)) }
    fun setSoundLabPersist(persist: Boolean) = update { it.copy(soundLabPersist = persist) }
    fun setSoundLabSavedConfig(config: com.catom.ymusic.playback.SoundLabConfig) = update {
        it.copy(soundLabSavedConfig = config)
    }

    fun setEqEnabled(enabled: Boolean) = update { it.copy(eqEnabled = enabled) }
    fun applyEqPreset(preset: EqPreset) = update {
        it.copy(
            eqEnabled = true,
            eqPresetId = preset.id,
            eqBands = preset.gainsFraction,
            bassBoost = preset.bassBoost
        )
    }

    fun setEqBand(index: Int, value: Float) = update { current ->
        val list = current.eqBands.toMutableList()
        while (list.size <= index) list.add(0f)
        list[index] = value.coerceIn(-1f, 1f)
        current.copy(eqPresetId = "custom", eqBands = list)
    }

    fun setBassBoost(value: Float) = update {
        it.copy(eqPresetId = "custom", bassBoost = value.coerceIn(0f, 1f))
    }

    fun addSafTreeUri(uriString: String) = update {
        it.copy(safTreeUris = it.safTreeUris + uriString)
    }

    fun removeSafTreeUri(uriString: String) = update {
        it.copy(safTreeUris = it.safTreeUris - uriString)
    }

    private companion object {
        const val PREFS_NAME = "catom_settings"
    }
}
