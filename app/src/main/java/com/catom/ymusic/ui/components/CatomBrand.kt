package com.catom.ymusic.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catom.ymusic.R
import com.catom.ymusic.ui.theme.LocalCatomPalette

/**
 * Brand accent blue from the CatomYmusiC logo sheet.
 */
val CatomLogoBlue = Color(0xFF89A2F8)

@Composable
fun CatomLogoBadge(
    size: Dp = 40.dp,
    cornerRadius: Dp = size * 0.24f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(0xFF0D0E14))
            .padding(size * 0.11f),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.catom_logo_mark),
            contentDescription = "CatomYmusiC",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun CatomBrandHeader(
    badgeSize: Dp = 42.dp,
    fontSize: TextUnit = 24.sp,
    modifier: Modifier = Modifier
) {
    val p = LocalCatomPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CatomLogoBadge(size = badgeSize)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = p.textPrimary)) {
                    append("CatomYmusi")
                }
                withStyle(SpanStyle(color = CatomLogoBlue)) {
                    append("C")
                }
            },
            fontSize = fontSize,
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.4).sp
        )
    }
}
