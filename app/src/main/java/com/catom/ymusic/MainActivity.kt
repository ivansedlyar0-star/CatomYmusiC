package com.catom.ymusic

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.catom.ymusic.data.api.ThemeMode
import com.catom.ymusic.ui.MainViewModel
import com.catom.ymusic.ui.components.AmbientBackdrop
import com.catom.ymusic.ui.components.BottomDock
import com.catom.ymusic.ui.components.DynamicWaveIsland
import com.catom.ymusic.ui.components.MainTab
import com.catom.ymusic.ui.screens.AuthScreen
import com.catom.ymusic.ui.screens.FavoritesScreen
import com.catom.ymusic.ui.screens.SettingsScreen
import com.catom.ymusic.ui.screens.WaveScreen
import com.catom.ymusic.ui.theme.CatomEase
import com.catom.ymusic.ui.theme.CatomTheme
import com.catom.ymusic.ui.theme.LocalCatomPalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val ui by vm.ui.collectAsState()
            val playback by vm.playback.collectAsState()
            val eqBandsInfo by vm.eqBandsInfo.collectAsState()
            val eqAttached by vm.eqAttached.collectAsState()
            val cacheUsageBytes by vm.cacheUsageBytes.collectAsState()
            val cachedIds by vm.cachedIds.collectAsState()
            val offlineTracks by vm.offlineTracks.collectAsState()
            val context = LocalContext.current

            val sysDark = isSystemInDarkTheme()
            val useDarkBars = when (settings.themeMode) {
                ThemeMode.SYSTEM -> sysDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(useDarkBars, settings.hideStatusBar) {
                val style = if (useDarkBars) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                val insetsCtrl = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
                insetsCtrl.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (settings.hideStatusBar) {
                    insetsCtrl.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                } else {
                    insetsCtrl.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
                }
            }

            // Measure exact front-camera punch-hole coordinates on ANY Android device (API 28+)
            val localDensity = LocalDensity.current
            val hostView = androidx.compose.ui.platform.LocalView.current
            val cutoutTopInsetPx = WindowInsets.displayCutout.getTop(localDensity)
            val (cutoutCenterYDp, cutoutBottomDp) = remember(cutoutTopInsetPx, localDensity, hostView) {
                val rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    hostView.rootWindowInsets?.displayCutout?.boundingRects
                        ?.firstOrNull { it.top < 200 && it.width() > 0 && it.height() > 0 }
                } else {
                    null
                }
                if (rect != null) {
                    val centerPx = (rect.top + rect.bottom) / 2f
                    with(localDensity) { centerPx.toDp() to rect.bottom.toDp() }
                } else {
                    val bottomDp = with(localDensity) { cutoutTopInsetPx.toDp() }.let {
                        if (it > 12.dp) it else 27.dp
                    }
                    (bottomDp / 2f) to bottomDp
                }
            }

            val audioPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) vm.scanMediaStore()
            }

            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }
            LaunchedEffect(ui.account?.uid) {
                if (ui.account != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val safPickerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    }
                    vm.addSafFolder(uri)
                }
            }

            CatomTheme(settings = settings) {
                val p = LocalCatomPalette.current
                if (ui.showAuthScreen) {
                    AuthScreen(
                        isLoading = ui.isAuthLoading,
                        errorMessage = ui.authError,
                        haptics = vm.haptics,
                        onTokenReceived = vm::submitToken,
                        onEnterPreview = vm::enterPreviewMode,
                        onDismissError = vm::dismissAuthError
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AmbientBackdrop(track = playback.currentTrack)

                        // Active screen area
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                                .padding(
                                    top = if (settings.hideStatusBar) {
                                        (cutoutBottomDp.takeIf { it > 0.dp } ?: 27.dp) + 12.dp
                                    } else {
                                        12.dp
                                    },
                                    bottom = if (ui.selectedTab == MainTab.WAVE) 84.dp else 0.dp
                                )
                        ) {
                            Crossfade(
                                targetState = ui.selectedTab,
                                animationSpec = tween(durationMillis = 190, easing = CatomEase),
                                label = "tabCrossfade"
                            ) { tab ->
                                when (tab) {
                                    MainTab.FAVORITES -> FavoritesScreen(
                                        likedTracks = ui.likedTracks,
                                        offlineTracks = offlineTracks,
                                        localTracks = ui.localTracks,
                                        cachedIds = cachedIds,
                                        downloadingIds = ui.downloadingIds,
                                        bulkDownload = ui.bulkDownload,
                                        currentTrackId = playback.currentTrack?.id,
                                        isLoadingLikes = ui.isLikesLoading,
                                        favoriteMoodIds = ui.favoriteMoodIds,
                                        isMoodBoostLoading = ui.isMoodBoostLoading,
                                        viewMode = settings.favoritesViewMode,
                                        revolverSpeed = settings.revolverSpeed,
                                        revolverGlide = settings.revolverGlide,
                                        haptics = vm.haptics,
                                        onViewModeChange = vm::setFavoritesViewMode,
                                        onMoodSelected = vm::loadFavoriteMoodHint,
                                        onPlayList = vm::playFromList,
                                        onRefreshLikes = vm::refreshLikes,
                                        onToggleLike = vm::toggleLike,
                                        onDownloadTrack = vm::downloadTrack,
                                        onDownloadAll = vm::downloadAllTracks,
                                        onCancelDownloadAll = vm::cancelDownloadAll
                                    )

                                    MainTab.WAVE -> WaveScreen(
                                        playback = playback,
                                        isWaveLoading = ui.isWaveLoading,
                                        isDemoMode = settings.demoMode && ui.account == null,
                                        vinylMode = settings.vinylMode,
                                        haptics = vm.haptics,
                                        onOpenWavePicker = { vm.setIslandExpanded(true) },
                                        onTogglePlayPause = vm::togglePlayPause,
                                        onNext = vm::nextTrack,
                                        onPrevious = vm::previousTrack,
                                        onSeek = vm::seekTo,
                                        onToggleLike = vm::toggleCurrentLike,
                                        onDislike = vm::dislikeCurrentTrack,
                                        onToggleShuffle = vm::toggleShuffle,
                                        onOpenAuth = vm::openAuth
                                    )

                                    MainTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        account = ui.account,
                                        eqBandsInfo = eqBandsInfo,
                                        eqAttached = eqAttached,
                                        cacheUsageBytes = cacheUsageBytes,
                                        yandexCacheStatus = ui.yandexCacheStatus,
                                        localTrackCount = ui.localTracks.size,
                                        haptics = vm.haptics,
                                        onDesignStyleChange = vm::setDesignStyle,
                                        onThemeModeChange = vm::setThemeMode,
                                        onDynamicColorChange = vm::setDynamicColor,
                                        onAccentChange = vm::setAccentPreset,
                                        onVinylModeChange = vm::setVinylMode,
                                        onRevolverVisibleCountChange = vm::setRevolverVisibleCount,
                                        onRevolverArcChange = vm::setRevolverArc,
                                        onRevolverDensityChange = vm::setRevolverDensity,
                                        onRevolverSpeedChange = vm::setRevolverSpeed,
                                        onRevolverGlideChange = vm::setRevolverGlide,
                                        onRevolver3dModeChange = vm::setRevolver3dMode,
                                        onWaveSetModeChange = vm::setWaveSetMode,
                                        onIslandAutoCutoutChange = vm::setIslandAutoCutout,
                                        onIslandOffsetYChange = vm::setIslandOffsetYDp,
                                        onIslandWidthChange = vm::setIslandWidthDp,
                                        onIslandHeightChange = vm::setIslandHeightDp,
                                        onHideStatusBarChange = vm::setHideStatusBar,
                                        onIslandReset = vm::resetIslandGeometry,
                                        onSearchTracksForWave = vm::searchYandexTracksForWave,
                                        onSaveCustomWave = vm::saveCustomWave,
                                        onDeleteCustomWave = vm::deleteCustomWave,
                                        onPlayCustomWave = { vm.playCustomWave(it, autoPlay = true) },
                                        onEqEnabledChange = vm::setEqEnabled,
                                        onEqPresetClick = vm::applyEqPreset,
                                        onEqBandChange = vm::setEqBand,
                                        onBassBoostChange = vm::setBassBoost,
                                        onHapticsRevolverChange = vm::setHapticsRevolver,
                                        onHapticsDockChange = vm::setHapticsDock,
                                        onHapticStrengthChange = vm::setHapticStrength,
                                        onAudioQualityChange = vm::setAudioQuality,
                                        onCacheLimitChange = vm::setCacheLimitMb,
                                        onClearCache = vm::clearCache,
                                        onScanMediaStore = {
                                            val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                Manifest.permission.READ_MEDIA_AUDIO
                                            } else {
                                                Manifest.permission.READ_EXTERNAL_STORAGE
                                            }
                                            if (ContextCompat.checkSelfPermission(context, perm) ==
                                                PackageManager.PERMISSION_GRANTED
                                            ) {
                                                vm.scanMediaStore()
                                            } else {
                                                audioPermLauncher.launch(perm)
                                            }
                                        },
                                        onPickSafFolder = { safPickerLauncher.launch(null) },
                                        onSignInClick = vm::openAuth,
                                        onSignOutClick = vm::signOut
                                    )
                                }
                            }
                        }

                        // Soft bottom fade scrim on scrollable screens
                        if (ui.selectedTab != MainTab.WAVE) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to androidx.compose.ui.graphics.Color.Transparent,
                                                0.84f to androidx.compose.ui.graphics.Color.Transparent,
                                                0.93f to p.background.copy(alpha = 0.88f),
                                                1.0f to p.background
                                            )
                                        )
                                    )
                            )
                        }

                        // Scrim overlay when Dynamic Island is expanded (tap outside cancels without switching wave)
                        AnimatedVisibility(
                            visible = ui.islandExpanded,
                            enter = fadeIn(tween(180, easing = CatomEase)),
                            exit = fadeOut(tween(140)),
                            modifier = Modifier.zIndex(90f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(androidx.compose.ui.graphics.Color(0x88000000))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        vm.setIslandExpanded(false)
                                    }
                            )
                        }

                        // Custom Dynamic Island sitting directly over the camera punch-hole
                        val waveOptions = remember(settings.waveSetMode, settings.customWaves) {
                            com.catom.ymusic.data.api.WaveOption.forMode(settings.waveSetMode, settings.customWaves)
                        }
                        DynamicWaveIsland(
                            expanded = ui.islandExpanded,
                            options = waveOptions,
                            activeWaveId = playback.activeWaveOptionId,
                            pendingWaveId = ui.pendingWaveOptionId,
                            isPlaying = playback.isPlaying,
                            visibleCount = settings.revolverVisibleCount,
                            arc = settings.revolverArc,
                            density = settings.revolverDensity,
                            speed = settings.revolverSpeed,
                            glide = settings.revolverGlide,
                            mode3d = settings.revolver3dMode,
                            cutoutCenterYDp = cutoutCenterYDp,
                            cutoutBottomDp = cutoutBottomDp,
                            islandAutoCutout = settings.islandAutoCutout,
                            islandOffsetYDp = settings.islandOffsetYDp,
                            islandWidthDp = settings.islandWidthDp,
                            islandHeightDp = settings.islandHeightDp,
                            haptics = vm.haptics,
                            onExpandedChange = vm::setIslandExpanded,
                            onPendingWaveChange = vm::setPendingWave,
                            onWaveConfirmed = vm::confirmWaveSelection,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .zIndex(110f)
                        )

                        // Floating liquid droplet bottom dock
                        BottomDock(
                            selectedTab = ui.selectedTab,
                            haptics = vm.haptics,
                            onTabSelected = vm::selectTab,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                        )
                    }
                }
            }
        }
    }
}
