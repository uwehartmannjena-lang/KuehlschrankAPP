package com.example.myapplication.data

import android.content.Context
import android.util.Log
import com.example.myapplication.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object LocalImageStorage {

    fun getProductImageDir(context: Context): File {
        return File(context.applicationContext.filesDir, "product_images").apply {
            if (!exists()) mkdirs()
        }
    }

    fun getProductImageFile(context: Context, barcode: String?, name: String): File {
        val dir = getProductImageDir(context)
        val cleanBarcode = barcode?.trim()?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } && it.length >= 8 }
        val fileName = if (cleanBarcode != null) {
            "img_bc_${cleanBarcode}.jpg"
        } else {
            val cleanNameKey = name.trim().lowercase(java.util.Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "_")
            val hash = (cleanNameKey.hashCode() and 0x7FFFFFFF).toString(16)
            val safeName = cleanNameKey.take(24).trimEnd('_')
            "img_${safeName}_${hash}.jpg"
        }
        return File(dir, fileName)
    }

    fun hasLocalImage(context: Context, barcode: String?, name: String): Boolean {
        val file = getProductImageFile(context, barcode, name)
        return file.exists() && file.length() > 0
    }

    fun getLocalImageUriIfPresent(context: Context, barcode: String?, name: String): String? {
        val file = getProductImageFile(context, barcode, name)
        return if (file.exists() && file.length() > 0) file.toURI().toString() else null
    }

    suspend fun saveImagePermanently(
        context: Context,
        imageUrl: String,
        barcode: String?,
        name: String
    ): String = withContext(Dispatchers.IO) {
        val cleanUrl = imageUrl.trim()
        if (cleanUrl.isBlank()) return@withContext ""
        if (cleanUrl.startsWith("file:/")) return@withContext cleanUrl

        val targetFile = getProductImageFile(context, barcode, name)
        if (targetFile.exists() && targetFile.length() > 0) {
            return@withContext targetFile.toURI().toString()
        }

        try {
            val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("User-Agent", OpenFoodFactsApi.USER_AGENT)
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (targetFile.exists() && targetFile.length() > 0) {
                    AppLogger.log(AppLogger.Level.INFO, AppLogger.Category.IMPORT, "Produktbild dauerhaft lokal gespeichert: ${targetFile.name}")
                    return@withContext targetFile.toURI().toString()
                }
            }
        } catch (e: Exception) {
            Log.w("LocalImageStorage", "Download für $cleanUrl fehlgeschlagen: ${e.message}")
        }
        cleanUrl
    }
}
