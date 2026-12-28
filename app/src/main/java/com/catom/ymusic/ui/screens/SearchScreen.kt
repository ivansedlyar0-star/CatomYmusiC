package com.catom.ymusic.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.catom.ymusic.data.api.AlbumSummary
import com.catom.ymusic.data.api.ArtistSummary
import com.catom.ymusic.data.api.GlobalSearchResults
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.data.api.TrackSource
import com.catom.ymusic.ui.components.TrackArtwork
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlinx.coroutines.delay

enum class SearchFilter(val label: String) {
    ALL("Всё"),
    TRACKS("Треки"),
    ARTISTS("Артисты"),
    ALBUMS("Альбомы")
}

@Composable
fun SearchScreen(
    likedIds: Set<String>,
    cachedIds: Set<String>,
    downloadingIds: Set<String>,
    currentTrackId: String?,
    haptics: HapticsEngine,
    onSearch: suspend (String) -> GlobalSearchResults,
    onClose: () -> Unit,
    onPlayTracks: (List<Track>, Int, String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenAlbum: (Long, String) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var isLoading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(GlobalSearchResults()) }
    var hasSearched by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query) {
        val clean = query.trim()
        if (clean.length < 2) {
            results = GlobalSearchResults()
            isLoading = false
            hasSearched = false
            return@LaunchedEffect
        }
        isLoading = true
        delay(320)
        val fetched = onSearch(clean)
        results = fetched
        hasSearched = true
        isLoading = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background.copy(alpha = 0.96f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search header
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
                            focusManager.clearFocus()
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

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(if (p.isLiquidGlass) 22.dp else 12.dp))
                        .background(if (p.isDark) Color(0x1EFFFFFF) else Color(0x12000000))
                        .border(
                            width = 1.dp,
                            color = p.hairline,
                            shape = RoundedCornerShape(if (p.isLiquidGlass) 22.dp else 12.dp)
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = CatomIcons.Search,
                        contentDescription = null,
                        tint = p.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Треки, артисты, альбомы…",
                                color = p.textMuted,
                                fontSize = 15.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = p.textPrimary,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(p.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = p.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptics.softTap(view)
                                    query = ""
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = CatomIcons.Close,
                                contentDescription = "Очистить",
                                tint = p.textMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchFilter.entries.forEach { chip ->
                    val selected = filter == chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) p.accent.copy(alpha = if (p.isDark) 0.24f else 0.16f)
                                else if (p.isDark) Color(0x16FFFFFF) else Color(0x10000000)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) p.accent.copy(alpha = 0.65f) else p.hairline,
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                haptics.softTap(view)
                                filter = chip
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = chip.label,
                            color = if (selected) p.textPrimary else p.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                        )
                    }
                }
            }

            // Results content
            if (query.trim().length < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = CatomIcons.Search,
                            contentDescription = null,
                            tint = p.textMuted.copy(alpha = 0.6f),
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = "Глобальный поиск по Яндекс Музыке",
                            color = p.textSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Введите название трека, имя артиста или альбом",
                            color = p.textMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            } else if (hasSearched && !isLoading && results.isEmpty) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Ничего не найдено по запросу «${query.trim()}»",
                        color = p.textMuted,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val showArtists = (filter == SearchFilter.ALL || filter == SearchFilter.ARTISTS) &&
                        results.artists.isNotEmpty()
                    val showAlbums = (filter == SearchFilter.ALL || filter == SearchFilter.ALBUMS) &&
                        results.albums.isNotEmpty()
                    val showTracks = (filter == SearchFilter.ALL || filter == SearchFilter.TRACKS) &&
                        results.tracks.isNotEmpty()

                    if (showArtists) {
                        item(key = "header_artists") {
                            SectionLabel("Артисты")
                        }
                        if (filter == SearchFilter.ALL) {
                            item(key = "row_artists") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.artists, key = { "a_${it.id}" }) { artist ->
                                        ArtistChipCard(
                                            artist = artist,
                                            onClick = {
                                                haptics.softTap(view)
                                                focusManager.clearFocus()
                                                onOpenArtist(artist.id, artist.name)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            items(results.artists, key = { "al_${it.id}" }) { artist ->
                                ArtistListRow(
                                    artist = artist,
                                    onClick = {
                                        haptics.softTap(view)
                                        focusManager.clearFocus()
                                        onOpenArtist(artist.id, artist.name)
                                    }
                                )
                            }
                        }
                    }

                    if (showAlbums) {
                        item(key = "header_albums") {
                            Spacer(modifier = Modifier.height(6.dp))
                            SectionLabel("Альбомы")
                        }
                        if (filter == SearchFilter.ALL) {
                            item(key = "row_albums") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.albums, key = { "alb_${it.id}" }) { album ->
                                        AlbumCard(
                                            album = album,
                                            onClick = {
                                                haptics.softTap(view)
                                                focusManager.clearFocus()
                                                onOpenAlbum(album.id, album.title)
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            items(results.albums, key = { "albl_${it.id}" }) { album ->
                                AlbumListRow(
                                    album = album,
                                    onClick = {
                                        haptics.softTap(view)
                                        focusManager.clearFocus()
                                        onOpenAlbum(album.id, album.title)
                                    }
                                )
                            }
                        }
                    }

                    if (showTracks) {
                        item(key = "header_tracks") {
                            Spacer(modifier = Modifier.height(6.dp))
                            SectionLabel("Треки")
                        }
                        itemsIndexed(results.tracks, key = { idx, t -> "tr_${t.id}_$idx" }) { idx, track ->
                            val enriched = track.copy(
                                isLiked = track.isLiked || track.id in likedIds,
                                isCached = track.isCached || track.id in cachedIds
                            )
                            SearchTrackRow(
                                track = enriched,
                                isCurrent = track.id == currentTrackId,
                                isDownloading = track.id in downloadingIds,
                                onPlay = {
                                    haptics.softTap(view)
                                    focusManager.clearFocus()
                                    onPlayTracks(results.tracks, idx, "Поиск · ${query.trim()}")
                                },
                                onToggleLike = {
                                    haptics.softTap(view)
                                    onToggleLike(enriched)
                                },
                                onDownload = {
                                    haptics.softTap(view)
                                    onDownloadTrack(enriched)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    val p = LocalCatomPalette.current
    Text(
        text = text,
        color = p.textSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    )
}

@Composable
internal fun ArtistAvatar(
    coverUrl: String?,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (p.isDark) Color(0x26FFFFFF) else Color(0x14000000)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = CatomIcons.MusicNote,
            contentDescription = null,
            tint = p.textMuted,
            modifier = Modifier.size(size * 0.42f)
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun AlbumCoverBox(
    coverUrl: String?,
    size: androidx.compose.ui.unit.Dp,
    cornerRadius: androidx.compose.ui.unit.Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (p.isDark) Color(0x26FFFFFF) else Color(0x14000000)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = CatomIcons.MusicNote,
            contentDescription = null,
            tint = p.textMuted,
            modifier = Modifier.size(size * 0.36f)
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun ArtistChipCard(
    artist: ArtistSummary,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Column(
        modifier = Modifier
            .width(86.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtistAvatar(coverUrl = artist.coverUrl(300), size = 72.dp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = artist.name,
            color = p.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ArtistListRow(
    artist: ArtistSummary,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ArtistAvatar(coverUrl = artist.coverUrl(300), size = 50.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                color = p.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val meta = artist.genres.take(2).joinToString(" · ").ifBlank { "Исполнитель" }
            Text(
                text = meta,
                color = p.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = CatomIcons.ChevronRight,
            contentDescription = null,
            tint = p.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun AlbumCard(
    album: AlbumSummary,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Column(
        modifier = Modifier
            .width(124.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        AlbumCoverBox(coverUrl = album.coverUrl(400), size = 124.dp, cornerRadius = 12.dp)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = album.title,
            color = p.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val sub = buildList {
            if (album.year != null && album.year > 0) add(album.year.toString())
            if (album.artist.isNotBlank()) add(album.artist)
        }.joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                color = p.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlbumListRow(
    album: AlbumSummary,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AlbumCoverBox(coverUrl = album.coverUrl(300), size = 50.dp, cornerRadius = 10.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                color = p.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildList {
                if (album.artist.isNotBlank()) add(album.artist)
                if (album.year != null && album.year > 0) add(album.year.toString())
            }.joinToString(" · ").ifBlank { "Альбом" }
            Text(
                text = sub,
                color = p.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = CatomIcons.ChevronRight,
            contentDescription = null,
            tint = p.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun SearchTrackRow(
    track: Track,
    isCurrent: Boolean,
    isDownloading: Boolean,
    indexNumber: Int? = null,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (indexNumber != null) {
            Text(
                text = indexNumber.toString(),
                color = if (isCurrent) p.accent else p.textMuted,
                fontSize = 13.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.width(24.dp),
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        } else {
            TrackArtwork(
                track = track,
                cornerRadius = 8.dp,
                sizePx = 200,
                modifier = Modifier.size(46.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) p.accent else p.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(track.artist)
                if (track.durationMs > 0L) {
                    append(" · ")
                    append(formatDuration(track.durationMs))
                }
            }
            Text(
                text = subtitle,
                color = p.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggleLike),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (track.isLiked) CatomIcons.HeartFilled else CatomIcons.Heart,
                contentDescription = "Нравится",
                tint = if (track.isLiked) p.accent else p.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        if (track.source == TrackSource.YANDEX) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !track.isCached && !isDownloading, onClick = onDownload),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isDownloading -> CircularProgressIndicator(
                        color = p.accent,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(15.dp)
                    )
                    track.isCached -> Icon(
                        imageVector = CatomIcons.Check,
                        contentDescription = "В кэше",
                        tint = p.positive,
                        modifier = Modifier.size(16.dp)
                    )
                    else -> Icon(
                        imageVector = CatomIcons.Download,
                        contentDescription = "Скачать",
                        tint = p.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
