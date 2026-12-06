package com.example.camvoid.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.StreamConfigurationMap
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.TextureView

class DualCamera2Fallback(private val context: Context) {

    private var thread: HandlerThread? = null
    private var handler: Handler? = null

    private var backCamera: CameraDevice? = null
    private var frontCamera: CameraDevice? = null
    private var backSession: CameraCaptureSession? = null
    private var frontSession: CameraCaptureSession? = null

    private var backTexView: TextureView? = null
    private var frontTexView: TextureView? = null

    @Volatile
    var isActive: Boolean = false
        private set

    @SuppressLint("MissingPermission")
    fun start(
        backTextureView: TextureView,
        frontTextureView: TextureView,
        onStarted: () -> Unit,
        onFallbackError: (String) -> Unit
    ) {
        stop()
        backTexView = backTextureView
        frontTexView = frontTextureView

        val bgThread = HandlerThread("DualCam2Thread").apply { start() }
        thread = bgThread
        val bgHandler = Handler(bgThread.looper)
        handler = bgHandler

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val backId = findCameraId(manager, CameraCharacteristics.LENS_FACING_BACK)
        val frontId = findCameraId(manager, CameraCharacteristics.LENS_FACING_FRONT)

        if (backId == null || frontId == null) {
            onFallbackError("Kamera depan/belakang tidak ditemukan.")
            stop()
            return
        }

        val backSize = chooseDualSize(manager, backId)
        val frontSize = chooseDualSize(manager, frontId)

        waitForSurfaceTexture(backTextureView) { backSt ->
            waitForSurfaceTexture(frontTextureView) { frontSt ->
                backSt.setDefaultBufferSize(backSize.width, backSize.height)
                frontSt.setDefaultBufferSize(frontSize.width, frontSize.height)
                applyCenterCropTransform(backTextureView, backSize)
                applyCenterCropTransform(frontTextureView, frontSize)

                val backSurface = Surface(backSt)
                val frontSurface = Surface(frontSt)

                runCatching {
                    manager.openCamera(backId, object : CameraDevice.StateCallback() {
                        override fun onOpened(camera: CameraDevice) {
                            backCamera = camera
                            startPreviewSession(camera, backSurface, bgHandler) { session ->
                                backSession = session
                                // Now open front camera simultaneously
                                runCatching {
                                    manager.openCamera(frontId, object : CameraDevice.StateCallback() {
                                        override fun onOpened(fCam: CameraDevice) {
                                            frontCamera = fCam
                                            startPreviewSession(fCam, frontSurface, bgHandler) { fSession ->
                                                frontSession = fSession
                                                isActive = true
                                                onStarted()
                                            }
                                        }

                                        override fun onDisconnected(fCam: CameraDevice) {
                                            fCam.close()
                                        }

                                        override fun onError(fCam: CameraDevice, error: Int) {
                                            fCam.close()
                                            onFallbackError("Kamera depan tidak bisa dibuka bersamaan (error $error)")
                                            stop()
                                        }
                                    }, bgHandler)
                                }.onFailure { err ->
                                    onFallbackError("Gagal membuka kamera depan bersamaan: ${err.message}")
                                    stop()
                                }
                            }
                        }

                        override fun onDisconnected(camera: CameraDevice) {
                            camera.close()
                        }

                        override fun onError(camera: CameraDevice, error: Int) {
                            camera.close()
                            onFallbackError("Kamera belakang gagal dibuka (error $error)")
                            stop()
                        }
                    }, bgHandler)
                }.onFailure { err ->
                    onFallbackError("Gagal membuka Dual Camera: ${err.message}")
                    stop()
                }
            }
        }
    }

    fun captureCompositeBitmap(): Bitmap? {
        val backBmp = backTexView?.bitmap ?: return null
        val frontBmp = frontTexView?.bitmap ?: return backBmp

        val output = backBmp.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val pipW = output.width * 0.30f
        val pipH = pipW * (frontBmp.height.toFloat() / frontBmp.width.coerceAtLeast(1))
        val margin = output.width * 0.04f
        val left = output.width - pipW - margin
        val top = output.height * 0.12f
        val rect = RectF(left, top, left + pipW, top + pipH)
        val radius = 28f

        val path = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(frontBmp, null, rect, Paint(Paint.ANTI_ALIAS_FLAG))
        canvas.restore()

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = android.graphics.Color.WHITE
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        backBmp.recycle()
        frontBmp.recycle()
        return output
    }

    private fun startPreviewSession(
        camera: CameraDevice,
        surface: Surface,
        bgHandler: Handler,
        onSessionReady: (CameraCaptureSession) -> Unit
    ) {
        runCatching {
            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        runCatching {
                            val req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(surface)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                            }.build()
                            session.setRepeatingRequest(req, null, bgHandler)
                            onSessionReady(session)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        Log.w("DualCamera2", "Session configure failed")
                    }
                },
                bgHandler
            )
        }
    }

    private fun waitForSurfaceTexture(tv: TextureView, onReady: (SurfaceTexture) -> Unit) {
        val st = tv.surfaceTexture
        if (st != null && tv.isAvailable) {
            onReady(st)
        } else {
            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    onReady(surface)
                }
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
    }

    private fun applyCenterCropTransform(tv: TextureView, bufferSize: Size) {
        tv.post {
            val viewW = tv.width.toFloat()
            val viewH = tv.height.toFloat()
            if (viewW <= 0f || viewH <= 0f) return@post
            val matrix = Matrix()
            val centerX = viewW / 2f
            val centerY = viewH / 2f
            // Sensor is typically landscape; swap w/h for portrait TextureView
            val bufRatio = bufferSize.height.toFloat() / bufferSize.width.toFloat()
            val viewRatio = viewW / viewH
            val scaleX = if (bufRatio > viewRatio) bufRatio / viewRatio else 1f
            val scaleY = if (bufRatio < viewRatio) viewRatio / bufRatio else 1f
            matrix.setScale(scaleX, scaleY, centerX, centerY)
            tv.setTransform(matrix)
        }
    }

    private fun findCameraId(manager: CameraManager, facing: Int): String? {
        return manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == facing
        }
    }

    private fun chooseDualSize(manager: CameraManager, cameraId: String): Size {
        val map: StreamConfigurationMap? = manager.getCameraCharacteristics(cameraId)
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val sizes = map?.getOutputSizes(SurfaceTexture::class.java)?.toList() ?: emptyList()
        return sizes.firstOrNull { it.width == 1280 && it.height == 720 }
            ?: sizes.firstOrNull { it.width <= 1280 && it.height <= 960 }
            ?: sizes.lastOrNull()
            ?: Size(1280, 720)
    }

    fun stop() {
        isActive = false
        runCatching { backSession?.close() }
        runCatching { frontSession?.close() }
        runCatching { backCamera?.close() }
        runCatching { frontCamera?.close() }
        backSession = null
        frontSession = null
        backCamera = null
        frontCamera = null
        thread?.quitSafely()
        thread = null
        handler = null
    }
}
