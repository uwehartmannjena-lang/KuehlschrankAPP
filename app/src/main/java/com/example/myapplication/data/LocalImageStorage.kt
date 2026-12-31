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

    // FIX: Gibt bei fehlgeschlagenem/unvollständigem Download null zurück (niemals die rohe Netz-URL), prüft Content-Length & Bild-Header vor atomarem Tausch
    suspend fun saveImagePermanently(
        context: Context,
        imageUrl: String,
        barcode: String?,
        name: String,
        forceReplace: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        val cleanUrl = imageUrl.trim()
        if (cleanUrl.isBlank()) return@withContext null
        if (cleanUrl.startsWith("file:/")) {
            return@withContext try {
                val localFile = File(java.net.URI(cleanUrl))
                if (localFile.exists() && localFile.length() > 0L) cleanUrl else null
            } catch (_: Exception) {
                null
            }
        }

        val targetFile = getProductImageFile(context, barcode, name)
        if (!forceReplace && targetFile.exists() && targetFile.length() > 0L) {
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
                if (declaredLength == 0L || declaredLength > MAX_SINGLE_IMAGE_BYTES) {
                    logWarn("Ungültige Content-Length ($declaredLength Bytes) für $cleanUrl")
                    return@withContext null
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

                // FIX: Unvollständige Downloads (tatsächliche Bytes != Content-Length) sauber verwerfen
                if (exceededLimit || !isDownloadLengthValid(declaredLength, totalBytes, MAX_SINGLE_IMAGE_BYTES)) {
                    tempFile.delete()
                    logWarn("Unvollständiger oder zu großer Download verworfen ($totalBytes/$declaredLength Bytes): $cleanUrl")
                    return@withContext null
                }

                // FIX: Bild-Header (Magic Bytes) UND Bitmap-Bounds vor dem atomaren Ersetzen prüfen
                if (!hasValidImageHeader(tempFile) || !isValidImageFile(tempFile)) {
                    tempFile.delete()
                    logWarn("Ungültiger Bild-Header oder defektes Bild verworfen: $cleanUrl")
                    return@withContext null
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
            logWarn("Download für $cleanUrl fehlgeschlagen: ${e.message}")
        } finally {
            conn?.disconnect()
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
        null
    }

    // FIX: JVM-Unit-Test-sicheres Logging (fängt fehlenden android.util.Log-Stub sauber ab)
    private fun logWarn(message: String) {
        try {
            Log.w("LocalImageStorage", message)
        } catch (_: RuntimeException) {
        }
    }

    // FIX: Prüft deklarierte Content-Length gegen tatsächlich empfangene Byte-Anzahl und Maximalgröße
    internal fun isDownloadLengthValid(
        declaredLength: Long,
        actualLength: Long,
        maxBytes: Long = MAX_SINGLE_IMAGE_BYTES
    ): Boolean {
        if (actualLength <= 0L || actualLength > maxBytes) return false
        if (declaredLength == 0L || declaredLength > maxBytes) return false
        if (declaredLength > 0L && actualLength != declaredLength) return false
        return true
    }

    // FIX: Prüft bekannte Bild-Signaturen (JPEG, PNG, WEBP, GIF, BMP) im Datei-Header
    internal fun hasValidImageHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 12L) return false
        return try {
            val header = ByteArray(12)
            val read = file.inputStream().use { it.read(header) }
            read >= 12 && hasValidImageHeaderBytes(header)
        } catch (_: Exception) {
            false
        }
    }

    internal fun hasValidImageHeaderBytes(header: ByteArray): Boolean {
        if (header.size < 12) return false
        val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        val isPng = header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        val isWebp = header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        val isGif = header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        val isBmp = header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()
        return isJpeg || isPng || isWebp || isGif || isBmp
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
