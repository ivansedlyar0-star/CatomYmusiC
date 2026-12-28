package com.catom.ymusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.catom.ymusic.data.api.CustomWaveConfig
import com.catom.ymusic.data.api.CustomWaveTrackRef
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlinx.coroutines.delay

@Composable
fun CustomWaveEditorDialog(
    initial: CustomWaveConfig?,
    haptics: HapticsEngine,
    onSearch: suspend (String) -> List<Track>,
    onDismiss: () -> Unit,
    onSave: (existingId: String?, name: String, refs: List<CustomWaveTrackRef>) -> Unit
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current

    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var selectedRefs by remember(initial?.id) {
        mutableStateOf(initial?.referenceTracks.orEmpty())
    }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val clean = query.trim()
        if (clean.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(340L)
        results = onSearch(clean)
        searching = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(p.panelRadius))
                .background(if (p.isDark) Color(0xFF17181E) else Color(0xFFF6F7FA))
                .border(1.dp, p.hairline, RoundedCornerShape(p.panelRadius))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initial == null) "Своя волна" else "Редактировать волну",
                        color = p.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Появится в наборе «Эксперимент»",
                        color = p.textMuted,
                        fontSize = 12.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(p.raised)
                        .clickable {
                            haptics.softTap(view)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CatomIcons.Close,
                        contentDescription = "Закрыть",
                        tint = p.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 28) name = it },
                singleLine = true,
                label = { Text("Название волны", fontSize = 12.sp) },
                placeholder = { Text("Например: Ночной вайб", fontSize = 13.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = p.textPrimary,
                    unfocusedTextColor = p.textPrimary,
                    focusedBorderColor = CatomLogoBlue,
                    unfocusedBorderColor = p.hairline,
                    focusedLabelColor = CatomLogoBlue,
                    unfocusedLabelColor = p.textMuted,
                    cursorColor = CatomLogoBlue
                ),
                shape = RoundedCornerShape(p.controlRadius),
                modifier = Modifier.fillMaxWidth()
            )

            // Selected reference tracks chips
            if (selectedRefs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Эталоны (${selectedRefs.size}):",
                        color = p.textSecondary,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectedRefs.forEach { ref ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(CatomLogoBlue.copy(alpha = 0.16f))
                                    .border(1.dp, CatomLogoBlue.copy(alpha = 0.55f), RoundedCornerShape(p.controlRadius))
                                    .clickable {
                                        haptics.softTap(view)
                                        selectedRefs = selectedRefs.filterNot { it.id == ref.id }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = ref.title,
                                    color = p.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = CatomIcons.Close,
                                    contentDescription = "Убрать",
                                    tint = p.textSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Live search input across all Yandex Music catalog
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = CatomIcons.Search,
                        contentDescription = null,
                        tint = p.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                },
                placeholder = { Text("Поиск эталонных треков в Яндекс Музыке", fontSize = 13.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = p.textPrimary,
                    unfocusedTextColor = p.textPrimary,
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.hairline,
                    cursorColor = p.accent
                ),
                shape = RoundedCornerShape(p.controlRadius),
                modifier = Modifier.fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 260.dp)
            ) {
                when {
                    searching -> Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CatomLogoBlue, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                    query.trim().length < 2 -> Box(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Введите исполнителя или название трека (рекомендуем 2–5 эталонов)",
                            color = p.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                    results.isEmpty() -> Box(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Ничего не найдено", color = p.textMuted, fontSize = 13.sp)
                    }
                    else -> LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(results, key = { it.id }) { track ->
                            val isSelected = selectedRefs.any { it.id == track.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(if (isSelected) CatomLogoBlue.copy(alpha = 0.14f) else p.raised)
                                    .border(
                                        1.dp,
                                        if (isSelected) CatomLogoBlue.copy(alpha = 0.6f) else p.hairline,
                                        RoundedCornerShape(p.controlRadius)
                                    )
                                    .clickable {
                                        haptics.revolverTick(view)
                                        selectedRefs = if (isSelected) {
                                            selectedRefs.filterNot { it.id == track.id }
                                        } else {
                                            selectedRefs + CustomWaveTrackRef(
                                                id = track.id,
                                                title = track.title,
                                                artist = track.artist,
                                                albumId = track.albumId,
                                                coverUri = track.coverUri,
                                                durationMs = track.durationMs,
                                                genre = track.genre
                                            )
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TrackArtwork(
                                    track = track,
                                    cornerRadius = 6.dp,
                                    sizePx = 120,
                                    modifier = Modifier.size(40.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = p.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        color = p.textMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) CatomLogoBlue else p.background),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = CatomIcons.Check,
                                            contentDescription = "Добавлен",
                                            tint = Color(0xFF0D0E14),
                                            modifier = Modifier.size(14.dp)
                                        )
                                    } else {
                                        Text("+", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(p.controlRadius))
                        .background(p.raised)
                        .border(1.dp, p.hairline, RoundedCornerShape(p.controlRadius))
                        .clickable {
                            haptics.softTap(view)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Отмена", color = p.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                val canSave = selectedRefs.isNotEmpty()
                Box(
                    modifier = Modifier
                        .weight(1.4f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(p.controlRadius))
                        .background(if (canSave) CatomLogoBlue else p.raised.copy(alpha = 0.5f))
                        .clickable(enabled = canSave) {
                            haptics.revolverLock(view)
                            onSave(initial?.id, name, selectedRefs)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (initial == null) "Сохранить волну" else "Обновить",
                        color = if (canSave) Color(0xFF0D0E14) else p.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
