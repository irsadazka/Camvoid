package com.example.camvoid.ui.camera

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.camvoid.model.CameraControlTool
import com.example.camvoid.model.CameraMode
import com.example.camvoid.model.CameraUiState
import com.example.camvoid.model.FlashMode
import com.example.camvoid.model.LensOption
import com.example.camvoid.model.PhotographicStyle
import com.example.camvoid.ui.theme.LiquidGlassCircleButton
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.LiquidGlassPill
import com.example.camvoid.ui.theme.liquidGlass
import java.util.Locale
import kotlin.math.abs

private enum class ControlTrayTab {
    NONE, EXPOSURE, STYLES, DEPTH, TOOLS
}

@Composable
fun TopLiquidGlassBar(
    state: CameraUiState,
    onCycleFlash: () -> Unit,
    onToggleLivePhoto: () -> Unit,
    onTogglePoseReaction: () -> Unit,
    onToggleVideoFps: () -> Unit,
    onToggleDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Pill: Flash + Live Photo + Pose Reaction (1 dedicated feature)
        LiquidGlassPill(
            elevated = true,
            padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val flashIcon = when (state.flashMode) {
                    FlashMode.OFF -> Icons.Rounded.FlashOff
                    FlashMode.AUTO -> Icons.Rounded.FlashAuto
                    FlashMode.ON -> Icons.Rounded.FlashOn
                    FlashMode.TORCH -> Icons.Rounded.FlashlightOn
                }
                val flashActive = state.flashMode == FlashMode.ON || state.flashMode == FlashMode.TORCH
                Icon(
                    imageVector = flashIcon,
                    contentDescription = "Flash",
                    tint = if (flashActive) LiquidGlassColors.IosYellow else Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onCycleFlash() }
                )

                if (state.mode == CameraMode.PHOTO) {
                    Icon(
                        imageVector = Icons.Rounded.MotionPhotosOn,
                        contentDescription = "Live Photo",
                        tint = if (state.livePhotoEnabled) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { onToggleLivePhoto() }
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.EmojiEmotions,
                    contentDescription = "Pose Reaction",
                    tint = if (state.poseReactionEnabled) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onTogglePoseReaction() }
                )
            }
        }

        // Center: Recording Timer OR 30/60 FPS Pill in Video modes
        if (state.isRecording) {
            val mins = state.recordingDurationSec / 60
            val secs = state.recordingDurationSec % 60
            LiquidGlassPill(
                elevated = true,
                padding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(LiquidGlassColors.IosRed)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else if (state.mode.isVideoCategory) {
            LiquidGlassPill(
                elevated = true,
                isActive = state.videoFps == 60,
                onClick = onToggleVideoFps,
                padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "${state.videoFps} FPS",
                    color = if (state.videoFps == 60) LiquidGlassColors.IosYellow else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Right Pill: Expand Tray + Settings
        LiquidGlassPill(
            elevated = true,
            padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (state.activeControlPanel) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Controls",
                    tint = if (state.activeControlPanel) LiquidGlassColors.IosYellow else Color.White,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onToggleDrawer() }
                )
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier
                        .size(19.dp)
                        .clickable { onOpenSettings() }
                )
            }
        }
    }
}

