package com.example.camvoid

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.camvoid.camera.CameraViewModel
import com.example.camvoid.model.CameraMode
import com.example.camvoid.ui.camera.CameraScreen
import com.example.camvoid.ui.gallery.GalleryAndEditorScreen
import com.example.camvoid.ui.theme.CamvoidTheme
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.LiquidGlassPill

class MainActivity : ComponentActivity() {

    private val cameraViewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.action == "android.media.action.VIDEO_CAMERA") {
            cameraViewModel.setMode(CameraMode.VIDEO)
        }

        setContent {
            CamvoidTheme {
                val uiState by cameraViewModel.uiState.collectAsStateWithLifecycle()
                val galleryMedia by cameraViewModel.galleryMedia.collectAsStateWithLifecycle()
                var showGallery by remember { mutableStateOf(false) }

                val requiredPermissions = remember {
                    buildList {
                        add(Manifest.permission.CAMERA)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.READ_MEDIA_IMAGES)
                            add(Manifest.permission.READ_MEDIA_VIDEO)
                        } else {
                            add(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                    }.toTypedArray()
                }

                var hasCameraPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                    )
                }
                var hasAudioPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { result ->
                    hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                    hasAudioPermission = result[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    if (hasCameraPermission) {
                        cameraViewModel.refreshGallery()
                    }
                }

                LaunchedEffect(Unit) {
                    if (!hasCameraPermission) {
                        permissionLauncher.launch(requiredPermissions)
                    }
                }

                if (!hasCameraPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Camvoid membutuhkan izin Kamera & Mikrofon untuk mengambil foto dan video.",
                                color = Color.White,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            LiquidGlassPill(
                                isActive = true,
                                onClick = { permissionLauncher.launch(requiredPermissions) }
                            ) {
                                Text(
                                    text = "Izinkan Kamera",
                                    color = LiquidGlassColors.IosYellow,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                } else if (showGallery) {
                    GalleryAndEditorScreen(
                        mediaItems = galleryMedia,
                        mediaRepository = cameraViewModel.mediaRepository,
                        onBackToCamera = { showGallery = false },
                        onMediaSaved = { cameraViewModel.refreshGallery() }
                    )
                } else {
                    CameraScreen(
                        viewModel = cameraViewModel,
                        state = uiState,
                        hasAudioPermission = hasAudioPermission,
                        onOpenGallery = {
                            cameraViewModel.refreshGallery()
                            showGallery = true
                        }
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            cameraViewModel.uiState.value.volumeShutterEnabled
        ) {
            val hasAudio = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            cameraViewModel.onShutterClick(hasAudio)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "android.media.action.VIDEO_CAMERA") {
            cameraViewModel.setMode(CameraMode.VIDEO)
        }
    }
}
