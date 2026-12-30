package com.catom.ymusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.playback.EqBandInfo
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val DEFAULT_EQ_LABELS = listOf("60 Гц", "230 Гц", "910 Гц", "3.6 кГц", "14 кГц")

/**
 * Guitar-amp / studio rotary dial control with 270-degree sweep, vertical drag gesture,
 * double-tap reset to default, and revolver-style haptic detents.
 */
@Composable
fun RotaryKnob(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    defaultValue: Float = 0f,
    onValueChange: (Float) -> Unit,
    haptics: HapticsEngine? = null,
    enabled: Boolean = true,
    bipolar: Boolean = false,
    size: Dp = 74.dp,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val density = LocalDensity.current
    val min = valueRange.start
    val max = valueRange.endInclusive
    val span = (max - min).coerceAtLeast(0.0001f)
    val fraction = ((value - min) / span).coerceIn(0f, 1f)
    val defaultFraction = ((defaultValue - min) / span).coerceIn(0f, 1f)
    val isModified = abs(value - defaultValue) > span * 0.015f

    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }

    val activeColor = if (enabled) p.accent else p.textMuted.copy(alpha = 0.45f)
    val trackBg = if (p.isDark) Color(0x2EFFFFFF) else Color(0x22000000)
    val capTop = if (p.isDark) Color(0xFF282B33) else Color(0xFFF6F7FB)
    val capBottom = if (p.isDark) Color(0xFF14161B) else Color(0xFFDCDFE8)
    val capBorder = if (isDragging) activeColor.copy(alpha = 0.85f) else p.specularTop
    val dragDistancePx = with(density) { 175.dp.toPx() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .pointerInput(enabled, defaultValue) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = {
                            haptics?.revolverLock(view)
                            latestOnValueChange(defaultValue)
                        }
                    )
                }
                .pointerInput(enabled, min, max) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var currentF = ((latestValue - min) / span).coerceIn(0f, 1f)
                        var lastStep = (currentF * 20f).roundToInt()
                        var passedSlop = false
                        var totalMove = 0f

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) break

                            val delta = change.positionChange()
                            if (!passedSlop) {
                                totalMove += kotlin.math.hypot(delta.x, delta.y)
                                if (totalMove > viewConfiguration.touchSlop) {
                                    passedSlop = true
                                    isDragging = true
                                }
                            }
                            if (passedSlop) {
                                change.consume()
                                val primaryPx = if (abs(delta.y) >= abs(delta.x)) -delta.y else delta.x
                                if (abs(primaryPx) > 0.01f) {
                                    val prevF = currentF
                                    currentF = (currentF + primaryPx / dragDistancePx).coerceIn(0f, 1f)
                                    val newStep = (currentF * 20f).roundToInt()
                                    if (bipolar && ((prevF < 0.5f && currentF >= 0.5f) || (prevF > 0.5f && currentF <= 0.5f))) {
                                        haptics?.revolverLock(view)
                                    } else if (newStep != lastStep) {
                                        haptics?.revolverTick(view)
                                    }
                                    lastStep = newStep
                                    latestOnValueChange(min + currentF * span)
                                }
                            }
                        }
                        isDragging = false
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val ringRadius = this.size.minDimension * 0.42f
                val strokeW = 3.5.dp.toPx()
                val arcRectTopLeft = Offset(center.x - ringRadius, center.y - ringRadius)
                val arcRectSize = Size(ringRadius * 2f, ringRadius * 2f)

                // Outer tick notches (11 marks around 270 deg)
                val tickOuter = this.size.minDimension * 0.495f
                val tickInner = this.size.minDimension * 0.455f
                for (i in 0..10) {
                    val tf = i / 10f
                    val deg = 135f + tf * 270f
                    val rad = (deg * PI / 180.0)
                    val tickActive = if (bipolar) {
                        val lo = minOf(defaultFraction, fraction)
                        val hi = maxOf(defaultFraction, fraction)
                        tf in (lo - 0.01f)..(hi + 0.01f) && isModified
                    } else {
                        tf <= fraction + 0.01f && fraction > 0.01f
                    }
                    drawLine(
                        color = if (tickActive) activeColor.copy(alpha = 0.85f) else p.textMuted.copy(alpha = 0.35f),
                        start = Offset(
                            center.x + (cos(rad) * tickInner).toFloat(),
                            center.y + (sin(rad) * tickInner).toFloat()
                        ),
                        end = Offset(
                            center.x + (cos(rad) * tickOuter).toFloat(),
                            center.y + (sin(rad) * tickOuter).toFloat()
                        ),
                        strokeWidth = if (i == 0 || i == 5 || i == 10) 1.6.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Background arc
                drawArc(
                    color = trackBg,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = arcRectTopLeft,
                    size = arcRectSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                // Active arc
                val curAngle = 135f + fraction * 270f
                val originAngle = if (bipolar) 135f + defaultFraction * 270f else 135f
                val sweep = curAngle - originAngle
                if (abs(sweep) > 1.2f) {
                    drawArc(
                        color = activeColor,
                        startAngle = originAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcRectTopLeft,
                        size = arcRectSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                // Inner metallic/glass knob cap
                val capRadius = this.size.minDimension * 0.32f
                drawCircle(
                    brush = Brush.verticalGradient(
                        colors = listOf(capTop, capBottom),
                        startY = center.y - capRadius,
                        endY = center.y + capRadius
                    ),
                    radius = capRadius,
                    center = center
                )
                drawCircle(
                    color = capBorder,
                    radius = capRadius,
                    center = center,
                    style = Stroke(width = if (isDragging) 1.5.dp.toPx() else 1.dp.toPx())
                )

                // Radial pointer notch on the knob cap
                val ptrRad = curAngle * PI / 180.0
                val ptrInner = capRadius * 0.28f
                val ptrOuter = capRadius * 0.78f
                val ptrColor = if (isModified || isDragging) activeColor else p.textPrimary.copy(alpha = 0.85f)
                drawLine(
                    color = ptrColor,
                    start = Offset(
                        center.x + (cos(ptrRad) * ptrInner).toFloat(),
                        center.y + (sin(ptrRad) * ptrInner).toFloat()
                    ),
                    end = Offset(
                        center.x + (cos(ptrRad) * ptrOuter).toFloat(),
                        center.y + (sin(ptrRad) * ptrOuter).toFloat()
                    ),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = p.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = valueText,
            color = if (isModified || isDragging) activeColor else p.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Interactive 5-band parabolic spline equalizer curve editor.
 * Drag vertically on any band column to sculpt frequencies smoothly.
 */
@Composable
fun ParametricEqCurveEditor(
    bands: List<EqBandInfo>,
    bandValues: List<Float>,
    enabled: Boolean,
    onBandChange: (Int, Float) -> Unit,
    haptics: HapticsEngine? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val count = 5
    val safeValues = List(count) { i -> bandValues.getOrElse(i) { 0f }.coerceIn(-1f, 1f) }
    val freqLabels = List(count) { i ->
        bands.getOrNull(i)?.centerFreqLabel ?: DEFAULT_EQ_LABELS[i]
    }
    val maxDb = bands.firstOrNull()?.let { abs(it.maxMb) / 100f } ?: 15f

    val latestValues by rememberUpdatedState(safeValues)
    val latestOnChange by rememberUpdatedState(onBandChange)
    var activeBand by remember { mutableStateOf<Int?>(null) }

    val frameBg = if (p.isDark) Color(0x45090B10) else Color(0x55E9ECF5)
    val frameBorder = if (p.isDark) Color(0x28FFFFFF) else Color(0x22000000)
    val gridColor = if (p.isDark) Color(0x1DFFFFFF) else Color(0x1A000000)
    val zeroLineColor = if (p.isDark) Color(0x3DFFFFFF) else Color(0x38000000)
    val accent = if (enabled) p.accent else p.textMuted.copy(alpha = 0.55f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(frameBg)
            .border(1.dp, frameBorder, RoundedCornerShape(16.dp))
            .padding(top = 10.dp, bottom = 10.dp)
    ) {
        // Header readout showing active node dB or hint
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (activeBand != null) {
                    val idx = activeBand!!
                    val db = safeValues[idx] * maxDb
                    "${freqLabels[idx]}  •  ${formatDb(db)}"
                } else {
                    "+${maxDb.roundToInt()} .. -${maxDb.roundToInt()} дБ"
                },
                color = if (activeBand != null) accent else p.textMuted,
                fontSize = 11.sp,
                fontWeight = if (activeBand != null) FontWeight.Bold else FontWeight.Medium
            )
            Text(
                text = if (enabled) "Потяните точку вверх/вниз" else "Эквалайзер выключен",
                color = p.textMuted,
                fontSize = 10.5.sp
            )
        }

        Spacer(Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val vPad = 18.dp.toPx()
                        val usableH = (h - vPad * 2f).coerceAtLeast(1f)

                        var bestIdx = 0
                        var bestDist = Float.MAX_VALUE
                        for (i in 0 until count) {
                            val nx = (i + 0.5f) / count * w
                            val d = abs(down.position.x - nx)
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = i
                            }
                        }
                        activeBand = bestIdx
                        down.consume()

                        var lastVal = latestValues[bestIdx]
                        fun updateFromY(y: Float) {
                            val clamped = ((y - vPad) / usableH).coerceIn(0f, 1f)
                            var norm = (1f - clamped * 2f).coerceIn(-1f, 1f)
                            // Gentle 0 dB center detent
                            if (abs(norm) < 0.045f) norm = 0f
                            if ((lastVal < 0f && norm >= 0f) || (lastVal > 0f && norm <= 0f) ||
                                (norm == 0f && lastVal != 0f)
                            ) {
                                haptics?.revolverTick(view)
                            } else if ((norm * 8f).roundToInt() != (lastVal * 8f).roundToInt()) {
                                haptics?.revolverTick(view)
                            }
                            lastVal = norm
                            latestOnChange(bestIdx, norm)
                        }

                        updateFromY(down.position.y)

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) break
                            change.consume()
                            updateFromY(change.position.y)
                        }
                        activeBand = null
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val vPad = 18.dp.toPx()
            val usableH = (h - vPad * 2f).coerceAtLeast(1f)
            val yZero = vPad + usableH * 0.5f

            fun valToY(v: Float): Float = vPad + (1f - v) * 0.5f * usableH

            // Horizontal reference grid lines (-1, -0.5, 0, +0.5, +1)
            for (g in listOf(-1f, -0.5f, 0f, 0.5f, 1f)) {
                val y = valToY(g)
                drawLine(
                    color = if (g == 0f) zeroLineColor else gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (g == 0f) 1.2.dp.toPx() else 0.8.dp.toPx()
                )
            }

            // Vertical band columns
            val nodes = ArrayList<Offset>(count)
            for (i in 0 until count) {
                val x = (i + 0.5f) / count * w
                val y = valToY(safeValues[i])
                nodes.add(Offset(x, y))
                val isSelected = activeBand == i
                drawLine(
                    color = if (isSelected) accent.copy(alpha = 0.4f) else gridColor,
                    start = Offset(x, vPad * 0.4f),
                    end = Offset(x, h - vPad * 0.4f),
                    strokeWidth = if (isSelected) 1.4.dp.toPx() else 0.8.dp.toPx()
                )
            }

            // Smooth Catmull-Rom parabolic spline with flat shelf edge extensions
            val anchors = listOf(Offset(0f, nodes.first().y)) + nodes + listOf(Offset(w, nodes.last().y))
            val curvePath = Path().apply {
                moveTo(anchors.first().x, anchors.first().y)
                for (i in 0 until anchors.size - 1) {
                    val p0 = anchors[(i - 1).coerceAtLeast(0)]
                    val p1 = anchors[i]
                    val p2 = anchors[i + 1]
                    val p3 = anchors[(i + 2).coerceAtMost(anchors.lastIndex)]
                    val c1x = p1.x + (p2.x - p0.x) / 6f
                    val c1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(vPad * 0.5f, h - vPad * 0.5f)
                    val c2x = p2.x - (p3.x - p1.x) / 6f
                    val c2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(vPad * 0.5f, h - vPad * 0.5f)
                    cubicTo(c1x, c1y, c2x, c2y, p2.x, p2.y)
                }
            }

            // Filled translucent area between frequency curve and 0 dB center line
            val fillPath = Path().apply {
                addPath(curvePath)
                lineTo(w, yZero)
                lineTo(0f, yZero)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accent.copy(alpha = if (enabled) 0.30f else 0.12f),
                        accent.copy(alpha = 0.02f)
                    ),
                    startY = vPad,
                    endY = h
                )
            )

            // Soft outer glow under curve
            drawPath(
                path = curvePath,
                color = accent.copy(alpha = if (enabled) 0.28f else 0.10f),
                style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Main crisp frequency curve
            drawPath(
                path = curvePath,
                color = accent,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Draggable control nodes
            for (i in 0 until count) {
                val pt = nodes[i]
                val isSelected = activeBand == i
                val haloR = if (isSelected) 15.dp.toPx() else 10.dp.toPx()
                val dotR = if (isSelected) 7.dp.toPx() else 5.2.dp.toPx()
                drawCircle(
                    color = accent.copy(alpha = if (isSelected) 0.32f else 0.18f),
                    radius = haloR,
                    center = pt
                )
                drawCircle(
                    color = if (p.isDark) Color(0xFF151820) else Color.White,
                    radius = dotR + 1.5.dp.toPx(),
                    center = pt
                )
                drawCircle(
                    color = accent,
                    radius = dotR,
                    center = pt
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Bottom 5 aligned columns showing frequency + current dB value
        Row(modifier = Modifier.fillMaxWidth()) {
            for (i in 0 until count) {
                val isSelected = activeBand == i
                val db = safeValues[i] * maxDb
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = freqLabels[i],
                        color = if (isSelected) accent else p.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = formatDb(db),
                        color = if (abs(safeValues[i]) > 0.03f || isSelected) accent else p.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Shared thin slider matching CatomYmusiC glass aesthetics with optional center detent tick.
 */
@Composable
fun CatomSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    centeredZero: Boolean = false,
    centerValue: Float = 0f,
    enabled: Boolean = true,
    haptics: HapticsEngine? = null,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val min = valueRange.start
    val max = valueRange.endInclusive
    val span = (max - min).coerceAtLeast(0.0001f)
    val fraction = ((value - min) / span).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onValueChange)

    val activeColor = if (enabled) p.accent else p.textMuted.copy(alpha = 0.5f)
    val trackColor = if (p.isDark) Color(0x30FFFFFF) else Color(0x24000000)

    Box(
        modifier = modifier
            .pointerInput(enabled, min, max) {
                if (!enabled) return@pointerInput
                detectTapGestures(onTap = { offset ->
                    val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    haptics?.revolverTick(view)
                    latestOnChange(min + f * span)
                })
            }
            .pointerInput(enabled, min, max) {
                if (!enabled) return@pointerInput
                var lastStep = (fraction * 20f).roundToInt()
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val step = (f * 20f).roundToInt()
                    if (step != lastStep) {
                        haptics?.revolverTick(view)
                        lastStep = step
                    }
                    latestOnChange(min + f * span)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val thumbR = 6.dp.toPx()
            val barH = 3.5.dp.toPx()
            val startX = thumbR
            val endX = (size.width - thumbR).coerceAtLeast(startX)
            val x = startX + (endX - startX) * fraction
            val anchorX = if (centeredZero) {
                val zeroFraction = ((centerValue - min) / span).coerceIn(0f, 1f)
                startX + (endX - startX) * zeroFraction
            } else {
                startX
            }

            drawLine(
                color = trackColor,
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = barH,
                cap = StrokeCap.Round
            )
            if (centeredZero) {
                drawLine(
                    color = p.textMuted.copy(alpha = 0.45f),
                    start = Offset(anchorX, cy - 5.dp.toPx()),
                    end = Offset(anchorX, cy + 5.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawLine(
                color = activeColor,
                start = Offset(anchorX, cy),
                end = Offset(x, cy),
                strokeWidth = barH,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = activeColor,
                radius = thumbR,
                center = Offset(x, cy)
            )
        }
    }
}

private fun formatDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return when {
        abs(rounded) < 0.15f -> "0 дБ"
        rounded > 0f -> String.format("+%.1f", rounded)
        else -> String.format("%.1f", rounded)
    }
}
