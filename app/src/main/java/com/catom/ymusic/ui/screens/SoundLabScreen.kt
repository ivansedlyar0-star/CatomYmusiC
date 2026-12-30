package com.catom.ymusic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.data.prefs.AppSettings
import com.catom.ymusic.data.prefs.EqPreset
import com.catom.ymusic.playback.EqBandInfo
import com.catom.ymusic.playback.PlaybackState
import com.catom.ymusic.playback.SoundLabConfig
import com.catom.ymusic.playback.SoundLabPreset
import com.catom.ymusic.ui.components.CatomSlider
import com.catom.ymusic.ui.components.ParametricEqCurveEditor
import com.catom.ymusic.ui.components.RotaryKnob
import com.catom.ymusic.ui.components.TrackArtwork
import com.catom.ymusic.ui.components.catomSurface
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val DEFAULT_EQ_FREQ_LABELS = listOf("60 Гц", "230 Гц", "910 Гц", "3.6 кГц", "14 кГц")
private val QUICK_SPEEDS = listOf(0.75f, 0.82f, 1.00f, 1.18f, 1.30f)

@Composable
fun SoundLabScreen(
    config: SoundLabConfig,
    settings: AppSettings,
    playback: PlaybackState,
    eqBandsInfo: List<EqBandInfo>,
    eqAttached: Boolean,
    haptics: HapticsEngine,
    topExtraPadding: Dp = 6.dp,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onApplyPreset: (SoundLabPreset) -> Unit,
    onUpdateConfig: ((SoundLabConfig) -> SoundLabConfig) -> Unit,
    onReset: () -> Unit,
    onPersistChange: (Boolean) -> Unit,
    onLyricsOffsetChange: (Long) -> Unit,
    onEqEnabledChange: (Boolean) -> Unit,
    onApplyEqPreset: (EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    var useEqCurveMode by remember { mutableStateOf(true) }

    val activePreset = remember(config) {
        SoundLabPreset.BUILT_IN.firstOrNull { config.matchesPreset(it) }
    }
    val hasAnyChanges = config.isModified || settings.lyricsOffsetMs != 0L

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        p.background,
                        p.deepestSurface
                    )
                )
            )
    ) {
        // Subtle ambient top tint echoing the audio lab vibe
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            p.accent.copy(alpha = if (p.isDark) 0.14f else 0.08f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = topExtraPadding)
        ) {
            // Top Header (matches SearchScreen overlay navigation)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            haptics.softTap(view)
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CatomIcons.ArrowBack,
                        contentDescription = "Назад",
                        tint = p.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Лаборатория звука",
                        color = p.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        activePreset != null && activePreset.id != "clean" -> activePreset.title
                        config.isModified -> "Свой пресет · ${String.format("%.2f×", config.speed)}"
                        settings.eqEnabled -> "Эквалайзер активен"
                        else -> "Пресеты и живые крутилки"
                    }
                    Text(
                        text = subtitle,
                        color = if (config.isModified || settings.eqEnabled) p.accent else p.textMuted,
                        fontSize = 12.sp,
                        fontWeight = if (config.isModified || settings.eqEnabled) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Instant Reset / Bypass pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (hasAnyChanges) p.accent.copy(alpha = 0.16f)
                            else if (p.isDark) Color(0x14FFFFFF) else Color(0x10000000)
                        )
                        .border(
                            width = 1.dp,
                            color = if (hasAnyChanges) p.accent.copy(alpha = 0.5f) else p.hairline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = hasAnyChanges) {
                            haptics.revolverLock(view)
                            onReset()
                            if (settings.lyricsOffsetMs != 0L) {
                                onLyricsOffsetChange(0L)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Сброс",
                        color = if (hasAnyChanges) p.accent else p.textMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Live current-track monitoring strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .catomSurface(cornerRadius = 18.dp, raised = true)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                val track = playback.currentTrack
                if (track != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TrackArtwork(
                            track = track,
                            cornerRadius = 10.dp,
                            sizePx = 200,
                            modifier = Modifier.size(38.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = p.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                color = p.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (abs(config.speed - 1.0f) > 0.015f) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.accent.copy(alpha = 0.16f))
                                    .border(1.dp, p.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = String.format("%.2f×", config.speed),
                                    color = p.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(p.accent)
                                .clickable {
                                    haptics.softTap(view)
                                    onTogglePlayPause()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) CatomIcons.Pause else CatomIcons.Play,
                                contentDescription = if (playback.isPlaying) "Пауза" else "Играть",
                                tint = p.onAccent,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (p.isDark) Color(0x18FFFFFF) else Color(0x12000000))
                                .clickable {
                                    haptics.softTap(view)
                                    onNext()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CatomIcons.SkipNext,
                                contentDescription = "Следующий трек",
                                tint = p.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = CatomIcons.MusicNote,
                            contentDescription = null,
                            tint = p.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Включите любой трек, чтобы сразу слышать настройки звука",
                            color = p.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // =========================================================================
                // 0. PRESETS (Each preset on its own rounded rectangular glass panel)
                // =========================================================================
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionEyebrow(
                            title = "ПРЕСЕТЫ",
                            trailing = "Готовые сцены в одно касание"
                        )
                        val rows = remember { SoundLabPreset.BUILT_IN.chunked(2) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { preset ->
                                        val isSelected = config.matchesPreset(preset)
                                        PresetGlassTile(
                                            preset = preset,
                                            selected = isSelected,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                haptics.revolverLock(view)
                                                onApplyPreset(preset)
                                            }
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // =========================================================================
                // 1. SPEED & VINYL PITCH + LYRICS SYNC TRIM
                // =========================================================================
                item {
                    SectionCard(
                        indexLabel = "1",
                        title = "Скорость",
                        statusText = String.format("%.2f×", config.speed),
                        isActive = abs(config.speed - 1.0f) > 0.015f || abs(config.effectivePitch - 1.0f) > 0.015f,
                        headerTrailing = {
                            val linked = config.linkPitch
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (linked) p.accent.copy(alpha = 0.18f)
                                        else if (p.isDark) Color(0x16FFFFFF) else Color(0x10000000)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (linked) p.accent.copy(alpha = 0.55f) else p.hairline,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        haptics.softTap(view)
                                        onUpdateConfig { cur ->
                                            if (cur.linkPitch) {
                                                // Keep current effective pitch when unlinking
                                                val currentSt = (12.0 * ln(cur.speed.toDouble()) / ln(2.0)).toFloat()
                                                    .coerceIn(-7f, 7f)
                                                cur.copy(linkPitch = false, pitchSemitones = currentSt)
                                            } else {
                                                cur.copy(linkPitch = true)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = CatomIcons.Link,
                                    contentDescription = null,
                                    tint = if (linked) p.accent else p.textMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Как пластинка",
                                    color = if (linked) p.accent else p.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    ) {
                        val linkedSemitones = (12.0 * ln(config.speed.toDouble()) / ln(2.0)).toFloat()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            RotaryKnob(
                                label = "Скорость",
                                valueText = String.format("%.2f×", config.speed),
                                value = config.speed,
                                valueRange = 0.60f..1.40f,
                                defaultValue = 1.0f,
                                bipolar = true,
                                haptics = haptics,
                                onValueChange = { next ->
                                    val snapped = if (abs(next - 1.0f) < 0.014f) 1.0f else next
                                    onUpdateConfig { it.copy(speed = snapped) }
                                }
                            )
                            RotaryKnob(
                                label = "Тон (Pitch)",
                                valueText = if (config.linkPitch) {
                                    formatSemitones(linkedSemitones)
                                } else {
                                    formatSemitones(config.pitchSemitones)
                                },
                                value = if (config.linkPitch) linkedSemitones.coerceIn(-7f, 7f) else config.pitchSemitones,
                                valueRange = -7f..7f,
                                defaultValue = 0f,
                                bipolar = true,
                                enabled = !config.linkPitch,
                                haptics = haptics,
                                onValueChange = { nextSt ->
                                    val snapped = if (abs(nextSt) < 0.18f) 0f else nextSt
                                    onUpdateConfig { it.copy(linkPitch = false, pitchSemitones = snapped) }
                                }
                            )
                        }

                        // Quick speed pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QUICK_SPEEDS.forEach { spd ->
                                val selected = abs(config.speed - spd) < 0.015f
                                LabPillButton(
                                    label = String.format("%.2f×", spd),
                                    selected = selected,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.softTap(view)
                                        onUpdateConfig { it.copy(speed = spd) }
                                    }
                                )
                            }
                        }

                        HorizontalDivider(color = p.hairline, modifier = Modifier.padding(vertical = 2.dp))

                        // Lyrics sync compensation strip
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Синхр. текста при скорости",
                                    color = p.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (settings.lyricsOffsetMs == 0L) "Авто (${String.format("%.2f×", config.speed)})"
                                        else formatOffsetMs(settings.lyricsOffsetMs),
                                        color = if (settings.lyricsOffsetMs != 0L) p.accent else p.textMuted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (settings.lyricsOffsetMs != 0L) {
                                        Text(
                                            text = "Сброс",
                                            color = p.accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    haptics.softTap(view)
                                                    onLyricsOffsetChange(0L)
                                                }
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            CatomSlider(
                                value = settings.lyricsOffsetMs.toFloat(),
                                valueRange = -1500f..1500f,
                                centeredZero = true,
                                centerValue = 0f,
                                haptics = haptics,
                                onValueChange = { raw ->
                                    val snapped = if (abs(raw) < 40f) 0L else (raw / 25f).roundToLong() * 25L
                                    onLyricsOffsetChange(snapped)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                            )
                        }
                    }
                }

                // =========================================================================
                // 2. REVERB & ROOM SPACE
                // =========================================================================
                item {
                    SectionCard(
                        indexLabel = "2",
                        title = "Реверб и объём",
                        statusText = if (config.reverbMix <= 0.01f) "Выкл"
                        else "${(config.reverbMix * 100).roundToInt()}%",
                        isActive = config.reverbMix > 0.01f
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            RotaryKnob(
                                label = "Комната",
                                valueText = "${(config.reverbSize * 100).roundToInt()}%",
                                value = config.reverbSize,
                                valueRange = 0f..1f,
                                defaultValue = 0f,
                                haptics = haptics,
                                onValueChange = { next ->
                                    onUpdateConfig { cur ->
                                        // If size turned up while mix is 0, wake mix slightly so user hears it right away
                                        val autoMix = if (cur.reverbMix < 0.02f && next > 0.08f) 0.22f else cur.reverbMix
                                        cur.copy(reverbSize = next, reverbMix = autoMix)
                                    }
                                }
                            )
                            RotaryKnob(
                                label = "Глубина (Mix)",
                                valueText = if (config.reverbMix <= 0.01f) "Выкл" else "${(config.reverbMix * 100).roundToInt()}%",
                                value = config.reverbMix,
                                valueRange = 0f..0.85f,
                                defaultValue = 0f,
                                haptics = haptics,
                                onValueChange = { next ->
                                    onUpdateConfig { cur ->
                                        val autoSize = if (cur.reverbSize < 0.1f && next > 0.03f) 0.55f else cur.reverbSize
                                        cur.copy(reverbMix = next, reverbSize = autoSize)
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val spaces = listOf(
                                Triple("Выкл", 0f, 0f),
                                Triple("Студия", 0.36f, 0.18f),
                                Triple("Холл", 0.72f, 0.38f),
                                Triple("Собор", 0.94f, 0.58f)
                            )
                            spaces.forEach { (label, sz, mx) ->
                                val selected = abs(config.reverbSize - sz) < 0.06f && abs(config.reverbMix - mx) < 0.05f
                                LabPillButton(
                                    label = label,
                                    selected = selected,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        haptics.softTap(view)
                                        onUpdateConfig { it.copy(reverbSize = sz, reverbMix = mx) }
                                    }
                                )
                            }
                        }
                    }
                }

                // =========================================================================
                // 3. TONE & SPATIAL FX
                // =========================================================================
                item {
                    val toneActive = config.toneCutoff < 0.99f ||
                        config.orbit8dSpeed > 0.01f ||
                        config.vinylWarmth > 0.01f ||
                        abs(config.stereoWidth - 0.5f) > 0.02f
                    SectionCard(
                        indexLabel = "3",
                        title = "Тон и пространство",
                        statusText = if (toneActive) "Активно" else "Чисто",
                        isActive = toneActive
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            RotaryKnob(
                                label = "Тембр ВЧ",
                                valueText = formatToneCutoff(config.toneCutoff),
                                value = config.toneCutoff,
                                valueRange = 0f..1f,
                                defaultValue = 1.0f,
                                haptics = haptics,
                                onValueChange = { next ->
                                    val snapped = if (next > 0.985f) 1.0f else next
                                    onUpdateConfig { it.copy(toneCutoff = snapped) }
                                }
                            )
                            RotaryKnob(
                                label = "8D Орбита",
                                valueText = if (config.orbit8dSpeed <= 0.01f) "Выкл"
                                else "${(config.orbit8dSpeed * 100).roundToInt()}%",
                                value = config.orbit8dSpeed,
                                valueRange = 0f..1f,
                                defaultValue = 0f,
                                haptics = haptics,
                                onValueChange = { next ->
                                    val snapped = if (next < 0.015f) 0f else next
                                    onUpdateConfig { it.copy(orbit8dSpeed = snapped) }
                                }
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            RotaryKnob(
                                label = "Тёплый винил",
                                valueText = if (config.vinylWarmth <= 0.01f) "Выкл"
                                else "${(config.vinylWarmth * 100).roundToInt()}%",
                                value = config.vinylWarmth,
                                valueRange = 0f..1f,
                                defaultValue = 0f,
                                haptics = haptics,
                                onValueChange = { next ->
                                    val snapped = if (next < 0.015f) 0f else next
                                    onUpdateConfig { it.copy(vinylWarmth = snapped) }
                                }
                            )
                            RotaryKnob(
                                label = "Стерео-база",
                                valueText = formatStereoWidth(config.stereoWidth),
                                value = config.stereoWidth,
                                valueRange = 0f..1f,
                                defaultValue = 0.5f,
                                bipolar = true,
                                haptics = haptics,
                                onValueChange = { next ->
                                    val snapped = if (abs(next - 0.5f) < 0.025f) 0.5f else next
                                    onUpdateConfig { it.copy(stereoWidth = snapped) }
                                }
                            )
                        }
                    }
                }

                // =========================================================================
                // 4. EQUALIZER (Parabola Spline <-> Sliders + Presets + Bass Boost)
                // =========================================================================
                item {
                    SectionCard(
                        indexLabel = "4",
                        title = "Эквалайзер",
                        statusText = if (settings.eqEnabled) "Вкл" else "Выкл",
                        isActive = settings.eqEnabled,
                        headerTrailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Curve vs Levers switcher
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (p.isDark) Color(0x18FFFFFF) else Color(0x10000000))
                                        .border(1.dp, p.hairline, RoundedCornerShape(10.dp))
                                        .clickable {
                                            haptics.softTap(view)
                                            useEqCurveMode = !useEqCurveMode
                                        }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (useEqCurveMode) "Рычажки" else "Парабола",
                                        color = p.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                // Enable / Disable toggle pill
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (settings.eqEnabled) p.accent
                                            else if (p.isDark) Color(0x18FFFFFF) else Color(0x10000000)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (settings.eqEnabled) Color.Transparent else p.hairline,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            haptics.softTap(view)
                                            onEqEnabledChange(!settings.eqEnabled)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (settings.eqEnabled) "Вкл" else "Выкл",
                                        color = if (settings.eqEnabled) p.onAccent else p.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    ) {
                        if (!eqAttached && settings.eqEnabled) {
                            Text(
                                text = "Запустите любой трек, чтобы движок Android привязал полосы частот",
                                color = p.textMuted,
                                fontSize = 11.sp
                            )
                        }

                        // Built-in EQ presets strip
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(EqPreset.BUILT_IN, key = { it.id }) { preset ->
                                val selected = settings.eqPresetId == preset.id
                                LabPillButton(
                                    label = preset.label,
                                    selected = selected,
                                    onClick = {
                                        haptics.softTap(view)
                                        if (!settings.eqEnabled) {
                                            onEqEnabledChange(true)
                                        }
                                        onApplyEqPreset(preset)
                                    }
                                )
                            }
                        }

                        if (useEqCurveMode) {
                            ParametricEqCurveEditor(
                                bands = eqBandsInfo,
                                bandValues = settings.eqBands,
                                enabled = settings.eqEnabled,
                                haptics = haptics,
                                onBandChange = { idx, v ->
                                    if (!settings.eqEnabled) {
                                        onEqEnabledChange(true)
                                    }
                                    onEqBandChange(idx, v)
                                }
                            )
                        } else {
                            // Classic 5-lever view
                            val maxDb = eqBandsInfo.firstOrNull()?.let { abs(it.maxMb) / 100f } ?: 15f
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (i in 0 until 5) {
                                    val freq = eqBandsInfo.getOrNull(i)?.centerFreqLabel ?: DEFAULT_EQ_FREQ_LABELS[i]
                                    val valNorm = settings.eqBands.getOrElse(i) { 0f }.coerceIn(-1f, 1f)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = freq,
                                            color = p.textSecondary,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.width(54.dp),
                                            maxLines = 1
                                        )
                                        CatomSlider(
                                            value = valNorm,
                                            valueRange = -1f..1f,
                                            centeredZero = true,
                                            centerValue = 0f,
                                            enabled = settings.eqEnabled,
                                            haptics = haptics,
                                            onValueChange = { v -> onEqBandChange(i, v) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(26.dp)
                                        )
                                        Text(
                                            text = formatEqDb(valNorm * maxDb),
                                            color = if (settings.eqEnabled && abs(valNorm) > 0.03f) p.accent else p.textMuted,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.width(48.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Bass Boost slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Бас",
                                color = p.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(54.dp)
                            )
                            CatomSlider(
                                value = settings.bassBoost,
                                valueRange = 0f..1f,
                                centeredZero = false,
                                enabled = settings.eqEnabled,
                                haptics = haptics,
                                onValueChange = onBassBoostChange,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(26.dp)
                            )
                            Text(
                                text = "${(settings.bassBoost * 100).roundToInt()}%",
                                color = if (settings.eqEnabled && settings.bassBoost > 0.02f) p.accent else p.textMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(48.dp)
                            )
                        }
                    }
                }

                // =========================================================================
                // 5. PERSIST ON RESTART TOGGLE
                // =========================================================================
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .catomSurface(cornerRadius = 20.dp)
                            .clickable {
                                haptics.softTap(view)
                                onPersistChange(!settings.soundLabPersist)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Сохранять эффекты после перезапуска",
                                color = p.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Если выключено — при новом открытии приложения включается чистый звук",
                                color = p.textMuted,
                                fontSize = 11.5.sp
                            )
                        }
                        Switch(
                            checked = settings.soundLabPersist,
                            onCheckedChange = { next ->
                                haptics.softTap(view)
                                onPersistChange(next)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = p.onAccent,
                                checkedTrackColor = p.accent,
                                uncheckedThumbColor = p.textSecondary,
                                uncheckedTrackColor = p.raised,
                                uncheckedBorderColor = p.hairline
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetGlassTile(
    preset: SoundLabPreset,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val fillColor = if (selected) {
        p.accent.copy(alpha = if (p.isDark) 0.17f else 0.13f)
    } else {
        null
    }
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .catomSurface(
                cornerRadius = 18.dp,
                raised = !selected,
                overrideColor = fillColor
            )
            .then(
                if (selected) Modifier.border(
                    width = 1.4.dp,
                    color = p.accent.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(18.dp)
                ) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = preset.title,
                color = p.textPrimary,
                fontSize = 12.8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (selected) p.accent
                        else if (p.isDark) Color(0x18FFFFFF) else Color(0x12000000)
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = preset.badge,
                    color = if (selected) p.onAccent else p.textSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = preset.subtitle,
            color = if (selected) p.accent else p.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionCard(
    indexLabel: String,
    title: String,
    statusText: String,
    isActive: Boolean,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val p = LocalCatomPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .catomSurface(cornerRadius = 22.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isActive) p.accent.copy(alpha = 0.22f)
                        else if (p.isDark) Color(0x16FFFFFF) else Color(0x10000000)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = indexLabel,
                    color = if (isActive) p.accent else p.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = title,
                color = p.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (headerTrailing != null) {
                headerTrailing()
            } else {
                Text(
                    text = statusText,
                    color = if (isActive) p.accent else p.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        content()
    }
}

@Composable
private fun SectionEyebrow(
    title: String,
    trailing: String
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = p.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Text(
            text = trailing,
            color = p.textMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun LabPillButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (selected) p.accent.copy(alpha = 0.18f)
                else if (p.isDark) Color(0x14FFFFFF) else Color(0x0E000000)
            )
            .border(
                width = if (selected) 1.2.dp else 1.dp,
                color = if (selected) p.accent else p.hairline,
                shape = RoundedCornerShape(11.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) p.accent else p.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun formatSemitones(st: Float): String {
    val r = (st * 10f).roundToInt() / 10f
    return when {
        abs(r) < 0.15f -> "0 st"
        r > 0f -> String.format("+%.1f st", r)
        else -> String.format("%.1f st", r)
    }
}

private fun formatToneCutoff(cutoff: Float): String {
    val t = cutoff.coerceIn(0f, 1f)
    if (t >= 0.99f) return "Открыт"
    val hz = (550.0 * (20_000.0 / 550.0).pow(t.toDouble())).roundToInt()
    return if (hz >= 1000) String.format("%.1f кГц", hz / 1000f) else "$hz Гц"
}

private fun formatStereoWidth(width: Float): String {
    val w = width.coerceIn(0f, 1f)
    return when {
        abs(w - 0.5f) < 0.025f -> "100%"
        w < 0.03f -> "Моно"
        else -> "${(w * 200f).roundToInt()}%"
    }
}

private fun formatOffsetMs(ms: Long): String {
    val sign = if (ms > 0) "+" else ""
    return "$sign$ms мс"
}

private fun formatEqDb(db: Float): String {
    val r = (db * 10f).roundToInt() / 10f
    return when {
        abs(r) < 0.15f -> "0 дБ"
        r > 0f -> String.format("+%.1f", r)
        else -> String.format("%.1f", r)
    }
}
