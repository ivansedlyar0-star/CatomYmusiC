package com.catom.ymusic.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.catom.ymusic.ui.theme.LocalCatomPalette

@Composable
fun Modifier.catomSurface(
    cornerRadius: Dp,
    raised: Boolean = false,
    denseGlass: Boolean = false,
    overrideColor: Color? = null,
    elevation: Dp = 0.dp
): Modifier {
    val p = LocalCatomPalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val baseFill = overrideColor ?: when {
        denseGlass && p.isLiquidGlass -> if (p.isDark) Color(0xEB18191D) else Color(0xF2F5F6F8)
        raised -> p.raised
        else -> p.card
    }

    if (!p.isLiquidGlass) {
        val shadowMod = if (!p.isDark && elevation > 0.dp) {
            Modifier.shadow(
                elevation = elevation.coerceAtMost(8.dp),
                shape = shape,
                ambientColor = Color(0x14000000),
                spotColor = Color(0x14000000)
            )
        } else {
            Modifier
        }
        return this
            .then(shadowMod)
            .clip(shape)
            .background(baseFill)
            .border(width = 1.dp, color = p.hairline, shape = shape)
    }

    val fillBrush = Brush.verticalGradient(
        colors = if (p.isDark) {
            listOf(
                baseFill.copy(alpha = (baseFill.alpha + 0.10f).coerceAtMost(0.96f)),
                baseFill
            )
        } else {
            listOf(
                baseFill.copy(alpha = (baseFill.alpha + 0.08f).coerceAtMost(0.98f)),
                baseFill.copy(alpha = (baseFill.alpha - 0.04f).coerceAtLeast(0.75f))
            )
        }
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(p.specularTop, p.hairline, p.specularBottom)
    )
    val shadowMod = if (elevation > 0.dp) {
        Modifier.shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color(0x55000000),
            spotColor = Color(0x66000000)
        )
    } else {
        Modifier
    }
    return this
        .then(shadowMod)
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}
