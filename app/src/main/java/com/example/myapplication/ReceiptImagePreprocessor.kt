// FIX: Bild-Vorverarbeitung (EXIF-Rotation, proportionale Skalierung, Kontrast-/Graustufen-Optimierung) vor ML-Kit-OCR ergänzt.
package com.example.myapplication

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.InputStream

object ReceiptImagePreprocessor {

    private const val MAX_WIDTH = 1600

    /**
     * Bereitet ein Bild von einer URI für die OCR-Verarbeitung und UI-Vorschau vor:
     * 1. Korrigiert die EXIF-Rotation für korrekte Ausrichtung.
     * 2. Skaliert proportional auf max. 1600px Breite (OOM-Schutz & Performance).
     * 3. Erzeugt ZWEI Bitmaps:
     *    - UI-Bitmap (korrekt gedreht & skaliert) für die Vorschau.
     *    - OCR-Bitmap (mit Thermopapier-Filter: Graustufen + Kontrast/Helligkeit) für präzisere Texterkennung.
     */
    fun prepareBitmapFromUri(context: Context, uri: Uri): Pair<Bitmap, Bitmap>? {
        var inputStream: InputStream? = null
        try {
            inputStream = context.contentResolver.openInputStream(uri) ?: return null
            val rawBitmap = BitmapFactory.decodeStream(inputStream) ?: return null

            val orientation = getExifOrientation(context, uri)
            val rotatedBitmap = rotateBitmap(rawBitmap, orientation)
            if (rotatedBitmap !== rawBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }

            val scaledBitmap = scaleProportionally(rotatedBitmap, MAX_WIDTH)
            if (scaledBitmap !== rotatedBitmap && !rotatedBitmap.isRecycled) {
                rotatedBitmap.recycle()
            }

            val ocrBitmap = createThermalPaperOcrCopy(scaledBitmap)

            return Pair(scaledBitmap, ocrBitmap)
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        } finally {
            try { inputStream?.close() } catch (_: Exception) {}
        }
    }

    private fun getExifOrientation(context: Context, uri: Uri): Int {
        var inputStream: InputStream? = null
        return try {
            inputStream = context.contentResolver.openInputStream(uri)
            if (inputStream != null) {
                val exif = ExifInterface(inputStream)
                exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } else {
                ExifInterface.ORIENTATION_NORMAL
            }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        } finally {
            try { inputStream?.close() } catch (_: Exception) {}
        }
    }

    fun rotateBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun scaleProportionally(bitmap: Bitmap, maxWidth: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxWidth) return bitmap
        val aspectRatio = height.toFloat() / width.toFloat()
        val targetWidth = maxWidth
        val targetHeight = (targetWidth * aspectRatio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun createThermalPaperOcrCopy(src: Bitmap): Bitmap {
        val width = src.width
        val height = src.height
        val dest = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dest)

        val colorMatrix = ColorMatrix().apply {
            setSaturation(0f)
        }
        val scale = 1.35f
        val translate = 25f
        val contrastMatrix = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))
        colorMatrix.postConcat(contrastMatrix)

        val paint = android.graphics.Paint().apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return dest
    }
}