@Composable
fun LiquidGlassControlDrawer(
    state: CameraUiState,
    onCycleTimer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleQr: () -> Unit,
    onToggleLiveText: () -> Unit,
    onOpenCaptionEditor: () -> Unit,
    onToggleWatermark: () -> Unit,
    onExposureChange: (Int) -> Unit,
    onPortraitFStopChange: (Float) -> Unit,
    onSelectStyle: (PhotographicStyle) -> Unit,
    onToneChange: (Float) -> Unit,
    onWarmthChange: (Float) -> Unit,
    onBurstTrigger: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(ControlTrayTab.NONE) }

    AnimatedVisibility(
        visible = state.activeControlPanel,
        enter = fadeIn() + slideInVertically { -it / 4 },
        exit = fadeOut() + slideOutVertically { -it / 4 },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Compact single-row Liquid Glass Strip
            LiquidGlassPill(
                elevated = true,
                padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrayIconButton(
                        icon = Icons.Rounded.AspectRatio,
                        label = state.aspectRatio.label,
                        active = false,
                        onClick = onCycleAspectRatio
                    )
                    TrayIconButton(
                        icon = Icons.Rounded.Timer,
                        label = state.timerDuration.label,
                        active = state.timerDuration.seconds > 0,
                        onClick = onCycleTimer
                    )
                    TrayIconButton(
                        icon = Icons.Rounded.Exposure,
                        label = "EV",
                        active = selectedTab == ControlTrayTab.EXPOSURE || state.exposureIndex != 0,
                        onClick = {
                            selectedTab = if (selectedTab == ControlTrayTab.EXPOSURE) ControlTrayTab.NONE else ControlTrayTab.EXPOSURE
                        }
                    )
                    TrayIconButton(
                        icon = Icons.Rounded.Palette,
                        label = "Style",
                        active = selectedTab == ControlTrayTab.STYLES || state.photographicStyle != PhotographicStyle.STANDARD,
                        onClick = {
                            selectedTab = if (selectedTab == ControlTrayTab.STYLES) ControlTrayTab.NONE else ControlTrayTab.STYLES
                        }
                    )
                    if (state.mode == CameraMode.PORTRAIT || state.mode == CameraMode.CINEMATIC) {
                        TrayIconButton(
                            icon = Icons.Rounded.AutoAwesome,
                            label = String.format(Locale.US, "f/%.1f", state.portraitFStop),
                            active = selectedTab == ControlTrayTab.DEPTH,
                            onClick = {
                                selectedTab = if (selectedTab == ControlTrayTab.DEPTH) ControlTrayTab.NONE else ControlTrayTab.DEPTH
                            }
                        )
                    }
                    if (!state.mode.isVideoCategory) {
                        TrayIconButton(
                            icon = Icons.Rounded.BurstMode,
                            label = if (state.burstCount > 0) "${state.burstCount}" else "Burst",
                            active = state.burstCount > 0,
                            onClick = onBurstTrigger
                        )
                    }
                    TrayIconButton(
                        icon = Icons.Rounded.GridOn,
                        label = "Tools",
                        active = selectedTab == ControlTrayTab.TOOLS,
                        onClick = {
                            selectedTab = if (selectedTab == ControlTrayTab.TOOLS) ControlTrayTab.NONE else ControlTrayTab.TOOLS
                        }
                    )
                }
            }

            // 2. Focused Secondary Capsule (only the ONE selected sub-tool)
            when (selectedTab) {
                ControlTrayTab.EXPOSURE -> {
                    val evValue = state.exposureIndex * state.exposureStepEv
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "EV %+.1f", evValue),
                            color = LiquidGlassColors.IosYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(56.dp)
                        )
                        Slider(
                            value = state.exposureIndex.toFloat(),
                            onValueChange = { onExposureChange(it.toInt()) },
                            valueRange = state.exposureRange.first.toFloat()..state.exposureRange.last.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = LiquidGlassColors.IosYellow,
                                activeTrackColor = LiquidGlassColors.IosYellow,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ControlTrayTab.DEPTH -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = String.format(Locale.US, "f/%.1f", state.portraitFStop),
                            color = LiquidGlassColors.IosYellow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.width(56.dp)
                        )
                        Slider(
                            value = state.portraitFStop,
                            onValueChange = onPortraitFStopChange,
                            valueRange = 1.4f..16f,
                            colors = SliderDefaults.colors(
                                thumbColor = LiquidGlassColors.IosYellow,
                                activeTrackColor = LiquidGlassColors.IosYellow,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ControlTrayTab.STYLES -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhotographicStyle.entries.forEach { style ->
                                val selected = state.photographicStyle == style
                                LiquidGlassPill(
                                    isActive = selected,
                                    onClick = { onSelectStyle(style) },
                                    padding = PaddingValues(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = style.label,
                                        color = if (selected) LiquidGlassColors.IosYellow else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tone", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                                Slider(
                                    value = state.styleTone,
                                    onValueChange = onToneChange,
                                    valueRange = -1f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = LiquidGlassColors.IosYellow
                                    )
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Warmth", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp)
                                Slider(
                                    value = state.styleWarmth,
                                    onValueChange = onWarmthChange,
                                    valueRange = -1f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = LiquidGlassColors.IosYellow
                                    )
                                )
                            }
                        }
                    }
                }
                ControlTrayTab.TOOLS -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TrayIconButton(Icons.Rounded.GridOn, "Grid", state.gridEnabled, onToggleGrid)
                        TrayIconButton(Icons.Rounded.Straighten, "Level", state.levelEnabled, onToggleLevel)
                        TrayIconButton(Icons.Rounded.Title, "Caption", state.snapchatCaption.isNotBlank(), onOpenCaptionEditor)
                        TrayIconButton(Icons.Rounded.BrandingWatermark, "Watermark", state.watermarkEnabled, onToggleWatermark)
                        TrayIconButton(Icons.Rounded.QrCodeScanner, "QR", state.qrScannerEnabled, onToggleQr)
                        TrayIconButton(Icons.Rounded.TextFields, "OCR", state.liveTextEnabled, onToggleLiveText)
                    }
                }
                ControlTrayTab.NONE -> Unit
            }
        }
    }
}

