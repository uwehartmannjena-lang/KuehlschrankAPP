// FIX: E-Mail & Worker gehärtet (Foreground-Services/Manifest/WifiLock Low-Latency, TLS-Zertifikats-/Hostname-Prüfung & getForegroundInfo in EmailFetchWorker, abbrechbares Sync-Overlay, sichere Share-Intents auf Dispatchers.IO und .tmp-Cleanup/AppLogger in AutoBackupWorker).
// FIX: IMAP-Abruffenster auf 150-200 Mails erweitert, REWE-PDF-Erkennung für application/octet-stream ergänzt und klare Auth-Fehlermeldungen für Gmail/T-Online eingebaut.
// FIX: Jetpack AppState für UI/Background-Entkopplung integriert
// FIX: E-Mail-Inhalte für Logging maskiert (Play Console Compliance)
// FIX: EmailFetchWorker als Foreground Service gegen Doze-Mode-Kills abgesichert
// FIX: IMAP Message-UIDs (UIDFETCH) anstelle von flüchtigen Postfachnummern verwendet, um Verwechslungen beim Löschen zu verhindern (RFC 9051).
package com.example.myapplication

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.myapplication.data.Product
import com.example.myapplication.data.ReceiptScannerService
import com.example.myapplication.data.UnconfirmedReceiptItem
import com.example.myapplication.data.UnconfirmedReceiptsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class EmailReceiptInfo(
    val id: String,
    val subject: String,
    val sender: String,
    val date: Long,
    val supermarket: String = when {
        sender.contains("penny", ignoreCase = true) || subject.contains("penny", ignoreCase = true) -> "PENNY"
        sender.contains("rewe", ignoreCase = true) || subject.contains("rewe", ignoreCase = true) -> "REWE"
        sender.contains("metro", ignoreCase = true) || subject.contains("metro", ignoreCase = true) -> "METRO"
        sender.contains("netto", ignoreCase = true) || subject.contains("netto", ignoreCase = true) || subject.contains("marken-discount", ignoreCase = true) -> "Netto"
        else -> "Kassenbon"
    },
    val formattedDate: String = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(Date(date)),
    var isAlreadyImported: Boolean = false,
    var importedAtDate: String? = null,
    var extractedProducts: List<Product> = emptyList(),
    var importFailed: Boolean = false,
    var failureReason: String? = null
)

object EmailProviderConfig {
    data class ProviderInfo(
        val domain: String,
        val imapServer: String,
        val port: Int = 993,
        val hint: String
    )

    private val providers = listOf(
        ProviderInfo("gmail.com", "imap.gmail.com", 993, "Google-App-Passwort (16-stellig) erforderlich"),
        ProviderInfo("googlemail.com", "imap.gmail.com", 993, "Google-App-Passwort (16-stellig) erforderlich"),
        ProviderInfo("t-online.de", "secureimap.t-online.de", 993, "Passwort für E-Mail-Programme erforderlich"),
        ProviderInfo("gmx.de", "imap.gmx.net", 993, "IMAP in GMX-Einstellungen aktivieren"),
        ProviderInfo("gmx.net", "imap.gmx.net", 993, "IMAP in GMX-Einstellungen aktivieren"),
        ProviderInfo("web.de", "imap.web.de", 993, "IMAP in WEB.DE-Einstellungen aktivieren"),
        ProviderInfo("icloud.com", "imap.mail.me.com", 993, "Anwendungsspezifisches Passwort erforderlich"),
        ProviderInfo("me.com", "imap.mail.me.com", 993, "Anwendungsspezifisches Passwort erforderlich"),
        ProviderInfo("yahoo.de", "imap.mail.yahoo.com", 993, "App-Passwort erforderlich"),
        ProviderInfo("yahoo.com", "imap.mail.yahoo.com", 993, "App-Passwort erforderlich"),
        ProviderInfo("ionos.de", "imap.ionos.de", 993, ""),
        ProviderInfo("1und1.de", "imap.ionos.de", 993, ""),
        ProviderInfo("outlook.de", "outlook.office365.com", 993, "Microsoft erfordert für Privatkonten oft OAuth2 / App-Passwort"),
        ProviderInfo("outlook.com", "outlook.office365.com", 993, "Microsoft erfordert für Privatkonten oft OAuth2 / App-Passwort"),
        ProviderInfo("hotmail.com", "outlook.office365.com", 993, "Microsoft erfordert für Privatkonten oft OAuth2 / App-Passwort"),
        ProviderInfo("live.de", "outlook.office365.com", 993, "Microsoft erfordert für Privatkonten oft OAuth2 / App-Passwort")
    )

    fun getImapServerForEmail(email: String): String? {
        val clean = email.trim().lowercase()
        val domain = clean.substringAfterLast('@')
        return providers.find { it.domain == domain }?.imapServer
    }

    fun getHintForEmail(email: String): String? {
        val clean = email.trim().lowercase()
        val domain = clean.substringAfterLast('@')
        return providers.find { it.domain == domain }?.hint
    }
}

class EmailFetchWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo()

    private fun createForegroundInfo(): ForegroundInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "E-Mail Kassenbon-Abruf",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = appContext.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(appContext, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("E-Mail-Abruf läuft")
            .setContentText("Suche nach neuen Kassenbons im Postfach…")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            try {
                setForeground(getForegroundInfo())
            } catch (fgErr: IllegalStateException) {
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EmailFetchWorker: Foreground-Promotion übersprungen (${fgErr.javaClass.simpleName})")
                Log.w(TAG, "Foreground-Start für EmailFetchWorker nicht möglich: ${maskSensitiveData(fgErr.message)}", fgErr)
            } catch (fgErr: SecurityException) {
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EmailFetchWorker: Foreground-Berechtigung fehlt (${fgErr.javaClass.simpleName})")
                Log.w(TAG, "SecurityException bei setForeground: ${maskSensitiveData(fgErr.message)}", fgErr)
            } catch (fgErr: Exception) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && fgErr is android.app.ForegroundServiceStartNotAllowedException) {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EmailFetchWorker: Foreground-Start im Hintergrund vom System verweigert")
                } else {
                    AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "EmailFetchWorker: Foreground-Promotion fehlgeschlagen (${fgErr.javaClass.simpleName})")
                }
                Log.w(TAG, "Foreground-Start für EmailFetchWorker nicht möglich: ${maskSensitiveData(fgErr.message)}", fgErr)
            }
            AppLogger.log("EmailFetchWorker gestartet")
            Log.d(TAG, "EmailFetchWorker gestartet")

            val preferences = appContext.settingsDataStore.data.first()
            val emailAddress = preferences[KEY_EMAIL_ADDRESS]?.trim()?.takeIf { it.isNotBlank() }
                ?: appContext.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                    .getString(PREF_EMAIL_ADDRESS, null)?.trim()?.takeIf { it.isNotBlank() }
            val emailAppPassword = preferences[KEY_EMAIL_APP_PASSWORD]?.trim()?.takeIf { it.isNotBlank() }
                ?: appContext.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                    .getString(PREF_EMAIL_APP_PASSWORD, null)?.trim()?.takeIf { it.isNotBlank() }
            val imapServer = preferences[KEY_IMAP_SERVER]?.trim()?.takeIf { it.isNotBlank() }
                ?: appContext.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                    .getString(PREF_IMAP_SERVER, null)?.trim()?.takeIf { it.isNotBlank() }

            if (emailAddress.isNullOrBlank() || emailAppPassword.isNullOrBlank() || imapServer.isNullOrBlank()) {
                val errorMsg = "E-Mail-Abruf fehlgeschlagen: Bitte E-Mail-Adresse, App-Passwort und IMAP-Server in den Einstellungen hinterlegen."
                AppLogger.log("Fehler: $errorMsg")
                Log.w(TAG, errorMsg)
                return@withContext Result.failure(workDataOf("ERROR_MESSAGE" to errorMsg))
            }

            val products = try {
                fetchEmailReceiptsDirectly(
                    context = appContext,
                    host = imapServer,
                    user = emailAddress,
                    pass = emailAppPassword
                )
            } catch (e: SocketTimeoutException) {
                AppLogger.log("Zeitüberschreitung (SocketTimeout) beim Lesen der E-Mails von Google.")
                Log.w(TAG, "SocketTimeoutException im EmailFetchWorker, plane Retry ein", e)
                return@withContext Result.retry()
            } catch (e: java.io.IOException) {
                val safeErr = maskSensitiveData(e.message)
                AppLogger.log("Netzwerkausfall beim IMAP-Abruf: $safeErr. Wiederhole Vorgang...")
                Log.w(TAG, "Netzwerkausfall im EmailFetchWorker, plane Retry ein: $safeErr", e)
                return@withContext Result.retry()
            }

            AppLogger.log("EmailFetchWorker erfolgreich beendet (${products.size} Artikel importiert)")
            Log.d(TAG, "EmailFetchWorker beendet, ${products.size} Artikel importiert")
            Result.success()
        } catch (e: Exception) {
            val safeErr = maskSensitiveData(e.message ?: "Unbekannter Fehler")
            if (e is SocketTimeoutException || e.cause is SocketTimeoutException || e is java.io.IOException || e.cause is java.io.IOException) {
                AppLogger.log("Netzwerkausfall oder Zeitüberschreitung beim E-Mail-Abruf: $safeErr")
                Log.w(TAG, "Netzwerkfehler im EmailFetchWorker, plane Retry ein: $safeErr", e)
                Result.retry()
            } else {
                val errorMsg = e.message ?: "Unbekannter Fehler beim E-Mail-Abruf."
                val safeMsg = maskSensitiveData(errorMsg)
                AppLogger.log("Fehler / Absturz: ${e.javaClass.simpleName} - $safeMsg")
                Log.e(TAG, "Fehler im EmailFetchWorker: $safeMsg", e)
                Result.failure(workDataOf("ERROR_MESSAGE" to safeMsg))
            }
        }
    }

    companion object {
        const val TAG = "EmailFetchWorker"
        const val WORK_NAME = "EmailFetchWorker"
        const val NOTIFICATION_ID = 1002
        const val NOTIFICATION_CHANNEL_ID = "EMAIL_SYNC_CHANNEL"
        const val PREFS_SETTINGS = "settings"
        const val PREF_EMAIL_ADDRESS = "pref_email_address"
        const val PREF_EMAIL_APP_PASSWORD = "pref_email_app_password"
        const val PREF_IMAP_SERVER = "pref_imap_server"

        val KEY_EMAIL_ADDRESS = stringPreferencesKey(PREF_EMAIL_ADDRESS)
        val KEY_EMAIL_APP_PASSWORD = stringPreferencesKey(PREF_EMAIL_APP_PASSWORD)
        val KEY_IMAP_SERVER = stringPreferencesKey(PREF_IMAP_SERVER)

        @JvmStatic
        fun maskSensitiveData(input: String?): String {
            if (input.isNullOrBlank()) return ""
            var masked = input

            val emailRegex = Regex("""(?i)\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
            masked = emailRegex.replace(masked) { matchResult ->
                val email = matchResult.value
                val atIndex = email.indexOf('@')
                if (atIndex > 2) {
                    "${email.first()}***${email[atIndex - 1]}@***.${email.substringAfterLast('.')}"
                } else {
                    "***@***.${email.substringAfterLast('.')}"
                }
            }

            val imapLoginRegex = Regex("""(?i)(A\d+\s+LOGIN\s+)(?:"[^"]*"|[^\s]+)(\s+)(?:"[^"]*"|[^\s]+)""")
            masked = imapLoginRegex.replace(masked, "$1\"***\"$2\"***\"")

            val secretRegex = Regex("""(?i)\b(pass(?:word|wort)?|pwd|secret|token|auth|key)[=:\s]+([^\s,;]+)""")
            masked = secretRegex.replace(masked, "$1=***")

            val ibanRegex = Regex("""\b[A-Z]{2}\d{2}[\s\-]?\d{4}[\s\-]?\d{4}[\s\-]?\d{4}[\s\-]?\d{2,6}\b""")
            masked = ibanRegex.replace(masked, "[IBAN_MASKIERT]")

            val creditCardRegex = Regex("""\b(?:\d{4}[\s\-]?){3}\d{4}\b""")
            masked = creditCardRegex.replace(masked, "[KARTE_MASKIERT]")

            val addressRegex = Regex("""(?i)\b(stra(?:ß|ss)e|str\.|weg|gasse|platz|allee)\s+\d+[a-zA-Z]?\b""")
            masked = addressRegex.replace(masked, "[ADRESSE_MASKIERT]")

            val zipCodeRegex = Regex("""\b(?:D-)?\d{5}\s+[A-Za-zÄÖÜäöüß\-\s]{3,25}\b""")
            masked = zipCodeRegex.replace(masked, "[ORT_MASKIERT]")

            val customerRegex = Regex("""(?i)\b(herrn?|frau|kunde|anschrift|inhaber|empf[aä]nger)[:\s]+([A-Za-zÄÖÜäöüß.\s\-]{3,30})\b""")
            masked = customerRegex.replace(masked, "$1: [NAME_MASKIERT]")

            val rawTextSnippetRegex = Regex("""(?i)(Extrahierter Rohtext.*?:\s*)(.*)""")
            masked = rawTextSnippetRegex.replace(masked, "$1[BON_INHALT_MASKIERT]")

            return masked
        }

        const val PREFS_NAME = "email_fetch_prefs"
        const val KEY_IMAP_HOST = "imap_host"
        const val KEY_IMAP_PORT = "imap_port"
        const val KEY_IMAP_USER = "imap_user"
        const val KEY_IMAP_PASSWORD = "imap_password"
        const val KEY_LAST_FETCH_TIME = "last_email_fetch_timestamp"

        val TARGET_SENDERS = listOf(
            "ebon@mailing.rewe.de",
            "ebon@mailing.penny.de",
            "info@kundenkonto.netto-online.de",
            "rechnung@metro.de",
            "rewe",
            "penny",
            "metro",
            "netto"
        )

        val TARGET_SUBJECTS = listOf(
            "Dein REWE eBon",
            "Dein PENNY eBon",
            "PENNY eBon",
            "Netto Marken-Discount",
            "METRO",
            "eBon",
            "Kassenbon"
        )

        fun schedule(context: Context, repeatIntervalHours: Long = 24) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<EmailFetchWorker>(repeatIntervalHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runOnce(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<EmailFetchWorker>()
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context).enqueue(request)
        }

        private const val KEYSTORE_ALIAS = "FoodRadarEmailMasterKey"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"

        private fun getOrCreateSecretKey(): javax.crypto.SecretKey {
            val keyStore = java.security.KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(KEYSTORE_ALIAS)) {
                val keyGenerator = javax.crypto.KeyGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = android.security.keystore.KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
            val entry = keyStore.getEntry(KEYSTORE_ALIAS, null) as? java.security.KeyStore.SecretKeyEntry
            return entry?.secretKey ?: throw IllegalStateException("KeyStore master key not found")
        }

        fun encryptData(plainText: String): String {
            if (plainText.isBlank()) return plainText
            return try {
                val cipher = javax.crypto.Cipher.getInstance(TRANSFORMATION)
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
                val iv = cipher.iv
                val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
                val combined = ByteArray(iv.size + encryptedBytes.size)
                System.arraycopy(iv, 0, combined, 0, iv.size)
                System.arraycopy(encryptedBytes, 0, combined, iv.size, encryptedBytes.size)
                Base64.encodeToString(combined, Base64.NO_WRAP)
            } catch (e: Exception) {
                Log.e(TAG, "Verschlüsselungsfehler: ${e.message}", e)
                throw IllegalStateException("Verschlüsselung fehlgeschlagen", e)
            }
        }

        private fun tryDecodeLegacyBase64(cipherText: String): String? {
            if (cipherText.any { it.isWhitespace() }) return null
            // Ein 16-stelliges Google-App-Passwort (nur Kleinbuchstaben) darf niemals als Legacy-Base64 fehlinterpretiert werden
            if (cipherText.length == 16 && cipherText.all { it in 'a'..'z' }) return null
            return try {
                val rawBytes = Base64.decode(cipherText, Base64.DEFAULT)
                if (rawBytes.isEmpty()) return null
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                val decoded = decoder.decode(java.nio.ByteBuffer.wrap(rawBytes)).toString()
                if (decoded.isNotEmpty() && decoded.none { it.isISOControl() }) decoded else null
            } catch (e: Exception) {
                Log.d(TAG, "Legacy-Base64-Dekodierung übersprungen: ${e.message}")
                null
            }
        }

        fun decryptData(cipherText: String): Pair<String, Boolean> {
            if (cipherText.isBlank()) return Pair(cipherText, false)
            return try {
                val combined = Base64.decode(cipherText, Base64.DEFAULT)
                // AES-GCM benötigt mindestens 12 Byte IV + 16 Byte Auth-Tag (= 28 Byte)
                if (combined.size < 28) {
                    val legacy = tryDecodeLegacyBase64(cipherText)
                    Pair(legacy ?: cipherText, true)
                } else {
                    val iv = ByteArray(12)
                    System.arraycopy(combined, 0, iv, 0, 12)
                    val encryptedBytes = ByteArray(combined.size - 12)
                    System.arraycopy(combined, 12, encryptedBytes, 0, encryptedBytes.size)

                    val cipher = javax.crypto.Cipher.getInstance(TRANSFORMATION)
                    val spec = javax.crypto.spec.GCMParameterSpec(128, iv)
                    cipher.init(javax.crypto.Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
                    val decryptedBytes = cipher.doFinal(encryptedBytes)
                    Pair(String(decryptedBytes, Charsets.UTF_8), false)
                }
            } catch (e: Exception) {
                val legacy = tryDecodeLegacyBase64(cipherText)
                Pair(legacy ?: cipherText, true)
            }
        }

        fun saveEmailCredentials(
            context: Context,
            host: String,
            port: Int = 993,
            user: String,
            pass: String
        ) {
            val cleanHost = host.trim().ifBlank { "imap.gmail.com" }
            val cleanUser = user.trim()
            val cleanPass = pass.trim()

            val encryptedUser = encryptData(cleanUser)
            val encryptedPass = encryptData(cleanPass)

            val settingsPrefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            settingsPrefs.edit()
                .putString(PREF_EMAIL_ADDRESS, encryptedUser)
                .putString(PREF_EMAIL_APP_PASSWORD, encryptedPass)
                .putString(PREF_IMAP_SERVER, cleanHost)
                .apply()

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_IMAP_HOST, cleanHost)
                .putInt(KEY_IMAP_PORT, port)
                .putString(KEY_IMAP_USER, encryptedUser)
                .putString(KEY_IMAP_PASSWORD, encryptedPass)
                .apply()
        }

        fun getSavedPassword(prefs: SharedPreferences): String? {
            val raw = prefs.getString(KEY_IMAP_PASSWORD, null) ?: return null
            val (decrypted, needsMigration) = decryptData(raw)
            if (needsMigration && decrypted.isNotBlank()) {
                val encrypted = encryptData(decrypted)
                prefs.edit().putString(KEY_IMAP_PASSWORD, encrypted).apply()
            }
            return decrypted
        }

        private suspend fun resolveCredentials(
            context: Context,
            host: String?,
            user: String?,
            pass: String?
        ): Triple<String, String, String>? {
            val settingsPrefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            val emailPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

            val dataStorePrefs = try {
                context.settingsDataStore.data.first()
            } catch (e: Exception) {
                Log.w(TAG, "DataStore konnte nicht gelesen werden: ${maskSensitiveData(e.message)}", e)
                null
            }

            val rawUser = user?.trim()?.takeIf { it.isNotBlank() }
                ?: dataStorePrefs?.get(KEY_EMAIL_ADDRESS)?.trim()?.takeIf { it.isNotBlank() }
                ?: settingsPrefs.getString(PREF_EMAIL_ADDRESS, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: emailPrefs.getString(KEY_IMAP_USER, null)?.trim()?.takeIf { it.isNotBlank() }

            val (finalUser, userNeedsMigration) = if (!rawUser.isNullOrBlank()) {
                decryptData(rawUser)
            } else Pair("", false)

            val rawPass = pass?.trim()?.takeIf { it.isNotBlank() }
                ?: dataStorePrefs?.get(KEY_EMAIL_APP_PASSWORD)?.trim()?.takeIf { it.isNotBlank() }
                ?: settingsPrefs.getString(PREF_EMAIL_APP_PASSWORD, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: emailPrefs.getString(KEY_IMAP_PASSWORD, null)

            val (finalPass, passNeedsMigration) = if (!rawPass.isNullOrBlank()) {
                if (pass == null && dataStorePrefs?.get(KEY_EMAIL_APP_PASSWORD) == null && settingsPrefs.getString(PREF_EMAIL_APP_PASSWORD, null) == null) {
                    val (dec, needMig) = decryptData(rawPass)
                    Pair(dec, needMig)
                } else {
                    decryptData(rawPass)
                }
            } else Pair("", false)

            val finalHost = host?.trim()?.takeIf { it.isNotBlank() }
                ?: dataStorePrefs?.get(KEY_IMAP_SERVER)?.trim()?.takeIf { it.isNotBlank() }
                ?: settingsPrefs.getString(PREF_IMAP_SERVER, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: emailPrefs.getString(KEY_IMAP_HOST, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: "imap.gmail.com"

            if ((userNeedsMigration || passNeedsMigration) && finalUser.isNotBlank() && finalPass.isNotBlank()) {
                saveEmailCredentials(context, finalHost, 993, finalUser, finalPass)
            }

            return if (finalUser.isNotBlank() && finalPass.isNotBlank() && finalHost.isNotBlank()) {
                Triple(finalHost, finalUser, finalPass)
            } else {
                null
            }
        }

        private const val SEARCH_WINDOW_DAYS = 60
        private const val FALLBACK_SCAN_MESSAGES = 150
        private const val MAX_SCAN_MESSAGES = 200
        private const val HEADER_FETCH_BATCH_SIZE = 40

        private fun sendImapCommand(writer: PrintWriter, cmd: String) {
            writer.print(cmd + "\r\n")
            writer.flush()
        }

        internal fun buildAuthFailureMessage(host: String, user: String, loginResponse: String?): String {
            val cleanHost = host.trim()
            val cleanUser = user.trim()
            val isGmail = cleanHost.contains("gmail", ignoreCase = true) ||
                cleanHost.contains("googlemail", ignoreCase = true) ||
                cleanUser.contains("@gmail.", ignoreCase = true) ||
                cleanUser.contains("@googlemail.", ignoreCase = true)
            val isTOnline = cleanHost.contains("t-online", ignoreCase = true) ||
                cleanUser.contains("@t-online.", ignoreCase = true)
            val isAuthFail = loginResponse?.contains("AUTHENTICATIONFAILED", ignoreCase = true) == true ||
                loginResponse?.contains("Invalid credentials", ignoreCase = true) == true ||
                loginResponse?.contains("LOGIN failed", ignoreCase = true) == true ||
                loginResponse?.contains("authentication failed", ignoreCase = true) == true ||
                loginResponse?.contains("NO", ignoreCase = true) == true

            return when {
                isGmail && isAuthFail ->
                    "Gmail-Anmeldung fehlgeschlagen: Google-App-Passwort (16-stellig) erforderlich (kein normales Google-Passwort). Bitte 2-Faktor-Authentifizierung und IMAP im Google-Konto prüfen."
                isTOnline && isAuthFail ->
                    "T-Online-Anmeldung fehlgeschlagen: Passwort für E-Mail-Programme erforderlich (im Telekom E-Mail-Center unter Einstellungen → Passwörter einrichten)."
                else ->
                    "E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten prüfen."
            }
        }

        internal fun formatImapSequenceSet(ids: List<Int>): String {
            if (ids.isEmpty()) return ""
            val sorted = ids.distinct().sorted()
            val ranges = mutableListOf<String>()
            var rangeStart = sorted.first()
            var rangeEnd = rangeStart
            for (i in 1 until sorted.size) {
                val curr = sorted[i]
                if (curr == rangeEnd + 1) {
                    rangeEnd = curr
                } else {
                    ranges.add(if (rangeStart == rangeEnd) "$rangeStart" else "$rangeStart:$rangeEnd")
                    rangeStart = curr
                    rangeEnd = curr
                }
            }
            ranges.add(if (rangeStart == rangeEnd) "$rangeStart" else "$rangeStart:$rangeEnd")
            return ranges.joinToString(",")
        }

        internal fun extractAttachmentFilenames(text: String): List<String> {
            val names = mutableListOf<String>()
            // IMAP BODYSTRUCTURE: ("FILENAME" "REWE-ebon.pdf") oder ("NAME" "REWE-ebon.pdf")
            val bodyStructRegex = Regex("""(?i)"(?:FILENAME|NAME)\*?"\s+"([^"]+)"""")
            bodyStructRegex.findAll(text).forEach { match ->
                val rawName = decodeMimeEncodedWords(match.groupValues[1].trim())
                if (rawName.isNotBlank()) names.add(rawName)
            }
            // MIME-Header: filename="REWE-ebon.pdf", name="REWE-ebon.pdf", filename*=UTF-8''REWE-ebon.pdf
            val unfolded = unfoldHeaders(text)
            val mimeHeaderRegex = Regex("""(?i)(?:filename|name)\*?\s*=\s*(?:[^'"\s;]*''\s*)?["']?([^"';\r\n]+)["']?""")
            mimeHeaderRegex.findAll(unfolded).forEach { match ->
                var rawName = match.groupValues[1].trim()
                if (rawName.contains("%")) {
                    try {
                        rawName = java.net.URLDecoder.decode(rawName, "UTF-8")
                    } catch (e: Exception) {
                        Log.d(TAG, "URL-Dekodierung für Dateiname fehlgeschlagen: ${e.message}")
                    }
                }
                rawName = decodeMimeEncodedWords(rawName)
                if (rawName.isNotBlank()) names.add(rawName)
            }
            return names.distinct()
        }

        internal fun hasPdfAttachmentHint(text: String): Boolean {
            if (text.contains("application/pdf", ignoreCase = true)) return true
            if (Regex("""(?i)"APPLICATION"\s+"PDF"""").containsMatchIn(text)) return true
            val filenames = extractAttachmentFilenames(text)
            if (filenames.any { it.endsWith(".pdf", ignoreCase = true) }) return true
            if (text.contains(".pdf", ignoreCase = true)) return true
            return false
        }

        private fun connectImap(host: String, port: Int, user: String, pass: String): Triple<Socket, BufferedReader, PrintWriter> {
            val cleanHost = host.trim()
            val cleanUser = user.trim()
            val isGmail = cleanHost.contains("gmail", ignoreCase = true) ||
                cleanHost.contains("googlemail", ignoreCase = true) ||
                cleanUser.contains("@gmail.", ignoreCase = true) ||
                cleanUser.contains("@googlemail.", ignoreCase = true)
            val cleanPass = if (isGmail) {
                pass.filter { !it.isWhitespace() }
            } else {
                pass.trim()
            }

            AppLogger.log("IMAPS-Login gestartet für ${maskSensitiveData(cleanUser)} auf $cleanHost:$port...")
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val rawSocket = Socket()
            var socket: SSLSocket? = null
            try {
                rawSocket.connect(InetSocketAddress(cleanHost, port), 30000)
                rawSocket.soTimeout = 60000
                val sslSocket = factory.createSocket(rawSocket, cleanHost, port, true) as SSLSocket
                socket = sslSocket
                sslSocket.soTimeout = 60000
                val allowedProtocols = arrayOf("TLSv1.3", "TLSv1.2")
                    .filter { it in sslSocket.supportedProtocols }
                    .toTypedArray()
                if (allowedProtocols.isNotEmpty()) {
                    sslSocket.enabledProtocols = allowedProtocols
                }
                val sslParams = sslSocket.sslParameters
                sslParams.endpointIdentificationAlgorithm = "HTTPS"
                sslSocket.sslParameters = sslParams
                sslSocket.startHandshake()
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(cleanHost, sslSocket.session)) {
                    throw SSLPeerUnverifiedException("Hostname-Verifizierung fehlgeschlagen für $cleanHost")
                }
            } catch (e: Exception) {
                try { socket?.close() } catch (closeErr: Exception) { AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "SSLSocket close Fehler (${closeErr.javaClass.simpleName})") }
                try { rawSocket.close() } catch (closeErr: Exception) { AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.IMPORT, "Socket close Fehler (${closeErr.javaClass.simpleName})") }
                throw e
            }
            val verifiedSocket = socket
            AppLogger.log("IMAPS-Verbindung aufgebaut (SSL/TLS Handshake & Hostname-Prüfung erfolgreich)")

            val reader = BufferedReader(InputStreamReader(verifiedSocket.inputStream, "UTF-8"))
            val writer = PrintWriter(OutputStreamWriter(verifiedSocket.outputStream, "UTF-8"), true)

            val banner = reader.readLine()
            Log.d(TAG, "IMAP Server Banner: $banner")

            val escapedUser = cleanUser.replace("\\", "\\\\").replace("\"", "\\\"")
            val escapedPass = cleanPass.replace("\\", "\\\\").replace("\"", "\\\"")
            sendImapCommand(writer, "A01 LOGIN \"$escapedUser\" \"$escapedPass\"")
            var loginResponse = reader.readLine()
            Log.d(TAG, "IMAP Login Response: ${maskSensitiveData(loginResponse)}")
            while (loginResponse != null && !loginResponse.startsWith("A01 ")) {
                loginResponse = reader.readLine()
                Log.d(TAG, "IMAP Login Response: ${maskSensitiveData(loginResponse)}")
            }
            if (loginResponse?.startsWith("A01 OK") != true) {
                val failMsg = maskSensitiveData("IMAP Login fehlgeschlagen: $loginResponse")
                AppLogger.log(failMsg)
                Log.w(TAG, failMsg)
                try { reader.close() } catch (closeErr: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Readers: ${closeErr.message}") }
                try { writer.close() } catch (closeErr: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Writers: ${closeErr.message}") }
                try { verifiedSocket.close() } catch (closeErr: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Sockets: ${closeErr.message}") }
                throw IllegalStateException(buildAuthFailureMessage(cleanHost, cleanUser, loginResponse))
            }
            AppLogger.log("Login erfolgreich.")
            return Triple(verifiedSocket, reader, writer)
        }

        internal fun mailKey(host: String, user: String, validity: Long, uid: Long): String {
            val scope = listOf(host.trim().lowercase(), user.trim(), "INBOX", validity.toString()).joinToString("\u0000")
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(scope.toByteArray())
            return "imap:" + digest.joinToString("") { "%02x".format(it) } + ":$uid"
        }

        suspend fun discoverEmailReceipts(
            context: Context,
            host: String? = null,
            user: String? = null,
            pass: String? = null
        ): List<EmailReceiptInfo> = withContext(Dispatchers.IO) {
            val (finalHost, finalUser, finalPass) = resolveCredentials(context, host, user, pass)
                ?: run {
                    val err = "E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten in den Einstellungen hinterlegen."
                    AppLogger.log("Fehler: $err")
                    throw IllegalStateException(err)
                }

            val emailPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val port = emailPrefs.getInt(KEY_IMAP_PORT, 993)

            AppLogger.log("Suche E-Mail-Kassenbons für ${maskSensitiveData(finalUser)} auf $finalHost:$port...")
            val results = mutableListOf<EmailReceiptInfo>()
            var socket: Socket? = null
            var reader: BufferedReader? = null
            var writer: PrintWriter? = null
            var succeeded = false

            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("E-Mail-Abruf läuft", "Verbinde mit Postfach...", 0.10f)
                val (s, r, w) = connectImap(finalHost, port, finalUser, finalPass)
                socket = s
                reader = r
                writer = w

                val folder = ImapFolder("INBOX", w, r)
                folder.open(Folder.READ_ONLY)
                val totalMessages = folder.messageCount
                AppLogger.log("Posteingang (INBOX) geöffnet [READ_ONLY] (Gesamtnachrichten: $totalMessages)")

                if (totalMessages == 0) {
                    AppLogger.log("Posteingang ist leer (0 Nachrichten).")
                    sendImapCommand(w, "A99 LOGOUT")
                    succeeded = true
                    return@withContext emptyList()
                }

                // Schnelles SINCE-Datumsfenster (60 Tage, inkl. gelesener & ungelesener Mails) mit sicherem Fallback auf die letzten 150-200 Mails
                val sinceCal = java.util.Calendar.getInstance().apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -SEARCH_WINDOW_DAYS)
                }
                val sinceDateStr = SimpleDateFormat("dd-MMM-yyyy", Locale.US).format(sinceCal.time)
                val sinceIds = mutableListOf<Int>()
                try {
                    sendImapCommand(w, "A03 SEARCH SINCE $sinceDateStr")
                    var sLine = r.readLine()
                    while (sLine != null && !sLine.startsWith("A03 ")) {
                        if (sLine.startsWith("* SEARCH", ignoreCase = true)) {
                            sLine.substringAfter("SEARCH", "")
                                .trim()
                                .split(Regex("""\s+"""))
                                .mapNotNull { it.toIntOrNull() }
                                .filter { it in 1..totalMessages }
                                .forEach { sinceIds.add(it) }
                        }
                        sLine = r.readLine()
                    }
                    if (sLine?.startsWith("A03 OK") != true) {
                        sinceIds.clear()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "IMAP SEARCH SINCE fehlgeschlagen, nutze Fallback: ${maskSensitiveData(e.message)}", e)
                    sinceIds.clear()
                }

                val fallbackStart = maxOf(1, totalMessages - FALLBACK_SCAN_MESSAGES + 1)
                val fallbackIds = (fallbackStart..totalMessages).toList()
                val candidateSeqNumbers = if (sinceIds.isNotEmpty()) {
                    (sinceIds + fallbackIds).distinct().sorted().takeLast(MAX_SCAN_MESSAGES)
                } else {
                    fallbackIds
                }

                val totalCount = candidateSeqNumbers.size
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask(
                    "Lade E-Mail-Header (letzte $totalCount Mails)...",
                    "",
                    0.25f
                )
                AppLogger.log(
                    "Prüfe $totalCount E-Mails (60-Tage-Fenster: ${sinceIds.size}, Fallback: ${fallbackIds.size}, Limit: $MAX_SCAN_MESSAGES) auf Kassenbons..."
                )

                val fp = FetchProfile().apply {
                    add(FetchProfile.Item.ENVELOPE)
                    add(FetchProfile.Item.BODY_STRUCTURE)
                }
                val envCmd = fp.toImap()
                val fetchLineRegex = Regex("""^\*\s+(\d+)\s+FETCH\s+\(""", RegexOption.IGNORE_CASE)
                val uidRegex = Regex("""\bUID\s+(\d+)""", RegexOption.IGNORE_CASE)

                val chunks = candidateSeqNumbers.chunked(HEADER_FETCH_BATCH_SIZE)
                var processedCount = 0

                for ((chunkIdx, chunk) in chunks.withIndex()) {
                    val seqSet = formatImapSequenceSet(chunk)
                    if (seqSet.isBlank()) continue

                    val batchTag = "E${chunkIdx + 1}"
                    sendImapCommand(w, "$batchTag FETCH $seqSet ($envCmd)")

                    val blocks = mutableListOf<Pair<String, String>>()
                    var currentSeq: String? = null
                    val currentBlock = StringBuilder()

                    var hLine = r.readLine()
                    while (hLine != null && !hLine.startsWith("$batchTag ")) {
                        val match = fetchLineRegex.find(hLine)
                        if (match != null) {
                            if (currentSeq != null) {
                                blocks.add(currentSeq to currentBlock.toString())
                                currentBlock.clear()
                            }
                            currentSeq = match.groupValues[1]
                        }
                        if (currentSeq != null) {
                            currentBlock.append(hLine).append("\n")
                        }
                        hLine = r.readLine()
                    }
                    if (currentSeq != null && currentBlock.isNotEmpty()) {
                        blocks.add(currentSeq to currentBlock.toString())
                    }

                    // Fallback ohne BODYSTRUCTURE, falls ein Server den kombinierten Batch ablehnt
                    if (blocks.isEmpty() && hLine?.startsWith("$batchTag OK") != true) {
                        val fallbackTag = "EF${chunkIdx + 1}"
                        val fallbackCmd = FetchProfile.toImap(FetchProfile.Item.ENVELOPE)
                        sendImapCommand(w, "$fallbackTag FETCH $seqSet ($fallbackCmd)")
                        var fbSeq: String? = null
                        val fbBlock = StringBuilder()
                        var fbLine = r.readLine()
                        while (fbLine != null && !fbLine.startsWith("$fallbackTag ")) {
                            val match = fetchLineRegex.find(fbLine)
                            if (match != null) {
                                if (fbSeq != null) {
                                    blocks.add(fbSeq to fbBlock.toString())
                                    fbBlock.clear()
                                }
                                fbSeq = match.groupValues[1]
                            }
                            if (fbSeq != null) {
                                fbBlock.append(fbLine).append("\n")
                            }
                            fbLine = r.readLine()
                        }
                        if (fbSeq != null && fbBlock.isNotEmpty()) {
                            blocks.add(fbSeq to fbBlock.toString())
                        }
                    }

                    for ((seqId, headerText) in blocks) {
                        processedCount++
                        try {
                            val progressPercent = 0.25f + (processedCount.toFloat() / totalCount.toFloat()).coerceAtMost(1f) * 0.65f
                            com.example.myapplication.data.BackgroundTaskMonitor.updateTask(
                                "Prüfe E-Mail $processedCount von $totalCount...",
                                "Analysiere Postfach...",
                                progressPercent
                            )

                            val mailSender = extractSender(headerText) ?: ""
                            val mailSubject = extractSubject(headerText) ?: "Kassenbon"
                            val mailDate = parseEmailDate(headerText) ?: System.currentTimeMillis()
                            val attachmentNames = extractAttachmentFilenames(headerText)
                            val hasPdfHint = hasPdfAttachmentHint(headerText)

                            val lowerSubject = mailSubject.lowercase()
                            val hasReceiptTerm = listOf("ebon", "e-bon", "kassenbon", "beleg", "rechnung", "einkauf", "quittung").any { lowerSubject.contains(it) }
                            val isNewsletterOrPromo = listOf("türchen", "adventskalender", "newsletter", "prospekt", "angebote").any { lowerSubject.contains(it) }

                            val hasMarketAttachment = attachmentNames.any { name ->
                                name.contains("rewe", ignoreCase = true) ||
                                    name.contains("netto", ignoreCase = true) ||
                                    name.contains("penny", ignoreCase = true) ||
                                    name.contains("metro", ignoreCase = true) ||
                                    name.contains("ebon", ignoreCase = true) ||
                                    name.contains("kassenbon", ignoreCase = true)
                            }

                            val hasExplicitMarketSubject = mailSubject.contains("penny", ignoreCase = true) ||
                                mailSubject.contains("rewe", ignoreCase = true) ||
                                mailSubject.contains("metro", ignoreCase = true) ||
                                mailSubject.contains("netto", ignoreCase = true) ||
                                mailSubject.contains("marken-discount", ignoreCase = true) ||
                                mailSubject.contains("ebon", ignoreCase = true) ||
                                mailSubject.contains("kassenbon", ignoreCase = true)

                            val isExcluded = mailSender.contains("telekom", ignoreCase = true) ||
                                mailSender.contains("travel", ignoreCase = true) ||
                                mailSender.contains("paypal", ignoreCase = true) ||
                                mailSender.contains("vodafone", ignoreCase = true) ||
                                mailSender.contains("o2", ignoreCase = true) ||
                                mailSender.contains("google", ignoreCase = true) ||
                                mailSender.contains("apple", ignoreCase = true) ||
                                mailSender.contains("microsoft", ignoreCase = true)

                            // Weitergeleitete Mails (z.B. über eigenes Postfach) nicht fälschlich ausschließen, wenn Markt-Bon eindeutig erkennbar ist
                            if (isExcluded && !(hasMarketAttachment || (hasExplicitMarketSubject && (hasPdfHint || hasReceiptTerm)))) continue

                            val isTargetMarket = mailSender.contains("penny", ignoreCase = true) ||
                                mailSender.contains("rewe", ignoreCase = true) ||
                                mailSender.contains("metro", ignoreCase = true) ||
                                mailSender.contains("netto", ignoreCase = true) ||
                                mailSender.contains("kundenkonto", ignoreCase = true) ||
                                mailSender.contains("rewe.de", ignoreCase = true) ||
                                mailSender.contains("netto-online.de", ignoreCase = true) ||
                                mailSender.contains("penny.de", ignoreCase = true) ||
                                hasExplicitMarketSubject ||
                                hasMarketAttachment

                            if (!isTargetMarket) continue

                            val isTrueReceipt = !isNewsletterOrPromo && (hasPdfHint || hasReceiptTerm)
                            if (!isTrueReceipt) continue

                            val blockLines = headerText.lines()
                            val envelopeUid = uidRegex.find(blockLines.firstOrNull().orEmpty())?.groupValues?.get(1)
                                ?: uidRegex.find(blockLines.lastOrNull { it.isNotBlank() }.orEmpty())?.groupValues?.get(1)
                            val uid = envelopeUid?.toLongOrNull()?.takeIf { it in 1L..4294967295L } ?: continue
                            val stableUid = mailKey(finalHost, finalUser, folder.uidValidity, uid)

                            val detectedSupermarket = when {
                                mailSender.contains("penny", ignoreCase = true) || mailSubject.contains("penny", ignoreCase = true) || attachmentNames.any { it.contains("penny", ignoreCase = true) } -> "PENNY"
                                mailSender.contains("rewe", ignoreCase = true) || mailSubject.contains("rewe", ignoreCase = true) || attachmentNames.any { it.contains("rewe", ignoreCase = true) } -> "REWE"
                                mailSender.contains("metro", ignoreCase = true) || mailSubject.contains("metro", ignoreCase = true) || attachmentNames.any { it.contains("metro", ignoreCase = true) } -> "METRO"
                                mailSender.contains("netto", ignoreCase = true) || mailSubject.contains("netto", ignoreCase = true) || mailSubject.contains("marken-discount", ignoreCase = true) || attachmentNames.any { it.contains("netto", ignoreCase = true) } -> "Netto"
                                else -> "Kassenbon"
                            }

                            val info = EmailReceiptInfo(
                                id = stableUid,
                                subject = mailSubject,
                                sender = mailSender,
                                date = mailDate,
                                supermarket = detectedSupermarket
                            )
                            results.add(info)
                            AppLogger.log("Gefundener Bon: [${info.supermarket}] $mailSubject (UID: $stableUid) von ${maskSensitiveData(mailSender)}")
                        } catch (itemErr: Exception) {
                            Log.w(TAG, "Fehler beim Lesen der Header für ID $seqId: ${maskSensitiveData(itemErr.message)}")
                        }
                    }
                }

                results.sortByDescending { it.date }
                // Nur tatsächlich gespeicherte Positionen desselben Postfachs zählen.
                val importedMail = com.example.myapplication.data.AppDatabase.getDatabase(context)
                    .fridgeItemDao().getImportHashes().asSequence().filter { it.startsWith("imap:") }
                    .map { it.substringBeforeLast(':') }.toSet()
                results.forEach { it.isAlreadyImported = it.id in importedMail }
                sendImapCommand(w, "A99 LOGOUT")
                succeeded = true
            } catch (e: Exception) {
                val safeErr = maskSensitiveData(e.message)
                if (e is SocketTimeoutException || e.cause is SocketTimeoutException) {
                    AppLogger.log("Zeitüberschreitung (Timeout) beim Lesen der E-Mails von Google.")
                    throw if (e is SocketTimeoutException) e else (e.cause as? SocketTimeoutException ?: e)
                } else if (e is java.io.IOException || e.cause is java.io.IOException) {
                    AppLogger.log("Netzwerkausfall beim IMAP-Zugriff: $safeErr")
                    throw if (e is java.io.IOException) e else (e.cause as? java.io.IOException ?: e)
                } else {
                    val imapErr = "Fehler / Absturz: ${e.javaClass.simpleName} - $safeErr"
                    AppLogger.log(imapErr)
                }
                Log.e(TAG, "Fehler bei der E-Mail-Bon-Suche: $safeErr", e)
                throw if (e is IllegalStateException) e else IllegalStateException("E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten prüfen.", e)
            } finally {
                if (succeeded) {
                    com.example.myapplication.data.BackgroundTaskMonitor.finishTask(
                        if (results.isEmpty()) "Keine neuen E-Mail-Bons gefunden" else "${results.size} E-Mail-Bons gefunden"
                    )
                } else {
                    com.example.myapplication.data.BackgroundTaskMonitor.hide()
                }
                try { reader?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Readers: ${e.message}") }
                try { writer?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Writers: ${e.message}") }
                try { socket?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Sockets: ${e.message}") }
            }

            results
        }

        suspend fun fetchAndProcessSelectedReceipts(
            context: Context,
            selectedReceipts: List<EmailReceiptInfo>,
            host: String? = null,
            user: String? = null,
            pass: String? = null,
            enqueueForReview: Boolean = true
        ): List<Product> = withContext(Dispatchers.IO) {
            if (selectedReceipts.isEmpty()) {
                AppLogger.log("Keine Bons zur Verarbeitung ausgewählt.")
                return@withContext emptyList()
            }

            val (finalHost, finalUser, finalPass) = resolveCredentials(context, host, user, pass)
                ?: run {
                    val err = "E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten in den Einstellungen hinterlegen."
                    AppLogger.log("Fehler: $err")
                    throw IllegalStateException(err)
                }

            val emailPrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val port = emailPrefs.getInt(KEY_IMAP_PORT, 993)

            AppLogger.log("Importiere ${selectedReceipts.size} ausgewählte Bons von $finalHost...")
            val products = mutableListOf<Product>()
            val scannerService = ReceiptScannerService(context)
            var socket: Socket? = null
            var reader: BufferedReader? = null
            var writer: PrintWriter? = null

            try {
                val (s, r, w) = connectImap(finalHost, port, finalUser, finalPass)
                socket = s
                reader = r
                writer = w

                val folder = ImapFolder("INBOX", w, r)
                folder.open(Folder.READ_ONLY)

                for ((index, receipt) in selectedReceipts.withIndex()) {
                    val uid = receipt.id.substringAfterLast(':').toLongOrNull()
                    check(uid != null && uid in 1L..4294967295L &&
                        receipt.id == mailKey(finalHost, finalUser, folder.uidValidity, uid)) {
                        "Postfach geändert. Bitte Bons erneut suchen."
                    }
                    receipt.extractedProducts = emptyList()
                    receipt.importFailed = false
                    receipt.failureReason = null
                    fun identify(lines: List<Product>): List<Product> = lines.mapIndexed { indexInReceipt, product ->
                        product.copy(mailImportHash = "${receipt.id}:$indexInReceipt")
                    }
                    try {
                        AppLogger.log("Lade Inhalt für Bon UID $uid (${receipt.subject})...")
                        val fetchTag = "F${index + 1}"
                        val bodyCmd = FetchProfile.toImap(FetchProfile.Item.FULL_BODY)
                        sendImapCommand(w, "$fetchTag UID FETCH $uid ($bodyCmd)")

                        val emailContent = StringBuilder()
                        var line = r.readLine()
                        while (line != null && !line.startsWith("$fetchTag ")) {
                            emailContent.append(line).append("\n")
                            line = r.readLine()
                        }

                        check(line?.startsWith("$fetchTag OK", ignoreCase = true) == true) { "IMAP-Abruf fehlgeschlagen" }
                        val rawText = emailContent.toString()
                        val pdfAttachment = extractPdfAttachmentFromRawEmail(rawText)
                        if (pdfAttachment != null) {
                            AppLogger.log("Gefundener Anhang: ${pdfAttachment.filename}")
                            val tempFile = File.createTempFile("email_receipt_", ".pdf", context.cacheDir)
                            FileOutputStream(tempFile).use { fos ->
                                fos.write(pdfAttachment.bytes)
                            }

                            val emailDate = parseEmailDate(rawText) ?: receipt.date
                            val imported = try { identify(scannerService.processEmailReceipt(
                                context = context,
                                pdfFile = tempFile,
                                emailSender = pdfAttachment.sender ?: receipt.sender,
                                emailSubject = pdfAttachment.subject ?: receipt.subject,
                                emailDate = emailDate
                            )) } finally { tempFile.delete() }
                            AppLogger.log("Kassenbon UID $uid (${pdfAttachment.filename}): ${imported.size} Artikel erkannt")
                            products.addAll(imported)
                            receipt.extractedProducts = imported
                        } else {
                            val rawBody = extractHtmlOrTextBody(rawText)
                            if (rawBody.isNotBlank()) {
                                val cleanText = htmlToPlainText(rawBody)
                                val parsedProducts = KassenzettelParser.parseReceiptText(cleanText)
                                if (parsedProducts.isNotEmpty()) {
                                    val effectiveSupermarket = receipt.supermarket
                                    val productsWithMeta = parsedProducts.map { prod ->
                                        prod.copy(
                                            purchaseDate = prod.purchaseDate ?: receipt.date,
                                            supermarket = prod.supermarket ?: effectiveSupermarket,
                                            rawText = prod.rawText?.ifBlank { prod.name } ?: prod.name
                                        )
                                    }
                                    val sanitized = identify(ReceiptImportSanitizer.prepareForImport(context, productsWithMeta))
                                    products.addAll(sanitized)
                                    receipt.extractedProducts = sanitized
                                    AppLogger.log("Kassenbon UID $uid (${receipt.subject}): ${sanitized.size} Artikel aus E-Mail-Text erkannt")
                                } else {
                                    receipt.importFailed = true
                                    receipt.failureReason = "Keine Artikel im E-Mail-Inhalt gefunden"
                                }
                            } else {
                                receipt.importFailed = true
                                receipt.failureReason = "Kein lesbarer Inhalt oder Anhang in E-Mail"
                            }
                        }
                        if (enqueueForReview) {
                            val existing = com.example.myapplication.data.AppDatabase.getDatabase(context)
                                .fridgeItemDao().getImportHashes().toSet()
                            UnconfirmedReceiptsRepository.addItems(receipt.extractedProducts.mapNotNull { prod ->
                                val key = prod.mailImportHash ?: return@mapNotNull null
                                if (key in existing) return@mapNotNull null
                                UnconfirmedReceiptItem(
                                    id = key, rawText = prod.rawText?.ifBlank { prod.name } ?: prod.name,
                                    suggestedName = prod.name, price = prod.price, quantity = prod.quantity,
                                    category = prod.category, unit = prod.unit, sourceFile = receipt.id,
                                    purchaseDate = prod.purchaseDate ?: receipt.date, supermarket = prod.supermarket
                                )
                            })
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (itemErr: Exception) {
                        val safeItemErr = maskSensitiveData(itemErr.message)
                        receipt.importFailed = true
                        receipt.failureReason = safeItemErr ?: "Unbekannter Fehler"
                        AppLogger.log("Fehler bei E-Mail UID $uid: $safeItemErr")
                        Log.e(TAG, "Fehler beim Verarbeiten von E-Mail UID $uid: $safeItemErr", itemErr)
                    }
                }

                sendImapCommand(w, "A99 LOGOUT")
            } catch (e: Exception) {
                val safeErr = maskSensitiveData(e.message)
                AppLogger.log("Fehler beim Importieren der ausgewählten Bons: $safeErr")
                Log.e(TAG, "Fehler beim Importieren der ausgewählten Bons: $safeErr", e)
                throw e
            } finally {
                try { reader?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Readers: ${e.message}") }
                try { writer?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Writers: ${e.message}") }
                try { socket?.close() } catch (e: Exception) { Log.d(TAG, "Fehler beim Schließen des IMAP-Sockets: ${e.message}") }
            }

            emailPrefs.edit().putLong(KEY_LAST_FETCH_TIME, System.currentTimeMillis()).apply()
            products
        }

        suspend fun fetchEmailReceiptsDirectly(
            context: Context,
            host: String? = null,
            user: String? = null,
            pass: String? = null
        ): List<Product> = withContext(Dispatchers.IO) {
            val discovered = try {
                discoverEmailReceipts(context, host, user, pass)
            } catch (e: SocketTimeoutException) {
                throw e
            } catch (e: java.io.IOException) {
                throw e
            } catch (e: Exception) {
                if (e.cause is SocketTimeoutException) throw (e.cause as SocketTimeoutException)
                if (e.cause is java.io.IOException) throw (e.cause as java.io.IOException)
                val safeErr = maskSensitiveData(e.message)
                Log.w(TAG, "Fehler bei discoverEmailReceipts in fetchEmailReceiptsDirectly: $safeErr")
                emptyList()
            }

            val importedProducts = mutableListOf<Product>()
            if (discovered.isNotEmpty()) {
                val fetched = fetchAndProcessSelectedReceipts(context, discovered, host, user, pass)
                importedProducts.addAll(fetched)
            }

            val localFiles = findLocalEmailPdfs(context)
            if (localFiles.isNotEmpty()) {
                AppLogger.log("Gefundene lokale Kassenbon-PDFs: ${localFiles.size}")
            }
            val scannerService = ReceiptScannerService(context)
            for (file in localFiles) {
                try {
                    AppLogger.log("Verarbeite lokale PDF-Datei: ${file.name}")
                    val products = scannerService.processEmailReceipt(
                        context = context,
                        pdfFile = file,
                        emailSender = when {
                            file.name.contains("penny", ignoreCase = true) -> "ebon@mailing.penny.de"
                            file.name.contains("rewe", ignoreCase = true) -> "ebon@mailing.rewe.de"
                            file.name.contains("metro", ignoreCase = true) -> "rechnung@metro.de"
                            else -> "info@kundenkonto.netto-online.de"
                        },
                        emailSubject = file.name,
                        emailDate = file.lastModified()
                    )
                    AppLogger.log("Lokale PDF ${file.name}: ${products.size} Artikel importiert")
                    importedProducts.addAll(products)
                } catch (e: Exception) {
                    val safeErr = maskSensitiveData(e.message)
                    val err = "Fehler beim Verarbeiten lokaler PDF-Datei: $safeErr"
                    AppLogger.log(err)
                    Log.e(TAG, err, e)
                }
            }

            if (importedProducts.isEmpty()) {
                AppLogger.log("E-Mail-Abruf beendet: Keine neuen Kassenbons oder Artikel gefunden.")
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("Keine neuen E-Mail-Bons")
            } else {
                AppLogger.log("E-Mail-Abruf beendet: Insgesamt ${importedProducts.size} Artikel erfolgreich importiert.")
                com.example.myapplication.data.BackgroundTaskMonitor.finishTask("E-Mail-Abruf abgeschlossen: ${importedProducts.size} Bons gefunden")
            }
            importedProducts
        }

        private fun findLocalEmailPdfs(context: Context): List<File> {
            val matched = mutableListOf<File>()
            val dirs = listOf(
                context.cacheDir,
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            )

            val regex = Regex("""(?i).*(rewe.*ebon|penny.*ebon|metro.*rechnung|netto.*kassenbon|ebon.*pdf).*""")
            for (dir in dirs) {
                if (dir != null && dir.exists() && dir.isDirectory) {
                    dir.listFiles()?.forEach { f ->
                        if (f.isFile && f.name.endsWith(".pdf", ignoreCase = true) && regex.matches(f.name)) {
                            matched.add(f)
                        }
                    }
                }
            }
            return matched.distinctBy { it.absolutePath }
        }

        object Folder {
            const val READ_ONLY = 1
            const val READ_WRITE = 2
        }

        class ImapFolder(private val name: String, private val writer: PrintWriter, private val reader: BufferedReader) {
            var messageCount: Int = 0
            var uidValidity = 0L
                private set

            fun open(mode: Int) {
                uidValidity = 0L
                val cmd = if (mode == Folder.READ_ONLY) "EXAMINE" else "SELECT"
                sendImapCommand(writer, "A02 $cmd $name")
                var selectResponse = reader.readLine()
                while (selectResponse != null && !selectResponse.startsWith("A02 ")) {
                    Regex("""(?i)^\* OK \[UIDVALIDITY (\d+)\]""").find(selectResponse)?.let {
                        uidValidity = it.groupValues[1].toLongOrNull() ?: 0L
                    }
                    if (selectResponse.contains("EXISTS", ignoreCase = true)) {
                        val match = Regex("""\*\s+(\d+)\s+EXISTS""", RegexOption.IGNORE_CASE).find(selectResponse)
                        if (match != null) {
                            messageCount = match.groupValues[1].toIntOrNull() ?: 0
                        }
                    }
                    selectResponse = reader.readLine()
                }
                check(selectResponse?.startsWith("A02 OK", ignoreCase = true) == true &&
                    uidValidity in 1L..4294967295L) { "IMAP-Postfach ohne gültige UIDVALIDITY" }
            }

            fun getMessages(start: Int, end: Int): List<String> {
                if (start > end || messageCount == 0) return emptyList()
                return (start..end).map { it.toString() }
            }

            fun fetch(messages: List<String>, fp: FetchProfile) {}
        }

        object Flags {
            enum class Flag { SEEN, ANSWERED, FLAGGED, DELETED, DRAFT, RECENT }
        }

        class FetchProfile {
            enum class Item { ENVELOPE, BODY_STRUCTURE, FULL_BODY }

            private val items = mutableSetOf<Item>()

            fun add(item: Item) {
                items.add(item)
            }

            fun toImap(): String {
                if (items.contains(Item.FULL_BODY)) return "BODY.PEEK[]"
                val parts = mutableListOf<String>()
                if (items.contains(Item.ENVELOPE)) {
                    parts.add("UID")
                    parts.add("FLAGS")
                }
                if (items.contains(Item.BODY_STRUCTURE)) {
                    parts.add("BODYSTRUCTURE")
                }
                if (items.contains(Item.ENVELOPE)) {
                    parts.add("BODY.PEEK[HEADER.FIELDS (FROM TO SUBJECT DATE CONTENT-TYPE)]")
                }
                return if (parts.isEmpty()) "UID FLAGS BODY.PEEK[HEADER.FIELDS (FROM TO SUBJECT DATE CONTENT-TYPE)]" else parts.joinToString(" ")
            }

            companion object {
                fun toImap(item: Item): String = when (item) {
                    Item.ENVELOPE -> "UID FLAGS BODY.PEEK[HEADER.FIELDS (FROM TO SUBJECT DATE CONTENT-TYPE)]"
                    Item.BODY_STRUCTURE -> "BODYSTRUCTURE"
                    Item.FULL_BODY -> "BODY.PEEK[]"
                }
            }
        }

        private fun setFlag(
            id: String,
            flag: Flags.Flag,
            state: Boolean,
            writer: PrintWriter,
            reader: BufferedReader
        ) {
            try {
                val flagStr = when (flag) {
                    Flags.Flag.SEEN -> "\\Seen"
                    Flags.Flag.DELETED -> "\\Deleted"
                    Flags.Flag.FLAGGED -> "\\Flagged"
                    Flags.Flag.ANSWERED -> "\\Answered"
                    Flags.Flag.DRAFT -> "\\Draft"
                    Flags.Flag.RECENT -> "\\Recent"
                }
                val op = if (state) "+FLAGS" else "-FLAGS"
                val tag = "FL$id"
                sendImapCommand(writer, "$tag STORE $id $op ($flagStr)")
                var resp = reader.readLine()
                while (resp != null && !resp.startsWith("$tag ")) {
                    resp = reader.readLine()
                }
                AppLogger.log("E-Mail ID $id als gelesen markiert ($flagStr)")
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Markieren von E-Mail ID $id as $flag: ${e.message}")
            }
        }

        private fun unfoldHeaders(raw: String): String =
            raw.replace(Regex("""\r?\n[ \t]+"""), " ")

        private fun decodeMimeEncodedWords(input: String): String {
            // RFC 2047: Leerzeichen zwischen direkt aufeinanderfolgenden encoded-words entfernen
            var result = input.replace(Regex("""\?=\s+=\?"""), "?==?")
            try {
                val b64Pattern = Regex("""=\?([^?]+)\?b\?([^?]+)\?=""", RegexOption.IGNORE_CASE)
                result = b64Pattern.replace(result) { match ->
                    val charsetName = match.groupValues[1]
                    try {
                        val cs = java.nio.charset.Charset.forName(charsetName)
                        String(Base64.decode(match.groupValues[2], Base64.DEFAULT), cs)
                    } catch (e: Exception) {
                        Log.d(TAG, "MIME-Base64-Dekodierung mit Charset $charsetName fehlgeschlagen: ${e.message}")
                        try {
                            String(Base64.decode(match.groupValues[2], Base64.DEFAULT), Charsets.UTF_8)
                        } catch (fallbackErr: Exception) {
                            Log.d(TAG, "MIME-Base64-UTF-8-Fallback fehlgeschlagen: ${fallbackErr.message}")
                            match.value
                        }
                    }
                }

                val qpPattern = Regex("""=\?([^?]+)\?q\?([^?]+)\?=""", RegexOption.IGNORE_CASE)
                result = qpPattern.replace(result) { match ->
                    val charsetName = match.groupValues[1]
                    try {
                        decodeQuotedPrintable(match.groupValues[2].replace("_", " "), charsetName)
                    } catch (e: Exception) {
                        Log.d(TAG, "MIME-Quoted-Printable-Dekodierung fehlgeschlagen: ${e.message}")
                        match.value
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fehler bei decodeMimeEncodedWords: ${e.message}")
            }
            return result
        }

        private fun extractSender(raw: String): String? {
            val unfolded = unfoldHeaders(raw)
            val fromMatch = Regex("""(?i)^From:\s*(.*)$""", RegexOption.MULTILINE).find(unfolded) ?: return null
            return decodeMimeEncodedWords(fromMatch.groupValues[1].trim())
        }

        private fun extractSubject(raw: String): String? {
            val unfolded = unfoldHeaders(raw)
            val subjectMatch = Regex("""(?i)^Subject:\s*(.*)$""", RegexOption.MULTILINE).find(unfolded) ?: return null
            return decodeMimeEncodedWords(subjectMatch.groupValues[1].trim())
        }

        internal data class ExtractedAttachment(
            val bytes: ByteArray,
            val filename: String,
            val sender: String?,
            val subject: String?
        )

        private fun sanitizePdfFilename(rawFilename: String?): String {
            val cleaned = (rawFilename ?: "ebon.pdf")
                .trim()
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .ifBlank { "ebon.pdf" }
            return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
        }

        private fun decodeBase64Payload(body: String): ByteArray? {
            val b64Lines = body.lineSequence()
                .map { it.trim() }
                .takeWhile { line ->
                    line.isEmpty() || line.all { ch ->
                        ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '+' || ch == '/' || ch == '='
                    }
                }
                .filter { it.isNotEmpty() }
                .joinToString("")
            val candidate = if (b64Lines.length >= 16) b64Lines else body.replace(Regex("""\s+"""), "")
            if (candidate.isEmpty()) return null
            return try {
                Base64.decode(candidate, Base64.DEFAULT)
            } catch (e: Exception) {
                Log.d(TAG, "Base64-Payload-Dekodierung fehlgeschlagen: ${e.message}")
                null
            }
        }

        internal fun extractPdfAttachmentFromRawEmail(raw: String): ExtractedAttachment? {
            try {
                val sender = extractSender(raw)
                val subject = extractSubject(raw)
                val unfoldedRaw = unfoldHeaders(raw)

                val boundaryMatches = Regex("""(?i)boundary=["']?([^"';\r\n]+)["']?""").findAll(unfoldedRaw)
                val boundaries = boundaryMatches.map { it.groupValues[1].trim() }.distinct().toList()
                for (boundary in boundaries) {
                    val parts = raw.split("--$boundary")
                    for (part in parts) {
                        val headerBodySplit = part.split(Regex("""\r?\n\r?\n"""), limit = 2)
                        if (headerBodySplit.size < 2) continue
                        val partHeaders = unfoldHeaders(headerBodySplit[0])
                        val partBody = headerBodySplit[1].substringBefore("--")

                        val filenames = extractAttachmentFilenames(partHeaders)
                        val pdfFilename = filenames.firstOrNull { it.endsWith(".pdf", ignoreCase = true) }
                            ?: filenames.firstOrNull()

                        val hasPdfExtension = pdfFilename?.endsWith(".pdf", ignoreCase = true) == true ||
                            partHeaders.contains(".pdf", ignoreCase = true)
                        val hasPdfMime = partHeaders.contains("application/pdf", ignoreCase = true)
                        val isOctetOrBinaryPart = partHeaders.contains("application/octet-stream", ignoreCase = true) ||
                            partHeaders.contains("Content-Disposition: attachment", ignoreCase = true) ||
                            partHeaders.contains("Content-Transfer-Encoding: base64", ignoreCase = true)

                        if (hasPdfExtension || hasPdfMime || isOctetOrBinaryPart) {
                            val safeFilename = sanitizePdfFilename(pdfFilename)

                            val decoded = decodeBase64Payload(partBody)
                            if (decoded != null && isPdfBytes(decoded)) {
                                return ExtractedAttachment(decoded, safeFilename, sender, subject)
                            }

                            val trimmedRaw = partBody.trimStart()
                            if (trimmedRaw.startsWith("%PDF-")) {
                                val rawPdfBytes = trimmedRaw.toByteArray(Charsets.ISO_8859_1)
                                if (isPdfBytes(rawPdfBytes)) {
                                    return ExtractedAttachment(rawPdfBytes, safeFilename, sender, subject)
                                }
                            }
                        }
                    }
                }

                val directPdfPattern = Regex("""(?s)(JVBERi0[A-Za-z0-9+/=\r\n]{100,})""")
                val directMatch = directPdfPattern.find(raw)
                if (directMatch != null) {
                    val decoded = decodeBase64Payload(directMatch.groupValues[1].substringBefore("--"))
                    if (decoded != null && isPdfBytes(decoded)) {
                        val hintedName = extractAttachmentFilenames(raw).firstOrNull { it.endsWith(".pdf", ignoreCase = true) }
                        return ExtractedAttachment(decoded, sanitizePdfFilename(hintedName), sender, subject)
                    }
                }

                val genericB64Pattern = Regex("""(?i)Content-Transfer-Encoding:\s*base64\s*\r?\n\r?\n([A-Za-z0-9+/=\r\n]{100,})""")
                val genericMatches = genericB64Pattern.findAll(raw)
                for (match in genericMatches) {
                    val decoded = decodeBase64Payload(match.groupValues[1].substringBefore("--"))
                    if (decoded != null && isPdfBytes(decoded)) {
                        val hintedName = extractAttachmentFilenames(raw).firstOrNull { it.endsWith(".pdf", ignoreCase = true) }
                        return ExtractedAttachment(decoded, sanitizePdfFilename(hintedName), sender, subject)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Fehler beim Extrahieren des PDF-Anhangs: ${e.message}", e)
            }
            return null
        }

        private fun extractHtmlOrTextBody(raw: String): String {
            try {
                val boundaryMatches = Regex("""(?i)boundary=["']?([^"';\r\n]+)["']?""").findAll(raw)
                val boundaries = boundaryMatches.map { it.groupValues[1].trim() }.distinct().toList()
                for (boundary in boundaries) {
                    val parts = raw.split("--$boundary")
                    for (part in parts) {
                        val headerBodySplit = part.split(Regex("""\r?\n\r?\n"""), limit = 2)
                        if (headerBodySplit.size < 2) continue
                        val partHeaders = headerBodySplit[0]
                        val partBody = headerBodySplit[1].substringBefore("--")

                        if (partHeaders.contains("text/html", ignoreCase = true) || partHeaders.contains("text/plain", ignoreCase = true)) {
                            var body = partBody
                            if (partHeaders.contains("base64", ignoreCase = true)) {
                                try {
                                    val cleanB64 = body.replace("\r", "").replace("\n", "").replace(" ", "").trim()
                                    body = String(Base64.decode(cleanB64, Base64.DEFAULT), Charsets.UTF_8)
                                } catch (e: Exception) {
                                    Log.d(TAG, "Base64-Body-Dekodierung fehlgeschlagen: ${e.message}")
                                }
                            } else if (partHeaders.contains("quoted-printable", ignoreCase = true)) {
                                val charsetMatch = Regex("""(?i)charset=["']?([^"';\r\n]+)["']?""").find(partHeaders)
                                val cs = charsetMatch?.groupValues?.get(1)?.trim() ?: "UTF-8"
                                body = decodeQuotedPrintable(body, cs)
                            }
                            return body
                        }
                    }
                }
                return raw
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Extrahieren des E-Mail-Bodys: ${e.message}")
                return raw
            }
        }

        private fun isPdfBytes(bytes: ByteArray): Boolean {
            if (bytes.size < 5) return false
            return bytes[0] == 0x25.toByte() && // '%'
                bytes[1] == 0x50.toByte() && // 'P'
                bytes[2] == 0x44.toByte() && // 'D'
                bytes[3] == 0x46.toByte() && // 'F'
                bytes[4] == 0x2D.toByte()    // '-'
        }

        private fun parseEmailDate(headerText: String): Long? {
            try {
                val dateMatch = Regex("""(?i)^Date:\s*(.*)$""", RegexOption.MULTILINE).find(headerText) ?: return null
                var dateStr = dateMatch.groupValues[1].trim()
                dateStr = dateStr.replace(Regex("""\([A-Za-z\s]+\)$"""), "").trim()

                val formats = listOf(
                    SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
                    SimpleDateFormat("dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
                    SimpleDateFormat("EEE, dd MMM yyyy HH:mm Z", Locale.ENGLISH),
                    SimpleDateFormat("dd MMM yyyy HH:mm Z", Locale.ENGLISH)
                )

                for (fmt in formats) {
                    try {
                        fmt.isLenient = true
                        val parsed = fmt.parse(dateStr)
                        if (parsed != null) return parsed.time
                    } catch (e: Exception) {
                        Log.d(TAG, "Datumsformat ${fmt.toPattern()} passte nicht: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Fehler beim Parsen des E-Mail-Datums: ${e.message}")
            }
            return null
        }

        private fun decodeQuotedPrintable(input: String, charsetName: String): String {
            try {
                val baos = java.io.ByteArrayOutputStream()
                val chars = input.toCharArray()
                var i = 0
                while (i < chars.size) {
                    val c = chars[i]
                    if (c == '=') {
                        if (i + 2 < chars.size) {
                            val hex = "" + chars[i + 1] + chars[i + 2]
                            if (hex.equals("\r\n", ignoreCase = true) || hex.equals("\n", ignoreCase = true)) {
                                i += 3
                                continue
                            }
                            try {
                                val b = hex.toInt(16).toByte()
                                baos.write(b.toInt())
                                i += 3
                                continue
                            } catch (e: Exception) {
                                Log.d(TAG, "Ungültige Quoted-Printable-Sequenz: ${e.message}")
                            }
                        }
                    }
                    baos.write(c.code)
                    i++
                }
                val cs = try {
                    java.nio.charset.Charset.forName(charsetName)
                } catch (e: Exception) {
                    Log.d(TAG, "Unbekannter Zeichensatz $charsetName, nutze UTF-8: ${e.message}")
                    Charsets.UTF_8
                }
                return String(baos.toByteArray(), cs)
            } catch (e: Exception) {
                Log.d(TAG, "Fehler bei decodeQuotedPrintable: ${e.message}")
                return input
            }
        }

        private fun htmlToPlainText(html: String): String {
            return html
                .replace(Regex("(?i)<br\\s*/?>"), "\n")
                .replace(Regex("(?i)</p>"), "\n")
                .replace(Regex("(?i)</tr>"), "\n")
                .replace(Regex("(?i)</li>"), "\n")
                .replace(Regex("<[^>]*>"), "")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .trim()
        }
    }
}
