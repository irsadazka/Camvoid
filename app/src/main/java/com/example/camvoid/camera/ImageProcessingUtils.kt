package com.example.camvoid.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import com.example.camvoid.model.PhotographicStyle
import com.example.camvoid.model.TechSettings
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PhotoEditParams(
    val brightness: Float = 0f,     // -1f..1f
    val contrast: Float = 1f,       // 0.5f..1.8f
    val saturation: Float = 1f,     // 0f..2f
    val sharpness: Float = 0f,      // 0f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val rotationDegrees: Float = 0f,
    val cropRect: RectF? = null,    // normalized 0f..1f
    val filterName: String = "Original",
    val cleanUpSpots: List<CleanUpSpot> = emptyList()
)

data class CleanUpSpot(
    val xNorm: Float,
    val yNorm: Float,
    val radiusNorm: Float = 0.045f
)

object ImageProcessingUtils {

    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    fun buildPhotographicStyleMatrix(
        style: PhotographicStyle,
        toneOffset: Float = 0f,
        warmthOffset: Float = 0f
    ): ColorMatrix {
        val contrast = (style.contrast + toneOffset * 0.25f).coerceIn(0.6f, 1.7f)
        val saturation = style.saturation.coerceIn(0f, 1.8f)
        val warmth = (style.warmth + warmthOffset * 0.3f).coerceIn(-0.5f, 0.5f)
        val brightness = (style.brightness + toneOffset * 0.1f) * 255f

        val result = ColorMatrix()

        // Saturation
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        result.postConcat(satMatrix)

        // Contrast & Brightness
        val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(contrastMatrix)

        // Warmth (Red/Blue balance)
        if (abs(warmth) > 0.005f) {
            val rScale = 1f + warmth * 0.28f
            val bScale = 1f - warmth * 0.28f
            val warmMatrix = ColorMatrix(
                floatArrayOf(
                    rScale, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, bScale, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(warmMatrix)
        }
        return result
    }

    suspend fun applyComputationalPipeline(
        source: Bitmap,
        style: PhotographicStyle,
        toneOffset: Float,
        warmthOffset: Float,
        tech: TechSettings,
        isNightMode: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        var working = source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Apply Photographic Style
        if (style != PhotographicStyle.STANDARD || abs(toneOffset) > 0.01f || abs(warmthOffset) > 0.01f) {
            val styled = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(styled)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(
                    buildPhotographicStyleMatrix(style, toneOffset, warmthOffset)
                )
            }
            canvas.drawBitmap(working, 0f, 0f, paint)
            working.recycle()
            working = styled
        }

        // 2. Smart HDR / Photonic Engine / Night Mode tone balancing
        if (tech.smartHdr || tech.photonicEngine || isNightMode) {
            val lift = when {
                isNightMode -> 18f
                tech.photonicEngine -> 8f
                else -> 4f
            }
            val hdrContrast = if (tech.smartHdr) 1.06f else 1.0f
            val t = (-0.5f * hdrContrast + 0.5f) * 255f + lift
            val hdrBitmap = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(hdrBitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            hdrContrast, 0f, 0f, 0f, t,
                            0f, hdrContrast, 0f, 0f, t,
                            0f, 0f, hdrContrast, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            canvas.drawBitmap(working, 0f, 0f, paint)
            working.recycle()
            working = hdrBitmap
        }

        // 3. Deep Fusion subtle detail micro-sharpening (fast downscale-diff unsharp mask)
        if (tech.deepFusion) {
            working = applyFastSharpen(working, amount = 0.22f)
        }

        working
    }

    fun applyCaptionAndWatermark(
        source: Bitmap,
        caption: String,
        captionYFraction: Float,
        watermarkEnabled: Boolean,
        deviceModel: String
    ): Bitmap {
        if (caption.isBlank() && !watermarkEnabled) return source
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val w = output.width.toFloat()
        val h = output.height.toFloat()

        // Snapchat-style centered dark ribbon with white text
        if (caption.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (w * 0.045f).coerceIn(28f, 96f)
                textAlign = Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val fm = textPaint.fontMetrics
            val textHeight = fm.descent - fm.ascent
            val padV = textHeight * 0.45f
            val centerY = (captionYFraction.coerceIn(0.12f, 0.88f)) * h
            val ribbonTop = centerY - textHeight / 2f - padV
            val ribbonBottom = centerY + textHeight / 2f + padV

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(155, 0, 0, 0)
            }
            canvas.drawRect(0f, ribbonTop, w, ribbonBottom, bgPaint)
            val baselineY = centerY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(caption, w / 2f, baselineY, textPaint)
        }

        // iOS-style Camvoid Watermark at bottom-left
        if (watermarkEnabled) {
            val dateStr = java.text.SimpleDateFormat("dd MMM yyyy • HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date())
            val wmText = "CAMVOID  |  $deviceModel  •  $dateStr"
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (w * 0.026f).coerceIn(18f, 54f)
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
                setShadowLayer(4f, 0f, 2f, android.graphics.Color.argb(180, 0, 0, 0))
            }
            val padX = w * 0.04f
            val padY = h - w * 0.04f
            canvas.drawText(wmText, padX, padY, wmPaint)
        }

        return output
    }

    suspend fun applyPortraitBokeh(
        source: Bitmap,
        fStop: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val inputImage = InputImage.fromBitmap(source, 0)
        val maskResult = suspendCancellableCoroutine<SegmentationMask?> { cont ->
            segmenter.process(inputImage)
                .addOnSuccessListener { mask -> cont.resume(mask) }
                .addOnFailureListener { cont.resume(null) }
        } ?: return@withContext source

        val maskWidth = maskResult.width
        val maskHeight = maskResult.height
        val buffer: ByteBuffer = maskResult.buffer
        buffer.rewind()

        // Create alpha mask bitmap at mask resolution
        val maskPixels = IntArray(maskWidth * maskHeight)
        for (i in maskPixels.indices) {
            val confidence = buffer.float.coerceIn(0f, 1f)
            val alpha = (confidence * 255f).roundToInt().coerceIn(0, 255)
            maskPixels[i] = (alpha shl 24) or 0x00FFFFFF
        }
        val smallMask = Bitmap.createBitmap(maskPixels, maskWidth, maskHeight, Bitmap.Config.ARGB_8888)
        val fullMask = Bitmap.createScaledBitmap(smallMask, source.width, source.height, true)
        smallMask.recycle()

        // Blur background proportional to f-stop (f/1.4 -> heavy blur, f/16 -> minimal blur)
        val blurFactor = ((16f - fStop) / 14.6f).coerceIn(0.05f, 1f)
        val blurredBg = fastBoxBlur(source, (1f / (1f + blurFactor * 14f)).coerceIn(0.06f, 0.5f))

        // Extract sharp foreground using mask
        val fgBitmap = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val fgCanvas = Canvas(fgBitmap)
        fgCanvas.drawBitmap(source, 0f, 0f, null)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        fgCanvas.drawBitmap(fullMask, 0f, 0f, maskPaint)
        fullMask.recycle()

        // Composite sharp foreground onto blurred background
        val output = blurredBg.copy(Bitmap.Config.ARGB_8888, true)
        val outCanvas = Canvas(output)
        outCanvas.drawBitmap(fgBitmap, 0f, 0f, null)
        fgBitmap.recycle()
        blurredBg.recycle()
        output
    }

    fun createSpatialSideBySide(source: Bitmap): Bitmap {
        val eyeWidth = source.width
        val eyeHeight = source.height
        val disparityPx = max(6, (eyeWidth * 0.012f).roundToInt())

        val combined = Bitmap.createBitmap(eyeWidth * 2, eyeHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(combined)
        // Left eye
        canvas.drawBitmap(
            source,
            Rect(disparityPx, 0, eyeWidth, eyeHeight),
            Rect(0, 0, eyeWidth - disparityPx, eyeHeight),
            null
        )
        // Right eye
        canvas.drawBitmap(
            source,
            Rect(0, 0, eyeWidth - disparityPx, eyeHeight),
            Rect(eyeWidth + disparityPx, 0, eyeWidth * 2, eyeHeight),
            null
        )
        return combined
    }

    fun stitchPanorama(frames: List<Bitmap>): Bitmap? {
        if (frames.isEmpty()) return null
        if (frames.size == 1) return frames.first()

        val targetHeight = frames.first().height
        val sliceFraction = 0.35f
        val sliceWidth = (frames.first().width * sliceFraction).roundToInt().coerceAtLeast(32)
        val totalWidth = frames.first().width + (frames.size - 1) * sliceWidth

        val result = Bitmap.createBitmap(totalWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        var currentX = 0

        frames.forEachIndexed { index, frame ->
            val scaled = if (frame.height != targetHeight) {
                Bitmap.createScaledBitmap(frame, frame.width, targetHeight, true)
            } else {
                frame
            }
            if (index == 0) {
                canvas.drawBitmap(scaled, 0f, 0f, null)
                currentX = scaled.width
            } else {
                val srcStart = ((scaled.width - sliceWidth) / 2).coerceAtLeast(0)
                val srcRect = Rect(srcStart, 0, min(scaled.width, srcStart + sliceWidth), targetHeight)
                val dstRect = Rect(currentX, 0, min(totalWidth, currentX + sliceWidth), targetHeight)
                canvas.drawBitmap(scaled, srcRect, dstRect, null)
                currentX += sliceWidth
            }
        }
        return result
    }

    fun applyPhotoEdits(source: Bitmap, params: PhotoEditParams): Bitmap {
        var working = source.copy(Bitmap.Config.ARGB_8888, true)

        // 1. Clean Up spots (radial soft patch blur)
        if (params.cleanUpSpots.isNotEmpty()) {
            val canvas = Canvas(working)
            params.cleanUpSpots.forEach { spot ->
                val cx = (spot.xNorm * working.width).roundToInt()
                val cy = (spot.yNorm * working.height).roundToInt()
                val r = (spot.radiusNorm * min(working.width, working.height)).roundToInt().coerceAtLeast(12)
                val left = (cx - r).coerceIn(0, working.width - 1)
                val top = (cy - r).coerceIn(0, working.height - 1)
                val right = (cx + r).coerceIn(left + 1, working.width)
                val bottom = (cy + r).coerceIn(top + 1, working.height)
                val patch = Bitmap.createBitmap(working, left, top, right - left, bottom - top)
                val blurredPatch = fastBoxBlur(patch, 0.14f)
                canvas.drawBitmap(blurredPatch, left.toFloat(), top.toFloat(), null)
                patch.recycle()
                blurredPatch.recycle()
            }
        }

        // 2. Crop
        params.cropRect?.let { norm ->
            val l = (norm.left.coerceIn(0f, 0.95f) * working.width).roundToInt()
            val t = (norm.top.coerceIn(0f, 0.95f) * working.height).roundToInt()
            val r = (norm.right.coerceIn(norm.left + 0.05f, 1f) * working.width).roundToInt()
            val b = (norm.bottom.coerceIn(norm.top + 0.05f, 1f) * working.height).roundToInt()
            val cropped = Bitmap.createBitmap(working, l, t, (r - l).coerceAtLeast(1), (b - t).coerceAtLeast(1))
            working.recycle()
            working = cropped
        }

        // 3. Rotate
        if (abs(params.rotationDegrees) > 0.1f) {
            val matrix = Matrix().apply { postRotate(params.rotationDegrees) }
            val rotated = Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true)
            working.recycle()
            working = rotated
        }

        // 4. Color adjustments + Filter
        val cm = buildEditColorMatrix(params)
        val colored = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
        val cCanvas = Canvas(colored)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        cCanvas.drawBitmap(working, 0f, 0f, paint)
        working.recycle()
        working = colored

        // 5. Sharpness
        if (params.sharpness > 0.05f) {
            working = applyFastSharpen(working, params.sharpness * 0.55f)
        }

        return working
    }

    fun buildEditColorMatrix(params: PhotoEditParams): ColorMatrix {
        val cm = ColorMatrix()

        // Preset Filter
        when (params.filterName) {
            "Vivid" -> cm.postConcat(ColorMatrix().apply { setSaturation(1.38f) })
            "Dramatic" -> {
                cm.postConcat(ColorMatrix().apply { setSaturation(0.75f) })
                cm.postConcat(contrastMatrix(1.28f, -12f))
            }
            "Mono" -> cm.postConcat(ColorMatrix().apply { setSaturation(0f) })
            "Noir" -> {
                cm.postConcat(ColorMatrix().apply { setSaturation(0f) })
                cm.postConcat(contrastMatrix(1.42f, -18f))
            }
            "Warm" -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1.10f, 0f, 0f, 0f, 6f,
                        0f, 1.02f, 0f, 0f, 0f,
                        0f, 0f, 0.88f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            "Cool" -> cm.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        0.90f, 0f, 0f, 0f, -4f,
                        0f, 1.0f, 0f, 0f, 0f,
                        0f, 0f, 1.14f, 0f, 8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        // Saturation
        cm.postConcat(ColorMatrix().apply { setSaturation(params.saturation) })

        // Brightness, Contrast, Highlights, Shadows approximation
        val brightShift = params.brightness * 90f + params.shadows * 30f + params.highlights * 20f
        val effectiveContrast = (params.contrast + params.highlights * 0.12f - params.shadows * 0.1f)
            .coerceIn(0.4f, 2.0f)
        cm.postConcat(contrastMatrix(effectiveContrast, brightShift))
        return cm
    }

    private fun contrastMatrix(contrast: Float, brightnessOffset: Float): ColorMatrix {
        val t = (-0.5f * contrast + 0.5f) * 255f + brightnessOffset
        return ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, t,
                0f, contrast, 0f, 0f, t,
                0f, 0f, contrast, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    private fun fastBoxBlur(source: Bitmap, downscale: Float): Bitmap {
        val w = (source.width * downscale).roundToInt().coerceAtLeast(4)
        val h = (source.height * downscale).roundToInt().coerceAtLeast(4)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val out = Bitmap.createScaledBitmap(small, source.width, source.height, true)
        small.recycle()
        return out
    }

    private fun applyFastSharpen(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val blurred = fastBoxBlur(source, 0.5f)
        val srcPixels = IntArray(w * h)
        val blurPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPixels, 0, w, 0, 0, w, h)
        blurred.recycle()

        for (i in srcPixels.indices) {
            val s = srcPixels[i]
            val b = blurPixels[i]
            val a = (s ushr 24) and 0xFF
            val sr = (s ushr 16) and 0xFF
            val sg = (s ushr 8) and 0xFF
            val sb = s and 0xFF
            val br = (b ushr 16) and 0xFF
            val bg = (b ushr 8) and 0xFF
            val bb = b and 0xFF

            val nr = (sr + ((sr - br) * amount)).roundToInt().coerceIn(0, 255)
            val ng = (sg + ((sg - bg) * amount)).roundToInt().coerceIn(0, 255)
            val nb = (sb + ((sb - bb) * amount)).roundToInt().coerceIn(0, 255)
            srcPixels[i] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
        return Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
