package com.example.camvoid.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin
import kotlin.random.Random

data class RecordedEmojiBurst(
    val timestampMs: Long,
    val emoji: String,
    val seeds: List<Float> = List(7) { 0.15f + Random.nextFloat() * 0.70f }
)

@OptIn(UnstableApi::class)
object VideoReactionCompositor {

    fun burnOverlaysIntoVideo(
        context: Context,
        videoUri: Uri,
        reactions: List<RecordedEmojiBurst>,
        caption: String,
        captionYFraction: Float,
        watermarkEnabled: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        if (reactions.isEmpty() && caption.isBlank() && !watermarkEnabled) {
            onComplete(true)
            return
        }

        val outFile = File(context.cacheDir, "composited_${System.currentTimeMillis()}.mp4")
        val overlayW = 720
        val overlayH = 1280
        val reusableBitmap = Bitmap.createBitmap(overlayW, overlayH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(reusableBitmap)

        val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 72f
            textAlign = Paint.Align.CENTER
        }
        val captionBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(155, 0, 0, 0)
        }
        val captionTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 36f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(4f, 0f, 2f, Color.argb(180, 0, 0, 0))
        }
        val wmDate = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault()).format(Date())
        val wmLabel = "CAMVOID  |  ${Build.MODEL ?: "Android"}  •  $wmDate"

        val dynamicOverlay = object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                val timeMs = presentationTimeUs / 1000L

                // 1. Draw flying pose reaction emojis active at this timestamp
                for (burst in reactions) {
                    val elapsed = timeMs - burst.timestampMs
                    if (elapsed in 0L..2200L) {
                        burst.seeds.forEachIndexed { idx, startX ->
                            val localElapsed = elapsed - idx * 70L
                            if (localElapsed in 0L..2000L) {
                                val progress = (localElapsed / 2000f).coerceIn(0f, 1f)
                                val x = startX * overlayW + sin(progress * 6.5f) * 32f
                                val y = overlayH * (0.82f - progress * 0.72f)
                                val alpha = when {
                                    progress < 0.15f -> progress / 0.15f
                                    progress > 0.75f -> (1f - progress) / 0.25f
                                    else -> 1f
                                }.coerceIn(0f, 1f)
                                emojiPaint.alpha = (alpha * 255).toInt()
                                canvas.drawText(burst.emoji, x, y, emojiPaint)
                            }
                        }
                    }
                }

                // 2. Draw Snapchat-style caption ribbon
                if (caption.isNotBlank()) {
                    val fm = captionTextPaint.fontMetrics
                    val textH = fm.descent - fm.ascent
                    val padV = textH * 0.45f
                    val centerY = captionYFraction.coerceIn(0.15f, 0.85f) * overlayH
                    canvas.drawRect(
                        0f,
                        centerY - textH / 2f - padV,
                        overlayW.toFloat(),
                        centerY + textH / 2f + padV,
                        captionBgPaint
                    )
                    val baseline = centerY - (fm.ascent + fm.descent) / 2f
                    canvas.drawText(caption, overlayW / 2f, baseline, captionTextPaint)
                }

                // 3. Draw Watermark
                if (watermarkEnabled) {
                    canvas.drawText(wmLabel, overlayW * 0.04f, overlayH - overlayW * 0.05f, wmPaint)
                }

                return reusableBitmap
            }
        }

        val overlayEffect = OverlayEffect(listOf(dynamicOverlay))
        val editedMediaItem = EditedMediaItem.Builder(Media3Item.fromUri(videoUri))
            .setEffects(Effects(emptyList(), listOf(overlayEffect)))
            .build()

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    val ok = runCatching {
                        context.contentResolver.openOutputStream(videoUri, "wt")?.use { out ->
                            outFile.inputStream().use { it.copyTo(out) }
                        }
                        true
                    }.getOrDefault(false)
                    outFile.delete()
                    reusableBitmap.recycle()
                    onComplete(ok)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    outFile.delete()
                    reusableBitmap.recycle()
                    onComplete(false)
                }
            })
            .build()

        transformer.start(editedMediaItem, outFile.absolutePath)
    }
}
