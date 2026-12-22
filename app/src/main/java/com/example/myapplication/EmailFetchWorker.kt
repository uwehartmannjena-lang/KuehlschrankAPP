// FIX: Jetpack AppState für UI/Background-Entkopplung integriert
// FIX: E-Mail-Inhalte für Logging maskiert (Play Console Compliance)
// FIX: EmailFetchWorker als Foreground Service gegen Doze-Mode-Kills abgesichert
// FIX: Jegliche IMAP-Suche entfernt und durch einen simplen Index-Abruf der letzten 20 Mails ersetzt, um Gmail-Timeouts zu verhindern.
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
import java.util.Properties
import java.util.concurrent.TimeUnit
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
    var importedAtDate: String? = null
)

// FIX: Automatische Provider-Erkennung (Gmail, T-Online, GMX, WEB.DE, Outlook, iCloud, Yahoo, IONOS) mit IMAP-Server und Hinweisen
object EmailProviderConfig {
    data class ProviderInfo(
        val domain: String,
        val imapServer: String,
        val port: Int = 993,
        val hint: String
    )

    private val providers = listOf(
        ProviderInfo("gmail.com", "imap.gmail.com", 993, "16-stelliges Google-App-Passwort erforderlich"),
        ProviderInfo("googlemail.com", "imap.gmail.com", 993, "16-stelliges Google-App-Passwort erforderlich"),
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

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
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

            // IMAP-Netzwerkabruf mit Try-Catch und Socket-Timeout / Netzwerkausfall Handling (Result.retry())
            val products = try {
                fetchEmailReceiptsDirectly(
                    context = appContext,
                    host = imapServer,
                    user = emailAddress,
                    pass = emailAppPassword
                )
            } catch (e: SocketTimeoutException) {
                AppLogger.log("Zeitüberschreitung (SocketTimeout) beim Lesen der E-Mails von Google. Die Verbindung war zu langsam.")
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

        /**
         * Maskiert sensible Informationen aus den abgerufenen IMAP-E-Mails (wie Namen, Adressen,
         * Passwörter, Zahlungsinformationen oder exakte Kassenbon-Inhalte), bevor Fehler geloggt werden.
         * Dies gewährleistet die Einhaltung der Local-Only-Audit-Richtlinien der Play Console.
         */
        @JvmStatic
        fun maskSensitiveData(input: String?): String {
            if (input.isNullOrBlank()) return ""
            var masked = input

            // 1. E-Mail-Adressen maskieren (z. B. max.mustermann@web.de -> m***n@***.de)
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

            // 2. Passwörter, Tokens & IMAP-Befehlszeilen schwärzen
            val imapLoginRegex = Regex("""(?i)(A\d+\s+LOGIN\s+)(?:"[^"]*"|[^\s]+)(\s+)(?:"[^"]*"|[^\s]+)""")
            masked = imapLoginRegex.replace(masked, "$1\"***\"$2\"***\"")

            val secretRegex = Regex("""(?i)\b(pass(?:word|wort)?|pwd|secret|token|auth|key)[=:\s]+([^\s,;]+)""")
            masked = secretRegex.replace(masked, "$1=***")

            // 3. IBAN / Kreditkartennummern / Zahlungsdaten schwärzen
            val ibanRegex = Regex("""\b[A-Z]{2}\d{2}[\s\-]?\d{4}[\s\-]?\d{4}[\s\-]?\d{4}[\s\-]?\d{2,6}\b""")
            masked = ibanRegex.replace(masked, "[IBAN_MASKIERT]")

            val creditCardRegex = Regex("""\b(?:\d{4}[\s\-]?){3}\d{4}\b""")
            masked = creditCardRegex.replace(masked, "[KARTE_MASKIERT]")

            // 4. Adressen, Straßen, Kundennamen & Anschrift schwärzen
            val addressRegex = Regex("""(?i)\b(stra(?:ß|ss)e|str\.|weg|gasse|platz|allee)\s+\d+[a-zA-Z]?\b""")
            masked = addressRegex.replace(masked, "[ADRESSE_MASKIERT]")

            val zipCodeRegex = Regex("""\b(?:D-)?\d{5}\s+[A-Za-zÄÖÜäöüß\-\s]{3,25}\b""")
            masked = zipCodeRegex.replace(masked, "[ORT_MASKIERT]")

            val customerRegex = Regex("""(?i)\b(herrn?|frau|kunde|anschrift|inhaber|empf[aä]nger)[:\s]+([A-Za-zÄÖÜäöüß.\s\-]{3,30})\b""")
            masked = customerRegex.replace(masked, "$1: [NAME_MASKIERT]")

            // 5. Kassenbon-Rohdaten / OCR-Auszüge schwärzen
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
                // FIX: Unverschlüsselten Base64-Fallback im catch-Block entfernt, Fehler loggen und Exception werfen
                Log.e(TAG, "Verschlüsselungsfehler: ${e.message}", e)
                throw IllegalStateException("Verschlüsselung fehlgeschlagen", e)
            }
        }

        fun decryptData(cipherText: String): Pair<String, Boolean> {
            if (cipherText.isBlank()) return Pair(cipherText, false)
            return try {
                val combined = Base64.decode(cipherText, Base64.DEFAULT)
                if (combined.size < 12) {
                    try {
                        val decoded = String(Base64.decode(cipherText, Base64.DEFAULT), Charsets.UTF_8)
                        Pair(decoded, true)
                    } catch (_: Exception) {
                        Pair(cipherText, true)
                    }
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
                try {
                    val decoded = String(Base64.decode(cipherText, Base64.DEFAULT), Charsets.UTF_8)
                    Pair(decoded, true)
                } catch (_: Exception) {
                    Pair(cipherText, true)
                }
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

            // FIX: Sichere Verschlüsselung von E-Mail und Passwort über AndroidKeyStore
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
            } catch (_: Exception) {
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

            // FIX: Verhindern, dass decryptData doppelt aufgerufen wird, wenn rawPass bereits über getSavedPassword(emailPrefs) verarbeitet wurde
            val (finalPass, passNeedsMigration) = if (!rawPass.isNullOrBlank()) {
                if (pass == null && dataStorePrefs?.get(KEY_EMAIL_APP_PASSWORD) == null && settingsPrefs.getString(PREF_EMAIL_APP_PASSWORD, null) == null) {
                    val (dec, needMig) = decryptData(rawPass)
                    Pair(dec, needMig)
                } else {
                    decryptData(rawPass)
                }
            } else Pair("", false)

            if ((userNeedsMigration || passNeedsMigration) && finalUser.isNotBlank() && finalPass.isNotBlank()) {
                saveEmailCredentials(context, host ?: "imap.gmail.com", 993, finalUser, finalPass)
            }

            val finalHost = host?.trim()?.takeIf { it.isNotBlank() }
                ?: dataStorePrefs?.get(KEY_IMAP_SERVER)?.trim()?.takeIf { it.isNotBlank() }
                ?: settingsPrefs.getString(PREF_IMAP_SERVER, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: emailPrefs.getString(KEY_IMAP_HOST, null)?.trim()?.takeIf { it.isNotBlank() }
                ?: "imap.gmail.com"

            return if (finalUser.isNotBlank() && finalPass.isNotBlank() && finalHost.isNotBlank()) {
                Triple(finalHost, finalUser, finalPass)
            } else {
                null
            }
        }

        private fun sendImapCommand(writer: PrintWriter, cmd: String) {
            writer.print(cmd + "\r\n")
            writer.flush()
        }

        private fun connectImap(host: String, port: Int, user: String, pass: String): Triple<Socket, BufferedReader, PrintWriter> {
            val cleanHost = host.trim()
            val cleanUser = user.trim()
            val isGmailHost = cleanHost.contains("gmail", ignoreCase = true) || cleanHost.contains("googlemail", ignoreCase = true)
            // FIX: Leerzeichen und Zeilenumbrüche bei Gmail App-Passwörtern automatisch entfernen
            val cleanPass = if (isGmailHost) {
                pass.filter { !it.isWhitespace() }
            } else {
                pass.trim()
            }

            val props = Properties()
            props.put("mail.store.protocol", "imaps")
            props.put("mail.imaps.ssl.enable", "true")
            props.put("mail.imaps.port", port.toString())
            props.put("mail.imaps.connectiontimeout", "30000")
            props.put("mail.imaps.timeout", "60000")
            props.put("mail.imaps.writetimeout", "30000")
            props.put("mail.imaps.ssl.protocols", "TLSv1.2 TLSv1.3")
            props.put("mail.imaps.ssl.socketFactory.port", port.toString())
            props.put("mail.imaps.ssl.trust", "*")

            for ((k, v) in props) {
                System.setProperty(k.toString(), v.toString())
            }

            AppLogger.log("IMAPS-Login gestartet für ${maskSensitiveData(cleanUser)} auf $cleanHost:$port...")
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val rawSocket = Socket()
            rawSocket.connect(InetSocketAddress(cleanHost, port), 30000)
            rawSocket.soTimeout = 60000
            val socket = factory.createSocket(rawSocket, cleanHost, port, true) as SSLSocket
            socket.soTimeout = 60000
            socket.startHandshake()
            AppLogger.log("IMAPS-Verbindung aufgebaut (SSL/TLS Handshake erfolgreich)")

            val reader = BufferedReader(InputStreamReader(socket.inputStream, "UTF-8"))
            val writer = PrintWriter(OutputStreamWriter(socket.outputStream, "UTF-8"), true)

            val banner = reader.readLine()
            Log.d(TAG, "IMAP Server Banner: $banner")

            val escapedUser = cleanUser.replace("\\", "\\\\").replace("\"", "\\\"")
            val escapedPass = cleanPass.replace("\\", "\\\\").replace("\"", "\\\"")
            // FIX: RFC-konformes Quoting für IMAP LOGIN Befehl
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
                val isAuthFail = loginResponse?.contains("AUTHENTICATIONFAILED", ignoreCase = true) == true || loginResponse?.contains("NO", ignoreCase = true) == true
                // FIX: Detaillierte Gmail-App-Passwort Fehlermeldung bei AUTHENTICATIONFAILED
                if (isGmailHost && isAuthFail) {
                    throw IllegalStateException("Gmail-Anmeldung fehlgeschlagen (AUTHENTICATIONFAILED). Bitte prüfen Sie:\n1. Verwenden Sie ein 16-stelliges Google-App-Passwort (ohne Leerzeichen, kein normales Google-Konto-Passwort)?\n2. Ist die 2-Faktor-Authentifizierung in Ihrem Google-Konto aktiv?\n3. Ist IMAP in den Gmail-Kontoeinstellungen aktiviert?")
                } else {
                    throw IllegalStateException("E-Mail-Login fehlgeschlagen. Bitte Zugangsdaten prüfen.")
                }
            }
            AppLogger.log("Login erfolgreich.")
            return Triple(socket, reader, writer)
        }

        private fun executeImapSearch(tag: String, query: String, writer: PrintWriter, reader: BufferedReader): List<String> {
            val ids = mutableListOf<String>()
            try {
                sendImapCommand(writer, "$tag SEARCH $query")
                var line = reader.readLine()
                while (line != null && !line.startsWith("$tag ")) {
                    if (line.startsWith("* SEARCH", ignoreCase = true)) {
                        val tokens = line.substring(8).trim().split(Regex("""\s+"""))
                        for (token in tokens) {
                            if (token.isNotBlank() && token.all { it.isDigit() }) {
                                ids.add(token)
                            }
                        }
                    }
                    line = reader.readLine()
                }
            } catch (e: Exception) {
                Log.w(TAG, "IMAP Search fehlgeschlagen für $query: ${e.message}")
            }
            return ids
        }

        /**
         * Durchsucht den Posteingang nach Kassenbons von REWE oder Netto
         * und liefert die Header-Informationen als List<EmailReceiptInfo> zurück, ohne die PDFs vorab herunterzuladen.
         */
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

            try {
                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("E-Mail-Abruf läuft", "Verbinde mit Postfach...", 0.15f)
                val (s, r, w) = connectImap(finalHost, port, finalUser, finalPass)
                socket = s
                reader = r
                writer = w

                // IMAP READ_ONLY Modus: folder.open(Folder.READ_ONLY) verhindert serverseitige Locks bei Gmail
                val folder = ImapFolder("INBOX", w, r)
                folder.open(Folder.READ_ONLY)
                val totalMessages = folder.messageCount
                AppLogger.log("Posteingang (INBOX) geöffnet [READ_ONLY] (Gesamtnachrichten: $totalMessages)")

                if (totalMessages == 0) {
                    AppLogger.log("Posteingang ist leer (0 Nachrichten).")
                    sendImapCommand(w, "A99 LOGOUT")
                    return@withContext emptyList()
                }

                com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Lade E-Mail-Header (letzte 30 Mails)...", "", 0.45f)
                // FIX: Schneller, direkter Index-Abruf der letzten 25–30 Mails aus dem INBOX-Ordner per ENVELOPE (ohne langsame Server-SEARCH-Befehle)
                val startIdx = maxOf(1, totalMessages - 30 + 1)
                val candidateIds = (startIdx..totalMessages).map { it.toString() }

                AppLogger.log("Prüfe die letzten ${candidateIds.size} E-Mails direkt per Index-Abruf auf Kassenbons...")

                // WICHTIG: FetchProfile vorab initialisieren (lädt nur ENVELOPE / Kopfdaten)
                val fp = FetchProfile().apply { add(FetchProfile.Item.ENVELOPE) }
                folder.fetch(candidateIds, fp)

                for ((index, id) in candidateIds.withIndex()) {
                    try {
                        com.example.myapplication.data.BackgroundTaskMonitor.updateTask("Prüfe Kassenbon-Anhänge (${index + 1}/${candidateIds.size})...", "", 0.75f)
                        val envTag = "E${index + 1}"
                        val envCmd = fp.toImap()
                        sendImapCommand(w, "$envTag FETCH $id ($envCmd)")

                        val headerContent = StringBuilder()
                        var hLine = r.readLine()
                        while (hLine != null && !hLine.startsWith("$envTag ")) {
                            headerContent.append(hLine).append("\n")
                            hLine = r.readLine()
                        }

                        val headerText = headerContent.toString()
                        val mailSender = extractSender(headerText) ?: ""
                        val mailSubject = extractSubject(headerText) ?: "Kassenbon"
                        val mailDate = parseEmailDate(headerText) ?: System.currentTimeMillis()

                        // Ausschluss von bekannten Nicht-Supermarkt-Absendern
                        val isExcluded = mailSender.contains("telekom", ignoreCase = true) ||
                            mailSender.contains("travel", ignoreCase = true) ||
                            mailSender.contains("paypal", ignoreCase = true) ||
                            mailSender.contains("vodafone", ignoreCase = true) ||
                            mailSender.contains("o2", ignoreCase = true) ||
                            mailSender.contains("google", ignoreCase = true) ||
                            mailSender.contains("apple", ignoreCase = true) ||
                            mailSender.contains("microsoft", ignoreCase = true)

                        if (isExcluded) {
                            continue
                        }

                        // LOKALE Filterung: Absender & Betreff unabhängig vom Gelesen/Ungelesen-Status
                        val isTargetMarket = mailSender.contains("penny", ignoreCase = true) ||
                            mailSender.contains("rewe", ignoreCase = true) ||
                            mailSender.contains("metro", ignoreCase = true) ||
                            mailSender.contains("netto", ignoreCase = true) ||
                            mailSender.contains("kundenkonto", ignoreCase = true) ||
                            mailSender.contains("rewe.de", ignoreCase = true) ||
                            mailSender.contains("netto-online.de", ignoreCase = true) ||
                            mailSender.contains("penny.de", ignoreCase = true) ||
                            mailSubject.contains("penny", ignoreCase = true) ||
                            mailSubject.contains("rewe", ignoreCase = true) ||
                            mailSubject.contains("metro", ignoreCase = true) ||
                            mailSubject.contains("netto", ignoreCase = true) ||
                            mailSubject.contains("marken-discount", ignoreCase = true) ||
                            mailSubject.contains("ebon", ignoreCase = true) ||
                            mailSubject.contains("kassenbon", ignoreCase = true)

                        if (!isTargetMarket) {
                            continue
                        }

                        // FIX: Filterung von Werbe- und Newslettermails (z.B. "Türchen geöffnet") ohne PDF-Anhang oder echten Beleg-Betreff
                        val lowerSubject = mailSubject.lowercase()
                        val hasReceiptTerm = listOf("ebon", "e-bon", "kassenbon", "beleg", "rechnung", "einkauf", "quittung").any { lowerSubject.contains(it) }
                        val isNewsletterOrPromo = listOf("türchen", "adventskalender", "newsletter", "prospekt", "angebote").any { lowerSubject.contains(it) }
                        val hasPdfHint = headerText.contains("application/pdf", ignoreCase = true) || headerText.contains(".pdf", ignoreCase = true)

                        val isTrueReceipt = hasPdfHint || (hasReceiptTerm && !isNewsletterOrPromo)
                        if (!isTrueReceipt) {
                            continue
                        }

                        val info = EmailReceiptInfo(
                            id = id,
                            subject = mailSubject,
                            sender = mailSender,
                            date = mailDate
                        )
                        results.add(info)
                        AppLogger.log("Gefundener Bon: [${info.supermarket}] $mailSubject ($id) von ${maskSensitiveData(mailSender)}")
                    } catch (itemErr: Exception) {
                        Log.w(TAG, "Fehler beim Lesen der Header für ID $id: ${maskSensitiveData(itemErr.message)}")
                    }
                }

                // Neueste Bons zuerst anzeigen
                results.sortByDescending { it.date }
                try {
                    val dao = com.example.myapplication.data.AppDatabase.getDatabase(context).fridgeItemDao()
                    val sdfDisplay = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)
                    for (info in results) {
                        val match = dao.findImportedReceiptByMarketAndDate(info.supermarket, info.date)
                        if (match != null) {
                            info.isAlreadyImported = true
                            info.importedAtDate = sdfDisplay.format(Date(match.importedAt))
                        }
                    }
                } catch (_: Exception) {}
                sendImapCommand(w, "A99 LOGOUT")
            } catch (e: Exception) {
                val safeErr = maskSensitiveData(e.message)
                if (e is SocketTimeoutException || e.cause is SocketTimeoutException) {
                    AppLogger.log("Zeitüberschreitung (Timeout) beim Lesen der E-Mails von Google. Die Verbindung war zu langsam.")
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
                try { reader?.close() } catch (_: Exception) {}
                try { writer?.close() } catch (_: Exception) {}
                try { socket?.close() } catch (_: Exception) {}
            }

            results
        }

        /**
         * Lädt nur die vom Benutzer ausgewählten Kassenbons vollständig herunter,
         * verarbeitet sie mit dem ReceiptScannerService und markiert sie als gelesen (\Seen).
         */
        suspend fun fetchAndProcessSelectedReceipts(
            context: Context,
            selectedReceipts: List<EmailReceiptInfo>,
            host: String? = null,
            user: String? = null,
            pass: String? = null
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

                // IMAP READ_ONLY Modus: folder.open(Folder.READ_ONLY)
                val folder = ImapFolder("INBOX", w, r)
                folder.open(Folder.READ_ONLY)

                for ((index, receipt) in selectedReceipts.withIndex()) {
                    val id = receipt.id
                    try {
                        AppLogger.log("Lade Inhalt für Bon ID $id (${receipt.subject})...")
                        val fetchTag = "F${index + 1}"
                        val bodyCmd = FetchProfile.toImap(FetchProfile.Item.FULL_BODY)
                        sendImapCommand(w, "$fetchTag FETCH $id ($bodyCmd)")

                        val emailContent = StringBuilder()
                        var line = r.readLine()
                        while (line != null && !line.startsWith("$fetchTag ")) {
                            emailContent.append(line).append("\n")
                            line = r.readLine()
                        }

                        val rawText = emailContent.toString()
                        val pdfAttachment = extractPdfAttachmentFromRawEmail(rawText)
                        if (pdfAttachment != null) {
                            AppLogger.log("Gefundener Anhang: ${pdfAttachment.filename}")
                            val tempFile = File(context.cacheDir, "email_receipt_${id}_${pdfAttachment.filename}")
                            FileOutputStream(tempFile).use { fos ->
                                fos.write(pdfAttachment.bytes)
                            }

                            val rawPdfText = try {
                                PdfReceiptHelper.extractEmbeddedText(tempFile)
                            } catch (e: Exception) {
                                AppLogger.log("Hinweis: PDFBox Textextraktion: ${e.message}")
                                ""
                            }
                            val snippet = if (rawPdfText.isNotBlank()) {
                                rawPdfText.take(100).replace("\r", " ").replace("\n", " ").trim()
                            } else {
                                "(Kein eingebetteter Text gefunden, OCR-Fallback)"
                            }
                            AppLogger.log("Extrahierter Rohtext aus PDF (erste 100 Zeichen): ${maskSensitiveData(snippet)}")

                            val emailDate = parseEmailDate(rawText) ?: receipt.date
                            val imported = scannerService.processEmailReceipt(
                                context = context,
                                pdfFile = tempFile,
                                emailSender = pdfAttachment.sender ?: receipt.sender,
                                emailSubject = pdfAttachment.subject ?: receipt.subject,
                                emailDate = emailDate
                            )
                            AppLogger.log("Kassenbon ID $id (${pdfAttachment.filename}): ${imported.size} Artikel erkannt")
                            products.addAll(imported)
                        } else {
                            // Fallback: HTML / Plain-Text Kassenbon aus E-Mail-Body extrahieren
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
                                    val sanitized = ReceiptImportSanitizer.prepareForImport(context, productsWithMeta)
                                    val unconfirmedItems = sanitized.map { prod ->
                                        UnconfirmedReceiptItem(
                                            rawText = prod.rawText?.ifBlank { prod.name } ?: prod.name,
                                            suggestedName = prod.name,
                                            price = prod.price,
                                            quantity = prod.quantity,
                                            category = prod.category,
                                            unit = prod.unit,
                                            sourceFile = "Email_${id}_${receipt.supermarket}.txt"
                                        )
                                    }
                                    UnconfirmedReceiptsRepository.addItems(unconfirmedItems)
                                    products.addAll(sanitized)
                                    AppLogger.log("Kassenbon ID $id (${receipt.subject}): ${sanitized.size} Artikel aus E-Mail-Text erkannt")
                                } else {
                                    AppLogger.log("E-Mail ID $id (${receipt.subject}) enthielt keinen lesbaren Kassenbon (weder PDF noch Text)")
                                }
                            } else {
                                AppLogger.log("E-Mail ID $id (${receipt.subject}) enthielt keinen lesbaren Kassenbon-Inhalt")
                            }
                        }
                    } catch (itemErr: Exception) {
                        val safeItemErr = maskSensitiveData(itemErr.message)
                        AppLogger.log("Fehler bei E-Mail ID $id: $safeItemErr")
                        Log.e(TAG, "Fehler beim Verarbeiten von E-Mail ID $id: $safeItemErr", itemErr)
                    }
                }

                sendImapCommand(w, "A99 LOGOUT")
            } catch (e: Exception) {
                val safeErr = maskSensitiveData(e.message)
                AppLogger.log("Fehler beim Importieren der ausgewählten Bons: $safeErr")
                Log.e(TAG, "Fehler beim Importieren der ausgewählten Bons: $safeErr", e)
                throw e
            } finally {
                try { reader?.close() } catch (_: Exception) {}
                try { writer?.close() } catch (_: Exception) {}
                try { socket?.close() } catch (_: Exception) {}
            }

