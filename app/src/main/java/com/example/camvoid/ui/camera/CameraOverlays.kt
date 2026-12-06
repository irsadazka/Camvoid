package com.example.camvoid.ui.camera

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import com.example.camvoid.camera.PoseReactionType
import kotlinx.coroutines.flow.SharedFlow
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camvoid.model.FocusPointUi
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.LiquidGlassPill
import com.example.camvoid.ui.theme.liquidGlass
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun GridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.28f)
        val stroke = 1.dp.toPx()
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f

        drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
        drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
        drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
        drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
    }
}

@Composable
fun LevelOverlay(
    rollDegrees: Float,
    modifier: Modifier = Modifier
) {
    val isLevel = abs(rollDegrees) < 1.6f
    val color = if (isLevel) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.72f)
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val halfLen = 58.dp.toPx()
        val gap = 16.dp.toPx()

        // Fixed reference ticks
        drawLine(
            color = Color.White.copy(alpha = 0.38f),
            start = Offset(center.x - halfLen - 12.dp.toPx(), center.y),
            end = Offset(center.x - halfLen - 2.dp.toPx(), center.y),
            strokeWidth = 1.5.dp.toPx()
        )
        drawLine(
            color = Color.White.copy(alpha = 0.38f),
            start = Offset(center.x + halfLen + 2.dp.toPx(), center.y),
            end = Offset(center.x + halfLen + 12.dp.toPx(), center.y),
            strokeWidth = 1.5.dp.toPx()
        )

        rotate(degrees = -rollDegrees.coerceIn(-35f, 35f), pivot = center) {
            if (isLevel) {
                drawLine(
                    color = color,
                    start = Offset(center.x - halfLen, center.y),
                    end = Offset(center.x + halfLen, center.y),
                    strokeWidth = 2.dp.toPx()
                )
            } else {
                drawLine(
                    color = color,
                    start = Offset(center.x - halfLen, center.y),
                    end = Offset(center.x - gap, center.y),
                    strokeWidth = 1.6.dp.toPx()
                )
                drawLine(
                    color = color,
                    start = Offset(center.x + gap, center.y),
                    end = Offset(center.x + halfLen, center.y),
                    strokeWidth = 1.6.dp.toPx()
                )
            }
        }
    }
}

