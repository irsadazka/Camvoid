package com.example.camvoid.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import coil.compose.rememberAsyncImagePainter
import com.example.camvoid.camera.CleanUpSpot
import com.example.camvoid.camera.ImageProcessingUtils
import com.example.camvoid.camera.PhotoEditParams
import com.example.camvoid.data.MediaRepository
import com.example.camvoid.model.MediaItem
import com.example.camvoid.ui.theme.LiquidGlassCircleButton
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.LiquidGlassPill
import com.example.camvoid.ui.theme.liquidGlass
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class EditorTab(val label: String) {
    ADJUST("Adjust"),
    FILTERS("Filters"),
    CROP("Crop"),
    CLEAN_UP("Clean Up")
}

private enum class AdjustParam(val label: String, val min: Float, val max: Float) {
    BRIGHTNESS("Brightness", -0.6f, 0.6f),
    CONTRAST("Contrast", 0.5f, 1.8f),
    SATURATION("Saturation", 0f, 2.0f),
    SHARPNESS("Sharpness", 0f, 1.0f),
    HIGHLIGHTS("Highlights", -0.6f, 0.6f),
    SHADOWS("Shadows", -0.6f, 0.6f)
}

@Composable
fun GalleryAndEditorScreen(
    mediaItems: List<MediaItem>,
    mediaRepository: MediaRepository,
    onBackToCamera: () -> Unit,
    onMediaSaved: () -> Unit
) {
    var selectedItem by remember { mutableStateOf<MediaItem?>(mediaItems.firstOrNull()) }
    var showGrid by remember { mutableStateOf(mediaItems.isEmpty()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (showGrid || selectedItem == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiquidGlassCircleButton(onClick = onBackToCamera) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = Color.White)
                    }
                    LiquidGlassPill {
                        Text(
                            text = "Photos (${mediaItems.size})",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.size(44.dp))
                }

                if (mediaItems.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Belum ada foto atau video", color = Color.White.copy(alpha = 0.65f))
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(mediaItems, key = { "${it.isVideo}_${it.id}" }) { item ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedItem = item
                                        showGrid = false
                                    }
                            ) {
                                Image(
                                    painter = rememberAsyncImagePainter(item.uri),
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (item.isVideo) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayCircle,
                                        contentDescription = "Video",
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(28.dp)
                                    )
                                }
                                if (item.liveVideoUri != null) {
                                    Text(
                                        text = "LIVE",
                                        color = LiquidGlassColors.IosYellow,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                } else if (item.isSpatial) {
                                    Text(
                                        text = "3D",
                                        color = LiquidGlassColors.IosYellow,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val item = selectedItem!!
            if (item.isVideo) {
                VideoEditorView(
                    item = item,
                    mediaRepository = mediaRepository,
                    onOpenGrid = { showGrid = true },
                    onBackToCamera = onBackToCamera,
                    onVideoSaved = {
                        onMediaSaved()
                    }
                )
            } else {
                PhotoEditorView(
                    item = item,
                    mediaRepository = mediaRepository,
                    onOpenGrid = { showGrid = true },
                    onBackToCamera = onBackToCamera,
                    onPhotoSaved = {
                        onMediaSaved()
                    }
                )
            }
        }
    }
}

@Composable
private fun PhotoEditorView(
    item: MediaItem,
    mediaRepository: MediaRepository,
    onOpenGrid: () -> Unit,
    onBackToCamera: () -> Unit,
    onPhotoSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var sourceBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var editParams by remember(item.uri) { mutableStateOf(PhotoEditParams()) }
    var activeTab by remember { mutableStateOf(EditorTab.ADJUST) }
    var activeAdjust by remember { mutableStateOf(AdjustParam.BRIGHTNESS) }
    var isSaving by remember { mutableStateOf(false) }
    var playingLiveClip by remember { mutableStateOf(false) }
    var recognizedText by remember(item.uri) { mutableStateOf<String?>(null) }
    var previewW by remember { mutableFloatStateOf(1f) }
    var previewH by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(item.uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(item.uri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()?.let { bmp ->
                sourceBitmap = bmp
            }
        }
    }

    val livePlayer = remember(item.liveVideoUri) {
        item.liveVideoUri?.let { liveUri ->
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(Media3Item.fromUri(liveUri))
                volume = 0f
                prepare()
            }
        }
    }
    DisposableEffect(livePlayer) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_ENDED) {
                    playingLiveClip = false
                    livePlayer?.seekTo(0)
                }
            }
        }
        livePlayer?.addListener(listener)
        onDispose {
            livePlayer?.removeListener(listener)
            livePlayer?.release()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassCircleButton(onClick = onBackToCamera, size = 40.dp) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kamera", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                LiquidGlassPill(onClick = onOpenGrid, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("All Photos", color = Color.White, fontSize = 12.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.liveVideoUri != null) {
                    LiquidGlassPill(
                        isActive = playingLiveClip,
                        onClick = {
                            playingLiveClip = !playingLiveClip
                            if (playingLiveClip) {
                                livePlayer?.seekTo(0)
                                livePlayer?.playWhenReady = true
                            } else {
                                livePlayer?.pause()
                            }
                        },
                        padding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.MotionPhotosOn, null, tint = LiquidGlassColors.IosYellow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("LIVE", color = LiquidGlassColors.IosYellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Live Text (OCR) button
                LiquidGlassCircleButton(
                    onClick = {
                        val bmp = sourceBitmap ?: return@LiquidGlassCircleButton
                        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        recognizer.process(InputImage.fromBitmap(bmp, 0))
                            .addOnSuccessListener { result ->
                                recognizedText = result.text.trim().ifEmpty { "Tidak ada teks terdeteksi" }
                            }
                    },
                    size = 40.dp
                ) {
                    Icon(Icons.Rounded.TextFields, "Live Text", tint = LiquidGlassColors.IosYellow, modifier = Modifier.size(18.dp))
                }

                // Save Edited Photo
                LiquidGlassPill(
                    isActive = true,
                    onClick = {
                        val bmp = sourceBitmap ?: return@LiquidGlassPill
                        if (isSaving) return@LiquidGlassPill
                        isSaving = true
                        scope.launch {
                            val edited = withContext(Dispatchers.Default) {
                                ImageProcessingUtils.applyPhotoEdits(bmp, editParams)
                            }
                            val savedUri = mediaRepository.saveBitmapToGallery(
                                bitmap = edited,
                                displayName = "${mediaRepository.createTimestampName("EDIT")}.jpg"
                            )
                            edited.recycle()
                            isSaving = false
                            if (savedUri != null) {
                                Toast.makeText(context, "Foto hasil edit disimpan", Toast.LENGTH_SHORT).show()
                                onPhotoSaved()
                            }
                        }
                    },
                    padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LiquidGlassColors.IosYellow, strokeWidth = 2.dp)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Check, null, tint = LiquidGlassColors.IosYellow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Done", color = LiquidGlassColors.IosYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Photo Preview Canvas (with real-time ColorMatrix + Clean Up tap)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .onSizeChanged {
                    previewW = it.width.toFloat().coerceAtLeast(1f)
                    previewH = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(activeTab, editParams.cleanUpSpots, item.liveVideoUri) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (activeTab == EditorTab.CLEAN_UP) {
                                val spot = CleanUpSpot(
                                    xNorm = (offset.x / previewW).coerceIn(0f, 1f),
                                    yNorm = (offset.y / previewH).coerceIn(0f, 1f)
                                )
                                editParams = editParams.copy(cleanUpSpots = editParams.cleanUpSpots + spot)
                            }
                        },
                        onLongPress = {
                            if (livePlayer != null) {
                                playingLiveClip = true
                                livePlayer.seekTo(0)
                                livePlayer.playWhenReady = true
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (playingLiveClip && livePlayer != null) {
                AndroidView(
                    factory = { ctx ->
                        android.view.TextureView(ctx).also { tv ->
                            livePlayer.setVideoTextureView(tv)
                        }
                    },
                    onRelease = { tv ->
                        livePlayer.clearVideoTextureView(tv)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val bmp = sourceBitmap
                if (bmp != null) {
                    val composeColorFilter = remember(editParams) {
                        val cm = ImageProcessingUtils.buildEditColorMatrix(editParams)
                        ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(cm.array))
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.displayName,
                        colorFilter = composeColorFilter,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = LiquidGlassColors.IosYellow)
                }
            }

            if (activeTab == EditorTab.CLEAN_UP && editParams.cleanUpSpots.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    editParams.cleanUpSpots.forEach { s ->
                        drawCircle(
                            color = LiquidGlassColors.IosYellow.copy(alpha = 0.45f),
                            radius = 18.dp.toPx(),
                            center = Offset(s.xNorm * size.width, s.yNorm * size.height)
                        )
                    }
                }
            }

            if (recognizedText != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                        .liquidGlass(shape = RoundedCornerShape(18.dp), elevated = true)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = recognizedText ?: "",
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(recognizedText ?: ""))
                        Toast.makeText(context, "Teks disalin", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = LiquidGlassColors.IosYellow, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Liquid Glass Editor Controls Panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .liquidGlass(shape = RoundedCornerShape(26.dp), elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeTab) {
                EditorTab.ADJUST -> {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdjustParam.entries.forEach { p ->
                            val selected = activeAdjust == p
                            LiquidGlassPill(
                                isActive = selected,
                                onClick = { activeAdjust = p },
                                padding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(p.label, color = if (selected) LiquidGlassColors.IosYellow else Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    val currentVal = when (activeAdjust) {
                        AdjustParam.BRIGHTNESS -> editParams.brightness
                        AdjustParam.CONTRAST -> editParams.contrast
                        AdjustParam.SATURATION -> editParams.saturation
                        AdjustParam.SHARPNESS -> editParams.sharpness
                        AdjustParam.HIGHLIGHTS -> editParams.highlights
                        AdjustParam.SHADOWS -> editParams.shadows
                    }
                    Slider(
                        value = currentVal,
                        onValueChange = { v ->
                            editParams = when (activeAdjust) {
                                AdjustParam.BRIGHTNESS -> editParams.copy(brightness = v)
                                AdjustParam.CONTRAST -> editParams.copy(contrast = v)
                                AdjustParam.SATURATION -> editParams.copy(saturation = v)
                                AdjustParam.SHARPNESS -> editParams.copy(sharpness = v)
                                AdjustParam.HIGHLIGHTS -> editParams.copy(highlights = v)
                                AdjustParam.SHADOWS -> editParams.copy(shadows = v)
                            }
                        },
                        valueRange = activeAdjust.min..activeAdjust.max,
                        colors = SliderDefaults.colors(
                            thumbColor = LiquidGlassColors.IosYellow,
                            activeTrackColor = LiquidGlassColors.IosYellow
                        )
                    )
                }
                EditorTab.FILTERS -> {
                    val filters = listOf("Original", "Vivid", "Dramatic", "Mono", "Noir", "Warm", "Cool")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filters.forEach { f ->
                            val selected = editParams.filterName == f
                            LiquidGlassPill(
                                isActive = selected,
                                onClick = { editParams = editParams.copy(filterName = f) },
                                padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(f, color = if (selected) LiquidGlassColors.IosYellow else Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
                EditorTab.CROP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassPill(onClick = {
                            editParams = editParams.copy(rotationDegrees = (editParams.rotationDegrees + 90f) % 360f)
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Rotate90DegreesCw, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rotate 90°", color = Color.White, fontSize = 11.sp)
                            }
                        }
                        LiquidGlassPill(
                            isActive = editParams.cropRect == null,
                            onClick = { editParams = editParams.copy(cropRect = null) }
                        ) { Text("Full", color = Color.White, fontSize = 11.sp) }
                        LiquidGlassPill(
                            onClick = { editParams = editParams.copy(cropRect = RectF(0.1f, 0.1f, 0.9f, 0.9f)) }
                        ) { Text("1:1 Center", color = Color.White, fontSize = 11.sp) }
                        LiquidGlassPill(
                            onClick = { editParams = editParams.copy(cropRect = RectF(0f, 0.18f, 1f, 0.82f)) }
                        ) { Text("16:9", color = Color.White, fontSize = 11.sp) }
                    }
                }
                EditorTab.CLEAN_UP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ketuk objek pada foto untuk Clean Up (${editParams.cleanUpSpots.size})",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                        LiquidGlassPill(onClick = {
                            if (editParams.cleanUpSpots.isNotEmpty()) {
                                editParams = editParams.copy(cleanUpSpots = editParams.cleanUpSpots.dropLast(1))
                            }
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Undo, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Undo", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Tab Switcher Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                EditorTabItem(Icons.Rounded.Tune, EditorTab.ADJUST, activeTab == EditorTab.ADJUST) { activeTab = EditorTab.ADJUST }
                EditorTabItem(Icons.Rounded.FilterVintage, EditorTab.FILTERS, activeTab == EditorTab.FILTERS) { activeTab = EditorTab.FILTERS }
                EditorTabItem(Icons.Rounded.Crop, EditorTab.CROP, activeTab == EditorTab.CROP) { activeTab = EditorTab.CROP }
                EditorTabItem(Icons.Rounded.AutoFixHigh, EditorTab.CLEAN_UP, activeTab == EditorTab.CLEAN_UP) { activeTab = EditorTab.CLEAN_UP }
            }
        }
    }
}

@Composable
private fun EditorTabItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tab: EditorTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.label,
            tint = if (selected) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = tab.label,
            color = if (selected) LiquidGlassColors.IosYellow else Color.White.copy(alpha = 0.7f),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoEditorView(
    item: MediaItem,
    mediaRepository: MediaRepository,
    onOpenGrid: () -> Unit,
    onBackToCamera: () -> Unit,
    onVideoSaved: () -> Unit
) {
    val context = LocalContext.current
    val totalDurationMs = (item.durationMs.takeIf { it > 1000L } ?: 10000L).toFloat()
    var trimRange by remember(item.uri) { mutableStateOf(0f..totalDurationMs) }
    var playbackSpeed by remember(item.uri) { mutableFloatStateOf(1.0f) }
    var isExporting by remember { mutableStateOf(false) }

    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(Media3Item.fromUri(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    LaunchedEffect(playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed)
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassCircleButton(onClick = onBackToCamera, size = 40.dp) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kamera", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                LiquidGlassPill(onClick = onOpenGrid, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("All Photos", color = Color.White, fontSize = 12.sp)
                }
            }

            LiquidGlassPill(
                isActive = true,
                onClick = {
                    if (isExporting) return@LiquidGlassPill
                    isExporting = true
                    exportTrimmedVideo(
                        context = context,
                        sourceUri = item.uri,
                        startMs = trimRange.start.toLong(),
                        endMs = trimRange.endInclusive.toLong(),
                        mediaRepository = mediaRepository,
                        onDone = { success ->
                            isExporting = false
                            if (success) {
                                Toast.makeText(context, "Video trim berhasil disimpan", Toast.LENGTH_SHORT).show()
                                onVideoSaved()
                            } else {
                                Toast.makeText(context, "Gagal mengekspor video", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                },
                padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LiquidGlassColors.IosYellow, strokeWidth = 2.dp)
                } else {
                    Text("Export Trim", color = LiquidGlassColors.IosYellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .liquidGlass(shape = RoundedCornerShape(26.dp), elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = String.format(
                    Locale.US,
                    "Video Trim: %.1fs – %.1fs",
                    trimRange.start / 1000f,
                    trimRange.endInclusive / 1000f
                ),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            RangeSlider(
                value = trimRange,
                onValueChange = { trimRange = it },
                valueRange = 0f..totalDurationMs,
                colors = SliderDefaults.colors(
                    thumbColor = LiquidGlassColors.IosYellow,
                    activeTrackColor = LiquidGlassColors.IosYellow
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.SlowMotionVideo, null, tint = LiquidGlassColors.IosYellow, modifier = Modifier.size(18.dp))
                Text("Speed:", color = Color.White, fontSize = 12.sp)
                listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f).forEach { spd ->
                    val selected = playbackSpeed == spd
                    LiquidGlassPill(
                        isActive = selected,
                        onClick = { playbackSpeed = spd },
                        padding = PaddingValues(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${spd}x",
                            color = if (selected) LiquidGlassColors.IosYellow else Color.White,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun exportTrimmedVideo(
    context: Context,
    sourceUri: Uri,
    startMs: Long,
    endMs: Long,
    mediaRepository: MediaRepository,
    onDone: (Boolean) -> Unit
) {
    val outFile = File(context.cacheDir, "${mediaRepository.createTimestampName("TRIM")}.mp4")
    val clipping = Media3Item.ClippingConfiguration.Builder()
        .setStartPositionMs(startMs.coerceAtLeast(0L))
        .setEndPositionMs(endMs.coerceAtLeast(startMs + 300L))
        .build()

    val mediaItem = Media3Item.Builder()
        .setUri(sourceUri)
        .setClippingConfiguration(clipping)
        .build()

    val editedItem = EditedMediaItem.Builder(mediaItem).build()

    val transformer = Transformer.Builder(context)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                runCatching {
                    val values = mediaRepository.createVideoMediaStoreValues(outFile.name)
                    val destUri = context.contentResolver.insert(
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        values
                    )
                    if (destUri != null) {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            outFile.inputStream().use { it.copyTo(out) }
                        }
                    }
                    outFile.delete()
                }
                onDone(true)
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                outFile.delete()
                onDone(false)
            }
        })
        .build()

    transformer.start(editedItem, outFile.absolutePath)
}
