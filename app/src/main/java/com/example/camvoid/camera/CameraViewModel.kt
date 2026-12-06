package com.example.camvoid.camera

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.camvoid.data.CameraSettingsStore
import com.example.camvoid.data.MediaRepository
import com.example.camvoid.data.PersistedSettings
import com.example.camvoid.model.AspectRatioMode
import com.example.camvoid.model.CameraControlTool
import com.example.camvoid.model.CameraMode
import com.example.camvoid.model.CameraUiState
import com.example.camvoid.model.FlashMode
import com.example.camvoid.model.FocusPointUi
import com.example.camvoid.model.MediaItem
import com.example.camvoid.model.PhotographicStyle
import com.example.camvoid.model.TechSettings
import com.example.camvoid.model.TimerDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.atan2

class CameraViewModel(application: Application) : AndroidViewModel(application), SensorEventListener {

    private val settingsStore = CameraSettingsStore(application)
    val mediaRepository = MediaRepository(application)
    val cameraEngine = CameraEngine(application, mediaRepository)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _galleryMedia = MutableStateFlow<List<MediaItem>>(emptyList())
    val galleryMedia: StateFlow<List<MediaItem>> = _galleryMedia.asStateFlow()

    private val _poseReactionEvents = MutableSharedFlow<PoseReactionType>(extraBufferCapacity = 4)
    val poseReactionEvents: SharedFlow<PoseReactionType> = _poseReactionEvents.asSharedFlow()
    private var lastPoseEmitMs = 0L
    private var recordingStartWallMs = 0L
    private val recordedEmojiBursts = mutableListOf<RecordedEmojiBurst>()

    private val sensorManager = application.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var timerJob: Job? = null
    private var recordingTickerJob: Job? = null
    private var burstJob: Job? = null
    private var panoJob: Job? = null
    private var zoomAnimJob: Job? = null
    private val panoFrames = mutableListOf<Bitmap>()

    private var lastLifecycleOwner: LifecycleOwner? = null
    private var lastPreviewView: PreviewView? = null
    private var lastSecondaryPreviewView: PreviewView? = null
    private var lastDualBackTextureView: android.view.TextureView? = null
    private var lastDualFrontTextureView: android.view.TextureView? = null

