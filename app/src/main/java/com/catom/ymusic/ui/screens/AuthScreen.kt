package com.catom.ymusic.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.catom.ymusic.data.api.YandexMusicApi
import com.catom.ymusic.ui.components.AmbientBackdrop
import com.catom.ymusic.ui.components.catomSurface
import com.catom.ymusic.ui.haptics.HapticsEngine
import com.catom.ymusic.ui.icons.CatomIcons
import com.catom.ymusic.ui.theme.LocalCatomPalette

@Composable
fun AuthScreen(
    isLoading: Boolean,
    errorMessage: String?,
    haptics: HapticsEngine,
    onTokenReceived: (String) -> Unit,
    onEnterPreview: () -> Unit,
    onDismissError: () -> Unit
) {
    val p = LocalCatomPalette.current
    val view = LocalView.current
    var showWebView by remember { mutableStateOf(false) }
    var showManualToken by remember { mutableStateOf(false) }
    var manualToken by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackdrop(track = null)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                // Brand mark and wordmark matching the launcher icon
                com.catom.ymusic.ui.components.CatomBrandHeader(
                    badgeSize = 42.dp,
                    fontSize = 24.sp
                )

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = "Яндекс Музыка\nбез лишнего",
                    color = p.textPrimary,
                    fontSize = 32.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.6).sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Волна в островке сверху, любимые треки слева, эквалайзер и темы справа.",
                    color = p.textSecondary,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )

                Spacer(modifier = Modifier.height(32.dp))

                // Auth action card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .catomSurface(
                            cornerRadius = p.panelRadius,
                            elevation = if (p.isLiquidGlass) 10.dp else 2.dp
                        )
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val primaryBtnBg = if (p.isDark) p.textPrimary else p.accent
                    val primaryBtnFg = if (p.isDark) Color(0xFF141415) else p.onAccent

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(p.controlRadius))
                            .background(primaryBtnBg)
                            .clickable(enabled = !isLoading) {
                                onDismissError()
                                haptics.dockClick(view)
                                showWebView = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = primaryBtnFg,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Text(
                                text = "Войти через Яндекс",
                                color = primaryBtnFg,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Toggle manual token input
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(p.controlRadius))
                            .background(p.raised)
                            .border(1.dp, p.hairline, RoundedCornerShape(p.controlRadius))
                            .clickable {
                                haptics.softTap(view)
                                showManualToken = !showManualToken
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showManualToken) "Скрыть ввод токена" else "Войти по OAuth-токену",
                            color = p.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }

                    AnimatedVisibility(visible = showManualToken) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = manualToken,
                                onValueChange = { manualToken = it },
                                placeholder = {
                                    Text(
                                        text = "Вставьте access_token",
                                        color = p.textMuted,
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = p.textPrimary,
                                    unfocusedTextColor = p.textPrimary,
                                    focusedBorderColor = p.accent,
                                    unfocusedBorderColor = p.hairline,
                                    cursorColor = p.accent
                                )
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(p.controlRadius))
                                    .background(p.accent)
                                    .clickable(enabled = !isLoading && manualToken.isNotBlank()) {
                                        haptics.dockClick(view)
                                        onTokenReceived(extractToken(manualToken) ?: manualToken.trim())
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Подтвердить токен",
                                    color = p.onAccent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            color = p.negative,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Пароль вводится напрямую на официальной странице oauth.yandex.ru. Приложение сохраняет только токен в зашифрованном Android Keystore.",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Открыть интерфейс без входа",
                    color = p.textSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptics.softTap(view)
                            onEnterPreview()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }

    if (showWebView) {
        YandexOAuthDialog(
            onToken = { token ->
                showWebView = false
                onTokenReceived(token)
            },
            onDismiss = { showWebView = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YandexOAuthDialog(
    onToken: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalCatomPalette.current
    var loading by remember { mutableStateOf(true) }
    var delivered by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(p.background)
                .safeDrawingPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(p.deepestSurface)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Вход через Яндекс ID",
                    color = p.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CatomIcons.Close,
                        contentDescription = "Закрыть",
                        tint = p.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = p.accent,
                    trackColor = p.hairline
                )
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        CookieManager.getInstance().setAcceptCookie(true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            private fun inspect(url: String?): Boolean {
                                val token = extractToken(url) ?: return false
                                if (!delivered) {
                                    delivered = true
                                    onToken(token)
                                }
                                return true
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = inspect(request?.url?.toString())

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: Bitmap?
                            ) {
                                loading = true
                                inspect(url)
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                inspect(url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                inspect(url)
                            }
                        }
                        loadUrl(YandexMusicApi.OAUTH_AUTHORIZE_URL)
                    }
                }
            )
        }
    }
}

private fun extractToken(rawUrl: String?): String? {
    if (rawUrl.isNullOrBlank()) return null
    val trimmed = rawUrl.trim()
    // Direct raw token pasted manually
    if (!trimmed.contains("://") && !trimmed.contains("=") && trimmed.length >= 20) {
        return trimmed
    }
    val match = Regex("[#&?]access_token=([^&]+)").find(trimmed)
    if (match != null) {
        return Uri.decode(match.groupValues[1])
    }
    return null
}
