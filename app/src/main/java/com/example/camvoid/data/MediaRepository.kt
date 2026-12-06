package com.example.camvoid.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.net.toUri
import com.example.camvoid.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaRepository(private val context: Context) {

    private val livePhotoDir: File
        get() = File(context.filesDir, "live_photos").apply { if (!exists()) mkdirs() }

    private val spatialMarkerDir: File
        get() = File(context.filesDir, "spatial_markers").apply { if (!exists()) mkdirs() }

    fun createTimestampName(prefix: String = "IMG"): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
        return "${prefix}_${fmt.format(Date())}"
    }

    fun getLivePhotoClipFile(photoDisplayName: String): File {
        val cleanName = photoDisplayName.substringBeforeLast(".")
        return File(livePhotoDir, "$cleanName.mp4")
    }

    fun markAsSpatial(displayName: String) {
        val cleanName = displayName.substringBeforeLast(".")
        File(spatialMarkerDir, "$cleanName.spatial").writeText("1")
    }

    fun isMarkedSpatial(displayName: String): Boolean {
        val cleanName = displayName.substringBeforeLast(".")
        return File(spatialMarkerDir, "$cleanName.spatial").exists()
    }

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        displayName: String = "${createTimestampName("IMG")}.jpg",
        isSpatial: Boolean = false
    ): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Camvoid")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        try {
            resolver.openOutputStream(uri)?.use { out: OutputStream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 98, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            if (isSpatial) {
                markAsSpatial(displayName)
            }
            uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun attachMotionPhotoToGalleryImage(
        imageUri: Uri,
        mp4File: File
    ): Boolean = withContext(Dispatchers.IO) {
        if (!mp4File.exists() || mp4File.length() <= 0L) return@withContext false
        runCatching {
            val jpegBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: return@withContext false
            if (jpegBytes.size < 4 || jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) {
                return@withContext false
            }
            val mp4Bytes = mp4File.readBytes()
            val mp4Len = mp4Bytes.size

            val xmpXml = """
                <x:xmpmeta xmlns:x="adobe:ns:meta/">
                  <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                    <rdf:Description rdf:about=""
                      xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                      xmlns:Container="http://ns.google.com/photos/1.0/container/"
                      xmlns:Item="http://ns.google.com/photos/1.0/container/item/"
                      GCamera:MotionPhoto="1"
                      GCamera:MotionPhotoVersion="1"
                      GCamera:MotionPhotoPresentationTimestampUs="0"
                      GCamera:MicroVideo="1"
                      GCamera:MicroVideoVersion="1"
                      GCamera:MicroVideoOffset="$mp4Len"
                      GCamera:MicroVideoPresentationTimestampUs="0">
                      <Container:Directory>
                        <rdf:Seq>
                          <rdf:li rdf:parseType="Resource">
                            <Container:Item
                              Item:Semantic="Primary"
                              Item:Mime="image/jpeg"/>
                          </rdf:li>
                          <rdf:li rdf:parseType="Resource">
                            <Container:Item
                              Item:Semantic="MotionPhoto"
                              Item:Mime="video/mp4"
                              Item:Length="$mp4Len"/>
                          </rdf:li>
                        </rdf:Seq>
                      </Container:Directory>
                    </rdf:Description>
                  </rdf:RDF>
                </x:xmpmeta>
            """.trimIndent()

            val headerBytes = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.UTF_8)
            val xmlBytes = xmpXml.toByteArray(Charsets.UTF_8)
            val app1PayloadSize = headerBytes.size + xmlBytes.size
            val app1LengthField = app1PayloadSize + 2
            if (app1LengthField > 65535) return@withContext false

            context.contentResolver.openOutputStream(imageUri, "wt")?.use { out ->
                // 1. JPEG SOI marker
                out.write(0xFF)
                out.write(0xD8)
                // 2. APP1 XMP segment
                out.write(0xFF)
                out.write(0xE1)
                out.write((app1LengthField ushr 8) and 0xFF)
                out.write(app1LengthField and 0xFF)
                out.write(headerBytes)
                out.write(xmlBytes)
                // 3. Rest of JPEG
                out.write(jpegBytes, 2, jpegBytes.size - 2)
                // 4. Appended MP4 motion clip
                out.write(mp4Bytes)
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    fun createImageMediaStoreValues(displayName: String): ContentValues {
        return ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Camvoid")
            }
        }
    }

    fun createVideoMediaStoreValues(displayName: String): ContentValues {
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Camvoid")
            }
        }
    }

    suspend fun loadRecentMedia(limit: Int = 60): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val resolver: ContentResolver = context.contentResolver

        // Query Images
        val imgProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        runCatching {
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imgProjection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "IMG_$id.jpg"
                    val dateAdded = cursor.getLong(dateCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    val liveFile = getLivePhotoClipFile(name)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = name,
                            isVideo = false,
                            dateAddedSec = dateAdded,
                            liveVideoUri = if (liveFile.exists()) liveFile.toUri() else null,
                            isSpatial = isMarkedSpatial(name)
                        )
                    )
                    count++
                }
            }
        }

        // Query Videos
        val vidProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION
        )
        runCatching {
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                vidProjection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "VID_$id.mp4"
                    val dateAdded = cursor.getLong(dateCol)
                    val duration = cursor.getLong(durCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = uri,
                            displayName = name,
                            isVideo = true,
                            dateAddedSec = dateAdded,
                            durationMs = duration,
                            isSpatial = isMarkedSpatial(name)
                        )
                    )
                    count++
                }
            }
        }

        items.sortedByDescending { it.dateAddedSec }.take(limit)
    }
}