    init {
        viewModelScope.launch {
            val saved = settingsStore.settingsFlow.first()
            _uiState.update {
                it.copy(
                    preserveSettings = saved.preserveSettings,
                    mode = saved.lastMode,
                    photographicStyle = saved.photographicStyle,
                    aspectRatio = saved.aspectRatio,
                    flashMode = saved.flashMode,
                    livePhotoEnabled = saved.livePhotoEnabled,
                    gridEnabled = saved.gridEnabled,
                    levelEnabled = saved.levelEnabled,
                    qrScannerEnabled = saved.qrScannerEnabled,
                    volumeShutterEnabled = saved.volumeShutterEnabled,
                    exposureIndex = saved.exposureIndex,
                    portraitFStop = saved.portraitFStop,
                    techSettings = saved.techSettings
                )
            }
            refreshGallery()
        }

        cameraEngine.onQrDetected = { qr ->
            _uiState.update { it.copy(detectedQrText = qr) }
        }
        cameraEngine.onLiveTextDetected = { text ->
            _uiState.update { it.copy(recognizedLiveText = text) }
        }
        cameraEngine.onPoseDetected = { pose ->
            val now = System.currentTimeMillis()
            if (now - lastPoseEmitMs > 1400L) {
                lastPoseEmitMs = now
                _poseReactionEvents.tryEmit(pose)
                if (_uiState.value.isRecording && recordingStartWallMs > 0L) {
                    val relMs = (now - recordingStartWallMs).coerceAtLeast(0L)
                    recordedEmojiBursts.add(RecordedEmojiBurst(timestampMs = relMs, emoji = pose.emoji))
                }
            }
        }
        cameraEngine.onPanoFrameCaptured = { bmp ->
            panoFrames.add(bmp)
            val progress = (panoFrames.size / 8f).coerceIn(0f, 1f)
            _uiState.update { it.copy(panoProgress = progress) }
        }

        gravitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    suspend fun initCameraEngine() {
        cameraEngine.init()
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        secondaryPreviewView: PreviewView?,
        dualBackTextureView: android.view.TextureView? = null,
        dualFrontTextureView: android.view.TextureView? = null
    ) {
        lastLifecycleOwner = lifecycleOwner
        lastPreviewView = previewView
        lastSecondaryPreviewView = secondaryPreviewView
        lastDualBackTextureView = dualBackTextureView
        lastDualFrontTextureView = dualFrontTextureView
        val s = _uiState.value
        cameraEngine.bindCamera(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            secondaryPreviewView = secondaryPreviewView,
            dualBackTextureView = dualBackTextureView,
            dualFrontTextureView = dualFrontTextureView,
            mode = s.mode,
            isFront = s.isFrontCamera,
            aspectRatio = s.aspectRatio,
            flashMode = s.flashMode,
            oisEnabled = s.techSettings.oisEnabled,
            smartHdr = s.techSettings.smartHdr,
            qrEnabled = s.qrScannerEnabled,
            liveTextEnabled = s.liveTextEnabled,
            poseReactionEnabled = s.poseReactionEnabled,
            videoFps = s.videoFps,
            onDualCamera2FallbackChanged = { active ->
                _uiState.update { it.copy(isDualCamera2Fallback = active) }
            },
            onCapabilitiesReady = { hw, lenses, expRange, expStep ->
                _uiState.update {
                    it.copy(
                        hardwareCapabilities = hw,
                        lensOptions = lenses,
                        exposureRange = expRange,
                        exposureStepEv = expStep,
                        zoomRatio = s.zoomRatio.coerceIn(hw.minZoom, hw.maxZoom)
                    )
                }
                cameraEngine.setZoomRatio(s.zoomRatio)
                cameraEngine.setExposureIndex(s.exposureIndex)
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    private fun rebindIfReady() {
        val lo = lastLifecycleOwner ?: return
        val pv = lastPreviewView ?: return
        bindCamera(lo, pv, lastSecondaryPreviewView, lastDualBackTextureView, lastDualFrontTextureView)
    }

    fun setMode(mode: CameraMode) {
        if (_uiState.value.isRecording) return
        _uiState.update {
            it.copy(
                mode = mode,
                showProMenu = false,
                detectedQrText = null,
                recognizedLiveText = null
            )
        }
        persistCurrentSettings()
        rebindIfReady()
    }

    fun setProMenuVisible(visible: Boolean) {
        _uiState.update { it.copy(showProMenu = visible) }
    }

    fun toggleVideoFps() {
        if (_uiState.value.isRecording) return
        val next = if (_uiState.value.videoFps == 60) 30 else 60
        _uiState.update { it.copy(videoFps = next) }
        showBanner("Video ${next} FPS")
        rebindIfReady()
    }

    fun toggleFrontBackCamera() {
        if (_uiState.value.isRecording) return
        _uiState.update { it.copy(isFrontCamera = !it.isFrontCamera, zoomRatio = 1.0f) }
        rebindIfReady()
    }

    fun cycleFlashMode() {
        val next = when (_uiState.value.flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.TORCH
            FlashMode.TORCH -> FlashMode.OFF
        }
        _uiState.update { it.copy(flashMode = next) }
        cameraEngine.setTorch(next == FlashMode.TORCH)
        persistCurrentSettings()
    }

    fun cycleAspectRatio() {
        val next = when (_uiState.value.aspectRatio) {
            AspectRatioMode.RATIO_4_3 -> AspectRatioMode.RATIO_16_9
            AspectRatioMode.RATIO_16_9 -> AspectRatioMode.RATIO_1_1
            AspectRatioMode.RATIO_1_1 -> AspectRatioMode.RATIO_4_3
        }
        _uiState.update { it.copy(aspectRatio = next) }
        persistCurrentSettings()
        rebindIfReady()
    }

    fun cycleTimer() {
        val next = when (_uiState.value.timerDuration) {
            TimerDuration.OFF -> TimerDuration.THREE
            TimerDuration.THREE -> TimerDuration.FIVE
            TimerDuration.FIVE -> TimerDuration.TEN
            TimerDuration.TEN -> TimerDuration.OFF
        }
        _uiState.update { it.copy(timerDuration = next) }
    }

    fun toggleLivePhoto() {
        _uiState.update { it.copy(livePhotoEnabled = !it.livePhotoEnabled) }
        persistCurrentSettings()
    }

    fun toggleGrid() {
        _uiState.update { it.copy(gridEnabled = !it.gridEnabled) }
        persistCurrentSettings()
    }

    fun toggleLevel() {
        _uiState.update { it.copy(levelEnabled = !it.levelEnabled) }
        persistCurrentSettings()
    }

    fun toggleQrScanner() {
        _uiState.update { it.copy(qrScannerEnabled = !it.qrScannerEnabled, detectedQrText = null) }
        persistCurrentSettings()
        rebindIfReady()
    }

    fun toggleLiveText() {
        _uiState.update { it.copy(liveTextEnabled = !it.liveTextEnabled, recognizedLiveText = null) }
        rebindIfReady()
    }

    fun togglePoseReaction() {
        val next = !_uiState.value.poseReactionEnabled
        _uiState.update { it.copy(poseReactionEnabled = next) }
        if (next) {
            showBanner("Pose Reaction aktif: ❤️ 👎 🤘")
        }
        rebindIfReady()
    }

    fun toggleWatermark() {
        _uiState.update { it.copy(watermarkEnabled = !it.watermarkEnabled) }
    }

    fun setShowCaptionInput(show: Boolean) {
        _uiState.update { it.copy(showCaptionInput = show) }
    }

    fun setSnapchatCaption(caption: String) {
        _uiState.update { it.copy(snapchatCaption = caption, showCaptionInput = false) }
    }

    fun setSnapchatCaptionYFraction(yFraction: Float) {
        _uiState.update { it.copy(snapchatCaptionYFraction = yFraction.coerceIn(0.15f, 0.85f)) }
    }

    fun toggleControlPanel() {
        _uiState.update { it.copy(activeControlPanel = !it.activeControlPanel) }
    }

    fun toggleCameraControlDial() {
        _uiState.update { it.copy(activeCameraControlDial = !it.activeCameraControlDial) }
    }

    fun selectCameraControlTool(tool: CameraControlTool) {
        _uiState.update { it.copy(selectedCameraControlTool = tool) }
    }

    fun setSettingsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = visible) }
    }

    fun setZoomRatio(ratio: Float) {
        zoomAnimJob?.cancel()
        val hw = _uiState.value.hardwareCapabilities
        val clamped = ratio.coerceIn(hw.minZoom, hw.maxZoom)
        _uiState.update { it.copy(zoomRatio = clamped) }
        cameraEngine.setZoomRatio(clamped)
    }

    fun animateZoomTo(targetRatio: Float) {
        val hw = _uiState.value.hardwareCapabilities
        val end = targetRatio.coerceIn(hw.minZoom, hw.maxZoom)
        val start = _uiState.value.zoomRatio
        if (kotlin.math.abs(end - start) < 0.02f) {
            setZoomRatio(end)
            return
        }
        zoomAnimJob?.cancel()
        zoomAnimJob = viewModelScope.launch {
            val steps = 28
            val stepDelayMs = 14L
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                // Smooth quartic ease-out for silky iOS-like zoom feel
                val inv = 1f - t
                val eased = 1f - inv * inv * inv * inv
                val current = start + (end - start) * eased
                _uiState.update { it.copy(zoomRatio = current) }
                cameraEngine.setZoomRatio(current)
                delay(stepDelayMs)
            }
            _uiState.update { it.copy(zoomRatio = end) }
            cameraEngine.setZoomRatio(end)
        }
    }

