package com.example.camvoid.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.camvoid.model.AspectRatioMode
import com.example.camvoid.model.CameraMode
import com.example.camvoid.model.FlashMode
import com.example.camvoid.model.PhotographicStyle
import com.example.camvoid.model.TechSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cameraDataStore by preferencesDataStore(name = "camvoid_preserve_settings")

data class PersistedSettings(
    val preserveSettings: Boolean = true,
    val lastMode: CameraMode = CameraMode.PHOTO,
    val photographicStyle: PhotographicStyle = PhotographicStyle.STANDARD,
    val aspectRatio: AspectRatioMode = AspectRatioMode.RATIO_4_3,
    val flashMode: FlashMode = FlashMode.AUTO,
    val livePhotoEnabled: Boolean = true,
    val gridEnabled: Boolean = true,
    val levelEnabled: Boolean = true,
    val qrScannerEnabled: Boolean = false,
    val volumeShutterEnabled: Boolean = true,
    val exposureIndex: Int = 0,
    val portraitFStop: Float = 2.8f,
    val techSettings: TechSettings = TechSettings()
)

class CameraSettingsStore(private val context: Context) {

    private object Keys {
        val PRESERVE_SETTINGS = booleanPreferencesKey("preserve_settings")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val PHOTO_STYLE = stringPreferencesKey("photo_style")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val LIVE_PHOTO = booleanPreferencesKey("live_photo")
        val GRID_ENABLED = booleanPreferencesKey("grid_enabled")
        val LEVEL_ENABLED = booleanPreferencesKey("level_enabled")
        val QR_SCANNER = booleanPreferencesKey("qr_scanner")
        val VOLUME_SHUTTER = booleanPreferencesKey("volume_shutter")
        val EXPOSURE_INDEX = intPreferencesKey("exposure_index")
        val PORTRAIT_FSTOP = floatPreferencesKey("portrait_fstop")
        val SMART_HDR = booleanPreferencesKey("smart_hdr")
        val DEEP_FUSION = booleanPreferencesKey("deep_fusion")
        val PHOTONIC_ENGINE = booleanPreferencesKey("photonic_engine")
        val PRO_RAW = booleanPreferencesKey("pro_raw")
        val OIS_ENABLED = booleanPreferencesKey("ois_enabled")
        val SENSOR_SHIFT = booleanPreferencesKey("sensor_shift")
        val LIDAR_ASSIST = booleanPreferencesKey("lidar_assist")
    }

    val settingsFlow: Flow<PersistedSettings> = context.cameraDataStore.data.map { prefs ->
        val preserve = prefs[Keys.PRESERVE_SETTINGS] ?: true
        if (!preserve) {
            PersistedSettings(preserveSettings = false)
        } else {
            PersistedSettings(
                preserveSettings = true,
                lastMode = prefs[Keys.LAST_MODE]?.let { runCatching { CameraMode.valueOf(it) }.getOrNull() }
                    ?: CameraMode.PHOTO,
                photographicStyle = prefs[Keys.PHOTO_STYLE]?.let {
                    runCatching { PhotographicStyle.valueOf(it) }.getOrNull()
                } ?: PhotographicStyle.STANDARD,
                aspectRatio = prefs[Keys.ASPECT_RATIO]?.let {
                    runCatching { AspectRatioMode.valueOf(it) }.getOrNull()
                } ?: AspectRatioMode.RATIO_4_3,
                flashMode = prefs[Keys.FLASH_MODE]?.let {
                    runCatching { FlashMode.valueOf(it) }.getOrNull()
                } ?: FlashMode.AUTO,
                livePhotoEnabled = prefs[Keys.LIVE_PHOTO] ?: true,
                gridEnabled = prefs[Keys.GRID_ENABLED] ?: true,
                levelEnabled = prefs[Keys.LEVEL_ENABLED] ?: true,
                qrScannerEnabled = prefs[Keys.QR_SCANNER] ?: false,
                volumeShutterEnabled = prefs[Keys.VOLUME_SHUTTER] ?: true,
                exposureIndex = prefs[Keys.EXPOSURE_INDEX] ?: 0,
                portraitFStop = prefs[Keys.PORTRAIT_FSTOP] ?: 2.8f,
                techSettings = TechSettings(
                    smartHdr = prefs[Keys.SMART_HDR] ?: true,
                    deepFusion = prefs[Keys.DEEP_FUSION] ?: true,
                    photonicEngine = prefs[Keys.PHOTONIC_ENGINE] ?: true,
                    proRawEnabled = prefs[Keys.PRO_RAW] ?: false,
                    oisEnabled = prefs[Keys.OIS_ENABLED] ?: true,
                    sensorShiftEnabled = prefs[Keys.SENSOR_SHIFT] ?: true,
                    lidarAssist = prefs[Keys.LIDAR_ASSIST] ?: true
                )
            )
        }
    }

    suspend fun save(settings: PersistedSettings) {
        context.cameraDataStore.edit { prefs ->
            prefs[Keys.PRESERVE_SETTINGS] = settings.preserveSettings
            prefs[Keys.LAST_MODE] = settings.lastMode.name
            prefs[Keys.PHOTO_STYLE] = settings.photographicStyle.name
            prefs[Keys.ASPECT_RATIO] = settings.aspectRatio.name
            prefs[Keys.FLASH_MODE] = settings.flashMode.name
            prefs[Keys.LIVE_PHOTO] = settings.livePhotoEnabled
            prefs[Keys.GRID_ENABLED] = settings.gridEnabled
            prefs[Keys.LEVEL_ENABLED] = settings.levelEnabled
            prefs[Keys.QR_SCANNER] = settings.qrScannerEnabled
            prefs[Keys.VOLUME_SHUTTER] = settings.volumeShutterEnabled
            prefs[Keys.EXPOSURE_INDEX] = settings.exposureIndex
            prefs[Keys.PORTRAIT_FSTOP] = settings.portraitFStop
            prefs[Keys.SMART_HDR] = settings.techSettings.smartHdr
            prefs[Keys.DEEP_FUSION] = settings.techSettings.deepFusion
            prefs[Keys.PHOTONIC_ENGINE] = settings.techSettings.photonicEngine
            prefs[Keys.PRO_RAW] = settings.techSettings.proRawEnabled
            prefs[Keys.OIS_ENABLED] = settings.techSettings.oisEnabled
            prefs[Keys.SENSOR_SHIFT] = settings.techSettings.sensorShiftEnabled
            prefs[Keys.LIDAR_ASSIST] = settings.techSettings.lidarAssist
        }
    }
}
