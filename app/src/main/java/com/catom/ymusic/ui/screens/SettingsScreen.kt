package com.catom.ymusic.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.BuildConfig
import com.catom.ymusic.data.api.AccentPreset
import com.catom.ymusic.data.api.AudioQuality
import com.catom.ymusic.data.api.DesignStyle
import com.catom.ymusic.data.api.HapticStrength
import com.catom.ymusic.data.api.LyricLine
import com.catom.ymusic.data.api.ThemeMode
import com.catom.ymusic.data.api.TrackLyrics
import com.catom.ymusic.data.api.UserAccount
import com.catom.ymusic.data.cache.YandexCacheStatus
import com.catom.ymusic.data.prefs.AppSettings
import com.catom.ymusic.data.prefs.EqPreset
import com.catom.ymusic.playback.EqBandInfo
import com.catom.ymusic.ui.components.CatomSlider
import com.catom.ymusic.ui.components.catomSurface
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun SettingsScreen(
    settings: AppSettings,
    account: UserAccount?,
    eqBandsInfo: List<EqBandInfo>,
    eqAttached: Boolean,
    cacheUsageBytes: Long,
    yandexCacheStatus: YandexCacheStatus,
    localTrackCount: Int,
    haptics: HapticsEngine,
    onDesignStyleChange: (DesignStyle) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentChange: (AccentPreset) -> Unit,
    onVinylModeChange: (Boolean) -> Unit,
    onLyricsTextScaleChange: (Float) -> Unit = {},
    onLyricsOffsetMsChange: (Long) -> Unit = {},
    onRevolverVisibleCountChange: (Int) -> Unit,
    onRevolverArcChange: (Float) -> Unit,
    onRevolverDensityChange: (Float) -> Unit,
    onRevolverSpeedChange: (Float) -> Unit,
    onRevolverGlideChange: (Float) -> Unit,
    onRevolver3dModeChange: (com.catom.ymusic.data.api.Revolver3dMode) -> Unit,
    onWaveSetModeChange: (com.catom.ymusic.data.api.WaveSetMode) -> Unit,
    onIslandAutoCutoutChange: (Boolean) -> Unit,
    onIslandOffsetYChange: (Float) -> Unit,
    onIslandWidthChange: (Float) -> Unit,
    onIslandHeightChange: (Float) -> Unit,
    onHideStatusBarChange: (Boolean) -> Unit,
    onIslandReset: () -> Unit,
    onSearchTracksForWave: suspend (String) -> List<com.catom.ymusic.data.api.Track>,
    onSaveCustomWave: (String?, String, List<com.catom.ymusic.data.api.CustomWaveTrackRef>) -> Unit,
    onDeleteCustomWave: (String) -> Unit,
    onPlayCustomWave: (com.catom.ymusic.data.api.CustomWaveConfig) -> Unit,
    onEqEnabledChange: (Boolean) -> Unit,
    onEqPresetClick: (EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onBassBoostChange: (Float) -> Unit,
    onHapticsRevolverChange: (Boolean) -> Unit,
    onHapticsDockChange: (Boolean) -> Unit,
    onHapticStrengthChange: (HapticStrength) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    onCacheLimitChange: (Int) -> Unit,
    onClearCache: () -> Unit,
    onScanMediaStore: () -> Unit,
    onPickSafFolder: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    var showWaveEditor by remember { mutableStateOf(false) }
    var editingWave by remember { mutableStateOf<com.catom.ymusic.data.api.CustomWaveConfig?>(null) }

    if (showWaveEditor) {
        com.catom.ymusic.ui.components.CustomWaveEditorDialog(
            initial = editingWave,
            haptics = haptics,
            onSearch = onSearchTracksForWave,
            onDismiss = {
                showWaveEditor = false
                editingWave = null
            },
            onSave = onSaveCustomWave
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Настройки",
                color = p.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.3).sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }

        // 1. Account
        item {
            SettingsCard(title = "Аккаунт") {
                if (account != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.displayName,
                                color = p.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(account.login)
                                    append(if (account.hasPlus) " · Плюс активен" else " · без Плюса")
                                },
                                color = p.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        SmallActionButton(
                            label = "Выйти",
                            icon = CatomIcons.Logout,
                            onClick = {
                                haptics.dockClick(view)
                                onSignOutClick()
                            }
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Режим предпросмотра",
                                color = p.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Войдите, чтобы загрузить волну и любимые",
                                color = p.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        SmallActionButton(
                            label = "Войти",
                            accent = true,
                            onClick = {
                                haptics.dockClick(view)
                                onSignInClick()
                            }
                        )
                    }
                }
            }
        }

        // 2. Design & Appearance (Liquid Glass vs Unslop + System Theme + Material You)
        item {
            SettingsCard(title = "Внешний вид") {
                Text(
                    text = "Стиль интерфейса",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DesignStyle.entries.forEach { style ->
                        val selected = settings.designStyle == style
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(p.controlRadius))
                                .background(if (selected) p.raised else Color.Transparent)
                                .border(
                                    width = if (selected) 1.4.dp else 1.dp,
                                    color = if (selected) p.accent else p.hairline,
                                    shape = RoundedCornerShape(p.controlRadius)
                                )
                                .clickable {
                                    haptics.dockClick(view)
                                    onDesignStyleChange(style)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = style.label,
                                color = p.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = style.subtitle,
                                color = p.textMuted,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Тема",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        ChoiceChipItem(
                            label = mode.label,
                            selected = settings.themeMode == mode,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.softTap(view)
                                onThemeModeChange(mode)
                            }
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        label = "Цвет темы телефона (Material You)",
                        caption = "Подстраивает акцент под обои",
                        checked = settings.dynamicColor,
                        onCheckedChange = {
                            haptics.softTap(view)
                            onDynamicColorChange(it)
                        }
                    )
                }

                if (!settings.dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Text(
                        text = "Акцент",
                        color = p.textSecondary,
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = settings.accentPreset == preset
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(if (selected) p.raised else Color.Transparent)
                                    .border(
                                        width = if (selected) 1.2.dp else 1.dp,
                                        color = if (selected) p.accent else p.hairline,
                                        shape = RoundedCornerShape(p.controlRadius)
                                    )
                                    .clickable {
                                        haptics.softTap(view)
                                        onAccentChange(preset)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.colorHex))
                                )
                                Text(
                                    text = preset.label,
                                    color = p.textPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                SwitchRow(
                    label = "Виниловая пластинка на главной",
                    caption = "Вращается при воспроизведении, можно крутить пальцем",
                    checked = settings.vinylMode,
                    onCheckedChange = {
                        haptics.softTap(view)
                        onVinylModeChange(it)
                    }
                )
            }
        }

        // 2a. Lyrics size + sync offset with live 2-line spotlight glass preview
        item {
            SettingsCard(title = "Текст песни (Лирикс)") {
                val previewLyrics = remember {
                    TrackLyrics(
                        isSynced = true,
                        lines = listOf(
                            LyricLine(0L, "Ночной проспект горит в окне"),
                            LyricLine(2000L, "И бас качает в тишине"),
                            LyricLine(4000L, "Две строчки ярче остальных"),
                            LyricLine(6000L, "Вокруг них тает лёгкий дым"),
                            LyricLine(8000L, "А сверху плавно гаснет след"),
                            LyricLine(10000L, "И снизу еле виден свет")
                        )
                    )
                }
                var previewActiveIdx by remember { mutableIntStateOf(2) }
                val previewRadius = if (settings.vinylMode) 98.dp else p.cardRadius

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(222.dp)
                        .clip(RoundedCornerShape(previewRadius))
                        .background(
                            Brush.verticalGradient(
                                colors = if (p.isDark) {
                                    listOf(
                                        p.accent.copy(alpha = 0.22f),
                                        Color(0x52181A22),
                                        Color(0x4512141B)
                                    )
                                } else {
                                    listOf(
                                        p.accent.copy(alpha = 0.14f),
                                        Color(0xCCFFFFFF),
                                        Color(0xB8EFF2F7)
                                    )
                                }
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(listOf(p.specularTop, p.hairline, p.specularBottom)),
                            shape = RoundedCornerShape(previewRadius)
                        )
                        .padding(
                            horizontal = if (settings.vinylMode) 28.dp else 16.dp,
                            vertical = 10.dp
                        )
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Превью · 2 строки в фокусе (нажмите на строку)",
                            color = p.textSecondary.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        LyricsSpotlightList(
                            lyrics = previewLyrics,
                            activeIndex = previewActiveIdx,
                            circular = settings.vinylMode,
                            textScale = settings.lyricsTextScale,
                            onLineClick = { idx, _ ->
                                haptics.softTap(view)
                                previewActiveIdx = idx
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }

                // Font size slider + chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Размер текста",
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${(settings.lyricsTextScale * 100).roundToInt()}%",
                            color = p.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    CatomSlider(
                        value = settings.lyricsTextScale,
                        valueRange = 0.80f..1.85f,
                        haptics = haptics,
                        onValueChange = onLyricsTextScaleChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val sizePresets = listOf(
                            "Мелкий" to 0.90f,
                            "Баланс" to 1.15f,
                            "Крупно" to 1.45f,
                            "Гигант" to 1.75f
                        )
                        sizePresets.forEach { (label, scaleVal) ->
                            ChoiceChipItem(
                                label = label,
                                selected = abs(settings.lyricsTextScale - scaleVal) < 0.05f,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.softTap(view)
                                    onLyricsTextScaleChange(scaleVal)
                                }
                            )
                        }
                    }
                }

                // Speed / Bluetooth lyrics sync offset slider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Сдвиг синхронизации",
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when {
                                    settings.lyricsOffsetMs == 0L -> "Авто"
                                    settings.lyricsOffsetMs > 0L -> "+${settings.lyricsOffsetMs} мс"
                                    else -> "${settings.lyricsOffsetMs} мс"
                                },
                                color = if (settings.lyricsOffsetMs != 0L) p.accent else p.textMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            if (settings.lyricsOffsetMs != 0L) {
                                Text(
                                    text = "Сброс",
                                    color = p.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            haptics.softTap(view)
                                            onLyricsOffsetMsChange(0L)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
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
                            onLyricsOffsetMsChange(snapped)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                    Text(
                        text = "Если при ускорении или Bluetooth-звуке текст чуть спешит или отстаёт",
                        color = p.textMuted,
                        fontSize = 11.5.sp
                    )
                }
            }
        }

        // 2b. Revolver drum customization + live interactive preview
        item {
            SettingsCard(title = "Барабан волны") {
                val activeOptions = com.catom.ymusic.data.api.WaveOption.forMode(
                    settings.waveSetMode,
                    settings.customWaves
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(138.dp)
                        .clip(RoundedCornerShape(p.cardRadius))
                        .background(p.deepestSurface)
                        .border(1.dp, p.hairline, RoundedCornerShape(p.cardRadius))
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    com.catom.ymusic.ui.components.RevolverCarousel(
                        options = activeOptions,
                        selectedId = activeOptions.getOrElse(2) { activeOptions.first() }.id,
                        visibleCount = settings.revolverVisibleCount,
                        arc = settings.revolverArc,
                        density = settings.revolverDensity,
                        speed = settings.revolverSpeed,
                        glide = settings.revolverGlide,
                        mode3d = settings.revolver3dMode,
                        haptics = haptics,
                        onOptionFocused = {},
                        onOptionConfirmed = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = "Режим карточек и 3D",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.catom.ymusic.data.api.Revolver3dMode.entries.forEach { mode ->
                        val chipWeight = if (mode == com.catom.ymusic.data.api.Revolver3dMode.POLYHEDRON) 1.55f else 0.85f
                        ChoiceChipItem(
                            label = mode.label,
                            selected = settings.revolver3dMode == mode,
                            modifier = Modifier.weight(chipWeight),
                            onClick = {
                                haptics.revolverTick(view)
                                onRevolver3dModeChange(mode)
                            }
                        )
                    }
                }

                Text(
                    text = "Набор волн",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            com.catom.ymusic.data.api.WaveSetMode.YANDEX,
                            com.catom.ymusic.data.api.WaveSetMode.CLASSIC
                        ).forEach { mode ->
                            val selected = settings.waveSetMode == mode
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(if (selected) p.raised else Color.Transparent)
                                    .border(
                                        width = if (selected) 1.3.dp else 1.dp,
                                        color = if (selected) p.accent else p.hairline,
                                        shape = RoundedCornerShape(p.controlRadius)
                                    )
                                    .clickable {
                                        haptics.dockClick(view)
                                        onWaveSetModeChange(mode)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    color = p.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                Text(
                                    text = mode.subtitle,
                                    color = p.textMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                    val expMode = com.catom.ymusic.data.api.WaveSetMode.EXPERIMENTAL
                    val expSelected = settings.waveSetMode == expMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(p.controlRadius))
                            .background(if (expSelected) p.raised else Color.Transparent)
                            .border(
                                width = if (expSelected) 1.3.dp else 1.dp,
                                color = if (expSelected) com.catom.ymusic.ui.components.CatomLogoBlue else p.hairline,
                                shape = RoundedCornerShape(p.controlRadius)
                            )
                            .clickable {
                                haptics.dockClick(view)
                                onWaveSetModeChange(expMode)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = expMode.label,
                                color = p.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${expMode.subtitle} (${settings.customWaves.size})",
                                color = p.textMuted,
                                fontSize = 10.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(com.catom.ymusic.ui.components.CatomLogoBlue)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (settings.revolver3dMode == com.catom.ymusic.data.api.Revolver3dMode.POLYHEDRON) {
                            "Граней"
                        } else {
                            "Карт"
                        },
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 78.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.revolverVisibleCount.toFloat(),
                        valueRange = 3f..10f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = { onRevolverVisibleCountChange(it.roundToInt()) },
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${settings.revolverVisibleCount}",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 42.dp, height = 18.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Дуга",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 78.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.revolverArc,
                        valueRange = 0f..1f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onRevolverArcChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${(settings.revolverArc * 100).roundToInt()}%",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 42.dp, height = 18.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Плотность",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 78.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.revolverDensity,
                        valueRange = 0f..1f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onRevolverDensityChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${(settings.revolverDensity * 100).roundToInt()}%",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 42.dp, height = 18.dp)
                    )
                }

                Text(
                    text = "Для всех револьверов (волна и любимые)",
                    color = p.textMuted,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Скорость",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 78.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.revolverSpeed,
                        valueRange = 0.4f..1.8f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onRevolverSpeedChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = String.format("%.1f×", settings.revolverSpeed),
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 42.dp, height = 18.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Скольжение",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 78.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.revolverGlide,
                        valueRange = 0f..1f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onRevolverGlideChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${(settings.revolverGlide * 100).roundToInt()}%",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 42.dp, height = 18.dp)
                    )
                }
            }
        }

        // 2b-exp. Experimental Custom Vibe Wave builder
        item {
            SettingsCard(title = "Своя волна · эксперимент") {
                Text(
                    text = "Выберите треки-эталоны из Яндекс Музыки — алгоритм подберёт близкие по вайбу, жанру и длительности. Появляется только в наборе «Эксперимент».",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (settings.customWaves.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        settings.customWaves.forEach { wave ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(p.raised)
                                    .border(1.dp, p.hairline, RoundedCornerShape(p.controlRadius))
                                    .clickable {
                                        haptics.revolverLock(view)
                                        onPlayCustomWave(wave)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(com.catom.ymusic.ui.components.CatomLogoBlue)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = wave.name,
                                        color = p.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${wave.referenceTracks.size} этал. · ${wave.detectedVibeLabel}",
                                        color = p.textMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(p.background)
                                        .clickable {
                                            haptics.softTap(view)
                                            editingWave = wave
                                            showWaveEditor = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CatomIcons.Sliders,
                                        contentDescription = "Редактировать",
                                        tint = p.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(p.background)
                                        .clickable {
                                            haptics.softTap(view)
                                            onDeleteCustomWave(wave.id)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CatomIcons.Trash,
                                        contentDescription = "Удалить",
                                        tint = p.textMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                SmallActionButton(
                    label = "+ Создать свою волну",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.dockClick(view)
                        editingWave = null
                        showWaveEditor = true
                    }
                )
            }
        }

        // 2c. Dynamic Island camera cutout auto + manual calibration
        item {
            SettingsCard(title = "Островок и камера") {
                SwitchRow(
                    label = "Автоподстройка под вырез",
                    caption = "Накрывает фронтальную камеру на любом Android по DisplayCutout",
                    checked = settings.islandAutoCutout,
                    onCheckedChange = {
                        haptics.softTap(view)
                        onIslandAutoCutoutChange(it)
                    }
                )
                SwitchRow(
                    label = "Скрывать строку состояния",
                    caption = "Полностью убирает иконки (VPN, уведомления) с островка. Свайп сверху — показать часы",
                    checked = settings.hideStatusBar,
                    onCheckedChange = {
                        haptics.softTap(view)
                        onHideStatusBarChange(it)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Смещение Y",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 76.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.islandOffsetYDp,
                        valueRange = -16f..32f,
                        centeredZero = true,
                        enabled = true,
                        onValueChange = onIslandOffsetYChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${settings.islandOffsetYDp.roundToInt()} dp",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 44.dp, height = 18.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ширина",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 76.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.islandWidthDp,
                        valueRange = 88f..178f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onIslandWidthChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${settings.islandWidthDp.roundToInt()} dp",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 44.dp, height = 18.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Толщина",
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.size(width = 76.dp, height = 18.dp)
                    )
                    CatomEqSlider(
                        value = settings.islandHeightDp,
                        valueRange = 20f..42f,
                        centeredZero = false,
                        enabled = true,
                        onValueChange = onIslandHeightChange,
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                    )
                    Text(
                        text = "${settings.islandHeightDp.roundToInt()} dp",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier.size(width = 44.dp, height = 18.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Иконки строки состояния рисуются системой поверх окон",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    SmallActionButton(
                        label = "Сбросить",
                        onClick = {
                            haptics.softTap(view)
                            onIslandReset()
                        }
                    )
                }
            }
        }

        // 3. Equalizer
        item {
            SettingsCard(title = "Эквалайзер") {
                SwitchRow(
                    label = "Включить эквалайзер",
                    caption = if (eqAttached) {
                        "Подключён к аудиосессии"
                    } else {
                        "Настройки применятся при старте трека"
                    },
                    checked = settings.eqEnabled,
                    onCheckedChange = {
                        haptics.softTap(view)
                        onEqEnabledChange(it)
                    }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqPreset.BUILT_IN.forEach { preset ->
                        ChoiceChipItem(
                            label = preset.label,
                            selected = settings.eqPresetId == preset.id && settings.eqEnabled,
                            onClick = {
                                haptics.softTap(view)
                                onEqPresetClick(preset)
                            }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    eqBandsInfo.forEachIndexed { idx, band ->
                        val value = settings.eqBands.getOrElse(idx) { 0f }
                        val dbValue = if (value >= 0f) {
                            (value * band.maxMb / 100f).roundToInt()
                        } else {
                            (-value * band.minMb / 100f).roundToInt()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = band.centerFreqLabel,
                                color = p.textSecondary,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.size(width = 58.dp, height = 18.dp)
                            )
                            CatomEqSlider(
                                value = value,
                                valueRange = -1f..1f,
                                centeredZero = true,
                                enabled = settings.eqEnabled,
                                onValueChange = { onEqBandChange(idx, it) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(28.dp)
                            )
                            Text(
                                text = if (dbValue > 0) "+$dbValue дБ" else "$dbValue дБ",
                                color = p.textMuted,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.size(width = 48.dp, height = 18.dp)
                            )
                        }
                    }

                    // Bass boost row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Бас",
                            color = p.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.size(width = 58.dp, height = 18.dp)
                        )
                        CatomEqSlider(
                            value = settings.bassBoost,
                            valueRange = 0f..1f,
                            centeredZero = false,
                            enabled = settings.eqEnabled,
                            onValueChange = onBassBoostChange,
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                        )
                        Text(
                            text = "${(settings.bassBoost * 100).roundToInt()}%",
                            color = p.textMuted,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.size(width = 48.dp, height = 18.dp)
                        )
                    }
                }
            }
        }

        // 4. Haptics
        item {
            SettingsCard(title = "Тактильный отклик") {
                SwitchRow(
                    label = "Револьвер в выборе волны",
                    caption = "Чёткие щелчки при прокрутке барабана",
                    checked = settings.hapticsRevolver,
                    onCheckedChange = {
                        onHapticsRevolverChange(it)
                        if (it) haptics.revolverLock(view)
                    }
                )
                SwitchRow(
                    label = "Щелчок нижней панели",
                    caption = "Классический отклик на вкладках",
                    checked = settings.hapticsDock,
                    onCheckedChange = {
                        onHapticsDockChange(it)
                        if (it) haptics.dockClick(view)
                    }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HapticStrength.entries.forEach { strength ->
                        ChoiceChipItem(
                            label = strength.label,
                            selected = settings.hapticStrength == strength,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onHapticStrengthChange(strength)
                                haptics.revolverTick(view)
                            }
                        )
                    }
                }
            }
        }

        // 5. Audio quality & Cache & Yandex Music offline notice
        item {
            SettingsCard(title = "Аудио и кэш") {
                Text(
                    text = "Качество потока",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        ChoiceChipItem(
                            label = quality.label,
                            selected = settings.audioQuality == quality,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                haptics.softTap(view)
                                onAudioQualityChange(quality)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Кэш CatomYmusiC",
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (settings.cacheLimitMb <= 0) {
                                "${formatBytes(cacheUsageBytes)} · без лимита"
                            } else {
                                val limitLabel = if (settings.cacheLimitMb >= 1024) {
                                    "${settings.cacheLimitMb / 1024} ГБ"
                                } else {
                                    "${settings.cacheLimitMb} МБ"
                                }
                                "${formatBytes(cacheUsageBytes)} из $limitLabel"
                            },
                            color = p.textMuted,
                            fontSize = 12.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    SmallActionButton(
                        label = "Очистить",
                        icon = CatomIcons.Trash,
                        onClick = {
                            haptics.dockClick(view)
                            onClearCache()
                        }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(512, 1024, 2048).forEach { limit ->
                            val label = if (limit >= 1024) "${limit / 1024} ГБ" else "$limit МБ"
                            ChoiceChipItem(
                                label = label,
                                selected = settings.cacheLimitMb == limit,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    haptics.softTap(view)
                                    onCacheLimitChange(limit)
                                }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChoiceChipItem(
                            label = "5 ГБ",
                            selected = settings.cacheLimitMb == 5120,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.softTap(view)
                                onCacheLimitChange(5120)
                            }
                        )
                        ChoiceChipItem(
                            label = "Без лимита",
                            selected = settings.cacheLimitMb <= 0,
                            modifier = Modifier.weight(1.4f),
                            onClick = {
                                haptics.softTap(view)
                                onCacheLimitChange(com.catom.ymusic.data.cache.AudioCacheManager.UNLIMITED_CACHE_LIMIT_MB)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(p.controlRadius))
                        .background(p.raised.copy(alpha = if (p.isLiquidGlass) 0.5f else 1f))
                        .border(1.dp, p.hairline, RoundedCornerShape(p.controlRadius))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (yandexCacheStatus.isOfficialAppInstalled) {
                            "Официальная Яндекс Музыка обнаружена"
                        } else {
                            "Локальные треки и кэш"
                        },
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = yandexCacheStatus.reason,
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Text(
                        text = "Найдено локальных треков: $localTrackCount",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SmallActionButton(
                            label = "Сканировать",
                            icon = CatomIcons.MusicNote,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.softTap(view)
                                onScanMediaStore()
                            }
                        )
                        SmallActionButton(
                            label = "Папка",
                            icon = CatomIcons.Folder,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.softTap(view)
                                onPickSafFolder()
                            }
                        )
                    }
                }
            }
        }

        // 6. About & attribution (CC BY 4.0 required by heydamir/unslop)
        item {
            SettingsCard(title = "О приложении") {
                com.catom.ymusic.ui.components.CatomBrandHeader(
                    badgeSize = 36.dp,
                    fontSize = 18.sp
                )
                Text(
                    text = "Версия ${BuildConfig.VERSION_NAME}",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "Минималистичный клиент с двумя системами оформления: Liquid Glass и Unslop. " +
                        "Режим Unslop основан на принципах скилла unslop от Damir Sokolovsky (@heydamir, CC BY 4.0, github.com/heydamir/unslop).",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Text(
                    text = "Автор: ivansedlyar0-star",
                    color = p.textMuted.copy(alpha = 0.72f),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    val p = LocalCatomPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .catomSurface(cornerRadius = p.panelRadius)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            color = p.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        content()
    }
}

@Composable
private fun SwitchRow(
    label: String,
    caption: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, color = p.textPrimary, fontSize = 14.sp)
            Text(text = caption, color = p.textMuted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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

@Composable
private fun ChoiceChipItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(p.controlRadius))
            .background(if (selected) p.raised else Color.Transparent)
            .border(
                width = if (selected) 1.2.dp else 1.dp,
                color = if (selected) p.accent else p.hairline,
                shape = RoundedCornerShape(p.controlRadius)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) p.textPrimary else p.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

@Composable
private fun SmallActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(p.controlRadius))
            .background(if (accent) p.accent else p.raised)
            .border(
                1.dp,
                if (accent) Color.Transparent else p.hairline,
                RoundedCornerShape(p.controlRadius)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent) p.onAccent else p.textPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = label,
            color = if (accent) p.onAccent else p.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L * 1024L) return "${bytes / 1024L} КБ"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format("%.1f ГБ", mb / 1024.0) else String.format("%.0f МБ", mb)
}

@Composable
private fun CatomEqSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    centeredZero: Boolean,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    CatomSlider(
        value = value,
        valueRange = valueRange,
        onValueChange = onValueChange,
        centeredZero = centeredZero,
        centerValue = 0f,
        enabled = enabled,
        modifier = modifier
    )
}

