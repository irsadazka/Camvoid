package com.example.camvoid.ui.camera

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camvoid.model.CameraUiState
import com.example.camvoid.model.TechSettings
import com.example.camvoid.ui.theme.LiquidGlassColors
import com.example.camvoid.ui.theme.liquidGlass

@Composable
fun TechSettingsSheet(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onUpdateTech: ((TechSettings) -> TechSettings) -> Unit,
    onSetPreserveSettings: (Boolean) -> Unit,
    onSetVolumeShutter: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .liquidGlass(shape = RoundedCornerShape(30.dp), elevated = true)
                .clickable(enabled = false) {}
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Teknologi & Pengaturan Kamera",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = Color.White)
                }
            }

            SectionHeader("Teknologi Komputasional & Stabilisasi")

            val hw = state.hardwareCapabilities
            val tech = state.techSettings

            TechToggleRow(
                title = "Smart HDR",
                subtitle = if (hw.supportsHdrExtension) "Didukung hardware + tone mapping" else "Tone mapping komputasional aktif",
                checked = tech.smartHdr,
                onCheckedChange = { v -> onUpdateTech { it.copy(smartHdr = v) } }
            )
            TechToggleRow(
                title = "Deep Fusion",
                subtitle = "Pemrosesan detail & tekstur mikro",
                checked = tech.deepFusion,
                onCheckedChange = { v -> onUpdateTech { it.copy(deepFusion = v) } }
            )
            TechToggleRow(
                title = "Photonic Engine",
                subtitle = "Peningkatan kualitas cahaya menengah–rendah",
                checked = tech.photonicEngine,
                onCheckedChange = { v -> onUpdateTech { it.copy(photonicEngine = v) } }
            )
            TechToggleRow(
                title = "ProRAW / RAW",
                subtitle = if (hw.supportsRaw) "Sensor mendukung RAW (DNG)" else "Mode RAW disimulasikan (perangkat non-RAW)",
                checked = tech.proRawEnabled,
                onCheckedChange = { v -> onUpdateTech { it.copy(proRawEnabled = v) } }
            )
            TechToggleRow(
                title = "Optical Image Stabilization (OIS)",
                subtitle = if (hw.supportsOis) "OIS hardware terdeteksi" else "Stabilisasi optik/elektronik",
                checked = tech.oisEnabled,
                onCheckedChange = { v -> onUpdateTech { it.copy(oisEnabled = v) } }
            )
            TechToggleRow(
                title = "Sensor-Shift Stabilization",
                subtitle = "Stabilisasi aktif saat merekam & memotret",
                checked = tech.sensorShiftEnabled,
                onCheckedChange = { v -> onUpdateTech { it.copy(sensorShiftEnabled = v) } }
            )
            TechToggleRow(
                title = "LiDAR / Depth Assist",
                subtitle = if (hw.hasDepthSensor) "Sensor depth hardware aktif" else "Estimasi kedalaman AI (ML Kit)",
                checked = tech.lidarAssist,
                onCheckedChange = { v -> onUpdateTech { it.copy(lidarAssist = v) } }
            )

            Spacer(Modifier.height(4.dp))
            SectionHeader("Fitur Tambahan")

            TechToggleRow(
                title = "Preserve Settings",
                subtitle = "Simpan mode, gaya foto, rasio & eksposur terakhir",
                checked = state.preserveSettings,
                onCheckedChange = onSetPreserveSettings
            )
            TechToggleRow(
                title = "Volume Button Shutter",
                subtitle = "Gunakan tombol Volume +/- untuk memotret atau merekam",
                checked = state.volumeShutterEnabled,
                onCheckedChange = onSetVolumeShutter
            )

            Text(
                text = "Info: Camvoid mendukung peluncuran cepat via Google Assistant / Voice (\"Open Camera\") & tombol shortcut kamera sistem.",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        color = LiquidGlassColors.IosYellow,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun TechToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = LiquidGlassColors.IosYellow,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
    }
}