@Composable
private fun TrayIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (active) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.7f),
            fontSize = 9.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun CameraControlSidePill(
    state: CameraUiState,
    onToggleDial: () -> Unit,
    onSelectTool: (CameraControlTool) -> Unit,
    onExposureChange: (Int) -> Unit,
    onPortraitFStopChange: (Float) -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectStyle: (PhotographicStyle) -> Unit,
    onToneChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = state.activeCameraControlDial) {
            Column(
                modifier = Modifier
                    .width(200.dp)
                    .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CameraControlTool.entries.forEach { tool ->
                        val active = state.selectedCameraControlTool == tool
                        LiquidGlassPill(
                            isActive = active,
                            onClick = { onSelectTool(tool) },
                            padding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = tool.label,
                                color = if (active) LiquidGlassColors.IosYellow else Color.White,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
                when (state.selectedCameraControlTool) {
                    CameraControlTool.EXPOSURE -> Slider(
                        value = state.exposureIndex.toFloat(),
                        onValueChange = { onExposureChange(it.toInt()) },
                        valueRange = state.exposureRange.first.toFloat()..state.exposureRange.last.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = LiquidGlassColors.IosYellow,
                            activeTrackColor = LiquidGlassColors.IosYellow
                        )
                    )
                    CameraControlTool.DEPTH -> Slider(
                        value = state.portraitFStop,
                        onValueChange = onPortraitFStopChange,
                        valueRange = 1.4f..16f,
                        colors = SliderDefaults.colors(
                            thumbColor = LiquidGlassColors.IosYellow,
                            activeTrackColor = LiquidGlassColors.IosYellow
                        )
                    )
                    CameraControlTool.ZOOM -> Slider(
                        value = state.zoomRatio,
                        onValueChange = onZoomChange,
                        valueRange = state.hardwareCapabilities.minZoom..state.hardwareCapabilities.maxZoom.coerceAtMost(10f),
                        colors = SliderDefaults.colors(
                            thumbColor = LiquidGlassColors.IosYellow,
                            activeTrackColor = LiquidGlassColors.IosYellow
                        )
                    )
                    CameraControlTool.STYLES -> Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PhotographicStyle.entries.forEach { style ->
                            LiquidGlassPill(
                                isActive = state.photographicStyle == style,
                                onClick = { onSelectStyle(style) },
                                padding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(style.label, color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                    CameraControlTool.TONE -> Slider(
                        value = state.styleTone,
                        onValueChange = onToneChange,
                        valueRange = -1f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = LiquidGlassColors.IosYellow,
                            activeTrackColor = LiquidGlassColors.IosYellow
                        )
                    )
                }
            }
        }

        // Subtle slim edge handle
        Box(
            modifier = Modifier
                .width(26.dp)
                .height(64.dp)
                .liquidGlass(shape = RoundedCornerShape(13.dp), isActive = state.activeCameraControlDial)
                .clickable { onToggleDial() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Camera Control",
                tint = if (state.activeCameraControlDial) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun LensSwitcherCapsule(
    lenses: List<LensOption>,
    currentZoom: Float,
    onSelectZoom: (Float) -> Unit
) {
    LiquidGlassPill(
        padding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lenses.forEach { lens ->
                val isSelected = abs(currentZoom - lens.zoomRatio) < 0.25f
                val displayText = if (isSelected) {
                    String.format(Locale.US, "%.1fx", currentZoom).replace(".0x", "x")
                } else {
                    lens.label
                }
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 34.dp else 28.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color.Black.copy(alpha = 0.55f) else Color.Transparent
                        )
                        .then(
                            if (isSelected) Modifier.border(1.dp, LiquidGlassColors.IosYellow.copy(alpha = 0.7f), CircleShape)
                            else Modifier
                        )
                        .clickable { onSelectZoom(lens.zoomRatio) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayText,
                        color = if (isSelected) LiquidGlassColors.IosYellow else Color.White,
                        fontSize = if (isSelected) 11.sp else 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun ModeCarousel(
    selectedMode: CameraMode,
    showProMenu: Boolean,
    onSelectMode: (CameraMode) -> Unit,
    onToggleProMenu: () -> Unit
) {
    val isProModeActive = selectedMode != CameraMode.VIDEO && selectedMode != CameraMode.PHOTO

    // Clean 3-item Liquid Glass capsule: VIDEO | PHOTO | PRO
    LiquidGlassPill(
        elevated = true,
        padding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ModeCapsuleItem(
                label = "VIDEO",
                selected = selectedMode == CameraMode.VIDEO && !showProMenu,
                onClick = { onSelectMode(CameraMode.VIDEO) }
            )
            ModeCapsuleItem(
                label = "PHOTO",
                selected = selectedMode == CameraMode.PHOTO && !showProMenu,
                onClick = { onSelectMode(CameraMode.PHOTO) }
            )
            ModeCapsuleItem(
                label = if (isProModeActive) "PRO • ${selectedMode.label}" else "PRO",
                selected = isProModeActive || showProMenu,
                onClick = onToggleProMenu
            )
        }
    }
}

@Composable
private fun ModeCapsuleItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .then(
                if (selected) Modifier.liquidGlass(shape = RoundedCornerShape(50), isActive = true, elevation = 4.dp)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun ProModesGlassMenu(
    visible: Boolean,
    selectedMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 4 },
        exit = fadeOut() + slideOutVertically { it / 4 },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .liquidGlass(shape = RoundedCornerShape(26.dp), elevated = true)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PRO MODES",
                    color = LiquidGlassColors.IosYellow,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "Tutup",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { onDismiss() }
                )
            }

            Text("Pro Foto", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            val proPhotoModes = listOf(
                CameraMode.PORTRAIT,
                CameraMode.NIGHT,
                CameraMode.MACRO,
                CameraMode.PANO,
                CameraMode.SPATIAL_PHOTO
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                proPhotoModes.forEach { m ->
                    val active = selectedMode == m
                    LiquidGlassPill(
                        elevated = true,
                        isActive = active,
                        onClick = { onSelectMode(m) },
                        padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = m.label,
                            color = if (active) LiquidGlassColors.IosYellow else Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Text("Pro Video", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            val proVideoModes = listOf(
                CameraMode.CINEMATIC,
                CameraMode.SLO_MO,
                CameraMode.TIME_LAPSE,
                CameraMode.ACTION,
                CameraMode.SPATIAL_VIDEO,
                CameraMode.DUAL_CAPTURE
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                proVideoModes.forEach { m ->
                    val active = selectedMode == m
                    LiquidGlassPill(
                        elevated = true,
                        isActive = active,
                        onClick = { onSelectMode(m) },
                        padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = m.label,
                            color = if (active) LiquidGlassColors.IosYellow else Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BottomLiquidGlassDock(
    state: CameraUiState,
    lastThumbnailUri: Uri?,
    onOpenGallery: () -> Unit,
    onShutterTap: () -> Unit,
    onQuickTakeStart: () -> Unit,
    onQuickTakeStop: () -> Unit,
    onTogglePause: () -> Unit,
    onFlipCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Gallery Thumbnail or Pause/Resume when recording
        if (state.isRecording) {
            LiquidGlassCircleButton(
                onClick = onTogglePause,
                size = 48.dp,
                elevated = true
            ) {
                Icon(
                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = "Pause/Resume",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .liquidGlass(shape = RoundedCornerShape(14.dp), elevated = true)
                    .clickable { onOpenGallery() },
                contentAlignment = Alignment.Center
            ) {
                if (lastThumbnailUri != null) {
                    Image(
                        painter = rememberAsyncImagePainter(lastThumbnailUri),
                        contentDescription = "Gallery",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Gallery",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Center: Clean iOS Shutter Button (Tap = Photo/Video, Long-Press = QuickTake)
        val isVideoMode = state.mode.isVideoCategory
        val innerSize by animateDpAsState(
            targetValue = when {
                state.isRecording && !state.isQuickTake -> 28.dp
                state.isQuickTake -> 66.dp
                else -> 60.dp
            },
            label = "shutterInnerSize"
        )
        val innerCorner by animateDpAsState(
            targetValue = if (state.isRecording && !state.isQuickTake) 8.dp else 33.dp,
            label = "shutterCorner"
        )
        val ringScale by animateFloatAsState(
            targetValue = if (state.isQuickTake) 1.12f else 1.0f,
            label = "shutterScale"
        )

        Box(
            modifier = Modifier
                .size((76 * ringScale).dp)
                .clip(CircleShape)
                .border(3.5.dp, Color.White, CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .pointerInput(isVideoMode, state.isRecording) {
                    detectTapGestures(
                        onTap = { onShutterTap() },
                        onLongPress = {
                            if (!isVideoMode && !state.isRecording) {
                                onQuickTakeStart()
                            }
                        },
                        onPress = {
                            tryAwaitRelease()
                            onQuickTakeStop()
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(RoundedCornerShape(innerCorner))
                    .background(
                        when {
                            isVideoMode || state.isRecording || state.isQuickTake -> LiquidGlassColors.IosRed
                            state.mode == CameraMode.PANO && state.isPanoCapturing -> LiquidGlassColors.IosRed
                            else -> Color.White
                        }
                    )
            )
        }

        // Right: Flip Camera Button
        LiquidGlassCircleButton(
            onClick = onFlipCamera,
            size = 48.dp,
            elevated = true
        ) {
            Icon(
                imageVector = Icons.Rounded.Cameraswitch,
                contentDescription = "Flip Camera",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