@Composable
fun FocusReticleOverlay(
    focusPoint: FocusPointUi?,
    containerWidthPx: Float,
    containerHeightPx: Float,
    exposureIndex: Int,
    exposureRange: IntRange,
    onExposureChange: (Int) -> Unit
) {
    if (focusPoint == null || containerWidthPx <= 0f || containerHeightPx <= 0f) return
    val xPx = (focusPoint.xFraction * containerWidthPx).roundToInt()
    val yPx = (focusPoint.yFraction * containerHeightPx).roundToInt()

    val scale by animateFloatAsState(
        targetValue = if (focusPoint.isLocked) 1.0f else 0.92f,
        label = "focusScale"
    )

    val span = (exposureRange.last - exposureRange.first).coerceAtLeast(1).toFloat()
    val normExp = ((exposureIndex - exposureRange.first) / span).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx - 48, yPx - 48) }
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (focusPoint.isLocked) {
                LiquidGlassPill(
                    isActive = true,
                    padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = LiquidGlassColors.IosYellow,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "AE/AF LOCK",
                            color = LiquidGlassColors.IosYellow,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size((70 * scale).dp)
                        .border(1.5.dp, LiquidGlassColors.IosYellow, RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))

                // Interactive iPhone-style Vertical Sun Exposure Slider (smooth, never restarts mid-drag)
                val currentExpIndex by rememberUpdatedState(exposureIndex)
                var dragAccum by remember { mutableFloatStateOf(0f) }

                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .height(132.dp)
                        .pointerInput(exposureRange) {
                            detectVerticalDragGestures(
                                onDragStart = { dragAccum = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragAccum -= dragAmount
                                    val stepPx = 7f
                                    if (abs(dragAccum) >= stepPx) {
                                        val deltaSteps = (dragAccum / stepPx).toInt()
                                        dragAccum -= deltaSteps * stepPx
                                        onExposureChange((currentExpIndex + deltaSteps).coerceIn(exposureRange))
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    // Vertical track line
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(104.dp)
                            .background(LiquidGlassColors.IosYellow.copy(alpha = 0.6f), RoundedCornerShape(1.dp))
                    )
                    // Sun icon positioned along track
                    val offsetYDp = ((0.5f - normExp) * 84f).dp
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = "Exposure",
                        tint = LiquidGlassColors.IosYellow,
                        modifier = Modifier
                            .offset(y = offsetYDp)
                            .size(22.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .padding(2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PanoramaGuideOverlay(
    isCapturing: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .liquidGlass(shape = RoundedCornerShape(18.dp), elevated = true)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isCapturing) "Gerakkan kamera perlahan ke kanan..." else "Tekan shutter untuk mulai Panorama",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (isCapturing) progress else 0.04f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = LiquidGlassColors.IosYellow,
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
fun CountdownOverlay(secondsRemaining: Int) {
    AnimatedVisibility(
        visible = secondsRemaining > 0,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .liquidGlass(shape = RoundedCornerShape(36.dp), elevated = true),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = secondsRemaining.toString(),
                    color = LiquidGlassColors.IosYellow,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun QrAndLiveTextBanner(
    qrText: String?,
    liveText: String?,
    onShowCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!qrText.isNullOrBlank()) {
            val isUrl = qrText.startsWith("http://") || qrText.startsWith("https://")
            Row(
                modifier = Modifier
                    .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true, isActive = true)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    tint = LiquidGlassColors.IosYellow,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = qrText,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(qrText))
                        onShowCopied("QR disalin")
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
                if (isUrl) {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(qrText)))
                            }
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Rounded.OpenInNew,
                            null,
                            tint = LiquidGlassColors.IosYellow,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (!liveText.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .liquidGlass(shape = RoundedCornerShape(22.dp), elevated = true)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.TextFields,
                    contentDescription = null,
                    tint = LiquidGlassColors.IosYellow,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = liveText.replace("\n", " "),
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(liveText))
                        onShowCopied("Live Text disalin")
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

private data class FlyingEmojiParticle(
    val id: Long,
    val emoji: String,
    val startXFraction: Float,
    val swayAmplitudeDp: Float,
    val speedFactor: Float,
    val scale: Float,
    val createdAtNanos: Long
)

@Composable
fun FloatingEmojiReactionsOverlay(
    reactionEvents: SharedFlow<PoseReactionType>,
    modifier: Modifier = Modifier
) {
    val particles = remember { mutableStateListOf<FlyingEmojiParticle>() }
    var frameTimeNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reactionEvents) {
        reactionEvents.collect { reaction ->
            val now = System.nanoTime()
            repeat(9) { idx ->
                particles.add(
                    FlyingEmojiParticle(
                        id = now + idx,
                        emoji = reaction.emoji,
                        startXFraction = 0.15f + Random.nextFloat() * 0.70f,
                        swayAmplitudeDp = 16f + Random.nextFloat() * 24f,
                        speedFactor = 0.85f + Random.nextFloat() * 0.45f,
                        scale = 0.85f + Random.nextFloat() * 0.65f,
                        createdAtNanos = now + idx * 75_000_000L
                    )
                )
            }
        }
    }

    LaunchedEffect(particles.isNotEmpty()) {
        while (particles.isNotEmpty()) {
            withFrameNanos { nanos ->
                frameTimeNanos = nanos
                val sysNow = System.nanoTime()
                particles.removeAll { (sysNow - it.createdAtNanos) > 2_400_000_000L }
            }
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val now = System.nanoTime()
        // trigger recomposition via frameTimeNanos
        val _tick = frameTimeNanos

        particles.forEach { p ->
            val elapsedSec = ((now - p.createdAtNanos).coerceAtLeast(0L) / 1_000_000_000f) * p.speedFactor
            val progress = (elapsedSec / 2.2f).coerceIn(0f, 1f)
            if (now >= p.createdAtNanos && progress < 1f) {
                val xPx = p.startXFraction * wPx + sin(progress * 6.5f) * p.swayAmplitudeDp * 2.5f
                val yPx = hPx * (0.82f - progress * 0.72f)
                val alpha = when {
                    progress < 0.15f -> progress / 0.15f
                    progress > 0.75f -> (1f - progress) / 0.25f
                    else -> 1f
                }.coerceIn(0f, 1f)

                Text(
                    text = p.emoji,
                    fontSize = 34.sp,
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .scale(p.scale)
                        .alpha(alpha)
                )
            }
        }
    }
}

@Composable
fun SnapchatCaptionOverlay(
    caption: String,
    yFraction: Float,
    containerHeightPx: Float,
    onYFractionChange: (Float) -> Unit,
    onTapToEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (caption.isBlank() || containerHeightPx <= 0f) return
    val currentY by rememberUpdatedState(yFraction)
    val yPx = (yFraction.coerceIn(0.15f, 0.85f) * containerHeightPx).roundToInt() - 32

    Box(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(0, yPx) }
            .background(Color.Black.copy(alpha = 0.58f))
            .pointerInput(containerHeightPx) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = dragAmount / containerHeightPx
                    onYFractionChange((currentY + delta).coerceIn(0.15f, 0.85f))
                }
            }
            .clickable { onTapToEdit() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = caption,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun WatermarkPreviewOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    val model = android.os.Build.MODEL ?: "Camvoid"
    Text(
        text = "CAMVOID  |  $model",
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 16.dp, bottom = 14.dp)
    )
}

@Composable
fun SnapchatCaptionDialog(
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { androidx.compose.runtime.mutableStateOf(initialText) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .liquidGlass(shape = RoundedCornerShape(26.dp), elevated = true)
                .clickable(enabled = false) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Caption Teks (Snapchat Style)",
                color = LiquidGlassColors.IosYellow,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Tulis caption...", color = Color.White.copy(alpha = 0.5f)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = LiquidGlassColors.IosYellow,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassPill(onClick = { onConfirm("") }) {
                    Text("Hapus", color = Color.White, fontSize = 12.sp)
                }
                Spacer(Modifier.width(10.dp))
                LiquidGlassPill(isActive = true, onClick = { onConfirm(text.trim()) }) {
                    Text("Pasang", color = LiquidGlassColors.IosYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
