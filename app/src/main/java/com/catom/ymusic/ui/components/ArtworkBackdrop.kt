package com.catom.ymusic.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.LocalCatomPalette

@Composable
fun AmbientBackdrop(
    track: Track?,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    if (!p.isLiquidGlass) {
        // Strict unslop: flat neutral background with zero glow or color washes
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(p.background)
        )
        return
    }

    val primarySeed = when {
        track == null -> if (p.isDark) Color(0xFF2B2D33) else Color(0xFFD5D8DF)
        track.coverUrl(200) != null -> if (p.isDark) Color(0xFF2B2E36) else Color(0xFFD6DAE2)
        else -> Color(track.demoAccentHex)
    }
    val secondarySeed = when {
        track == null -> p.accent.copy(alpha = 0.25f)
        track.coverUrl(200) != null -> p.accent.copy(alpha = 0.22f)
        else -> Color(track.demoSecondaryHex).copy(alpha = 0.35f)
    }

    val animTop by animateColorAsState(
        targetValue = primarySeed,
        animationSpec = tween(420, easing = CatomEase),
        label = "bgTop"
    )
    val animAccent by animateColorAsState(
        targetValue = secondarySeed,
        animationSpec = tween(420, easing = CatomEase),
        label = "bgAccent"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(p.background)
    ) {
        // Real blurred album cover behind glass cards when artwork URL is available (API 31+)
        val coverUrl = track?.coverUrl(200)
        if (coverUrl != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverUrl)
                    .crossfade(400)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(64.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (p.isDark) Color(0xBA0E0F12) else Color(0xCCEAECEF)
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (p.isDark) {
                                listOf(animTop.copy(alpha = 0.85f), p.background, p.deepestSurface)
                            } else {
                                listOf(animTop.copy(alpha = 0.55f), p.background, p.deepestSurface)
                            }
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(animAccent.copy(alpha = if (p.isDark) 0.28f else 0.16f), Color.Transparent),
                            center = Offset(300f, 520f),
                            radius = 900f
                        )
                    )
            )
        }
    }
}

@Composable
fun TrackArtwork(
    track: Track?,
    cornerRadius: Dp,
    sizePx: Int = 600,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val url = track?.coverUrl(sizePx)

    Box(
        modifier = modifier
            .clip(shape)
            .background(if (p.isDark) Color(0xFF1F2024) else Color(0xFFE5E7EB))
    ) {
        if (url != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(220)
                    .build(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val baseColor = track?.let { Color(it.demoAccentHex) } ?: Color(0xFF23252A)
            val accentColor = track?.let { Color(it.demoSecondaryHex) } ?: p.accent
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(color = baseColor)
                // Quiet vinyl sleeve geometry — crisp and minimal
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val maxR = size.minDimension * 0.42f
                drawCircle(
                    color = Color(0xFF121316).copy(alpha = 0.42f),
                    radius = maxR,
                    center = center
                )
                drawCircle(
                    color = Color(0xFFFFFFFF).copy(alpha = 0.08f),
                    radius = maxR * 0.78f,
                    center = center,
                    style = Stroke(width = size.minDimension * 0.008f)
                )
                drawCircle(
                    color = Color(0xFFFFFFFF).copy(alpha = 0.07f),
                    radius = maxR * 0.56f,
                    center = center,
                    style = Stroke(width = size.minDimension * 0.006f)
                )
                drawCircle(
                    color = accentColor.copy(alpha = 0.92f),
                    radius = maxR * 0.28f,
                    center = center
                )
                drawCircle(
                    color = baseColor,
                    radius = maxR * 0.065f,
                    center = center
                )
                // Minimal sleeve hairline stripe
                drawLine(
                    color = Color(0xFFFFFFFF).copy(alpha = 0.14f),
                    start = Offset(size.width * 0.08f, size.height * 0.11f),
                    end = Offset(size.width * 0.34f, size.height * 0.11f),
                    strokeWidth = size.minDimension * 0.012f
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.65f),
                    start = Offset(size.width * 0.08f, size.height * 0.89f),
                    end = Offset(size.width * 0.92f, size.height * 0.89f),
                    strokeWidth = size.minDimension * 0.006f
                )
            }
        }
    }
}
