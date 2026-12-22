// FIX: Zwei-Pass-Dekodierung, OOM-Sicherheit, Skalierung vor EXIF-Rotation und try/finally für OCR-Kopie optimiert.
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
    private const val MAX_HEIGHT = 4800

    fun prepareBitmapFromUri(context: Context, uri: Uri): Pair<Bitmap, Bitmap>? {
        var inputStream: InputStream? = null
        var inputStream2: InputStream? = null
        var rawBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        var rotatedBitmap: Bitmap? = null
        var ocrBitmap: Bitmap? = null
        try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            inputStream = context.contentResolver.openInputStream(uri) ?: return null
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream.close()
            inputStream = null

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                return null
            }

            options.inSampleSize = calculateInSampleSize(options, MAX_WIDTH, MAX_HEIGHT)
            options.inJustDecodeBounds = false

            inputStream2 = context.contentResolver.openInputStream(uri) ?: return null
            rawBitmap = BitmapFactory.decodeStream(inputStream2, null, options) ?: return null
            inputStream2.close()
            inputStream2 = null

            // 1. Erst skalieren
            scaledBitmap = scaleProportionally(rawBitmap, MAX_WIDTH)
            if (scaledBitmap !== rawBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
            rawBitmap = null

            // 2. Dann EXIF rotieren
            val orientation = getExifOrientation(context, uri)
            rotatedBitmap = rotateBitmap(scaledBitmap, orientation)
            if (rotatedBitmap !== scaledBitmap && scaledBitmap != null && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
            scaledBitmap = null

            // 3. OCR Copy erzeugen mit try/finally Schutz
            try {
                ocrBitmap = createThermalPaperOcrCopy(rotatedBitmap)
                return Pair(rotatedBitmap, ocrBitmap)
            } catch (t: Throwable) {
                if (rotatedBitmap != null && !rotatedBitmap.isRecycled) {
                    rotatedBitmap.recycle()
                }
                if (ocrBitmap != null && !ocrBitmap.isRecycled) {
                    ocrBitmap.recycle()
                }
                throw t
            }
        } catch (oom: OutOfMemoryError) {
            System.gc()
            if (rawBitmap != null && !rawBitmap.isRecycled) rawBitmap.recycle()
            if (scaledBitmap != null && !scaledBitmap.isRecycled) scaledBitmap.recycle()
            if (rotatedBitmap != null && !rotatedBitmap.isRecycled) rotatedBitmap.recycle()
            if (ocrBitmap != null && !ocrBitmap.isRecycled) ocrBitmap.recycle()
            return null
        } catch (e: Exception) {
            e.printStackTrace()
            if (rawBitmap != null && !rawBitmap.isRecycled) rawBitmap.recycle()
            if (scaledBitmap != null && !scaledBitmap.isRecycled) scaledBitmap.recycle()
            if (rotatedBitmap != null && !rotatedBitmap.isRecycled) rotatedBitmap.recycle()
            if (ocrBitmap != null && !ocrBitmap.isRecycled) ocrBitmap.recycle()
            return null
        } finally {
            try { inputStream?.close() } catch (_: Exception) {}
            try { inputStream2?.close() } catch (_: Exception) {}
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val (height: Int, width: Int) = options.run { outHeight to outWidth }
        var inSampleSize = 1
        // FIX: Bedingung von && auf || umgestellt, damit auch extrem lange Kassenbons zuverlässig herunterskaliert werden.
        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight || (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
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
        return try {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.postRotate(90f)
                    matrix.postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.postRotate(270f)
                    matrix.postScale(-1f, 1f)
                }
                else -> return bitmap
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (oom: OutOfMemoryError) {
            System.gc()
            bitmap
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun scaleProportionally(bitmap: Bitmap, maxWidth: Int): Bitmap {
        return try {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= maxWidth) return bitmap
            val aspectRatio = height.toFloat() / width.toFloat()
            val targetWidth = maxWidth
            val targetHeight = (targetWidth * aspectRatio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        } catch (oom: OutOfMemoryError) {
            System.gc()
            bitmap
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
        // FIX: Kontraschonende Vorverarbeitung ohne aggressive Aufhellung oder Binarisierung, um Ziffern (z.B. 2,95 oder 1,66) nicht zu verfälschen
        val scale = 1.12f
        val translate = 4f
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
