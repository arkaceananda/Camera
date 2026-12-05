package com.arka.camera.ui

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

/**
 * Utility for saving captured Motion Photo containers (JPEG + embedded MP4) into the device's public Gallery.
 */
object GallerySaver {

    fun saveToGallery(context: Context, jpegBytes: ByteArray): Uri? {
        return try {
            val filename = "MOTION_${System.currentTimeMillis()}.jpg"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/MotionCamera")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return null

                resolver.openOutputStream(uri)?.use { stream ->
                    stream.write(jpegBytes)
                }

                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } else {
                val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val targetDir = File(picturesDir, "MotionCamera")
                if (!targetDir.exists()) targetDir.mkdirs()

                val file = File(targetDir, filename)
                FileOutputStream(file).use { stream ->
                    stream.write(jpegBytes)
                }

                val uriString = MediaStore.Images.Media.insertImage(
                    context.contentResolver,
                    file.absolutePath,
                    filename,
                    null,
                )

                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf("image/jpeg"),
                    null,
                )

                uriString?.let { Uri.parse(it) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
