package com.catom.ymusic.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.catom.ymusic.data.api.FavoritesViewMode
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackMood
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.data.api.YandexMusicApi
import com.catom.ymusic.ui.components.TrackArtwork
import com.catom.ymusic.ui.components.catomSurface
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class BulkDownloadState(
    val active: Boolean = false,
    val done: Int = 0,
    val total: Int = 0
)

@Composable
fun FavoritesScreen(
    likedTracks: List<Track>,
    offlineTracks: List<Track>,
    localTracks: List<Track>,
    cachedIds: Set<String>,
    downloadingIds: Set<String>,
    bulkDownload: BulkDownloadState,
    currentTrackId: String?,
    isLoadingLikes: Boolean,
    favoriteMoodIds: Map<TrackMood, Set<String>>,
    isMoodBoostLoading: Boolean,
    viewMode: FavoritesViewMode,
    revolverSpeed: Float,
    revolverGlide: Float,
    haptics: HapticsEngine,
    onViewModeChange: (FavoritesViewMode) -> Unit,
    onMoodSelected: (TrackMood) -> Unit,
    onPlayList: (List<Track>, Int, String, String) -> Unit,
    onRefreshLikes: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onDownloadAll: (List<Track>) -> Unit,
    onCancelDownloadAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    var section by remember { mutableIntStateOf(0) } // 0 = Любимые, 1 = Офлайн и файлы
    var query by remember { mutableStateOf("") }
    var selectedMood by remember { mutableStateOf(TrackMood.ALL) }

    val combinedOffline = remember(offlineTracks, localTracks) {
        val ids = HashSet<String>()
        (offlineTracks + localTracks).filter { ids.add(it.id) }
    }
    val sourceList = if (section == 0) likedTracks else combinedOffline
    val moodBoostSet = remember(selectedMood, favoriteMoodIds) {
        favoriteMoodIds[selectedMood].orEmpty()
    }
    val filtered = remember(sourceList, query, section, selectedMood, moodBoostSet) {
        val q = query.trim().lowercase()
        val searched = if (q.isEmpty()) sourceList
        else sourceList.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
        if (section == 0 && selectedMood != TrackMood.ALL) {
            val matched = searched.filter { YandexMusicApi.matchesMood(it, selectedMood, moodBoostSet) }
            // Promote Yandex Rotor mood-verified matches first
            val boosted = matched.filter { it.id in moodBoostSet }
            val rest = matched.filterNot { it.id in moodBoostSet }
            boosted + rest
        } else {
            searched
        }
    }

    val playbackSourceTitle = when {
        section == 1 -> "Офлайн и файлы"
        selectedMood == TrackMood.ALL -> "Любимые треки"
        else -> "Любимые · ${selectedMood.label}"
    }
    val playbackSourceId = if (section == 0) "collection:favorites" else "collection:offline"

    val yandexPendingCount = remember(filtered, cachedIds) {
        filtered.count { it.source == TrackSource.YANDEX && it.id !in cachedIds }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (section == 0) "Любимые треки" else "Офлайн и файлы",
                    color = p.textPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = if (section == 0 && selectedMood != TrackMood.ALL) {
                        "${pluralTracks(filtered.size)} · ${selectedMood.label}"
                    } else {
                        pluralTracks(filtered.size)
                    },
                    color = p.textMuted,
                    fontSize = 13.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (section == 0 && (yandexPendingCount > 0 || bulkDownload.active)) {
                    HeaderIconButton(
                        icon = if (bulkDownload.active) CatomIcons.StopSquare else CatomIcons.Download,
                        contentDescription = if (bulkDownload.active) "Остановить загрузку" else "Скачать все треки",
                        tint = if (bulkDownload.active) p.accent else p.textPrimary,
                        onClick = {
                            haptics.dockClick(view)
                            if (bulkDownload.active) {
                                onCancelDownloadAll()
                            } else {
                                onDownloadAll(filtered)
                            }
                        }
                    )
                }
                HeaderIconButton(
                    icon = CatomIcons.Shuffle,
                    contentDescription = "Перемешать",
                    onClick = {
                        if (filtered.isNotEmpty()) {
                            haptics.dockClick(view)
                            onPlayList(filtered.shuffled(), 0, playbackSourceTitle, playbackSourceId)
                        }
                    }
                )
                HeaderIconButton(
                    icon = CatomIcons.Refresh,
                    contentDescription = "Обновить",
                    onClick = {
                        haptics.softTap(view)
                        onRefreshLikes()
                    }
                )
            }
        }

        // Bulk download progress bar
        if (bulkDownload.active && bulkDownload.total > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .catomSurface(cornerRadius = p.controlRadius)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Скачивание всех треков…",
                        color = p.textPrimary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${bulkDownload.done} / ${bulkDownload.total}",
                        color = p.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                LinearProgressIndicator(
                    progress = { (bulkDownload.done.toFloat() / bulkDownload.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    color = p.accent,
                    trackColor = p.hairline.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Segmented switcher (Любимые / Офлайн и файлы)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .catomSurface(cornerRadius = p.controlRadius)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentTab(
                label = "Любимые",
                selected = section == 0,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.softTap(view)
                    section = 0
                }
            )
            SegmentTab(
                label = "Офлайн и файлы",
                selected = section == 1,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.softTap(view)
                    section = 1
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Search box + 4-mode view switcher row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .catomSurface(cornerRadius = p.controlRadius)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = CatomIcons.Search,
                    contentDescription = null,
                    tint = p.textMuted,
                    modifier = Modifier.size(16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(text = "Поиск", color = p.textMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = p.textPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = CatomIcons.Close,
                        contentDescription = "Очистить",
                        tint = p.textMuted,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { query = "" }
                    )
                }
            }

            // Compact 4-mode icon bar: List / Vertical Drum / Horizontal Cover Flow / Rhythia Grid
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .catomSurface(cornerRadius = p.controlRadius)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewModeIconButton(CatomIcons.ListRows, viewMode == FavoritesViewMode.LIST) {
                    haptics.dockClick(view)
                    onViewModeChange(FavoritesViewMode.LIST)
                }
                ViewModeIconButton(CatomIcons.CarouselV, viewMode == FavoritesViewMode.REVOLVER_VERTICAL) {
                    haptics.dockClick(view)
                    onViewModeChange(FavoritesViewMode.REVOLVER_VERTICAL)
                }
                ViewModeIconButton(CatomIcons.CarouselH, viewMode == FavoritesViewMode.REVOLVER_HORIZONTAL) {
                    haptics.dockClick(view)
                    onViewModeChange(FavoritesViewMode.REVOLVER_HORIZONTAL)
                }
                ViewModeIconButton(CatomIcons.GridTiles, viewMode == FavoritesViewMode.RHYTHIA_GRID) {
                    haptics.dockClick(view)
                    onViewModeChange(FavoritesViewMode.RHYTHIA_GRID)
                }
            }
        }

        // Compact mood filter bar for Favorites
        if (section == 0 && likedTracks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TrackMood.entries.forEach { mood ->
                    val selected = selectedMood == mood
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(RoundedCornerShape(p.controlRadius))
                            .background(if (selected) p.raised else p.raised.copy(alpha = 0.35f))
                            .border(
                                width = if (selected) 1.dp else 0.8.dp,
                                color = if (selected) p.accent else p.hairline,
                                shape = RoundedCornerShape(p.controlRadius)
                            )
                            .clickable {
                                haptics.softTap(view)
                                selectedMood = mood
                                onMoodSelected(mood)
                            }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = mood.label,
                            color = if (selected) p.textPrimary else p.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1
                        )
                        if (selected && isMoodBoostLoading && mood.rotorMoodEnergy != null) {
                            CircularProgressIndicator(
                                color = p.accent,
                                strokeWidth = 1.4.dp,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isLoadingLikes && sourceList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        section == 1 -> "Скачанные и локальные треки появятся здесь"
                        selectedMood != TrackMood.ALL && query.isEmpty() ->
                            "Не нашли треков с настроением «${selectedMood.label}»"
                        else -> "Пока нет любимых треков"
                    },
                    color = p.textMuted,
                    fontSize = 14.sp
                )
            }
        } else {
            when (viewMode) {
                FavoritesViewMode.LIST -> TrackListView(
                    tracks = filtered,
                    section = section,
                    cachedIds = cachedIds,
                    downloadingIds = downloadingIds,
                    currentTrackId = currentTrackId,
                    haptics = haptics,
                    onPlay = { idx -> onPlayList(filtered, idx, playbackSourceTitle, playbackSourceId) },
                    onToggleLike = onToggleLike,
                    onDownloadTrack = onDownloadTrack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                FavoritesViewMode.REVOLVER_VERTICAL -> VerticalRevolverView(
                    tracks = filtered,
                    cachedIds = cachedIds,
                    currentTrackId = currentTrackId,
                    speed = revolverSpeed,
                    glide = revolverGlide,
                    haptics = haptics,
                    onPlay = { idx -> onPlayList(filtered, idx, playbackSourceTitle, playbackSourceId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                FavoritesViewMode.REVOLVER_HORIZONTAL -> HorizontalCoverFlowView(
                    tracks = filtered,
                    cachedIds = cachedIds,
                    currentTrackId = currentTrackId,
                    speed = revolverSpeed,
                    glide = revolverGlide,
                    haptics = haptics,
                    onPlay = { idx -> onPlayList(filtered, idx, playbackSourceTitle, playbackSourceId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                FavoritesViewMode.RHYTHIA_GRID -> RhythiaTileGridView(
                    tracks = filtered,
                    cachedIds = cachedIds,
                    currentTrackId = currentTrackId,
                    haptics = haptics,
                    onPlay = { idx -> onPlayList(filtered, idx, playbackSourceTitle, playbackSourceId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TrackListView(
    tracks: List<Track>,
    section: Int,
    cachedIds: Set<String>,
    downloadingIds: Set<String>,
    currentTrackId: String?,
    haptics: HapticsEngine,
    onPlay: (Int) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current

    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        itemsIndexed(tracks, key = { _, item -> "${section}_${item.id}" }) { idx, track ->
            val isCurrent = track.id == currentTrackId
            val isCached = if (track.source == TrackSource.YANDEX) track.id in cachedIds else track.isCached
            val isDownloading = track.id in downloadingIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .catomSurface(
                        cornerRadius = p.cardRadius,
                        raised = isCurrent
                    )
                    .clickable {
                        haptics.softTap(view)
                        onPlay(idx)
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TrackArtwork(
                    track = track,
                    cornerRadius = (p.cardRadius - 8.dp).coerceAtLeast(6.dp),
                    sizePx = 200,
                    modifier = Modifier.size(48.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = if (isCurrent) p.accent else p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isCached) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(p.positive)
                            )
                        }
                        Text(
                            text = track.artist,
                            color = p.textSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                Text(
                    text = formatDuration(track.durationMs),
                    color = p.textMuted,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                if (track.source == TrackSource.YANDEX) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isDownloading && !isCached) {
                                haptics.softTap(view)
                                onDownloadTrack(track)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isDownloading -> CircularProgressIndicator(
                                color = p.accent,
                                strokeWidth = 1.8.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            isCached -> Icon(
                                imageVector = CatomIcons.Check,
                                contentDescription = "Сохранено",
                                tint = p.positive,
                                modifier = Modifier.size(17.dp)
                            )
                            else -> Icon(
                                imageVector = CatomIcons.Download,
                                contentDescription = "Сохранить офлайн",
                                tint = p.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
                if (section == 0) {
                    Icon(
                        imageVector = if (track.isLiked) CatomIcons.HeartFilled else CatomIcons.Heart,
                        contentDescription = "Убрать из любимых",
                        tint = if (track.isLiked) p.accent else p.textMuted,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.softTap(view)
                                onToggleLike(track)
                            }
                            .padding(4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Old-school vertical wheel/revolver drum selector for tracks.
 */
@Composable
private fun VerticalRevolverView(
    tracks: List<Track>,
    cachedIds: Set<String>,
    currentTrackId: String?,
    speed: Float,
    glide: Float,
    haptics: HapticsEngine,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val startIdx = remember(currentTrackId, tracks.size) {
        val found = tracks.indexOfFirst { it.id == currentTrackId }
        if (found >= 0) found else 2.coerceAtMost((tracks.size - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(initialPage = startIdx, pageCount = { tracks.size })
    val scope = rememberCoroutineScope()
    var lastTick by remember { mutableIntStateOf(startIdx) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page != lastTick) {
                    lastTick = page
                    haptics.revolverTick(view)
                }
            }
    }

    val safeSpeed = speed.coerceIn(0.4f, 1.8f)
    val safeGlide = glide.coerceIn(0f, 1f)
    val maxJump = (lerp(4f, 28f, safeGlide) * safeSpeed).roundToInt().coerceIn(2, 40)
    val snapMs = (lerp(180f, 760f, safeGlide) / safeSpeed.coerceAtLeast(0.55f)).roundToInt()

    val fling = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(maxJump),
        snapAnimationSpec = androidx.compose.animation.core.tween(
            durationMillis = snapMs,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
        ),
        snapPositionalThreshold = lerp(0.42f, 0.22f, safeGlide)
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 92.dp)
    ) {
            val cardH = 88.dp
            val vPad = ((maxHeight - cardH) / 2f).coerceAtLeast(24.dp)
            val camDist = 12f

            VerticalPager(
                state = pagerState,
                pageSize = PageSize.Fixed(cardH),
                contentPadding = PaddingValues(vertical = vPad),
                pageSpacing = 8.dp,
                flingBehavior = fling,
                beyondViewportPageCount = 7,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val track = tracks[page]
                val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val dist = abs(offset).coerceIn(0f, 3f)
                val scale = lerp(1f, 0.78f, (dist / 2.2f).coerceIn(0f, 1f))
                val alphaVal = lerp(1f, 0.36f, (dist / 2.2f).coerceIn(0f, 1f))
                val isCenter = dist < 0.35f
                val isCached = if (track.source == TrackSource.YANDEX) track.id in cachedIds else track.isCached

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = alphaVal
                            rotationX = (offset * 18f).coerceIn(-40f, 40f)
                            cameraDistance = camDist
                        }
                        .catomSurface(
                            cornerRadius = p.cardRadius,
                            raised = isCenter
                        )
                        .then(
                            if (isCenter) {
                                Modifier.border(1.2.dp, p.accent, RoundedCornerShape(p.cardRadius))
                            } else Modifier
                        )
                        .clickable {
                            if (page == pagerState.currentPage) {
                                haptics.revolverLock(view)
                                onPlay(page)
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page,
                                        animationSpec = androidx.compose.animation.core.tween(
                                            (340f / safeSpeed.coerceAtLeast(0.6f)).roundToInt(),
                                            easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                                        )
                                    )
                                }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackArtwork(
                        track = track,
                        cornerRadius = 10.dp,
                        sizePx = 200,
                        modifier = Modifier.size(62.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = if (track.id == currentTrackId || isCenter) p.textPrimary else p.textSecondary,
                            fontSize = 16.sp,
                            fontWeight = if (isCenter) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isCached) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(p.positive)
                                )
                            }
                            Text(
                                text = track.artist,
                                color = p.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = formatDuration(track.durationMs),
                        color = p.textMuted,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
}

/**
 * Classic angled 3D Cover Flow carousel matching user sketch with
 * customizable speed and weighted coasting glide.
 */
@Composable
private fun HorizontalCoverFlowView(
    tracks: List<Track>,
    cachedIds: Set<String>,
    currentTrackId: String?,
    speed: Float,
    glide: Float,
    haptics: HapticsEngine,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val startIdx = remember(currentTrackId, tracks.size) {
        val found = tracks.indexOfFirst { it.id == currentTrackId }
        if (found >= 0) found else 2.coerceAtMost((tracks.size - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(initialPage = startIdx, pageCount = { tracks.size })
    val scope = rememberCoroutineScope()
    var lastTick by remember { mutableIntStateOf(startIdx) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (page != lastTick) {
                    lastTick = page
                    haptics.revolverTick(view)
                }
            }
    }

    val safeSpeed = speed.coerceIn(0.4f, 1.8f)
    val safeGlide = glide.coerceIn(0f, 1f)
    val maxJump = (lerp(4f, 28f, safeGlide) * safeSpeed).roundToInt().coerceIn(2, 40)
    val snapMs = (lerp(180f, 780f, safeGlide) / safeSpeed.coerceAtLeast(0.55f)).roundToInt()

    val fling = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(maxJump),
        snapAnimationSpec = androidx.compose.animation.core.tween(
            durationMillis = snapMs,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
        ),
        snapPositionalThreshold = lerp(0.42f, 0.22f, safeGlide)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
            ) {
                val cardW = 160.dp
                val hPad = ((maxWidth - cardW) / 2f).coerceAtLeast(16.dp)
                val density = LocalDensity.current
                val camDist = 7.5f

                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(cardW),
                    contentPadding = PaddingValues(horizontal = hPad, vertical = 14.dp),
                    pageSpacing = 12.dp,
                    flingBehavior = fling,
                    beyondViewportPageCount = 6,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                val track = tracks[page]
                val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                val dist = abs(offset).coerceIn(0f, 3f)
                val scale = lerp(1f, 0.88f, (dist / 2.2f).coerceIn(0f, 1f))
                val alphaVal = when {
                    dist > 2.6f -> 0f
                    else -> lerp(1f, 0.45f, (dist / 2.4f).coerceIn(0f, 1f))
                }
                // Hinge adjacent cards along their inner seam so tall edges flank center card
                // while outer edges swing sharply away into perspective.
                val hingeOrigin = when {
                    offset > 0f -> TransformOrigin(1f, 0.5f)
                    offset < 0f -> TransformOrigin(0f, 0.5f)
                    else -> TransformOrigin.Center
                }
                val rotY = when {
                    dist <= 1f -> offset * -58f
                    else -> {
                        val sign = if (offset > 0f) -1f else 1f
                        sign * lerp(58f, 72f, ((dist - 1f) / 1.2f).coerceIn(0f, 1f))
                    }
                }
                // Pull outer cards (|offset| > 1) inward so the next card peeks at the edge like a book stack.
                val inwardPullPx = with(density) {
                    val pull = ((dist - 1f).coerceAtLeast(0f) * 96.dp.toPx())
                    if (offset > 0f) pull else -pull
                }
                val isCenter = dist < 0.35f

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(10f - dist)
                        .graphicsLayer {
                            transformOrigin = hingeOrigin
                            scaleX = scale
                            scaleY = scale
                            alpha = alphaVal
                            rotationY = rotY
                            translationX = inwardPullPx
                            cameraDistance = camDist
                        }
                        .catomSurface(cornerRadius = p.panelRadius)
                        .then(
                            if (isCenter) {
                                Modifier.border(1.5.dp, p.accent, RoundedCornerShape(p.panelRadius))
                            } else Modifier
                        )
                        .clickable {
                            if (page == pagerState.currentPage) {
                                haptics.revolverLock(view)
                                onPlay(page)
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page,
                                        animationSpec = androidx.compose.animation.core.tween(
                                            340,
                                            easing = androidx.compose.animation.core.CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
                                        )
                                    )
                                }
                            }
                        }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TrackArtwork(
                            track = track,
                            cornerRadius = (p.panelRadius - 8.dp).coerceAtLeast(10.dp),
                            sizePx = 400,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = track.title,
                                color = p.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                                color = p.textMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${pagerState.currentPage + 1} / ${tracks.size}",
            color = p.textMuted,
            fontSize = 12.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * Rhythia-inspired full-bleed rounded artwork tile grid with gallery-style pinch zoom:
 * pinching out smoothly steps columns 2×2 → 4×4 → 8×8 anchored to the pinch midpoint,
 * pinching in restores larger cards.
 */
@Composable
private fun RhythiaTileGridView(
    tracks: List<Track>,
    cachedIds: Set<String>,
    currentTrackId: String?,
    haptics: HapticsEngine,
    onPlay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val tileBorders = remember {
        listOf(
            Color(0xFF9C5EC9),
            Color(0xFF4CA873),
            Color(0xFF5A8DEE),
            Color(0xFFD08C46),
            Color(0xFFC95A6B)
        )
    }

    val zoomLevels = remember { listOf(2, 4, 8) }
    var levelIndex by remember { mutableIntStateOf(0) } // 0 -> 2 cols, 1 -> 4 cols, 2 -> 8 cols
    val columns = zoomLevels[levelIndex]
    val gridState = rememberLazyGridState()
    var pendingAnchorIndex by remember { mutableStateOf<Int?>(null) }
    val visualScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(columns) {
        val anchor = pendingAnchorIndex
        if (anchor != null) {
            pendingAnchorIndex = null
            if (tracks.isNotEmpty()) {
                gridState.scrollToItem(anchor.coerceIn(0, tracks.lastIndex))
            }
        }
    }

    fun findAnchorItem(centroid: androidx.compose.ui.geometry.Offset): Int? {
        val items = gridState.layoutInfo.visibleItemsInfo
        if (items.isEmpty()) return null
        return items.minByOrNull { info ->
            val cx = info.offset.x + info.size.width / 2f
            val cy = info.offset.y + info.size.height / 2f
            val dx = cx - centroid.x
            val dy = cy - centroid.y
            dx * dx + dy * dy
        }?.index
    }

    val spacing = when (columns) {
        2 -> 10.dp
        4 -> 5.dp
        else -> 2.dp
    }
    val cornerDp = when {
        p.isLiquidGlass && columns == 2 -> 16.dp
        p.isLiquidGlass && columns == 4 -> 9.dp
        p.isLiquidGlass -> 3.dp
        columns == 2 -> 10.dp
        columns == 4 -> 5.dp
        else -> 2.dp
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(tracks.size) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var gestureZoom = 1f
                    var didPinch = false
                    do {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            didPinch = true
                            val zoomChange = event.calculateZoom()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoomChange != 1f) {
                                gestureZoom *= zoomChange
                                when {
                                    gestureZoom <= 0.78f && levelIndex < zoomLevels.lastIndex -> {
                                        pendingAnchorIndex = findAnchorItem(centroid)
                                        levelIndex += 1
                                        gestureZoom = 1f
                                        haptics.revolverTick(view)
                                        scope.launch {
                                            visualScale.snapTo(1.10f)
                                            visualScale.animateTo(
                                                1f,
                                                spring(dampingRatio = 0.80f, stiffness = 420f)
                                            )
                                        }
                                    }
                                    gestureZoom >= 1.28f && levelIndex > 0 -> {
                                        pendingAnchorIndex = findAnchorItem(centroid)
                                        levelIndex -= 1
                                        gestureZoom = 1f
                                        haptics.revolverTick(view)
                                        scope.launch {
                                            visualScale.snapTo(0.90f)
                                            visualScale.animateTo(
                                                1f,
                                                spring(dampingRatio = 0.80f, stiffness = 420f)
                                            )
                                        }
                                    }
                                    else -> {
                                        val damped = when {
                                            levelIndex == 0 && gestureZoom > 1f ->
                                                1f + (gestureZoom - 1f) * 0.14f
                                            levelIndex == zoomLevels.lastIndex && gestureZoom < 1f ->
                                                1f - (1f - gestureZoom) * 0.14f
                                            else -> gestureZoom.coerceIn(0.82f, 1.22f)
                                        }
                                        scope.launch { visualScale.snapTo(damped) }
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        } else if (didPinch) {
                            // Consume trailing single-finger events after releasing a pinch
                            // so lifting one finger slightly before the other does not tap a tile.
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })

                    if (didPinch) {
                        scope.launch {
                            visualScale.animateTo(
                                1f,
                                spring(dampingRatio = 0.82f, stiffness = 460f)
                            )
                        }
                    }
                }
            }
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = visualScale.value
                    scaleY = visualScale.value
                },
            verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            itemsIndexed(tracks, key = { _, item -> "grid_${item.id}" }) { idx, track ->
                val isCurrent = track.id == currentTrackId
                val isCached = if (track.source == TrackSource.YANDEX) track.id in cachedIds else track.isCached
                val tileShape = RoundedCornerShape(cornerDp)
                val borderTint = when {
                    isCurrent -> p.accent
                    p.isLiquidGlass -> tileBorders[abs(track.id.hashCode()) % tileBorders.size].copy(
                        alpha = when (columns) {
                            2 -> 0.72f
                            4 -> 0.52f
                            else -> 0.25f
                        }
                    )
                    else -> p.hairline
                }
                val borderWidth = when {
                    isCurrent && columns == 8 -> 1.5.dp
                    isCurrent -> 2.dp
                    columns == 8 -> 0.5.dp
                    columns == 4 -> 0.8.dp
                    else -> 1.2.dp
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(tileShape)
                        .border(
                            width = borderWidth,
                            color = borderTint,
                            shape = tileShape
                        )
                        .clickable {
                            haptics.softTap(view)
                            onPlay(idx)
                        }
                ) {
                    TrackArtwork(
                        track = track,
                        cornerRadius = 0.dp,
                        sizePx = 400,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (columns == 2) {
                        // Dark bottom scrim for legible text over any artwork
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x40000000),
                                        0.35f to Color.Transparent,
                                        0.58f to Color(0x66000000),
                                        1.0f to Color(0xDD0A0B0E)
                                    )
                                )
                        )

                        // Top badges matching Rhythia card structure
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                                .align(Alignment.TopCenter),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeLabel = when {
                                track.source == TrackSource.LOCAL_DEVICE -> "ФАЙЛ"
                                isCached -> "КЭШ"
                                track.isLiked -> "ЛАЙК"
                                else -> ""
                            }
                            if (badgeLabel.isNotEmpty()) {
                                Text(
                                    text = badgeLabel,
                                    color = Color(0xFFEDEDED),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xA6000000))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else {
                                Spacer(modifier = Modifier.size(1.dp))
                            }
                            Text(
                                text = formatDuration(track.durationMs),
                                color = Color(0xFFEDEDED),
                                fontSize = 10.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xA6000000))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Bottom title & artist
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = track.title,
                                color = if (isCurrent) p.accent else Color(0xFFF5F6F8),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                color = Color(0xFFC4C6CE),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (columns == 4) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.48f to Color.Transparent,
                                        1.0f to Color(0xD60A0B0E)
                                    )
                                )
                        )
                        Text(
                            text = track.title,
                            color = if (isCurrent) p.accent else Color(0xFFF2F3F6),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (columns > 2) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .clip(CircleShape)
                    .background(p.raised.copy(alpha = 0.92f))
                    .border(1.dp, p.hairline, CircleShape)
                    .clickable {
                        haptics.softTap(view)
                        pendingAnchorIndex = gridState.firstVisibleItemIndex
                        levelIndex = 0
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${columns}×${columns} · Сброс",
                    color = p.textPrimary,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Box(
        modifier = Modifier
            .size(36.dp)
            .catomSurface(cornerRadius = p.controlRadius)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: p.textPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ViewModeIconButton(
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val radius = (p.controlRadius - 2.dp).coerceAtLeast(6.dp)
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(radius))
            .background(if (selected) p.raised else Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, p.accent, RoundedCornerShape(radius))
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) p.accent else p.textMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun SegmentTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val radius = (p.controlRadius - 2.dp).coerceAtLeast(6.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(radius))
            .then(
                if (selected) {
                    Modifier
                        .background(p.raised)
                        .border(1.dp, p.hairline, RoundedCornerShape(radius))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) p.textPrimary else p.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}

private fun pluralTracks(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "треков"
        mod10 == 1 -> "трек"
        mod10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$count $word"
}
