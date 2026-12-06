package com.example.camvoid.ui.camera

import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.camvoid.camera.CameraViewModel
import com.example.camvoid.model.AspectRatioMode
import com.example.camvoid.model.CameraMode
import com.example.camvoid.model.CameraUiState
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.LiquidGlassPill

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    state: CameraUiState,
    hasAudioPermission: Boolean,
    onOpenGallery: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val primaryPreviewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val secondaryPreviewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val dualBackTextureView = remember {
        android.view.TextureView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    val dualFrontTextureView = remember {
        android.view.TextureView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.initCameraEngine()
        viewModel.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = primaryPreviewView,
            secondaryPreviewView = secondaryPreviewView,
            dualBackTextureView = dualBackTextureView,
            dualFrontTextureView = dualFrontTextureView
        )
    }

    var previewWidthPx by remember { mutableFloatStateOf(0f) }
    var previewHeightPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Viewfinder Container with Aspect Ratio
        val ratioModifier = when (state.aspectRatio) {
            AspectRatioMode.RATIO_1_1 -> Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .align(Alignment.Center)
            AspectRatioMode.RATIO_4_3 -> Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .align(Alignment.Center)
            AspectRatioMode.RATIO_16_9 -> Modifier.fillMaxSize()
        }

        Box(
            modifier = ratioModifier
                .clip(RoundedCornerShape(if (state.aspectRatio == AspectRatioMode.RATIO_16_9) 0.dp else 22.dp))
                .onSizeChanged {
                    previewWidthPx = it.width.toFloat()
                    previewHeightPx = it.height.toFloat()
                }
                .pointerInput(state.zoomRatio) {
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) {
                            viewModel.setZoomRatio(state.zoomRatio * zoom)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            viewModel.onPreviewTap(
                                previewView = primaryPreviewView,
                                x = offset.x,
                                y = offset.y,
                                w = previewWidthPx,
                                h = previewHeightPx,
                                lockAeAf = false
                            )
                        },
                        onLongPress = { offset ->
                            viewModel.onPreviewTap(
                                previewView = primaryPreviewView,
                                x = offset.x,
                                y = offset.y,
                                w = previewWidthPx,
                                h = previewHeightPx,
                                lockAeAf = true
                            )
                        }
                    )
                }
        ) {
            if (state.mode == CameraMode.DUAL_CAPTURE && state.isDualCamera2Fallback) {
                AndroidView(
                    factory = { dualBackTextureView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AndroidView(
                    factory = { primaryPreviewView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Dual Capture Front PiP Viewfinder
            if (state.mode == CameraMode.DUAL_CAPTURE) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 74.dp, end = 16.dp)
                        .size(width = 112.dp, height = 156.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                ) {
                    if (state.isDualCamera2Fallback) {
                        AndroidView(
                            factory = { dualFrontTextureView },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AndroidView(
                            factory = { secondaryPreviewView },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            if (state.gridEnabled) {
                GridOverlay()
            }

            if (state.levelEnabled) {
                LevelOverlay(rollDegrees = state.levelRollDegrees)
            }

            FocusReticleOverlay(
                focusPoint = state.focusPoint,
                containerWidthPx = previewWidthPx,
                containerHeightPx = previewHeightPx,
                exposureIndex = state.exposureIndex,
                exposureRange = state.exposureRange,
                onExposureChange = viewModel::setExposureIndex
            )

            FloatingEmojiReactionsOverlay(
                reactionEvents = viewModel.poseReactionEvents
            )

            SnapchatCaptionOverlay(
                caption = state.snapchatCaption,
                yFraction = state.snapchatCaptionYFraction,
                containerHeightPx = previewHeightPx,
                onYFractionChange = viewModel::setSnapchatCaptionYFraction,
                onTapToEdit = { viewModel.setShowCaptionInput(true) }
            )

            WatermarkPreviewOverlay(
                visible = state.watermarkEnabled,
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }

        // Top Floating Liquid Glass Bar & Expandable Drawer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopLiquidGlassBar(
                state = state,
                onCycleFlash = viewModel::cycleFlashMode,
                onToggleLivePhoto = viewModel::toggleLivePhoto,
                onTogglePoseReaction = viewModel::togglePoseReaction,
                onToggleVideoFps = viewModel::toggleVideoFps,
                onToggleDrawer = viewModel::toggleControlPanel,
                onOpenSettings = { viewModel.setSettingsSheetVisible(true) }
            )

            LiquidGlassControlDrawer(
                state = state,
                onCycleTimer = viewModel::cycleTimer,
                onCycleAspectRatio = viewModel::cycleAspectRatio,
                onToggleGrid = viewModel::toggleGrid,
                onToggleLevel = viewModel::toggleLevel,
                onToggleQr = viewModel::toggleQrScanner,
                onToggleLiveText = viewModel::toggleLiveText,
                onOpenCaptionEditor = { viewModel.setShowCaptionInput(true) },
                onToggleWatermark = viewModel::toggleWatermark,
                onExposureChange = viewModel::setExposureIndex,
                onPortraitFStopChange = viewModel::setPortraitFStop,
                onSelectStyle = viewModel::setPhotographicStyle,
                onToneChange = viewModel::setStyleTone,
                onWarmthChange = viewModel::setStyleWarmth,
                onBurstTrigger = viewModel::startBurstCapture
            )

            // Status Banner (e.g. AE/AF Lock, Dual Capture notice, Burst saved)
            AnimatedVisibility(
                visible = state.statusBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                state.statusBanner?.let { msg ->
                    LiquidGlassPill(
                        elevated = true,
                        isActive = true,
                        padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = msg,
                            color = LiquidGlassColors.IosYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Bottom Liquid Glass Controls Stack (airy & minimal)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.mode == CameraMode.PANO) {
                PanoramaGuideOverlay(
                    isCapturing = state.isPanoCapturing,
                    progress = state.panoProgress
                )
            }

            QrAndLiveTextBanner(
                qrText = state.detectedQrText,
                liveText = state.recognizedLiveText,
                onShowCopied = viewModel::showBanner
            )

            if (!state.isRecording) {
                ProModesGlassMenu(
                    visible = state.showProMenu,
                    selectedMode = state.mode,
                    onSelectMode = viewModel::setMode,
                    onDismiss = { viewModel.setProMenuVisible(false) }
                )

                LensSwitcherCapsule(
                    lenses = state.lensOptions,
                    currentZoom = state.zoomRatio,
                    onSelectZoom = viewModel::animateZoomTo
                )

                ModeCarousel(
                    selectedMode = state.mode,
                    showProMenu = state.showProMenu,
                    onSelectMode = viewModel::setMode,
                    onToggleProMenu = { viewModel.setProMenuVisible(!state.showProMenu) }
                )
            } else {
                Spacer(Modifier.height(4.dp))
            }

            BottomLiquidGlassDock(
                state = state,
                lastThumbnailUri = state.lastCapturedUri,
                onOpenGallery = onOpenGallery,
                onShutterTap = { viewModel.onShutterClick(hasAudioPermission) },
                onQuickTakeStart = { viewModel.startQuickTake(hasAudioPermission) },
                onQuickTakeStop = viewModel::stopQuickTake,
                onTogglePause = viewModel::togglePauseRecording,
                onFlipCamera = viewModel::toggleFrontBackCamera
            )
        }

        CountdownOverlay(secondsRemaining = state.countdownRemaining)

        if (state.showCaptionInput) {
            SnapchatCaptionDialog(
                initialText = state.snapchatCaption,
                onDismiss = { viewModel.setShowCaptionInput(false) },
                onConfirm = viewModel::setSnapchatCaption
            )
        }

        if (state.showSettingsSheet) {
            TechSettingsSheet(
                state = state,
                onDismiss = { viewModel.setSettingsSheetVisible(false) },
                onUpdateTech = viewModel::updateTechSettings,
                onSetPreserveSettings = viewModel::setPreserveSettings,
                onSetVolumeShutter = viewModel::setVolumeShutterEnabled
            )
        }
    }
}