    fun setExposureIndex(index: Int) {
        val range = _uiState.value.exposureRange
        val clamped = index.coerceIn(range.first, range.last)
        _uiState.update { it.copy(exposureIndex = clamped) }
        cameraEngine.setExposureIndex(clamped)
        persistCurrentSettings()
    }

    fun setPortraitFStop(fStop: Float) {
        _uiState.update { it.copy(portraitFStop = fStop.coerceIn(1.4f, 16f)) }
        persistCurrentSettings()
    }

    fun setPhotographicStyle(style: PhotographicStyle) {
        _uiState.update { it.copy(photographicStyle = style) }
        persistCurrentSettings()
    }

    fun setStyleTone(tone: Float) {
        _uiState.update { it.copy(styleTone = tone.coerceIn(-1f, 1f)) }
    }

    fun setStyleWarmth(warmth: Float) {
        _uiState.update { it.copy(styleWarmth = warmth.coerceIn(-1f, 1f)) }
    }

    fun updateTechSettings(transform: (TechSettings) -> TechSettings) {
        _uiState.update { it.copy(techSettings = transform(it.techSettings)) }
        persistCurrentSettings()
        rebindIfReady()
    }

    fun setPreserveSettings(enabled: Boolean) {
        _uiState.update { it.copy(preserveSettings = enabled) }
        persistCurrentSettings()
    }

