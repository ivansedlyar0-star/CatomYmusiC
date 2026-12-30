package com.catom.ymusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.catom.ymusic.data.api.Track
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Interactive vinyl record displaying the current track cover on the center label.
 * Spins smoothly while playing and can be grabbed and spun back and forth by hand
 * with angular momentum inertia and subtle detent tick haptics.
 */
@Composable
fun VinylDisc(
    track: Track?,
    isPlaying: Boolean,
    haptics: HapticsEngine,
    playbackSpeed: Float = 1.0f,
    onCenterTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val currentSpeed by rememberUpdatedState(playbackSpeed)

    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var angularVelocity by remember { mutableFloatStateOf(0f) } // deg/sec
    var isDragging by remember { mutableStateOf(false) }
    var accumulatedTickDeg by remember { mutableFloatStateOf(0f) }

    // Continuous 33 RPM spin (scaled by playback speed) + inertia decay loop
    LaunchedEffect(isPlaying, isDragging) {
        var lastNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (lastNs != 0L) {
                    val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    if (!isDragging) {
                        val targetSpeed = if (isPlaying) 24f * currentSpeed else 0f
                        // Smoothly decay manual scratch inertia back toward playback speed
                        val blend = (1f - (dt * 2.8f)).coerceIn(0f, 1f)
                        angularVelocity = targetSpeed + (angularVelocity - targetSpeed) * blend
                        if (abs(angularVelocity) > 0.05f) {
                            rotationDeg = (rotationDeg + angularVelocity * dt) % 360f
                        }
                    }
                }
                lastNs = nowNs
            }
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(6.dp)
            .pointerInput(onCenterTap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val downDx = down.position.x - cx
                    val downDy = down.position.y - cy
                    val downDist = kotlin.math.hypot(downDx, downDy)
                    val labelRadius = minOf(size.width, size.height) * 0.34f
                    val downInCenter = downDist <= labelRadius
                    val downTimeNs = System.nanoTime()
                    var prevPos = down.position
                    var totalMovePx = 0f

                    var lastAngle = atan2(downDy, downDx)
                    var lastTime = downTimeNs
                    isDragging = true
                    accumulatedTickDeg = 0f

                    do {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val stepDist = kotlin.math.hypot(
                            change.position.x - prevPos.x,
                            change.position.y - prevPos.y
                        )
                        totalMovePx += stepDist
                        prevPos = change.position

                        val angle = atan2(change.position.y - cy, change.position.x - cx)
                        var deltaRad = angle - lastAngle
                        while (deltaRad > PI) deltaRad -= (2.0 * PI).toFloat()
                        while (deltaRad < -PI) deltaRad += (2.0 * PI).toFloat()
                        val deltaDeg = (deltaRad * 180f / PI.toFloat())
                        val now = System.nanoTime()
                        val dt = ((now - lastTime) / 1_000_000_000f).coerceAtLeast(0.004f)

                        if (abs(deltaDeg) > 0.2f && totalMovePx > 6f) {
                            change.consume()
                            rotationDeg = (rotationDeg + deltaDeg) % 360f
                            angularVelocity = (deltaDeg / dt).coerceIn(-720f, 720f)
                            accumulatedTickDeg += abs(deltaDeg)
                            if (accumulatedTickDeg >= 36f) {
                                accumulatedTickDeg = 0f
                                haptics.revolverTick(view)
                            }
                        }
                        lastAngle = angle
                        lastTime = now
                    } while (event.changes.any { it.pressed })

                    isDragging = false
                    val elapsedMs = (System.nanoTime() - downTimeNs) / 1_000_000L
                    if (downInCenter && totalMovePx < 18f && elapsedMs < 350L && onCenterTap != null) {
                        haptics.softTap(view)
                        onCenterTap()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Disc body + grooves + rotating label
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = if (p.isDark) 18.dp else 10.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x80000000),
                    spotColor = Color(0x99000000)
                )
                .clip(CircleShape)
                .graphicsLayer { rotationZ = rotationDeg }
                .background(
                    Brush.sweepGradient(
                        0.0f to Color(0xFF141518),
                        0.12f to Color(0xFF282A30),
                        0.25f to Color(0xFF121316),
                        0.50f to Color(0xFF16171B),
                        0.64f to Color(0xFF2E3038),
                        0.78f to Color(0xFF111215),
                        1.0f to Color(0xFF141518)
                    )
                )
                .border(1.5.dp, Color(0x28FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Micro-grooves
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val maxR = size.minDimension / 2f
                val grooveRatios = listOf(0.95f, 0.90f, 0.85f, 0.80f, 0.75f, 0.70f, 0.65f, 0.60f, 0.54f)
                grooveRatios.forEachIndexed { idx, ratio ->
                    drawCircle(
                        color = if (idx % 2 == 0) Color(0x18FFFFFF) else Color(0x36000000),
                        radius = maxR * ratio,
                        center = c,
                        style = Stroke(width = if (idx == 4) 2.2f else 1.1f)
                    )
                }
            }

            // Enlarged center album-cover label for bold visual presence
            Box(
                modifier = Modifier
                    .fillMaxSize(0.60f)
                    .clip(CircleShape)
                    .border(1.5.dp, Color(0x45FFFFFF), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                TrackArtwork(
                    track = track,
                    cornerRadius = 220.dp,
                    sizePx = 600,
                    modifier = Modifier.fillMaxSize()
                )
                // Spindle hole
                Box(
                    modifier = Modifier
                        .fillMaxSize(0.11f)
                        .clip(CircleShape)
                        .background(p.deepestSurface)
                        .border(1.dp, Color(0x66FFFFFF), CircleShape)
                )
            }
        }
    }
}
