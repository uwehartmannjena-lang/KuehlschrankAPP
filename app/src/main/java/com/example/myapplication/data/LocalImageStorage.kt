package com.example.myapplication.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import com.example.myapplication.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object LocalImageStorage {

    // FIX: Maximalgröße pro Bild (5 MB) und Gesamtlimit für den Produktbild-Ordner (50 MB)
    private const val MAX_SINGLE_IMAGE_BYTES = 5L * 1024L * 1024L
    private const val MAX_TOTAL_STORAGE_BYTES = 50L * 1024L * 1024L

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

    // FIX: Temporär schreiben, Bild & Größe prüfen, Gesamt-Speicher begrenzen, atomar austauschen und gezieltes Ersetzen bei Refresh unterstützen
    suspend fun saveImagePermanently(
        context: Context,
        imageUrl: String,
        barcode: String?,
        name: String,
        forceReplace: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val cleanUrl = imageUrl.trim()
        if (cleanUrl.isBlank()) return@withContext ""
        if (cleanUrl.startsWith("file:/")) return@withContext cleanUrl

        val targetFile = getProductImageFile(context, barcode, name)
        if (!forceReplace && targetFile.exists() && targetFile.length() > 0) {
            return@withContext targetFile.toURI().toString()
        }

        val parentDir = targetFile.parentFile ?: getProductImageDir(context)
        val tempFile = File(parentDir, "${targetFile.name}.${System.nanoTime()}.tmp")
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 6000
                requestMethod = "GET"
                setRequestProperty("User-Agent", OpenFoodFactsApi.USER_AGENT)
            }
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val declaredLength = conn.contentLengthLong
                if (declaredLength > MAX_SINGLE_IMAGE_BYTES) {
                    Log.w("LocalImageStorage", "Bild zu groß ($declaredLength Bytes) für $cleanUrl")
                    return@withContext cleanUrl
                }

                var totalBytes = 0L
                var exceededLimit = false
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > MAX_SINGLE_IMAGE_BYTES) {
                                exceededLimit = true
                                break
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                if (exceededLimit || totalBytes <= 0L || !isValidImageFile(tempFile)) {
                    tempFile.delete()
                    Log.w("LocalImageStorage", "Ungültiges oder zu großes Bild verworfen: $cleanUrl")
                    return@withContext cleanUrl
                }

                if (replaceFileAtomically(tempFile, targetFile)) {
                    enforceStorageLimit(parentDir, protectedFile = targetFile)
                    AppLogger.log(
                        AppLogger.Level.INFO,
                        AppLogger.Category.IMPORT,
                        "Produktbild dauerhaft lokal gespeichert: ${targetFile.name} ($totalBytes Bytes)"
                    )
                    return@withContext targetFile.toURI().toString()
                }
            }
        } catch (e: Exception) {
            Log.w("LocalImageStorage", "Download für $cleanUrl fehlgeschlagen: ${e.message}")
        } finally {
            conn?.disconnect()
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
        cleanUrl
    }

    // FIX: Validiert das heruntergeladene Bild per BitmapFactory-Bounds ohne vollen Speicherverbrauch
    private fun isValidImageFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth > 0 && opts.outHeight > 0
    }

    // FIX: Atomarer Dateiaustausch ohne Verlust des Altbilds bei Fehlschlag (Backup & Rollback)
    internal fun replaceFileAtomically(source: File, target: File): Boolean {
        if (!source.exists() || source.length() <= 0L) return false
        return try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
            true
        } catch (_: AtomicMoveNotSupportedException) {
            try {
                Files.move(
                    source.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
                true
            } catch (_: Exception) {
                replaceWithBackupRollback(source, target)
            }
        } catch (e: Exception) {
            Log.w("LocalImageStorage", "Atomarer Austausch fehlgeschlagen: ${e.message}")
            false
        }
    }

    // FIX: Sichert das bestehende Zielbild vor dem Austausch und stellt es bei Fehler vollständig wieder her
    private fun replaceWithBackupRollback(source: File, target: File): Boolean {
        val parent = target.parentFile ?: return source.renameTo(target)
        val backup = File(parent, "${target.name}.${System.nanoTime()}.bak")
        val hadExisting = target.exists()
        if (hadExisting) {
            if (!target.renameTo(backup)) {
                Log.w("LocalImageStorage", "Backup des Altbilds fehlgeschlagen – Altbild bleibt unverändert erhalten.")
                return false
            }
        }
        return if (source.renameTo(target)) {
            if (backup.exists()) backup.delete()
            true
        } else {
            if (hadExisting && backup.exists() && !target.exists()) {
                backup.renameTo(target)
            }
            Log.w("LocalImageStorage", "Austausch fehlgeschlagen – Altbild wurde wiederhergestellt.")
            false
        }
    }

    // FIX: Begrenzt die Gesamtgröße des Bildordners durch Entfernen der ältesten Dateien (LRU)
    private fun enforceStorageLimit(dir: File, protectedFile: File) {
        val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
        var totalSize = files.sumOf { it.length() }
        if (totalSize <= MAX_TOTAL_STORAGE_BYTES) return

        val candidates = files
            .filter { it.absolutePath != protectedFile.absolutePath }
            .sortedBy { it.lastModified() }

        for (file in candidates) {
            if (totalSize <= MAX_TOTAL_STORAGE_BYTES) break
            val size = file.length()
            if (file.delete()) {
                totalSize -= size
            }
        }
    }
}
