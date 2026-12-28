package com.catom.ymusic.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackLyrics
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.playback.PlaybackState
import com.catom.ymusic.ui.components.TrackArtwork
import com.catom.ymusic.ui.components.VinylDisc
import com.catom.ymusic.ui.components.catomSurface
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.LocalCatomPalette

@Composable
fun WaveScreen(
    playback: PlaybackState,
    isWaveLoading: Boolean,
    isDemoMode: Boolean,
    vinylMode: Boolean,
    haptics: HapticsEngine,
    onOpenWavePicker: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onOpenAuth: () -> Unit,
    onTrackTitleClick: () -> Unit = {},
    onArtistClick: () -> Unit = {},
    onLoadLyrics: suspend (Track) -> TrackLyrics = { TrackLyrics() },
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val track = playback.currentTrack

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val duration = playback.durationMs.coerceAtLeast(1L)
    val liveFraction = (playback.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    val sliderValue = if (isScrubbing) scrubFraction else liveFraction
    val shownTimeMs = if (isScrubbing) (scrubFraction * duration).toLong() else playback.positionMs

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .catomSurface(
                    cornerRadius = p.panelRadius,
                    elevation = if (p.isLiquidGlass) 16.dp else 2.dp
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top wave label (tap opens the Dynamic Island revolver picker)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        haptics.dockClick(view)
                        onOpenWavePicker()
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = playback.activeWaveTitle,
                    color = p.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                if (isWaveLoading) {
                    CircularProgressIndicator(
                        color = p.accent,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(12.dp)
                    )
                } else {
                    Icon(
                        imageVector = CatomIcons.ChevronDown,
                        contentDescription = "Выбрать волну",
                        tint = p.textMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (isDemoMode || track?.source == TrackSource.DEMO) {
                Text(
                    text = "Предпросмотр · войти в Яндекс",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptics.softTap(view)
                            onOpenAuth()
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Cover art OR interactive spinning vinyl disc — flips 180° to reveal synced lyrics!
            var showLyrics by remember { mutableStateOf(false) }
            var lyricsLoading by remember { mutableStateOf(false) }
            var lyricsData by remember { mutableStateOf(TrackLyrics()) }
            val density = LocalDensity.current

            LaunchedEffect(track?.id, showLyrics) {
                if (showLyrics && track != null) {
                    lyricsLoading = true
                    lyricsData = onLoadLyrics(track)
                    lyricsLoading = false
                }
            }

            val flipAngle by animateFloatAsState(
                targetValue = if (showLyrics) 180f else 0f,
                animationSpec = tween(durationMillis = 480, easing = CatomEase),
                label = "artworkLyricsFlip"
            )
            val showBack = flipAngle > 90f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer {
                        rotationY = flipAngle
                        cameraDistance = 12f * density.density
                    },
                contentAlignment = Alignment.Center
            ) {
                // Front face (cover art or vinyl disc)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (showBack) 0f else 1f }
                ) {
                    if (vinylMode) {
                        VinylDisc(
                            track = track,
                            isPlaying = playback.isPlaying,
                            haptics = haptics,
                            onCenterTap = if (track != null && !showBack) {
                                { showLyrics = true }
                            } else null,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        var swipeAccum by remember { mutableFloatStateOf(0f) }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(track?.id, showBack) {
                                    if (showBack) return@pointerInput
                                    detectHorizontalDragGestures(
                                        onDragStart = { swipeAccum = 0f },
                                        onHorizontalDrag = { _, delta -> swipeAccum += delta },
                                        onDragEnd = {
                                            if (swipeAccum < -120f) {
                                                haptics.revolverTick(view)
                                                onNext()
                                            } else if (swipeAccum > 120f) {
                                                haptics.revolverTick(view)
                                                onPrevious()
                                            }
                                        }
                                    )
                                }
                                .clickable(
                                    enabled = track != null && !showBack,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    haptics.softTap(view)
                                    showLyrics = true
                                }
                        ) {
                            TrackArtwork(
                                track = track,
                                cornerRadius = p.artworkRadius,
                                sizePx = 1000,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (track?.isCached == true) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xA6000000)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = CatomIcons.Check,
                                        contentDescription = "В кэше",
                                        tint = p.positive,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Back face (synced / plain lyrics, counter-rotated 180° so text is readable)
                if (showBack) {
                    LyricsBackFace(
                        lyrics = lyricsData,
                        isLoading = lyricsLoading,
                        positionMs = playback.positionMs,
                        circular = vinylMode,
                        onSeek = { ms ->
                            haptics.softTap(view)
                            onSeek(ms)
                        },
                        onFlipBack = {
                            haptics.softTap(view)
                            showLyrics = false
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = 180f }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Track title + inline Heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = track?.title ?: if (isWaveLoading) "Загрузка волны…" else "Волна готова",
                            color = p.textPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(
                                    enabled = track != null && track.source == TrackSource.YANDEX,
                                    onClick = {
                                        haptics.softTap(view)
                                        onTrackTitleClick()
                                    }
                                )
                        )
                        if (track != null) {
                            val liked = track.isLiked
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        haptics.softTap(view)
                                        onToggleLike()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (liked) CatomIcons.HeartFilled else CatomIcons.Heart,
                                    contentDescription = if (liked) "Убрать из любимых" else "Добавить в любимые",
                                    tint = if (liked) p.accent else p.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track?.artist ?: "Откройте островок сверху, чтобы выбрать настроение",
                        color = p.textSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(
                                enabled = track != null && track.source == TrackSource.YANDEX,
                                onClick = {
                                    haptics.softTap(view)
                                    onArtistClick()
                                }
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Ultra-responsive custom seekbar + tabular timestamps
            Column(modifier = Modifier.fillMaxWidth()) {
                val trackActiveColor = if (p.isLiquidGlass) p.textPrimary else p.accent
                val trackInactiveColor = if (p.isDark) Color(0x38FFFFFF) else Color(0x28000000)
                val thumbScale by animateFloatAsState(
                    targetValue = if (isScrubbing) 1.3f else 1f,
                    animationSpec = tween(durationMillis = 120, easing = CatomEase),
                    label = "thumbScale"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .pointerInput(track?.id, duration) {
                            if (track == null) return@pointerInput
                            detectTapGestures(onTap = { offset ->
                                val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                haptics.softTap(view)
                                onSeek((f * duration).toLong())
                            })
                        }
                        .pointerInput(track?.id, duration) {
                            if (track == null) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isScrubbing = true
                                    scrubFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    scrubFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                    isScrubbing = false
                                    haptics.softTap(view)
                                    onSeek((scrubFraction * duration).toLong())
                                },
                                onDragCancel = { isScrubbing = false }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                    ) {
                        val centerY = size.height / 2f
                        val barH = if (isScrubbing) 6.dp.toPx() else 4.5.dp.toPx()
                        val thumbR = 6.5.dp.toPx() * thumbScale
                        val startX = thumbR
                        val endX = (size.width - thumbR).coerceAtLeast(startX)
                        val activeX = startX + (endX - startX) * sliderValue

                        drawLine(
                            color = trackInactiveColor,
                            start = Offset(startX, centerY),
                            end = Offset(endX, centerY),
                            strokeWidth = barH,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = if (track != null) trackActiveColor else p.textMuted,
                            start = Offset(startX, centerY),
                            end = Offset(activeX, centerY),
                            strokeWidth = barH,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = if (track != null) trackActiveColor else p.textMuted,
                            radius = thumbR,
                            center = Offset(activeX, centerY)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDuration(shownTimeMs),
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = formatDuration(playback.durationMs),
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Transport controls: quiet Dislike & Shuffle flanking dominant Prev / Play-Pause / Next
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportButton(
                    icon = CatomIcons.ThumbsDown,
                    contentDescription = "Не нравится",
                    size = 42.dp,
                    iconSize = 20.dp,
                    tint = p.textSecondary,
                    onClick = {
                        haptics.revolverLock(view)
                        onDislike()
                    }
                )
                TransportButton(
                    icon = CatomIcons.SkipPrev,
                    contentDescription = "Предыдущий трек",
                    size = 52.dp,
                    iconSize = 30.dp,
                    onClick = {
                        haptics.softTap(view)
                        onPrevious()
                    }
                )
                Box(contentAlignment = Alignment.Center) {
                    TransportButton(
                        icon = if (playback.isPlaying) CatomIcons.Pause else CatomIcons.Play,
                        contentDescription = if (playback.isPlaying) "Пауза" else "Играть",
                        size = 64.dp,
                        iconSize = 38.dp,
                        onClick = {
                            haptics.dockClick(view)
                            onTogglePlayPause()
                        }
                    )
                    if (playback.isBuffering) {
                        CircularProgressIndicator(
                            color = p.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
                TransportButton(
                    icon = CatomIcons.SkipNext,
                    contentDescription = "Следующий трек",
                    size = 52.dp,
                    iconSize = 30.dp,
                    onClick = {
                        haptics.softTap(view)
                        onNext()
                    }
                )
                TransportButton(
                    icon = CatomIcons.Shuffle,
                    contentDescription = "Перемешать",
                    size = 42.dp,
                    iconSize = 20.dp,
                    tint = if (playback.isShuffled) p.accent else p.textSecondary,
                    onClick = {
                        haptics.softTap(view)
                        onToggleShuffle()
                    }
                )
            }

            if (!playback.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = playback.errorMessage,
                    color = p.negative,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TransportButton(
    icon: ImageVector,
    contentDescription: String,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = tween(durationMillis = 100, easing = CatomEase),
        label = "transportScale"
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: p.textPrimary,
            modifier = Modifier.size(iconSize)
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

@Composable
private fun LyricsBackFace(
    lyrics: TrackLyrics,
    isLoading: Boolean,
    positionMs: Long,
    circular: Boolean,
    onSeek: (Long) -> Unit,
    onFlipBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val shape = if (circular) CircleShape else RoundedCornerShape(p.artworkRadius)
    val listState = rememberLazyListState()

    val activeIndex = remember(lyrics, positionMs) {
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) -1
        else lyrics.lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= positionMs }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lyrics.isSynced) {
            listState.animateScrollToItem(index = (activeIndex - 2).coerceAtLeast(0))
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                if (p.isDark) Color(0xE8121318) else Color(0xF0F4F5F9)
            )
            .border(1.dp, p.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFlipBack
            )
    ) {
        if (circular) {
            // Subtle vinyl grooves on the reverse side of the record
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                listOf(0.95f, 0.90f, 0.85f).forEachIndexed { idx, ratio ->
                    drawCircle(
                        color = if (idx % 2 == 0) Color(0x14FFFFFF) else Color(0x24000000),
                        radius = maxR * ratio,
                        center = c,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (circular) 34.dp else 18.dp,
                    vertical = if (circular) 24.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with subtle "Текст" label and flip-back button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onFlipBack
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (lyrics.isSynced) "Текст · синхрон" else "Текст",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            when {
                isLoading -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = p.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }

                lyrics.lines.isEmpty() -> Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Для этого трека текст не найден\nНажмите, чтобы вернуться",
                        color = p.textSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start
                ) {
                    itemsIndexed(lyrics.lines) { idx, line ->
                        val isActive = lyrics.isSynced && idx == activeIndex
                        val isPast = lyrics.isSynced && activeIndex >= 0 && idx < activeIndex
                        val lineTime = line.timeMs
                        Text(
                            text = line.text,
                            color = when {
                                isActive -> p.textPrimary
                                isPast -> p.textSecondary.copy(alpha = 0.55f)
                                lyrics.isSynced -> p.textSecondary.copy(alpha = 0.78f)
                                else -> p.textPrimary.copy(alpha = 0.9f)
                            },
                            fontSize = if (isActive) 18.sp else 15.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = if (isActive) 24.sp else 21.sp,
                            textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    if (lineTime != null) {
                                        onSeek(lineTime)
                                    } else {
                                        onFlipBack()
                                    }
                                }
                                .padding(vertical = 2.dp)
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
