package com.catom.ymusic.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.catom.ymusic.data.api.Revolver3dMode
import com.catom.ymusic.data.api.WavePreset
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Custom Dynamic Island placed DIRECTLY over the front camera punch-hole cutout
 * (auto-calibrated via DisplayCutout bounding rect, plus full manual overrides in Settings).
 * Expanded panel is 100% opaque and layered above all app content.
 * Wave selection commits ONLY when the user explicitly taps the focused wave card.
 */
@Composable
fun DynamicWaveIsland(
    expanded: Boolean,
    options: List<com.catom.ymusic.data.api.WaveOption>,
    activeWaveId: String,
    pendingWaveId: String,
    isPlaying: Boolean,
    visibleCount: Int,
    arc: Float,
    density: Float,
    speed: Float,
    glide: Float,
    mode3d: Revolver3dMode,
    cutoutCenterYDp: Dp,
    cutoutBottomDp: Dp,
    islandAutoCutout: Boolean,
    islandOffsetYDp: Float,
    islandWidthDp: Float,
    islandHeightDp: Float,
    haptics: HapticsEngine,
    onExpandedChange: (Boolean) -> Unit,
    onPendingWaveChange: (com.catom.ymusic.data.api.WaveOption) -> Unit,
    onWaveConfirmed: (com.catom.ymusic.data.api.WaveOption) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current

    // Keep user-calibrated collapsed camera geometry untouched
    val collapsedW = islandWidthDp.dp
    val collapsedH = islandHeightDp.dp
    val baseCollapsedTop = if (islandAutoCutout) {
        (cutoutCenterYDp - collapsedH / 2f).coerceAtLeast(1.dp)
    } else {
        (cutoutBottomDp + 2.dp)
    }
    val collapsedTop = (baseCollapsedTop + islandOffsetYDp.dp).coerceAtLeast(0.dp)
    val expandedTop = (cutoutBottomDp + 4.dp).coerceAtLeast(24.dp)

    val widthAnim by animateDpAsState(
        targetValue = if (expanded) 344.dp else collapsedW,
        animationSpec = tween(durationMillis = 270, easing = CatomEase),
        label = "islandW"
    )
    val heightAnim by animateDpAsState(
        targetValue = if (expanded) 232.dp else collapsedH,
        animationSpec = tween(durationMillis = 290, easing = CatomEase),
        label = "islandH"
    )
    val topOffsetAnim by animateDpAsState(
        targetValue = if (expanded) expandedTop else collapsedTop,
        animationSpec = tween(durationMillis = 270, easing = CatomEase),
        label = "islandTop"
    )
    val radiusAnim by animateDpAsState(
        targetValue = if (expanded) {
            if (p.isLiquidGlass) 30.dp else 16.dp
        } else {
            (collapsedH / 2f).coerceAtLeast(10.dp)
        },
        animationSpec = tween(durationMillis = 270, easing = CatomEase),
        label = "islandR"
    )

    val containerShape = RoundedCornerShape(radiusAnim)
    // Completely opaque surfaces so the island cleanly covers everything underneath it
    val surfaceColor = if (!expanded) {
        Color(0xFF000000)
    } else if (p.isLiquidGlass) {
        if (p.isDark) Color(0xFF15161A) else Color(0xFFF3F4F8)
    } else {
        p.card
    }
    val rimColor = if (!expanded) {
        Color(0x2EFFFFFF)
    } else if (p.isLiquidGlass) {
        if (p.isDark) Color(0x3DFFFFFF) else Color(0x28000000)
    } else {
        p.hairline
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(100f),
        contentAlignment = Alignment.TopCenter
    ) {
        // Visual Dynamic Island pill / expanded panel
        Box(
            modifier = Modifier
                .padding(top = topOffsetAnim)
                .width(widthAnim)
                .height(heightAnim)
                .then(
                    if (expanded) {
                        Modifier.shadow(
                            elevation = if (p.isLiquidGlass) 24.dp else 10.dp,
                            shape = containerShape,
                            ambientColor = Color(0x99000000),
                            spotColor = Color(0xAA000000)
                        )
                    } else Modifier
                )
                .clip(containerShape)
                .background(surfaceColor)
                .border(
                    width = if (expanded) 1.dp else 0.75.dp,
                    brush = if (expanded && p.isLiquidGlass && p.isDark) {
                        Brush.linearGradient(
                            listOf(Color(0x52FFFFFF), Color(0x14FFFFFF), Color(0x2EFFFFFF))
                        )
                    } else {
                        Brush.linearGradient(listOf(rimColor, rimColor))
                    },
                    shape = containerShape
                )
                .then(
                    if (expanded) {
                        Modifier.pointerInput(Unit) {
                            var totalDrag = 0f
                            detectVerticalDragGestures(
                                onDragStart = { totalDrag = 0f },
                                onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                onDragEnd = {
                                    if (totalDrag < -26f) {
                                        haptics.softTap(view)
                                        onExpandedChange(false)
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            // Collapsed camera-swallowing pill
            AnimatedVisibility(
                visible = !expanded,
                enter = fadeIn(tween(150, easing = CatomEase)),
                exit = fadeOut(tween(80))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isPlaying) p.accent else Color(0xFF7B7F88))
                        )
                        if (collapsedW >= 146.dp) {
                            Text(
                                text = "Волна",
                                color = Color(0xFFEDEDED),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val barHeights = if (isPlaying) listOf(6.dp, 11.dp, 8.dp) else listOf(4.dp, 7.dp, 4.dp)
                        barHeights.forEach { h ->
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(h)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isPlaying) p.accent else Color(0xFF6B6F78))
                            )
                        }
                    }
                }
            }

            // Expanded clean wave picker: zero tick clutter, explicit tap to commit wave
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(180, delayMillis = 55, easing = CatomEase)),
                exit = fadeOut(tween(80))
            ) {
                val textPrimary = if (p.isLiquidGlass && p.isDark) Color(0xFFF3F4F6) else p.textPrimary

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 14.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Что послушаем?",
                        color = textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    RevolverCarousel(
                        options = options,
                        selectedId = pendingWaveId,
                        activeId = activeWaveId,
                        visibleCount = visibleCount,
                        arc = arc,
                        density = density,
                        speed = speed,
                        glide = glide,
                        mode3d = mode3d,
                        haptics = haptics,
                        onOptionFocused = onPendingWaveChange,
                        onOptionConfirmed = onWaveConfirmed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val textMuted = if (p.isLiquidGlass && p.isDark) Color(0xFF9EA2AC) else p.textMuted
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(textMuted.copy(alpha = 0.5f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.softTap(view)
                                onExpandedChange(false)
                            }
                    )
                }
            }
        }

        // Top-layer hitbox from top edge over camera pill down into comfortable tap zone
        if (!expanded) {
            val hitboxWidth = (collapsedW + 28.dp).coerceAtLeast(140.dp)
            val hitboxHeight = (collapsedTop + collapsedH + 28.dp).coerceAtLeast(58.dp)
            Box(
                modifier = Modifier
                    .width(hitboxWidth)
                    .height(hitboxHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptics.dockClick(view)
                        onExpandedChange(true)
                    }
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                            onDragEnd = {
                                if (totalDrag > 16f) {
                                    haptics.dockClick(view)
                                    onExpandedChange(true)
                                }
                            }
                        )
                    }
            )
        }
    }
}

