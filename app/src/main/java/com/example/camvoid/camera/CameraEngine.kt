package com.example.camvoid.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Log
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.camvoid.data.MediaRepository
import com.example.camvoid.model.AspectRatioMode
import com.example.camvoid.model.CameraMode
import com.example.camvoid.model.FlashMode
import com.example.camvoid.model.HardwareCapabilities
import com.example.camvoid.model.LensOption
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class CameraEngine(
    private val context: Context,
    private val mediaRepository: MediaRepository
) {
    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var activeCamera: Camera? = null
    private var secondaryCamera: Camera? = null

    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null

    private var activeRecording: Recording? = null
    private var liveClipRecording: Recording? = null

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val barcodeScanner by lazy { BarcodeScanning.getClient() }
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val poseDetector by lazy { PoseReactionDetector(context) }
    val dualCamera2 = DualCamera2Fallback(context)

    var onQrDetected: ((String?) -> Unit)? = null
    var onLiveTextDetected: ((String?) -> Unit)? = null
    var onPoseDetected: ((PoseReactionType) -> Unit)? = null
    var onPanoFrameCaptured: ((Bitmap) -> Unit)? = null

    private var lastAnalysisTimeMs = 0L
    private var lastPoseTimeMs = 0L
    @Volatile
    var captureNextPanoFrame = false

    suspend fun init(): ProcessCameraProvider? = suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull()
            cameraProvider = provider
            if (provider != null) {
                val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                extFuture.addListener({
                    extensionsManager = runCatching { extFuture.get() }.getOrNull()
                    cont.resume(provider)
                }, ContextCompat.getMainExecutor(context))
            } else {
                cont.resume(null)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        secondaryPreviewView: PreviewView?,
        dualBackTextureView: android.view.TextureView? = null,
        dualFrontTextureView: android.view.TextureView? = null,
        mode: CameraMode,
        isFront: Boolean,
        aspectRatio: AspectRatioMode,
        flashMode: FlashMode,
        oisEnabled: Boolean,
        smartHdr: Boolean,
        qrEnabled: Boolean,
        liveTextEnabled: Boolean,
        poseReactionEnabled: Boolean,
        videoFps: Int,
        onCapabilitiesReady: (HardwareCapabilities, List<LensOption>, IntRange, Float) -> Unit,
        onDualCamera2FallbackChanged: (Boolean) -> Unit = {},
        onError: (String) -> Unit
    ) {
        val provider = cameraProvider ?: return
        dualCamera2.stop()
        onDualCamera2FallbackChanged(false)
        provider.unbindAll()
        activeCamera = null
        secondaryCamera = null

        val baseSelector = if (isFront) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        // Dual Capture ConcurrentCamera path
        if (mode == CameraMode.DUAL_CAPTURE && secondaryPreviewView != null) {
            val concurrentConfigs = provider.availableConcurrentCameraInfos
            if (concurrentConfigs.isNotEmpty()) {
                val pair = concurrentConfigs.firstOrNull { list ->
                    list.any { it.lensFacing == CameraSelector.LENS_FACING_BACK } &&
                        list.any { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
                }
                if (pair != null) {
                    val backInfo = pair.first { it.lensFacing == CameraSelector.LENS_FACING_BACK }
                    val frontInfo = pair.first { it.lensFacing == CameraSelector.LENS_FACING_FRONT }

                    val backPreview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    val frontPreview = Preview.Builder().build().apply {
                        surfaceProvider = secondaryPreviewView.surfaceProvider
                    }
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.FHD,
                                FallbackStrategy.lowerQualityThan(Quality.FHD)
                            )
                        )
                        .build()
                    val backVideo = VideoCapture.withOutput(recorder)
                    videoCapture = backVideo

                    val backConfig = ConcurrentCamera.SingleCameraConfig(
                        backInfo.cameraSelector,
                        UseCaseGroup.Builder().addUseCase(backPreview).addUseCase(backVideo).build(),
                        lifecycleOwner
                    )
                    val frontConfig = ConcurrentCamera.SingleCameraConfig(
                        frontInfo.cameraSelector,
                        UseCaseGroup.Builder().addUseCase(frontPreview).build(),
                        lifecycleOwner
                    )

                    val boundWithVideo = runCatching {
                        val concurrent = provider.bindToLifecycle(listOf(backConfig, frontConfig))
                        activeCamera = concurrent.cameras.firstOrNull()
                        secondaryCamera = concurrent.cameras.getOrNull(1)
                        val caps = inspectCapabilities(activeCamera, provider, baseSelector)
                        onCapabilitiesReady(caps.first, caps.second, caps.third, caps.fourth)
                        true
                    }.getOrElse {
                        Log.w("CameraEngine", "Concurrent dual capture with video failed: ${it.message}")
                        false
                    }

                    if (boundWithVideo) return

                    // Fallback: bind dual previews only if ConcurrentCamera rejects 3 streams
                    val backPreviewOnly = ConcurrentCamera.SingleCameraConfig(
                        backInfo.cameraSelector,
                        UseCaseGroup.Builder().addUseCase(backPreview).build(),
                        lifecycleOwner
                    )
                    val boundPreviews = runCatching {
                        val concurrent = provider.bindToLifecycle(listOf(backPreviewOnly, frontConfig))
                        activeCamera = concurrent.cameras.firstOrNull()
                        secondaryCamera = concurrent.cameras.getOrNull(1)
                        val caps = inspectCapabilities(activeCamera, provider, baseSelector)
                        onCapabilitiesReady(caps.first, caps.second, caps.third, caps.fourth)
                        true
                    }.getOrElse { false }

                    if (boundPreviews) return
                }
            }

            // Fallback for MediaTek / Infinix / Transsion devices where CameraX ConcurrentCamera is empty
            if (dualBackTextureView != null && dualFrontTextureView != null) {
                onDualCamera2FallbackChanged(true)
                dualCamera2.start(
                    backTextureView = dualBackTextureView,
                    frontTextureView = dualFrontTextureView,
                    onStarted = {},
                    onFallbackError = { msg ->
                        onDualCamera2FallbackChanged(false)
                        onError(msg)
                    }
                )
                return
            }
            onError("Perangkat ini tidak mendukung Dual Camera bersamaan.")
        }

        // Extensions selector (HDR, Night, Bokeh) when supported
        var finalSelector = baseSelector
        val ext = extensionsManager
        if (ext != null && !mode.isVideoCategory) {
            val desiredExt = when {
                mode == CameraMode.NIGHT -> ExtensionMode.NIGHT
                mode == CameraMode.PORTRAIT -> ExtensionMode.BOKEH
                smartHdr && mode == CameraMode.PHOTO -> ExtensionMode.HDR
                else -> ExtensionMode.NONE
            }
            if (desiredExt != ExtensionMode.NONE && ext.isExtensionAvailable(baseSelector, desiredExt)) {
                finalSelector = ext.getExtensionEnabledCameraSelector(baseSelector, desiredExt)
            }
        }

        val targetAspect = when (aspectRatio) {
            AspectRatioMode.RATIO_16_9 -> AspectRatio.RATIO_16_9
            else -> AspectRatio.RATIO_4_3
        }
        val resSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(
                AspectRatioStrategy(targetAspect, AspectRatioStrategy.FALLBACK_RULE_AUTO)
            )
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()

        val previewBuilder = Preview.Builder().setResolutionSelector(resSelector)
        if (mode == CameraMode.ACTION) {
            previewBuilder.setPreviewStabilizationEnabled(true)
        }
        if (mode.isVideoCategory) {
            val targetFps = if (mode == CameraMode.SLO_MO) 60 else videoFps.coerceIn(30, 60)
            Camera2Interop.Extender(previewBuilder).setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                Range(targetFps, targetFps)
            )
        }
        val previewUseCase = previewBuilder.build().apply {
            surfaceProvider = previewView.surfaceProvider
        }
        preview = previewUseCase

        val captureBuilder = ImageCapture.Builder()
            .setResolutionSelector(resSelector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(
                when (flashMode) {
                    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
                    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
                    else -> ImageCapture.FLASH_MODE_OFF
                }
            )

        // Apply OIS / Macro / Stabilization via Camera2Interop
        Camera2Interop.Extender(captureBuilder).apply {
            if (oisEnabled) {
                setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }
            if (mode == CameraMode.MACRO) {
                setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_MACRO
                )
            }
            if (mode == CameraMode.SLO_MO) {
                setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(60, 60)
                )
            }
        }

        val imageCaptureUseCase = captureBuilder.build()
        imageCapture = imageCaptureUseCase

        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(
                    Quality.UHD,
                    FallbackStrategy.higherQualityOrLowerThan(Quality.FHD)
                )
            )
            .build()
        val videoBuilder = VideoCapture.Builder(recorder).apply {
            if (mode == CameraMode.ACTION || mode == CameraMode.CINEMATIC) {
                setVideoStabilizationEnabled(true)
            }
            val targetFps = if (mode == CameraMode.SLO_MO) 60 else videoFps.coerceIn(30, 60)
            Camera2Interop.Extender(this).setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                Range(targetFps, targetFps)
            )
        }
        val videoUseCase = videoBuilder.build()
        videoCapture = videoUseCase

        val analysisUseCase = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply {
                setAnalyzer(cameraExecutor) { proxy ->
                    analyzeFrame(proxy, qrEnabled, liveTextEnabled, poseReactionEnabled, mode == CameraMode.PANO)
                }
            }
        imageAnalysis = analysisUseCase

        val useCases = mutableListOf(previewUseCase, imageCaptureUseCase, videoUseCase)
        if (qrEnabled || liveTextEnabled || poseReactionEnabled || mode == CameraMode.PANO) {
            useCases.add(analysisUseCase)
        }

        runCatching {
            val camera = provider.bindToLifecycle(
                lifecycleOwner,
                finalSelector,
                *useCases.toTypedArray()
            )
            activeCamera = camera
            if (flashMode == FlashMode.TORCH) {
                camera.cameraControl.enableTorch(true)
            } else {
                camera.cameraControl.enableTorch(false)
            }
            val caps = inspectCapabilities(camera, provider, baseSelector)
            onCapabilitiesReady(caps.first, caps.second, caps.third, caps.fourth)
        }.onFailure { err ->
            onError("Gagal mengikat kamera: ${err.localizedMessage ?: err.message}")
        }
    }

    @SuppressLint("UnsafeOptInUsageError")
    private fun analyzeFrame(
        imageProxy: ImageProxy,
        qrEnabled: Boolean,
        liveTextEnabled: Boolean,
        poseReactionEnabled: Boolean,
        isPano: Boolean
    ) {
        if (isPano && captureNextPanoFrame) {
            captureNextPanoFrame = false
            val bmp = imageProxyToRotatedBitmap(imageProxy)
            onPanoFrameCaptured?.invoke(bmp)
            imageProxy.close()
            return
        }

        val now = System.currentTimeMillis()
        if (poseReactionEnabled && now - lastPoseTimeMs >= 320L) {
            val bmp = imageProxyToRotatedBitmap(imageProxy)
            val small = Bitmap.createScaledBitmap(bmp, 320, (320f * bmp.height / bmp.width).toInt().coerceAtLeast(180), true)
            if (small !== bmp) bmp.recycle()
            val pose = poseDetector.detect(small)
            small.recycle()
            lastPoseTimeMs = now
            if (pose != null) {
                onPoseDetected?.invoke(pose)
            }
            if (!qrEnabled && !liveTextEnabled) {
                imageProxy.close()
                return
            }
        }

        if ((!qrEnabled && !liveTextEnabled) || now - lastAnalysisTimeMs < 550L) {
            imageProxy.close()
            return
        }
        lastAnalysisTimeMs = now

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        if (qrEnabled) {
            barcodeScanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    val raw = barcodes.firstOrNull()?.rawValue
                    onQrDetected?.invoke(raw)
                }
                .addOnCompleteListener {
                    if (!liveTextEnabled) {
                        imageProxy.close()
                    }
                }
        }

        if (liveTextEnabled) {
            textRecognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text.trim().takeIf { it.isNotEmpty() }
                    onLiveTextDetected?.invoke(text)
                }
                .addOnCompleteListener {
                    imageProxy.close()
                }
        } else if (!qrEnabled) {
            imageProxy.close()
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    @OptIn(ExperimentalCamera2Interop::class)
    private fun inspectCapabilities(
        camera: Camera?,
        provider: ProcessCameraProvider,
        selector: CameraSelector
    ): Quad<HardwareCapabilities, List<LensOption>, IntRange, Float> {
        val zoomState = camera?.cameraInfo?.zoomState?.value
        val minZoom = zoomState?.minZoomRatio ?: 1.0f
        val maxZoom = zoomState?.maxZoomRatio ?: 8.0f

        val lenses = mutableListOf<LensOption>()
        if (minZoom <= 0.65f) lenses.add(LensOption("0.5x", minZoom.coerceAtLeast(0.5f)))
        lenses.add(LensOption("1x", 1.0f))
        if (maxZoom >= 2.0f) lenses.add(LensOption("2x", 2.0f))
        if (maxZoom >= 5.0f) lenses.add(LensOption("5x", 5.0f))

        val expState = camera?.cameraInfo?.exposureState
        val expRange = expState?.exposureCompensationRange?.let { it.lower..it.upper } ?: (-12..12)
        val expStep = expState?.exposureCompensationStep?.toFloat() ?: 0.25f

        var supportsRaw = false
        var supportsOis = false
        var hasDepth = false
        camera?.cameraInfo?.let { info ->
            runCatching {
                val c2 = Camera2CameraInfo.from(info)
                val caps = c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                supportsRaw = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
                hasDepth = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT) == true
                val oisModes = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                supportsOis = oisModes?.contains(CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
            }
        }

        val ext = extensionsManager
        val hw = HardwareCapabilities(
            hasUltraWide = minZoom <= 0.65f,
            hasTelephoto = maxZoom >= 3.0f,
            supportsRaw = supportsRaw,
            supportsConcurrentDual = provider.availableConcurrentCameraInfos.isNotEmpty(),
            supportsHdrExtension = ext?.isExtensionAvailable(selector, ExtensionMode.HDR) == true,
            supportsNightExtension = ext?.isExtensionAvailable(selector, ExtensionMode.NIGHT) == true,
            supportsBokehExtension = ext?.isExtensionAvailable(selector, ExtensionMode.BOKEH) == true,
            supportsOis = supportsOis,
            hasDepthSensor = hasDepth,
            minZoom = minZoom,
            maxZoom = maxZoom
        )
        return Quad(hw, lenses, expRange, expStep)
    }

    fun setZoomRatio(ratio: Float) {
        val state = activeCamera?.cameraInfo?.zoomState?.value ?: return
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        activeCamera?.cameraControl?.setZoomRatio(clamped)
    }

    fun setExposureIndex(index: Int) {
        activeCamera?.cameraControl?.setExposureCompensationIndex(index)
    }

    fun setTorch(enabled: Boolean) {
        activeCamera?.cameraControl?.enableTorch(enabled)
    }

    fun tapToFocus(
        previewView: PreviewView,
        xPx: Float,
        yPx: Float,
        lockAeAf: Boolean
    ) {
        val point = previewView.meteringPointFactory.createPoint(xPx, yPx)
        val builder = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
        )
        if (lockAeAf) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        activeCamera?.cameraControl?.startFocusAndMetering(builder.build())
    }

    fun capturePhotoBitmap(
        flashMode: FlashMode,
        onCaptured: (Bitmap) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: return onError("Kamera belum siap")
        capture.flashMode = when (flashMode) {
            FlashMode.ON -> ImageCapture.FLASH_MODE_ON
            FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            else -> ImageCapture.FLASH_MODE_OFF
        }
        capture.takePicture(
            cameraExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = imageProxyToRotatedBitmap(image)
                    image.close()
                    onCaptured(bmp)
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception.message ?: "Gagal mengambil foto")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startLivePhotoClip(
        outputFile: File,
        onStarted: () -> Unit,
        onFinished: (Boolean) -> Unit
    ) {
        val vc = videoCapture ?: run {
            onFinished(false)
            return
        }
        liveClipRecording?.stop()
        liveClipRecording = null
        val opts = FileOutputOptions.Builder(outputFile).build()
        liveClipRecording = vc.output
            .prepareRecording(context, opts)
            .start(ContextCompat.getMainExecutor(context)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> onStarted()
                    is VideoRecordEvent.Finalize -> {
                        liveClipRecording = null
                        val ok = !event.hasError() && outputFile.exists() && outputFile.length() > 0L
                        if (!ok && outputFile.exists()) {
                            outputFile.delete()
                        }
                        onFinished(ok)
                    }
                }
            }
    }

    fun stopLivePhotoClip() {
        liveClipRecording?.stop()
        liveClipRecording = null
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecording(
        displayName: String,
        withAudio: Boolean,
        isSpatial: Boolean = false,
        onStarted: () -> Unit,
        onFinalized: (android.net.Uri?) -> Unit,
        onError: (String) -> Unit
    ) {
        val vc = videoCapture ?: return onError("VideoCapture belum siap")
        val values = mediaRepository.createVideoMediaStoreValues(displayName)
        val outputOptions = MediaStoreOutputOptions.Builder(
            context.contentResolver,
            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
            .setContentValues(values)
            .build()

        var pending = vc.output.prepareRecording(context, outputOptions)
        if (withAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    if (event.hasError()) {
                        onError("Perekaman gagal (code ${event.error})")
                        onFinalized(null)
                    } else {
                        if (isSpatial) {
                            mediaRepository.markAsSpatial(displayName)
                        }
                        onFinalized(event.outputResults.outputUri)
                    }
                }
            }
        }
    }

    fun togglePauseRecording(currentlyPaused: Boolean) {
        if (currentlyPaused) activeRecording?.resume() else activeRecording?.pause()
    }

    fun stopVideoRecording() {
        activeRecording?.stop()
        activeRecording = null
    }

    private fun imageProxyToRotatedBitmap(proxy: ImageProxy): Bitmap {
        val raw = proxy.toBitmap()
        val rot = proxy.imageInfo.rotationDegrees
        if (rot == 0) return raw
        val matrix = Matrix().apply { postRotate(rot.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        raw.recycle()
        return rotated
    }

    fun shutdown() {
        activeRecording?.stop()
        liveClipRecording?.stop()
        dualCamera2.stop()
        poseDetector.close()
        cameraProvider?.unbindAll()
        cameraExecutor.shutdown()
    }
}