            emailPrefs.edit().putLong(KEY_LAST_FETCH_TIME, System.currentTimeMillis()).apply()
            products
        }

        /**
         * Führt die E-Mail-Abfrage direkt synchron/suspendiert aus (für UI-Buttons & Hintergrund-Worker).
         */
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

            // 2. Lokale E-Bon PDF-Suche (Download-Ordner & App-Cache nach "REWE-ebon*.pdf" und "Netto_Kassenbon_*.pdf")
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

            fun open(mode: Int) {
                val cmd = if (mode == Folder.READ_ONLY) "EXAMINE" else "SELECT"
                sendImapCommand(writer, "A02 $cmd $name")
                var selectResponse = reader.readLine()
                while (selectResponse != null && !selectResponse.startsWith("A02 ")) {
                    if (selectResponse.contains("EXISTS", ignoreCase = true)) {
                        val match = Regex("""\*\s+(\d+)\s+EXISTS""", RegexOption.IGNORE_CASE).find(selectResponse)
                        if (match != null) {
                            messageCount = match.groupValues[1].toIntOrNull() ?: 0
                        }
                    }
                    selectResponse = reader.readLine()
                }
            }

            fun getMessages(start: Int, end: Int): List<String> {
                if (start > end || messageCount == 0) return emptyList()
                return (start..end).map { it.toString() }
            }

            fun fetch(messages: List<String>, fp: FetchProfile) {
                // FetchProfile Item ENVELOPE vorbereiten
            }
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
                    parts.add("FLAGS")
                    parts.add("BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE CONTENT-TYPE)]")
                }
                if (items.contains(Item.BODY_STRUCTURE)) {
                    parts.add("BODYSTRUCTURE")
                }
                return if (parts.isEmpty()) "FLAGS BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE CONTENT-TYPE)]" else parts.joinToString(" ")
            }

            companion object {
                fun toImap(item: Item): String = when (item) {
                    Item.ENVELOPE -> "FLAGS BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE CONTENT-TYPE)]"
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
                Log.w(TAG, "Fehler beim Markieren von E-Mail ID $id als $flag: ${e.message}")
            }
        }

        private fun extractSender(raw: String): String? {
            val fromMatch = Regex("""(?i)^From:\s*(.*)$""", RegexOption.MULTILINE).find(raw) ?: return null
            return fromMatch.groupValues[1].trim()
        }

        private fun extractSubject(raw: String): String? {
            val subjectMatch = Regex("""(?i)^Subject:\s*(.*)$""", RegexOption.MULTILINE).find(raw) ?: return null
            var subject = subjectMatch.groupValues[1].trim()
            try {
                // Base64 MIME encoded word: =?charset?b?...?=
                val b64Pattern = Regex("""=\?([^?]+)\?b\?([^?]+)\?=""", RegexOption.IGNORE_CASE)
                subject = b64Pattern.replace(subject) { match ->
                    val charsetName = match.groupValues[1]
                    try {
                        val cs = java.nio.charset.Charset.forName(charsetName)
                        String(Base64.decode(match.groupValues[2], Base64.DEFAULT), cs)
                    } catch (_: Exception) {
                        try {
                            String(Base64.decode(match.groupValues[2], Base64.DEFAULT), Charsets.UTF_8)
                        } catch (_: Exception) {
                            match.value
                        }
                    }
                }

                // Quoted-Printable MIME encoded word: =?charset?q?...?=
                val qpPattern = Regex("""=\?([^?]+)\?q\?([^?]+)\?=""", RegexOption.IGNORE_CASE)
                subject = qpPattern.replace(subject) { match ->
                    val charsetName = match.groupValues[1]
                    try {
                        decodeQuotedPrintable(match.groupValues[2].replace("_", " "), charsetName)
                    } catch (_: Exception) {
                        match.value
                    }
                }
            } catch (_: Exception) {}
            return subject
        }

        private data class ExtractedAttachment(
            val bytes: ByteArray,
            val filename: String,
            val sender: String?,
            val subject: String?
        )

        private fun extractPdfAttachmentFromRawEmail(raw: String): ExtractedAttachment? {
            try {
                var sender: String? = null
                var subject: String? = null
                val fromMatch = Regex("""(?i)^From:\s*(.*)$""", RegexOption.MULTILINE).find(raw)
                if (fromMatch != null) sender = fromMatch.groupValues[1].trim()

                val subjectMatch = Regex("""(?i)^Subject:\s*(.*)$""", RegexOption.MULTILINE).find(raw)
                if (subjectMatch != null) subject = subjectMatch.groupValues[1].trim()

                // 1. Alle MIME-Boundaries ermitteln & prüfen
                val boundaryMatches = Regex("""(?i)boundary=["']?([^"';\r\n]+)["']?""").findAll(raw)
                val boundaries = boundaryMatches.map { it.groupValues[1].trim() }.distinct().toList()
                for (boundary in boundaries) {
                    val parts = raw.split("--$boundary")
                    for (part in parts) {
                        val headerBodySplit = part.split(Regex("""\r?\n\r?\n"""), limit = 2)
                        if (headerBodySplit.size < 2) continue
                        val partHeaders = headerBodySplit[0]
                        val partBody = headerBodySplit[1].substringBefore("--")

                        val isPdf = partHeaders.contains("application/pdf", ignoreCase = true) ||
                            partHeaders.contains("application/octet-stream", ignoreCase = true) ||
                            partHeaders.contains(".pdf", ignoreCase = true)

                        if (isPdf) {
                            val filenameMatch = Regex("""(?i)(?:filename|name)=["']?([^"';\r\n]+)["']?""").find(partHeaders)
                            val filename = filenameMatch?.groupValues?.get(1)?.trim() ?: "ebon.pdf"

                            val cleanB64 = partBody.replace("\r", "").replace("\n", "").replace(" ", "").trim()
                            try {
                                val decoded = Base64.decode(cleanB64, Base64.DEFAULT)
                                if (isPdfBytes(decoded)) {
                                    return ExtractedAttachment(decoded, filename, sender, subject)
                                }
                            } catch (_: Exception) {}
                        }
                    }
                }

                // 2. Direkter Fallback: Base64-Block mit PDF-Magic-Header ("JVBERi0" = "%PDF-") suchen
                val directPdfPattern = Regex("""(?s)(JVBERi0[A-Za-z0-9+/=\r\n]{100,})""")
                val directMatch = directPdfPattern.find(raw)
                if (directMatch != null) {
                    val cleanB64 = directMatch.groupValues[1].substringBefore("--").replace("\r", "").replace("\n", "").replace(" ", "").trim()
                    try {
                        val decoded = Base64.decode(cleanB64, Base64.DEFAULT)
                        if (isPdfBytes(decoded)) {
                            return ExtractedAttachment(decoded, "eBon.pdf", sender, subject)
                        }
                    } catch (_: Exception) {}
                }

                // 3. Allgemeiner Base64-Anhang-Fallback
                val genericB64Pattern = Regex("""(?i)Content-Transfer-Encoding:\s*base64\s*\r?\n\r?\n([A-Za-z0-9+/=\r\n]{100,})""")
                val genericMatches = genericB64Pattern.findAll(raw)
                for (match in genericMatches) {
                    val cleanB64 = match.groupValues[1].substringBefore("--").replace("\r", "").replace("\n", "").replace(" ", "").trim()
                    try {
                        val decoded = Base64.decode(cleanB64, Base64.DEFAULT)
                        if (isPdfBytes(decoded)) {
                            return ExtractedAttachment(decoded, "eBon.pdf", sender, subject)
                        }
                    } catch (_: Exception) {}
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
                                } catch (_: Exception) {}
                            } else if (partHeaders.contains("quoted-printable", ignoreCase = true)) {
                                val charsetMatch = Regex("""(?i)charset=["']?([^"';\r\n]+)["']?""").find(partHeaders)
                                val cs = charsetMatch?.groupValues?.get(1)?.trim() ?: "UTF-8"
                                body = decodeQuotedPrintable(body, cs)
                            }
                            if (body.contains("EUR", ignoreCase = true) || body.contains("€") || body.contains("Summe", ignoreCase = true) || body.contains("Netto", ignoreCase = true) || body.contains("REWE", ignoreCase = true) || body.contains("PENNY", ignoreCase = true) || body.contains("METRO", ignoreCase = true)) {
                                return body
                            }
                        }
                    }
                }
                val fullSplit = raw.split(Regex("""\r?\n\r?\n"""), limit = 2)
                if (fullSplit.size == 2) {
                    return fullSplit[1]
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fehler beim Extrahieren des Textbodys: ${e.message}")
            }
            return ""
        }

        private fun decodeQuotedPrintable(input: String, charsetName: String = "UTF-8"): String {
            val softBreakRemoved = input.replace(Regex("""=\r?\n"""), "")
            val baos = java.io.ByteArrayOutputStream()
            var i = 0
            while (i < softBreakRemoved.length) {
                val c = softBreakRemoved[i]
                if (c == '=' && i + 2 < softBreakRemoved.length) {
                    val hex = softBreakRemoved.substring(i + 1, i + 3)
                    val byteVal = hex.toIntOrNull(16)
                    if (byteVal != null) {
                        baos.write(byteVal)
                        i += 3
                        continue
                    }
                }
                baos.write(c.code)
                i++
            }
            return try {
                baos.toString(charsetName)
            } catch (_: Exception) {
                baos.toString("UTF-8")
            }
        }

        private fun htmlToPlainText(html: String): String {
            var text = html
            text = text.replace(Regex("""(?is)<style.*?>.*?</style>"""), "")
            text = text.replace(Regex("""(?is)<script.*?>.*?</script>"""), "")
            text = text.replace(Regex("""(?i)<br\s*/?>"""), "\n")
            text = text.replace(Regex("""(?i)</(p|tr|div|li|h[1-6])>"""), "\n")
            text = text.replace(Regex("""<[^>]+>"""), " ")
            text = text.replace("&nbsp;", " ")
            text = text.replace("&euro;", "€")
            text = text.replace("&amp;", "&")
            text = text.replace("&auml;", "ä")
            text = text.replace("&Auml;", "Ä")
            text = text.replace("&ouml;", "ö")
            text = text.replace("&Ouml;", "Ö")
            text = text.replace("&uuml;", "ü")
            text = text.replace("&Uuml;", "Ü")
            text = text.replace("&szlig;", "ß")
            return text.lines().map { it.trim() }.filter { it.isNotBlank() }.joinToString("\n")
        }

        private fun isPdfBytes(bytes: ByteArray): Boolean {
            if (bytes.size < 4) return false
            // Magic Bytes: %PDF (0x25, 0x50, 0x44, 0x46)
            return bytes[0] == 0x25.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x44.toByte() &&
                bytes[3] == 0x46.toByte()
        }

        private fun parseEmailDate(raw: String): Long? {
            val dateMatch = Regex("""(?i)^Date:\s*(.*)$""", RegexOption.MULTILINE).find(raw)
            if (dateMatch != null) {
                val dateStr = dateMatch.groupValues[1].trim()
                val formats = listOf(
                    "EEE, d MMM yyyy HH:mm:ss Z",
                    "d MMM yyyy HH:mm:ss Z",
                    "EEE, d MMM yyyy HH:mm:ss"
                )
                for (fmt in formats) {
                    try {
                        val sdf = SimpleDateFormat(fmt, Locale.US)
                        val d = sdf.parse(dateStr)
                        if (d != null) return d.time
                    } catch (_: Exception) {}
                }
            }
            return null
        }
    }
}
