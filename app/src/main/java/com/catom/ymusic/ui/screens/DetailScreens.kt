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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.data.api.AlbumPageData
import com.catom.ymusic.data.api.ArtistPageData
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette

@Composable
fun ArtistDetailScreen(
    artistId: Long,
    initialName: String,
    likedIds: Set<String>,
    cachedIds: Set<String>,
    downloadingIds: Set<String>,
    currentTrackId: String?,
    haptics: HapticsEngine,
    onLoadArtist: suspend (Long) -> Result<ArtistPageData>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, String) -> Unit,
    onOpenAlbum: (Long, String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current

    var isLoading by remember(artistId) { mutableStateOf(true) }
    var errorMessage by remember(artistId) { mutableStateOf<String?>(null) }
    var data by remember(artistId) { mutableStateOf<ArtistPageData?>(null) }

    LaunchedEffect(artistId) {
        isLoading = true
        errorMessage = null
        onLoadArtist(artistId)
            .onSuccess { data = it }
            .onFailure { errorMessage = it.message ?: "Не удалось загрузить артиста" }
        isLoading = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background.copy(alpha = 0.96f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DetailTopBar(
                title = data?.artist?.name ?: initialName.ifBlank { "Артист" },
                onBack = {
                    haptics.softTap(view)
                    onBack()
                }
            )

            when {
                isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = p.accent, strokeWidth = 2.5.dp)
                }

                errorMessage != null -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage ?: "Ошибка загрузки",
                        color = p.textSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }

                data != null -> {
                    val page = data!!
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 110.dp)
                    ) {
                        item(key = "artist_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                ArtistAvatar(coverUrl = page.artist.coverUrl(600), size = 132.dp)
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = page.artist.name,
                                    color = p.textPrimary,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildList {
                                    if (page.artist.genres.isNotEmpty()) {
                                        add(page.artist.genres.take(3).joinToString(" · "))
                                    }
                                    if (page.artist.trackCount > 0) {
                                        add("${page.artist.trackCount} треков")
                                    }
                                }.joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = meta,
                                        color = p.textSecondary,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (page.popularTracks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DetailActionButton(
                                            icon = CatomIcons.Play,
                                            label = "Слушать",
                                            primary = true,
                                            onClick = {
                                                haptics.dockClick(view)
                                                onPlayTracks(page.popularTracks, 0, page.artist.name)
                                            }
                                        )
                                        DetailActionButton(
                                            icon = CatomIcons.Shuffle,
                                            label = "Перемешать",
                                            primary = false,
                                            onClick = {
                                                haptics.softTap(view)
                                                onPlayTracks(
                                                    page.popularTracks.shuffled(),
                                                    0,
                                                    page.artist.name
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (page.popularTracks.isNotEmpty()) {
                            item(key = "header_popular") {
                                Spacer(modifier = Modifier.height(8.dp))
                                SectionLabel("Популярные треки")
                            }
                            itemsIndexed(
                                page.popularTracks,
                                key = { idx, t -> "at_${t.id}_$idx" }
                            ) { idx, track ->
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
                                        onPlayTracks(page.popularTracks, idx, page.artist.name)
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

                        if (page.albums.isNotEmpty()) {
                            item(key = "header_albums") {
                                Spacer(modifier = Modifier.height(14.dp))
                                SectionLabel("Альбомы и синглы")
                            }
                            item(key = "row_albums") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(page.albums, key = { "aalb_${it.id}" }) { album ->
                                        AlbumCard(
                                            album = album,
                                            onClick = {
                                                haptics.softTap(view)
                                                onOpenAlbum(album.id, album.title)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (page.similarArtists.isNotEmpty()) {
                            item(key = "header_similar") {
                                Spacer(modifier = Modifier.height(14.dp))
                                SectionLabel("Похожие артисты")
                            }
                            item(key = "row_similar") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(page.similarArtists, key = { "sim_${it.id}" }) { similar ->
                                        ArtistChipCard(
                                            artist = similar,
                                            onClick = {
                                                haptics.softTap(view)
                                                onOpenArtist(similar.id, similar.name)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumDetailScreen(
    albumId: Long,
    initialTitle: String,
    likedIds: Set<String>,
    cachedIds: Set<String>,
    downloadingIds: Set<String>,
    currentTrackId: String?,
    haptics: HapticsEngine,
    onLoadAlbum: suspend (Long) -> Result<AlbumPageData>,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current

    var isLoading by remember(albumId) { mutableStateOf(true) }
    var errorMessage by remember(albumId) { mutableStateOf<String?>(null) }
    var data by remember(albumId) { mutableStateOf<AlbumPageData?>(null) }

    LaunchedEffect(albumId) {
        isLoading = true
        errorMessage = null
        onLoadAlbum(albumId)
            .onSuccess { data = it }
            .onFailure { errorMessage = it.message ?: "Не удалось загрузить альбом" }
        isLoading = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background.copy(alpha = 0.96f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DetailTopBar(
                title = data?.album?.title ?: initialTitle.ifBlank { "Альбом" },
                onBack = {
                    haptics.softTap(view)
                    onBack()
                }
            )

            when {
                isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = p.accent, strokeWidth = 2.5.dp)
                }

                errorMessage != null -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = errorMessage ?: "Ошибка загрузки",
                        color = p.textSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }

                data != null -> {
                    val page = data!!
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 110.dp)
                    ) {
                        item(key = "album_header") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AlbumCoverBox(
                                    coverUrl = page.album.coverUrl(800),
                                    size = 186.dp,
                                    cornerRadius = p.artworkRadius
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = page.album.title,
                                    color = p.textPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (page.album.artist.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    val artistId = page.album.primaryArtistId
                                    Text(
                                        text = page.album.artist,
                                        color = if (artistId != null) p.accent else p.textSecondary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(enabled = artistId != null) {
                                                if (artistId != null) {
                                                    haptics.softTap(view)
                                                    onOpenArtist(artistId, page.album.artist)
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                val meta = buildList {
                                    if (page.album.year != null && page.album.year > 0) add(page.album.year.toString())
                                    if (page.album.genre.isNotBlank()) add(page.album.genre)
                                    if (page.tracks.isNotEmpty()) add("${page.tracks.size} треков")
                                }.joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = meta,
                                        color = p.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                if (page.tracks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DetailActionButton(
                                            icon = CatomIcons.Play,
                                            label = "Слушать",
                                            primary = true,
                                            onClick = {
                                                haptics.dockClick(view)
                                                onPlayTracks(page.tracks, 0, page.album.title)
                                            }
                                        )
                                        DetailActionButton(
                                            icon = CatomIcons.Shuffle,
                                            label = "Перемешать",
                                            primary = false,
                                            onClick = {
                                                haptics.softTap(view)
                                                onPlayTracks(
                                                    page.tracks.shuffled(),
                                                    0,
                                                    page.album.title
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            page.tracks,
                            key = { idx, t -> "albt_${t.id}_$idx" }
                        ) { idx, track ->
                            val enriched = track.copy(
                                isLiked = track.isLiked || track.id in likedIds,
                                isCached = track.isCached || track.id in cachedIds
                            )
                            SearchTrackRow(
                                track = enriched,
                                isCurrent = track.id == currentTrackId,
                                isDownloading = track.id in downloadingIds,
                                indexNumber = idx + 1,
                                onPlay = {
                                    haptics.softTap(view)
                                    onPlayTracks(page.tracks, idx, page.album.title)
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
private fun DetailTopBar(
    title: String,
    onBack: () -> Unit
) {
    val p = LocalCatomPalette.current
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
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = CatomIcons.ArrowBack,
                contentDescription = "Назад",
                tint = p.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = title,
            color = p.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DetailActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val bg = if (primary) p.accent else if (p.isDark) Color(0x20FFFFFF) else Color(0x12000000)
    val fg = if (primary) p.onAccent else p.textPrimary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .then(
                if (!primary) Modifier.border(1.dp, p.hairline, RoundedCornerShape(22.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = fg,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