private fun wrapIndex(index: Int, size: Int): Int {
    if (size <= 0) return 0
    val m = index % size
    return if (m < 0) m + size else m
}

/**
 * Infinite continuous custom revolver carousel (replaces HorizontalPager so cylinder/polyhedron
 * modes never lock up or clip at 3 visible faces).
 * Supports 3 modes:
 *  - CARDS_TABLE: straight upright cards standing side-by-side
 *  - CARDS_FAN: playing-card hand arc (Durak style)
 *  - POLYHEDRON: true N-sided 3D prism where visibleCount controls the polygon face count
 */
@Composable
fun RevolverCarousel(
    options: List<com.catom.ymusic.data.api.WaveOption>,
    selectedId: String,
    visibleCount: Int,
    arc: Float,
    density: Float,
    mode3d: Revolver3dMode,
    haptics: HapticsEngine,
    onOptionFocused: (com.catom.ymusic.data.api.WaveOption) -> Unit,
    onOptionConfirmed: (com.catom.ymusic.data.api.WaveOption) -> Unit,
    activeId: String? = null,
    speed: Float = 1.0f,
    glide: Float = 0.55f,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return

    val p = LocalCatomPalette.current
    val view = LocalView.current
    val localDensity = LocalDensity.current
    val scope = rememberCoroutineScope()

    val initialIdx = remember(options) { options.indexOfFirst { it.id == selectedId }.coerceAtLeast(0) }
    val scrollPos = remember(options) { Animatable(initialIdx.toFloat()) }
    var animJob by remember { mutableStateOf<Job?>(null) }
    var lastTickSlot by remember(options) { mutableIntStateOf(initialIdx) }

    val textPrimary = if (p.isLiquidGlass && p.isDark) Color(0xFFF3F4F6) else p.textPrimary
    val textMuted = if (p.isLiquidGlass && p.isDark) Color(0xFF9EA2AC) else p.textMuted

    // Fire crisp revolver ratchet tick on every slot crossed during drag, coast, or snap
    LaunchedEffect(scrollPos, options) {
        snapshotFlow { floor(scrollPos.value + 0.5f).toInt() }
            .distinctUntilChanged()
            .collect { slot ->
                if (slot != lastTickSlot) {
                    lastTickSlot = slot
                    haptics.revolverTick(view)
                    onOptionFocused(options[wrapIndex(slot, options.size)])
                }
            }
    }

    val safeCount = visibleCount.coerceIn(3, 10)
    val speedFactor = speed.coerceIn(0.4f, 1.8f)
    val glideFactor = glide.coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .pointerInput(options, speedFactor, glideFactor, mode3d, safeCount, density) {
                val velocityTracker = VelocityTracker()
                val slotPx = with(localDensity) {
                    val approxW = when {
                        safeCount <= 3 -> 114.dp
                        safeCount <= 5 -> 92.dp
                        safeCount <= 7 -> 76.dp
                        else -> 64.dp
                    }
                    lerp(approxW, approxW * 0.72f, density).toPx().coerceAtLeast(42f)
                }

                detectHorizontalDragGestures(
                    onDragStart = {
                        animJob?.cancel()
                        velocityTracker.resetTracking()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val deltaSlots = -(dragAmount / slotPx) * speedFactor
                        scope.launch {
                            scrollPos.snapTo(scrollPos.value + deltaSlots)
                        }
                    },
                    onDragCancel = {
                        val target = scrollPos.value.roundToInt().toFloat()
                        animJob = scope.launch {
                            scrollPos.animateTo(
                                target,
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    },
                    onDragEnd = {
                        val vxPx = velocityTracker.calculateVelocity().x
                        val vxSlots = -(vxPx / slotPx) * speedFactor * lerp(0.75f, 1.65f, glideFactor)
                        // Lower frictionMultiplier -> longer silky coasting glide
                        val friction = lerp(3.8f, 0.72f, glideFactor)
                        animJob = scope.launch {
                            if (abs(vxSlots) > 0.35f) {
                                scrollPos.animateDecay(
                                    initialVelocity = vxSlots,
                                    animationSpec = exponentialDecay(frictionMultiplier = friction)
                                )
                            }
                            val target = scrollPos.value.roundToInt().toFloat()
                            val snapMs = (lerp(160f, 340f, glideFactor) / speedFactor.coerceAtLeast(0.6f)).roundToInt()
                            scrollPos.animateTo(
                                target,
                                animationSpec = tween(
                                    durationMillis = snapMs,
                                    easing = CubicBezierEasing(0.18f, 1f, 0.3f, 1f)
                                )
                            )
                            val chosen = options[wrapIndex(target.roundToInt(), options.size)]
                            haptics.revolverLock(view)
                            onOptionFocused(chosen)
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val pos = scrollPos.value
        val centerSlot = floor(pos + 0.5f).toInt()
        val halfSpan = when (mode3d) {
            Revolver3dMode.POLYHEDRON -> (safeCount / 2 + 1).coerceAtLeast(2)
            else -> (safeCount / 2 + 2).coerceAtLeast(3)
        }

        val cardW = when (mode3d) {
            Revolver3dMode.POLYHEDRON -> when {
                safeCount <= 3 -> lerp(132.dp, 112.dp, density * 0.5f)
                safeCount <= 5 -> lerp(118.dp, 98.dp, density * 0.5f)
                safeCount <= 7 -> lerp(100.dp, 82.dp, density * 0.5f)
                else -> lerp(86.dp, 70.dp, density * 0.5f)
            }
            Revolver3dMode.CARDS_FAN -> when {
                safeCount <= 3 -> lerp(124.dp, 102.dp, density)
                safeCount <= 5 -> lerp(112.dp, 88.dp, density)
                safeCount <= 7 -> lerp(92.dp, 72.dp, density)
                else -> lerp(78.dp, 62.dp, density)
            }
            Revolver3dMode.CARDS_TABLE -> when {
                safeCount <= 3 -> lerp(128.dp, 106.dp, density)
                safeCount <= 5 -> lerp(110.dp, 86.dp, density)
                safeCount <= 7 -> lerp(90.dp, 70.dp, density)
                else -> lerp(76.dp, 58.dp, density)
            }
        }
        val cardH = (maxHeight - 10.dp).coerceIn(82.dp, 134.dp)
        val compact = safeCount >= 7 || cardW < 78.dp
        val cardWPx = with(localDensity) { cardW.toPx() }
        val maxArcDropPx = with(localDensity) { lerp(0.dp, 26.dp, arc).toPx() }

        // Render all cards in visible window around continuous scrollPos
        val slots = (centerSlot - halfSpan)..(centerSlot + halfSpan)

        // Polyhedron math: exact apothem for regular N-gon (with crisp wide faces for 3 & 4)
        val stepDegPoly = when (safeCount) {
            3 -> 76f
            4 -> 68f
            else -> 360f / safeCount.toFloat()
        }
        val polyRadiusPx = when (safeCount) {
            3 -> cardWPx * 0.54f
            4 -> cardWPx * 0.66f
            else -> {
                val rawR = (cardWPx / 2f) / tan(PI / safeCount.toDouble()).toFloat()
                rawR.coerceAtMost(with(localDensity) { maxWidth.toPx() * 0.58f })
            }
        }
        val polyCamExtraPx = cardWPx * 2.5f

        for (slot in slots) {
            val optIdx = wrapIndex(slot, options.size)
            val option = options[optIdx]
            val rel = slot - pos // >0 is to the RIGHT of center, <0 is to the LEFT of center
            val dist = abs(rel)
            val isCenter = dist < 0.36f
            val isActive = option.id == activeId
            val isCustom = option.customWave != null
            val normDist = (dist / (safeCount / 2f).coerceAtLeast(1.2f)).coerceIn(0f, 1.4f)

            var tx = 0f
            var ty = 0f
            var scale = 1f
            var alphaVal = 1f
            var rotY = 0f
            var rotZ = 0f
            var origin = TransformOrigin.Center
            var zOrder = 10f - dist
            var visible = true
            var camDist = 10f
            var shadeLight = 1f

            when (mode3d) {
                Revolver3dMode.CARDS_TABLE -> {
                    val stepPx = cardWPx * lerp(1.16f, 0.96f, density)
                    tx = rel * stepPx
                    ty = 0f
                    scale = lerp(1f, 0.84f, normDist.coerceIn(0f, 1f))
                    alphaVal = if (dist > safeCount / 2f + 0.9f) 0f else lerp(1f, 0.45f, normDist.coerceIn(0f, 1f))
                    rotY = 0f
                    rotZ = 0f
                    visible = alphaVal > 0.02f
                }

                Revolver3dMode.CARDS_FAN -> {
                    // Classic Durak playing-card fan held from bottom pivot
                    val stepPx = cardWPx * lerp(0.92f, 0.62f, density)
                    val fanDeg = lerp(5f, 13f, arc.coerceAtLeast(0.25f))
                    tx = rel * stepPx
                    ty = (rel * rel * maxArcDropPx * 0.32f).coerceAtMost(with(localDensity) { 28.dp.toPx() })
                    rotZ = (rel * fanDeg).coerceIn(-44f, 44f)
                    origin = TransformOrigin(0.5f, 2.35f)
                    scale = lerp(1f, 0.88f, normDist.coerceIn(0f, 1f))
                    alphaVal = if (dist > safeCount / 2f + 0.9f) 0f else lerp(1f, 0.56f, normDist.coerceIn(0f, 1f))
                    zOrder = 20f - dist
                    visible = alphaVal > 0.02f
                }

                Revolver3dMode.POLYHEDRON -> {
                    val angleDeg = rel * stepDegPoly
                    val maxVisAngle = when (safeCount) {
                        3 -> 106f
                        4 -> 100f
                        else -> 88f
                    }
                    if (abs(angleDeg) > maxVisAngle) {
                        visible = false
                    } else {
                        val rad = angleDeg * (PI / 180.0)
                        val cosA = cos(rad).toFloat()
                        val sinA = sin(rad).toFloat()
                        tx = polyRadiusPx * sinA
                        val z = polyRadiusPx * (cosA - 1f)
                        val d = polyRadiusPx + polyCamExtraPx
                        scale = (d / (d - z)).coerceIn(0.45f, 1.05f)
                        rotY = angleDeg.coerceIn(-86f, 86f)
                        // Keep solid prism faces 100% opaque and shade with cosine lighting instead
                        alphaVal = 1f
                        shadeLight = cosA.coerceIn(0.15f, 1f)
                        zOrder = 20f + cosA * 10f
                        camDist = 8.5f
                    }
                }
            }

            if (!visible) continue

            val cardRadius = when (mode3d) {
                Revolver3dMode.POLYHEDRON -> if (p.isLiquidGlass) 14.dp else 8.dp
                else -> if (p.isLiquidGlass) 18.dp else 10.dp
            }
            val faceBg = when {
                mode3d == Revolver3dMode.POLYHEDRON && p.isDark ->
                    androidx.compose.ui.graphics.lerp(Color(0xFF17181D), Color(0xFF2D303A), shadeLight)
                mode3d == Revolver3dMode.POLYHEDRON && !p.isDark ->
                    androidx.compose.ui.graphics.lerp(Color(0xFFD5D8DF), Color(0xFFFFFFFF), shadeLight)
                p.isLiquidGlass && p.isDark ->
                    if (isCenter) Color(0xFF2C2F38) else Color(0xFF202228)
                p.isLiquidGlass && !p.isDark ->
                    if (isCenter) Color(0xFFFFFFFF) else Color(0xFFE7E9EE)
                else ->
                    if (isCenter) p.raised else p.background
            }

            Box(
                modifier = Modifier
                    .width(cardW)
                    .height(cardH)
                    .zIndex(zOrder)
                    .graphicsLayer {
                        transformOrigin = origin
                        translationX = tx
                        translationY = ty
                        scaleX = scale
                        scaleY = scale
                        alpha = alphaVal
                        rotationY = rotY
                        rotationZ = rotZ
                        cameraDistance = camDist
                    }
                    .clip(RoundedCornerShape(cardRadius))
                    .background(faceBg)
                    .border(
                        width = if (isCenter) 1.4.dp else 1.dp,
                        color = when {
                            isCenter -> if (isCustom) CatomLogoBlue else if (p.isLiquidGlass && p.isDark) Color(0x88FFFFFF) else p.accent
                            isActive -> p.accent.copy(alpha = 0.6f)
                            isCustom -> CatomLogoBlue.copy(alpha = 0.4f)
                            else -> if (p.isLiquidGlass && p.isDark) Color(0x2BFFFFFF) else p.hairline
                        },
                        shape = RoundedCornerShape(cardRadius)
                    )
                    .clickable(
                        interactionSource = remember(slot) { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (isCenter) {
                            haptics.revolverLock(view)
                            onOptionConfirmed(option)
                        } else {
                            animJob?.cancel()
                            animJob = scope.launch {
                                val target = slot.toFloat()
                                val snapMs = (240f / speedFactor.coerceAtLeast(0.6f)).roundToInt()
                                scrollPos.animateTo(
                                    target,
                                    animationSpec = tween(durationMillis = snapMs, easing = CatomEase)
                                )
                            }
                        }
                    }
                    .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 6.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCustom -> CatomLogoBlue
                                    isCenter || isActive -> p.accent
                                    else -> textMuted.copy(alpha = 0.42f)
                                }
                            )
                    )
                    Spacer(modifier = Modifier.height(if (compact) 5.dp else 8.dp))
                    Text(
                        text = option.title,
                        color = textPrimary,
                        fontSize = if (compact || cardW < 96.dp) 11.sp else 12.5.sp,
                        fontWeight = if (isCenter) FontWeight.Medium else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        lineHeight = if (compact || cardW < 96.dp) 13.sp else 15.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compact) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = option.caption,
                            color = textMuted,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
