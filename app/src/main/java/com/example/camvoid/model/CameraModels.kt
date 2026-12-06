package com.example.camvoid.model

import android.net.Uri

enum class CameraMode(
    val label: String,
    val isVideoCategory: Boolean,
    val shortDescription: String
) {
    TIME_LAPSE("TIME-LAPSE", true, "Percepat rekaman aktivitas panjang"),
    SLO_MO("SLO-MO", true, "Video gerakan lambat"),
    CINEMATIC("CINEMATIC", true, "Video dengan efek bokeh sinematik"),
    VIDEO("VIDEO", true, "Merekam video standar"),
    ACTION("ACTION", true, "Stabilisasi ekstra saat bergerak"),
    SPATIAL_VIDEO("SPATIAL VIDEO", true, "Video 3D stereoskopis / parallax"),
    DUAL_CAPTURE("DUAL", true, "Kamera depan & belakang bersamaan"),
    PHOTO("PHOTO", false, "Foto standar + Live Photo & QuickTake"),
    PORTRAIT("PORTRAIT", false, "Latar belakang blur (bokeh)"),
    NIGHT("NIGHT", false, "Pencahayaan minim & Photonic Engine"),
    MACRO("MACRO", false, "Fokus jarak sangat dekat"),
    PANO("PANO", false, "Foto panorama sudut sangat luas"),
    SPATIAL_PHOTO("SPATIAL", false, "Foto 3D stereoskopis / parallax")
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class AspectRatioMode(val label: String, val ratioValue: Float) {
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_1_1("1:1", 1f)
}

enum class TimerDuration(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    THREE(3, "3s"),
    FIVE(5, "5s"),
    TEN(10, "10s")
}

enum class PhotographicStyle(
    val label: String,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val brightness: Float
) {
    STANDARD("Standard", 1.0f, 1.0f, 0.0f, 0.0f),
    RICH_CONTRAST("Rich Contrast", 1.24f, 1.08f, -0.02f, -0.03f),
    VIBRANT("Vibrant", 1.06f, 1.32f, 0.03f, 0.02f),
    WARM("Warm", 1.04f, 1.10f, 0.22f, 0.02f),
    COOL("Cool", 1.05f, 1.02f, -0.22f, 0.0f),
    DRAMATIC("Dramatic", 1.30f, 0.85f, -0.05f, -0.05f),
    MONO("Mono", 1.18f, 0.0f, 0.0f, 0.0f)
}

enum class CameraControlTool(val label: String) {
    EXPOSURE("Exposure"),
    DEPTH("Depth (f/)"),
    ZOOM("Zoom"),
    STYLES("Styles"),
    TONE("Tone")
}

data class LensOption(
    val label: String,
    val zoomRatio: Float,
    val cameraId: String? = null
)

data class FocusPointUi(
    val xFraction: Float,
    val yFraction: Float,
    val isLocked: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TechSettings(
    val smartHdr: Boolean = true,
    val deepFusion: Boolean = true,
    val photonicEngine: Boolean = true,
    val proRawEnabled: Boolean = false,
    val oisEnabled: Boolean = true,
    val sensorShiftEnabled: Boolean = true,
    val lidarAssist: Boolean = true
)

data class HardwareCapabilities(
    val hasUltraWide: Boolean = false,
    val hasTelephoto: Boolean = false,
    val supportsRaw: Boolean = false,
    val supportsConcurrentDual: Boolean = false,
    val supportsHdrExtension: Boolean = false,
    val supportsNightExtension: Boolean = false,
    val supportsBokehExtension: Boolean = false,
    val supportsOis: Boolean = false,
    val hasDepthSensor: Boolean = false,
    val minZoom: Float = 1.0f,
    val maxZoom: Float = 8.0f
)

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val isVideo: Boolean,
    val dateAddedSec: Long,
    val durationMs: Long = 0L,
    val liveVideoUri: Uri? = null,
    val isSpatial: Boolean = false
)

data class CameraUiState(
    val mode: CameraMode = CameraMode.PHOTO,
    val isFrontCamera: Boolean = false,
    val flashMode: FlashMode = FlashMode.AUTO,
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_4_3,
    val timerDuration: TimerDuration = TimerDuration.OFF,
    val photographicStyle: PhotographicStyle = PhotographicStyle.STANDARD,
    val styleTone: Float = 0f,
    val styleWarmth: Float = 0f,
    val livePhotoEnabled: Boolean = true,
    val gridEnabled: Boolean = true,
    val levelEnabled: Boolean = true,
    val qrScannerEnabled: Boolean = false,
    val liveTextEnabled: Boolean = false,
    val poseReactionEnabled: Boolean = false,
    val watermarkEnabled: Boolean = false,
    val snapchatCaption: String = "",
    val snapchatCaptionYFraction: Float = 0.5f,
    val showCaptionInput: Boolean = false,
    val preserveSettings: Boolean = true,
    val volumeShutterEnabled: Boolean = true,
    val voiceShutterEnabled: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val lensOptions: List<LensOption> = listOf(LensOption("1x", 1.0f)),
    val exposureIndex: Int = 0,
    val exposureRange: IntRange = -12..12,
    val exposureStepEv: Float = 0.25f,
    val portraitFStop: Float = 2.8f,
    val focusPoint: FocusPointUi? = null,
    val aeAfLocked: Boolean = false,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isQuickTake: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val burstCount: Int = 0,
    val countdownRemaining: Int = 0,
    val panoProgress: Float = 0f,
    val isPanoCapturing: Boolean = false,
    val levelRollDegrees: Float = 0f,
    val detectedQrText: String? = null,
    val recognizedLiveText: String? = null,
    val techSettings: TechSettings = TechSettings(),
    val hardwareCapabilities: HardwareCapabilities = HardwareCapabilities(),
    val activeControlPanel: Boolean = false,
    val activeCameraControlDial: Boolean = false,
    val selectedCameraControlTool: CameraControlTool = CameraControlTool.EXPOSURE,
    val showProMenu: Boolean = false,
    val videoFps: Int = 60,
    val supports60Fps: Boolean = true,
    val isDualCamera2Fallback: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val statusBanner: String? = null,
    val lastCapturedUri: Uri? = null
)
