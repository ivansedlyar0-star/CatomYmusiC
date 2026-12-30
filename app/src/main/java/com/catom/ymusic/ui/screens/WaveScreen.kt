package com.catom.ymusic.ui.screens

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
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
import kotlin.math.abs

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
    lyricsTextScale: Float = 1.15f,
    lyricsOffsetMs: Long = 0L,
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
                    lyricsData = TrackLyrics()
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
                            playbackSpeed = playback.playbackSpeed,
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
                        track = track,
                        lyrics = lyricsData,
                        isLoading = lyricsLoading,
                        positionMs = playback.positionMs,
                        playbackSpeed = playback.playbackSpeed,
                        lyricsTextScale = lyricsTextScale,
                        lyricsOffsetMs = lyricsOffsetMs,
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
    track: Track?,
    lyrics: TrackLyrics,
    isLoading: Boolean,
    positionMs: Long,
    playbackSpeed: Float,
    lyricsTextScale: Float,
    lyricsOffsetMs: Long,
    circular: Boolean,
    onSeek: (Long) -> Unit,
    onFlipBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val shape = if (circular) CircleShape else RoundedCornerShape(p.artworkRadius)
    val coverUrl = track?.coverUrl(400)

    // Speed-scaled lookahead (~110ms at 1.0x) + user offset so scroll lands right on the vocal
    val effectivePosMs = (positionMs + lyricsOffsetMs + (110f * playbackSpeed).toLong()).coerceAtLeast(0L)
    val activeIndex = remember(lyrics, effectivePosMs) {
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) -1
        else lyrics.lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= effectivePosMs }
    }

    val glassFill = if (p.isLiquidGlass) {
        Brush.verticalGradient(
            colors = if (p.isDark) {
                listOf(
                    Color(0x5C2C2F3A),
                    Color(0x3D171920),
                    Color(0x521B1D24)
                )
            } else {
                listOf(
                    Color(0xB8FFFFFF),
                    Color(0x8FEFF1F6),
                    Color(0xA6FFFFFF)
                )
            }
        )
    } else {
        Brush.verticalGradient(listOf(p.raised, p.raised))
    }

    val rimBrush = if (p.isLiquidGlass) {
        Brush.linearGradient(colors = listOf(p.specularTop, p.hairline, p.specularBottom))
    } else {
        Brush.linearGradient(colors = listOf(p.hairline, p.hairline))
    }

    Box(
        modifier = modifier
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFlipBack
            )
    ) {
        // Subtle blurred artwork bleeding through frosted Liquid Glass
        if (p.isLiquidGlass && coverUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverUrl)
                    .crossfade(220)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.14f
                        scaleY = 1.14f
                        alpha = if (p.isDark) 0.22f else 0.16f
                    }
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(26.dp)
                        } else {
                            Modifier
                        }
                    )
            )
        }

        // Translucent frosted glass body + top highlight sheen + specular rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(glassFill)
                .then(
                    if (p.isLiquidGlass) {
                        Modifier.background(
                            Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = if (p.isDark) 0.09f else 0.28f),
                                0.30f to Color.Transparent,
                                1.0f to Color.Transparent
                            )
                        )
                    } else {
                        Modifier
                    }
                )
                .border(width = 1.dp, brush = rimBrush, shape = shape)
        )

        if (circular) {
            // Subtle glass vinyl grooves on the reverse side of the record
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                listOf(0.95f, 0.90f, 0.85f).forEachIndexed { idx, ratio ->
                    drawCircle(
                        color = if (idx % 2 == 0) Color(0x1CFFFFFF) else Color(0x1F000000),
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
            // Top bar with subtle "Текст" label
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
                val speedBadge = if (abs(playbackSpeed - 1.0f) > 0.02f) {
                    " · ${String.format("%.2f×", playbackSpeed)}"
                } else {
                    ""
                }
                Text(
                    text = (if (lyrics.isSynced) "Текст · синхрон" else "Текст") + speedBadge,
                    color = p.textSecondary.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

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

                else -> LyricsSpotlightList(
                    lyrics = lyrics,
                    activeIndex = activeIndex,
                    circular = circular,
                    textScale = lyricsTextScale,
                    onLineClick = { _, lineTime ->
                        if (lineTime != null) {
                            onSeek(lineTime)
                        } else {
                            onFlipBack()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Shared 2-line spotlight lyrics renderer used by WaveScreen LyricsBackFace and the
 * Settings live preview card. Highlights ~2 focal lines cleanly while keeping upper/lower
 * neighbor lines soft and dim with smooth alpha & scale transitions.
 */
@Composable
internal fun LyricsSpotlightList(
    lyrics: TrackLyrics,
    activeIndex: Int,
    circular: Boolean,
    textScale: Float,
    onLineClick: (idx: Int, timeMs: Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val listState = rememberLazyListState()
    val clampedScale = textScale.coerceIn(0.80f, 1.85f)
    val baseFontSizeSp = 15.5f * clampedScale
    val baseLineHeightSp = 21.0f * clampedScale

    LaunchedEffect(activeIndex, lyrics.isSynced) {
        if (lyrics.isSynced && activeIndex >= 0 && activeIndex < lyrics.lines.size) {
            listState.animateScrollToItem(index = activeIndex)
        }
    }

    val centerFocusIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) 0
            else {
                val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                visible.minByOrNull { abs(it.offset + it.size / 2f - mid) }?.index ?: 0
            }
        }
    }

    val focalIdx = if (lyrics.isSynced) activeIndex else centerFocusIndex

    BoxWithConstraints(modifier = modifier) {
        val padVertical = (maxHeight * 0.34f).coerceAtLeast(32.dp)

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(vertical = padVertical),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.14f to Color.Black,
                            0.86f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                },
            verticalArrangement = Arrangement.spacedBy(11.dp),
            horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start
        ) {
            itemsIndexed(lyrics.lines) { idx, line ->
                val targetAlpha: Float
                val targetScale: Float
                val weight: FontWeight
                val baseColor: Color

                when {
                    focalIdx < 0 -> {
                        when (idx) {
                            0 -> {
                                targetAlpha = 0.68f
                                targetScale = 0.94f
                                weight = FontWeight.SemiBold
                                baseColor = p.textPrimary
                            }
                            1 -> {
                                targetAlpha = 0.30f
                                targetScale = 0.85f
                                weight = FontWeight.Normal
                                baseColor = p.textSecondary
                            }
                            else -> {
                                targetAlpha = 0.12f
                                targetScale = 0.78f
                                weight = FontWeight.Normal
                                baseColor = p.textMuted
                            }
                        }
                    }
                    idx == focalIdx -> {
                        targetAlpha = 1.0f
                        targetScale = 1.0f
                        weight = FontWeight.Bold
                        baseColor = p.textPrimary
                    }
                    idx == focalIdx + 1 -> {
                        targetAlpha = 0.64f
                        targetScale = 0.91f
                        weight = FontWeight.SemiBold
                        baseColor = p.textPrimary
                    }
                    idx == focalIdx - 1 || idx == focalIdx + 2 -> {
                        targetAlpha = 0.22f
                        targetScale = 0.82f
                        weight = FontWeight.Normal
                        baseColor = p.textSecondary
                    }
                    else -> {
                        targetAlpha = 0.09f
                        targetScale = 0.76f
                        weight = FontWeight.Normal
                        baseColor = p.textMuted
                    }
                }

                val animAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = tween(durationMillis = 260, easing = CatomEase),
                    label = "lyricAlpha"
                )
                val animScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = tween(durationMillis = 280, easing = CatomEase),
                    label = "lyricScale"
                )

                Text(
                    text = line.text,
                    color = baseColor,
                    fontSize = baseFontSizeSp.sp,
                    fontWeight = weight,
                    lineHeight = baseLineHeightSp.sp,
                    textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = animAlpha
                            scaleX = animScale
                            scaleY = animScale
                            transformOrigin = if (circular) {
                                TransformOrigin.Center
                            } else {
                                TransformOrigin(0f, 0.5f)
                            }
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onLineClick(idx, line.timeMs) }
                        .padding(vertical = 2.dp)
                )
            }
        }
    }
}

