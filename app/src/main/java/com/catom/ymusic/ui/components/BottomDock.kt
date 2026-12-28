package com.catom.ymusic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.LocalCatomPalette
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MainTab(val title: String) {
    FAVORITES("Любимые"),
    WAVE("Волна"),
    SETTINGS("Настройки")
}

/**
 * Floating bottom navigation dock with a translucent liquid droplet indicator
 * that physically rolls and stretches across the tabs when switching!
 * Order: Left = Favorites (Heart), Center = Wave, Right = Settings (Sliders).
 */
@Composable
fun BottomDock(
    selectedTab: MainTab,
    haptics: HapticsEngine,
    onTabSelected: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    val dockRadius = if (p.isLiquidGlass) 34.dp else 16.dp
    val bubbleRadius = if (p.isLiquidGlass) 28.dp else 10.dp

    val targetPos = when (selectedTab) {
        MainTab.FAVORITES -> 0f
        MainTab.WAVE -> 1f
        MainTab.SETTINGS -> 2f
    }

    // Fluid rolling spring for the liquid droplet
    val animatedPos by animateFloatAsState(
        targetValue = targetPos,
        animationSpec = spring(
            dampingRatio = 0.64f,
            stiffness = 340f
        ),
        label = "dropPos"
    )
    // Jelly stretch proportional to distance still in flight
    val stretch = (abs(targetPos - animatedPos)).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .height(64.dp)
            .catomSurface(
                cornerRadius = dockRadius,
                denseGlass = true,
                elevation = if (p.isLiquidGlass) 14.dp else 4.dp
            )
            .padding(6.dp)
    ) {
        val totalW = maxWidth
        val gap = 6.dp
        // Weights match 1 : 1.18 : 1
        val wSum = 3.18f
        val avail = totalW - gap * 2
        val w0 = avail * (1f / wSum)
        val w1 = avail * (1.18f / wSum)
        val w2 = avail * (1f / wSum)

        val x0 = 0.dp
        val x1 = w0 + gap
        val x2 = w0 + gap + w1 + gap

        val dropX = when {
            animatedPos <= 1f -> x0 + (x1 - x0) * animatedPos
            else -> x1 + (x2 - x1) * (animatedPos - 1f)
        }
        val baseDropW = when {
            animatedPos <= 1f -> w0 + (w1 - w0) * animatedPos
            else -> w1 + (w2 - w1) * (animatedPos - 1f)
        }
        // Stretch wider mid-flight, tighten slightly vertically like a sliding water drop
        val dropExtraW = 18.dp * stretch
        val dropScaleY = 1f - (0.08f * stretch)
        val dropShape = RoundedCornerShape(bubbleRadius)

        // Rolling translucent liquid droplet layer
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        x = ((dropX - dropExtraW / 2f).toPx()).roundToInt(),
                        y = 0
                    )
                }
                .width(baseDropW + dropExtraW)
                .fillMaxHeight()
                .graphicsLayer { scaleY = dropScaleY }
                .clip(dropShape)
                .then(
                    if (p.isLiquidGlass) {
                        Modifier
                            .background(
                                Brush.verticalGradient(
                                    if (p.isDark) {
                                        // Slightly more transparent crystal droplet look
                                        listOf(
                                            Color(0x3DFFFFFF),
                                            Color(0x1CFFFFFF),
                                            Color(0x28FFFFFF)
                                        )
                                    } else {
                                        listOf(
                                            Color(0xB8FFFFFF),
                                            Color(0x6EFFFFFF),
                                            Color(0x90FFFFFF)
                                        )
                                    }
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    if (p.isDark) {
                                        listOf(Color(0x6BFFFFFF), Color(0x14FFFFFF), Color(0x38FFFFFF))
                                    } else {
                                        listOf(Color(0xE6FFFFFF), Color(0x26000000), Color(0x99FFFFFF))
                                    }
                                ),
                                shape = dropShape
                            )
                    } else {
                        Modifier
                            .background(p.raised.copy(alpha = 0.88f))
                            .border(1.dp, p.hairline, dropShape)
                    }
                )
        )

        // Foreground tab icons
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockIconButton(
                icon = if (selectedTab == MainTab.FAVORITES) CatomIcons.HeartFilled else CatomIcons.Heart,
                contentDescription = "Любимые треки",
                selected = selectedTab == MainTab.FAVORITES,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.dockClick(view)
                    onTabSelected(MainTab.FAVORITES)
                }
            )
            DockIconButton(
                icon = CatomIcons.WaveTarget,
                contentDescription = "Моя волна",
                selected = selectedTab == MainTab.WAVE,
                modifier = Modifier.weight(1.18f),
                onClick = {
                    haptics.dockClick(view)
                    onTabSelected(MainTab.WAVE)
                }
            )
            DockIconButton(
                icon = CatomIcons.Sliders,
                contentDescription = "Настройки",
                selected = selectedTab == MainTab.SETTINGS,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.dockClick(view)
                    onTabSelected(MainTab.SETTINGS)
                }
            )
        }
    }
}

@Composable
private fun DockIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalCatomPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 120, easing = CatomEase),
        label = "dockScale"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) {
            if (p.isLiquidGlass) p.textPrimary else p.accent
        } else {
            p.textSecondary
        },
        animationSpec = tween(durationMillis = 150, easing = CatomEase),
        label = "dockTint"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(25.dp)
        )
    }
}
