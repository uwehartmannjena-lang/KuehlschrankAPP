// FIX: Bon-Erkennung um Summen-Check, Markt-/Rabatt-/Pfand-Logik, Non-Food-Filter, Fuzzy-Matching, Qualitäts-Check, Bon-Duplikat-Schutz, Vertrauens-Ampel mit Rohzeile/Crop und Abbrechen-fähigen Phasen-Fortschritt erweitert.
package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object CameraHelper {
    private const val TAG = "CameraHelper"

    data class QualityResult(
        val isGood: Boolean,
        val message: String
    )

    fun checkImageQuality(bitmap: Bitmap?): QualityResult {
        if (bitmap == null) return QualityResult(false, "Kein Bild vorhanden")
        try {
            val width = bitmap.width
            val height = bitmap.height
            if (width < 300 || height < 300) {
                return QualityResult(false, "Bildauflösung zu gering. Bitte näher fotografieren.")
            }
            var totalBrightness = 0L
            var sampleCount = 0
            var minPixel = 255
            var maxPixel = 0

            for (y in 0 until height step maxOf(1, height / 20)) {
                for (x in 0 until width step maxOf(1, width / 20)) {
                    val pixel = bitmap.getPixel(x, y)
                    val r = (pixel shr 16) and 0xff
                    val g = (pixel shr 8) and 0xff
                    val b = pixel and 0xff
                    val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
                    totalBrightness += lum
                    minPixel = minOf(minPixel, lum)
                    maxPixel = maxOf(maxPixel, lum)
                    sampleCount++
                }
            }

            val avgBrightness = if (sampleCount > 0) totalBrightness / sampleCount else 128
            val contrast = maxPixel - minPixel

            if (avgBrightness < 45) {
                return QualityResult(false, "Das Foto ist zu dunkel. Bitte bei besserem Licht fotografieren.")
            }
            if (contrast < 30) {
                return QualityResult(false, "Zu geringer Kontrast. Bitte Reflexionen oder Schatten vermeiden.")
            }
            return QualityResult(true, "Bildqualität gut")
        } catch (e: Exception) {
            return QualityResult(true, "Qualitätsprüfung übersprungen")
        }
    }

    fun downscaleBitmap(uri: Uri, context: Context, maxDimension: Int = 1920): Bitmap? {
        return try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
            val width = options.outWidth
            val height = options.outHeight
            var inSampleSize = 1
            if (width > maxDimension || height > maxDimension) {
                val halfWidth = width / 2
                val halfHeight = height / 2
                while ((halfWidth / inSampleSize) >= maxDimension || (halfHeight / inSampleSize) >= maxDimension) {
                    inSampleSize *= 2
                }
            }
            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOptions)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fehler beim Downscaling des Bildes", e)
            null
        }
    }

    fun createTempPictureUri(context: Context): Uri {
        val imagesFolder = File(context.filesDir, "images")
        if (!imagesFolder.exists()) {
            imagesFolder.mkdirs()
        }
        val tempFile = File(imagesFolder, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
    }

    fun copyImageToLocalStorage(context: Context, sourceUri: Uri): Uri? {
        return try {
            val imagesFolder = File(context.filesDir, "images")
            if (!imagesFolder.exists()) imagesFolder.mkdirs()
            val destFile = File(imagesFolder, "product_${System.currentTimeMillis()}.jpg")

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        } catch (e: Exception) {
            Log.e(TAG, "Fehler beim Speichern des Bildes", e)
            null
        }
    }

    fun deleteLocalImage(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val file = uri.path?.let { File(it) }
                file != null && file.exists() && file.delete()
            } else if (uri.scheme == "content" && uri.authority == "${context.packageName}.fileprovider") {
                val pathSegment = uri.lastPathSegment
                val imagesFolder = File(context.filesDir, "images")
                val targetFile = File(imagesFolder, pathSegment ?: "")
                if (targetFile.exists()) {
                    targetFile.delete()
                } else {
                    val fileInCache = File(context.cacheDir, pathSegment ?: "")
                    if (fileInCache.exists()) fileInCache.delete() else false
                }
            } else {
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fehler beim Löschen des lokalen Bildes", e)
            false
        }
    }
}