    fun setVolumeShutterEnabled(enabled: Boolean) {
        _uiState.update { it.copy(volumeShutterEnabled = enabled) }
        persistCurrentSettings()
    }

    fun onPreviewTap(previewView: PreviewView, x: Float, y: Float, w: Float, h: Float, lockAeAf: Boolean) {
        cameraEngine.tapToFocus(previewView, x, y, lockAeAf)
        _uiState.update {
            it.copy(
                focusPoint = FocusPointUi(
                    xFraction = (x / w).coerceIn(0.05f, 0.95f),
                    yFraction = (y / h).coerceIn(0.05f, 0.95f),
                    isLocked = lockAeAf
                ),
                aeAfLocked = lockAeAf
            )
        }
        if (lockAeAf) {
            showBanner("AE/AF Lock aktif")
        }
    }

    fun onShutterClick(hasAudioPermission: Boolean) {
        val state = _uiState.value
        if (state.countdownRemaining > 0) {
            timerJob?.cancel()
            _uiState.update { it.copy(countdownRemaining = 0) }
            return
        }

        if (state.mode == CameraMode.PANO) {
            togglePanoramaCapture()
            return
        }

        if (state.mode == CameraMode.DUAL_CAPTURE && cameraEngine.dualCamera2.isActive) {
            val bmp = cameraEngine.dualCamera2.captureCompositeBitmap()
            if (bmp != null) {
                viewModelScope.launch {
                    val uri = mediaRepository.saveBitmapToGallery(
                        bitmap = bmp,
                        displayName = "${mediaRepository.createTimestampName("DUAL")}.jpg"
                    )
                    bmp.recycle()
                    if (uri != null) {
                        _uiState.update { it.copy(lastCapturedUri = uri) }
                        refreshGallery()
                        showBanner("Dual Photo disimpan")
                    }
                }
            }
            return
        }

        if (state.mode.isVideoCategory) {
            if (state.isRecording) {
                stopRecording()
            } else {
                startRecording(hasAudioPermission, isQuickTake = false)
            }
            return
        }

        val delaySec = state.timerDuration.seconds
        if (delaySec > 0) {
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                for (rem in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = rem) }
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownRemaining = 0) }
                executeSinglePhotoCapture()
            }
        } else {
            executeSinglePhotoCapture()
        }
    }

    private fun executeSinglePhotoCapture() {
        val s = _uiState.value
        val displayName = "${mediaRepository.createTimestampName("IMG")}.jpg"
        val shouldRecordLive = s.mode == CameraMode.PHOTO && s.livePhotoEnabled

        cameraEngine.capturePhotoBitmap(
            flashMode = s.flashMode,
            onCaptured = { rawBitmap ->
                val clipFile = if (shouldRecordLive) {
                    mediaRepository.getLivePhotoClipFile(displayName)
                } else null

                val savedUriDeferred = kotlinx.coroutines.CompletableDeferred<Uri?>()

                if (clipFile != null) {
                    cameraEngine.startLivePhotoClip(
                        outputFile = clipFile,
                        onStarted = {
                            viewModelScope.launch {
                                delay(1500L)
                                cameraEngine.stopLivePhotoClip()
                            }
                        },
                        onFinished = { ok ->
                            if (ok) {
                                viewModelScope.launch {
                                    val savedUri = savedUriDeferred.await()
                                    if (savedUri != null) {
                                        mediaRepository.attachMotionPhotoToGalleryImage(savedUri, clipFile)
                                    }
                                    refreshGallery()
                                }
                            }
                        }
                    )
                }

                viewModelScope.launch(Dispatchers.Default) {
                    var processed = ImageProcessingUtils.applyComputationalPipeline(
                        source = rawBitmap,
                        style = s.photographicStyle,
                        toneOffset = s.styleTone,
                        warmthOffset = s.styleWarmth,
                        tech = s.techSettings,
                        isNightMode = s.mode == CameraMode.NIGHT
                    )
                    if (s.mode == CameraMode.PORTRAIT) {
                        val bokeh = ImageProcessingUtils.applyPortraitBokeh(processed, s.portraitFStop)
                        if (bokeh !== processed) {
                            processed.recycle()
                            processed = bokeh
                        }
                    } else if (s.mode == CameraMode.SPATIAL_PHOTO) {
                        val spatial = ImageProcessingUtils.createSpatialSideBySide(processed)
                        processed.recycle()
                        processed = spatial
                    }

                    val stamped = ImageProcessingUtils.applyCaptionAndWatermark(
                        source = processed,
                        caption = s.snapchatCaption,
                        captionYFraction = s.snapchatCaptionYFraction,
                        watermarkEnabled = s.watermarkEnabled,
                        deviceModel = android.os.Build.MODEL ?: "Camvoid"
                    )
                    if (stamped !== processed) {
                        processed.recycle()
                        processed = stamped
                    }

                    val uri = mediaRepository.saveBitmapToGallery(
                        bitmap = processed,
                        displayName = displayName,
                        isSpatial = s.mode == CameraMode.SPATIAL_PHOTO
                    )
                    processed.recycle()
                    savedUriDeferred.complete(uri)
                    if (uri != null) {
                        _uiState.update { it.copy(lastCapturedUri = uri) }
                        refreshGallery()
                    }
                }
            },
            onError = { showBanner(it) }
        )
    }

    fun startQuickTake(hasAudioPermission: Boolean) {
        if (_uiState.value.mode.isVideoCategory || _uiState.value.isRecording) return
        startRecording(hasAudioPermission, isQuickTake = true)
    }

    fun stopQuickTake() {
        if (_uiState.value.isQuickTake && _uiState.value.isRecording) {
            stopRecording()
        }
    }

    fun startBurstCapture() {
        if (_uiState.value.mode.isVideoCategory) return
        if (burstJob?.isActive == true) {
            stopBurstCapture()
            return
        }
        burstJob = viewModelScope.launch {
            var count = 0
            while (count < 5) {
                count++
                _uiState.update { it.copy(burstCount = count) }
                executeSinglePhotoCapture()
                delay(320L)
            }
            showBanner("Burst: $count foto disimpan")
            _uiState.update { it.copy(burstCount = 0) }
        }
    }

    fun stopBurstCapture() {
        burstJob?.cancel()
        burstJob = null
        if (_uiState.value.burstCount > 0) {
            showBanner("Burst: ${_uiState.value.burstCount} foto disimpan")
            _uiState.update { it.copy(burstCount = 0) }
        }
    }

    private fun togglePanoramaCapture() {
        if (_uiState.value.isPanoCapturing) {
            finishPanoramaCapture()
        } else {
            panoFrames.forEach { it.recycle() }
            panoFrames.clear()
            _uiState.update { it.copy(isPanoCapturing = true, panoProgress = 0f) }
            panoJob?.cancel()
            panoJob = viewModelScope.launch {
                repeat(8) {
                    cameraEngine.captureNextPanoFrame = true
                    delay(650L)
                }
                finishPanoramaCapture()
            }
        }
    }

    private fun finishPanoramaCapture() {
        panoJob?.cancel()
        _uiState.update { it.copy(isPanoCapturing = false, panoProgress = 0f) }
        val framesSnapshot = panoFrames.toList()
        panoFrames.clear()
        if (framesSnapshot.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            val stitched = ImageProcessingUtils.stitchPanorama(framesSnapshot)
            framesSnapshot.forEach { it.recycle() }
            if (stitched != null) {
                val uri = mediaRepository.saveBitmapToGallery(
                    bitmap = stitched,
                    displayName = "${mediaRepository.createTimestampName("PANO")}.jpg"
                )
                stitched.recycle()
                if (uri != null) {
                    _uiState.update { it.copy(lastCapturedUri = uri) }
                    refreshGallery()
                    showBanner("Panorama berhasil disimpan")
                }
            }
        }
    }

    private fun startRecording(hasAudioPermission: Boolean, isQuickTake: Boolean) {
        val mode = _uiState.value.mode
        val prefix = when (mode) {
            CameraMode.SLO_MO -> "SLOMO"
            CameraMode.TIME_LAPSE -> "TIMELAPSE"
            CameraMode.CINEMATIC -> "CINE"
            CameraMode.ACTION -> "ACTION"
            CameraMode.SPATIAL_VIDEO -> "SPATIAL"
            else -> "VID"
        }
        val name = "${mediaRepository.createTimestampName(prefix)}.mp4"
        recordedEmojiBursts.clear()
        cameraEngine.startVideoRecording(
            displayName = name,
            withAudio = hasAudioPermission && mode != CameraMode.TIME_LAPSE,
            isSpatial = mode == CameraMode.SPATIAL_VIDEO,
            onStarted = {
                recordingStartWallMs = System.currentTimeMillis()
                _uiState.update {
                    it.copy(
                        isRecording = true,
                        isPaused = false,
                        isQuickTake = isQuickTake,
                        recordingDurationSec = 0L
                    )
                }
                recordingTickerJob?.cancel()
                recordingTickerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000L)
                        if (!_uiState.value.isPaused) {
                            _uiState.update { it.copy(recordingDurationSec = it.recordingDurationSec + 1) }
                        }
                    }
                }
            },
            onFinalized = { uri ->
                recordingTickerJob?.cancel()
                recordingStartWallMs = 0L
                val burstsSnapshot = recordedEmojiBursts.toList()
                recordedEmojiBursts.clear()
                val curState = _uiState.value
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        isPaused = false,
                        isQuickTake = false,
                        recordingDurationSec = 0L,
                        lastCapturedUri = uri ?: it.lastCapturedUri
                    )
                }
                if (uri != null && (burstsSnapshot.isNotEmpty() || curState.snapchatCaption.isNotBlank() || curState.watermarkEnabled)) {
                    showBanner("Menyimpan efek ke video...")
                    VideoReactionCompositor.burnOverlaysIntoVideo(
                        context = getApplication(),
                        videoUri = uri,
                        reactions = burstsSnapshot,
                        caption = curState.snapchatCaption,
                        captionYFraction = curState.snapchatCaptionYFraction,
                        watermarkEnabled = curState.watermarkEnabled,
                        onComplete = {
                            refreshGallery()
                            showBanner("Video selesai disimpan")
                        }
                    )
                } else {
                    refreshGallery()
                }
            },
            onError = { showBanner(it) }
        )
    }

    fun togglePauseRecording() {
        if (!_uiState.value.isRecording) return
        val paused = _uiState.value.isPaused
        cameraEngine.togglePauseRecording(paused)
        _uiState.update { it.copy(isPaused = !paused) }
    }

    fun stopRecording() {
        cameraEngine.stopVideoRecording()
    }

    fun refreshGallery() {
        viewModelScope.launch {
            val items = mediaRepository.loadRecentMedia(60)
            _galleryMedia.value = items
            if (items.isNotEmpty() && _uiState.value.lastCapturedUri == null) {
                _uiState.update { it.copy(lastCapturedUri = items.first().uri) }
            }
        }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
        viewModelScope.launch {
            delay(2600L)
            _uiState.update {
                if (it.statusBanner == message) it.copy(statusBanner = null) else it
            }
        }
    }

    private fun persistCurrentSettings() {
        val s = _uiState.value
        viewModelScope.launch {
            settingsStore.save(
                PersistedSettings(
                    preserveSettings = s.preserveSettings,
                    lastMode = s.mode,
                    photographicStyle = s.photographicStyle,
                    aspectRatio = s.aspectRatio,
                    flashMode = s.flashMode,
                    livePhotoEnabled = s.livePhotoEnabled,
                    gridEnabled = s.gridEnabled,
                    levelEnabled = s.levelEnabled,
                    qrScannerEnabled = s.qrScannerEnabled,
                    volumeShutterEnabled = s.volumeShutterEnabled,
                    exposureIndex = s.exposureIndex,
                    portraitFStop = s.portraitFStop,
                    techSettings = s.techSettings
                )
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val x = event.values[0]
        val y = event.values[1]
        val angleRad = atan2(x.toDouble(), y.toDouble())
        val deg = Math.toDegrees(angleRad).toFloat()
        _uiState.update { it.copy(levelRollDegrees = deg) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onCleared() {
        super.onCleared()
        sensorManager.unregisterListener(this)
        cameraEngine.shutdown()
    }
}
