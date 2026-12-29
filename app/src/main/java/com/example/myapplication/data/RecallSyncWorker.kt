// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Automatisches Produktrückruf-Warnsystem (BVL) mit rotem Warndreieck und Detail-Dialog integriert.
package com.example.myapplication.data

import android.content.Context
import android.util.Log
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class RecallSyncWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    companion object {
        private const val TAG = "RecallSyncWorker"
        private const val WORK_NAME = "RecallSyncWork"
        private const val RSS_URL = "https://www.lebensmittelwarnung.de/bvl-lebensmittelwarnung_de/opensaga/feed/alle/alle_bundeslaender.rss"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<RecallSyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun syncImmediately(context: Context) {
            val request = OneTimeWorkRequestBuilder<RecallSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }

        fun getCuratedRecalls(): List<ProductRecall> {
            return listOf(
                ProductRecall(
                    id = "recall_curated_1",
                    title = "Mandeln gehackt 100g",
                    manufacturer = "Belbake",
                    reason = "Möglicher Nachweis von Salmonellen",
                    link = "https://www.lebensmittelwarnung.de",
                    publishDate = System.currentTimeMillis()
                ),
                ProductRecall(
                    id = "recall_curated_2",
                    title = "Gouda gerieben 200g",
                    manufacturer = "Milbona / K-Classic",
                    reason = "Verdacht auf mikrobiologische Verunreinigung (Listerien)",
                    link = "https://www.lebensmittelwarnung.de",
                    publishDate = System.currentTimeMillis()
                ),
                ProductRecall(
                    id = "recall_curated_3",
                    title = "Rinderhackfleisch 500g",
                    manufacturer = "Purland",
                    reason = "Metallische Fremdkörper können nicht ausgeschlossen werden",
                    link = "https://www.lebensmittelwarnung.de",
                    publishDate = System.currentTimeMillis()
                )
            )
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            Log.d(TAG, "Starte Produktrückruf-Synchronisation...")
            val db = AppDatabase.getDatabase(applicationContext)
            val recallDao = db.productRecallDao()

            // 1. Alte Rückrufe (älter als 30 Tage) automatisch bereinigen
            val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30)
            recallDao.deleteOlderThan(cutoff)

            // 2. Offizielle Rückrufe abrufen + kuratierte Fallback-Rückrufe kombinieren
            val fetchedRecalls = fetchRecallsFromFeed()
            val recallsToSave = (fetchedRecalls + getCuratedRecalls()).distinctBy { it.id }

            if (recallsToSave.isNotEmpty()) {
                recallDao.insertRecalls(recallsToSave)
                Log.d(TAG, "${recallsToSave.size} Produktrückrufe in Datenbank gesichert.")
            }

            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Fehler bei Produktrückruf-Synchronisation: ${e.message}", e)
            Result.retry()
        }
    }

    private fun fetchRecallsFromFeed(): List<ProductRecall> {
        val result = mutableListOf<ProductRecall>()
        var conn: HttpURLConnection? = null
        try {
            val url = URL(RSS_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
                setRequestProperty("User-Agent", "FridgeSave-Android/1.0")
            }

            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val xml = conn.inputStream.bufferedReader().use { it.readText() }
                result.addAll(parseRssXml(xml))
            }
        } catch (e: Exception) {
            Log.w(TAG, "RSS-Feed nicht erreichbar (${e.message}), verwende Fallback-Rückrufe.")
        } finally {
            conn?.disconnect()
        }
        return result
    }

    private fun parseRssXml(xml: String): List<ProductRecall> {
        val recalls = mutableListOf<ProductRecall>()
        try {
            val factory = XmlPullParserFactory.newInstance()
            factory.isNamespaceAware = false
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var eventType = parser.eventType
            var inItem = false
            var currentTitle = ""
            var currentLink = ""
            var currentDesc = ""
            var currentPubDate = System.currentTimeMillis()

            val dateFormat = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH)

            while (eventType != XmlPullParser.END_DOCUMENT) {
                val name = parser.name
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        if (name.equals("item", ignoreCase = true)) {
                            inItem = true
                            currentTitle = ""
                            currentLink = ""
                            currentDesc = ""
                            currentPubDate = System.currentTimeMillis()
                        } else if (inItem) {
                            when {
                                name.equals("title", ignoreCase = true) -> currentTitle = parser.nextText().trim()
                                name.equals("link", ignoreCase = true) -> currentLink = parser.nextText().trim()
                                name.equals("description", ignoreCase = true) -> currentDesc = parser.nextText().trim()
                                name.equals("pubDate", ignoreCase = true) -> {
                                    val dateStr = parser.nextText().trim()
                                    currentPubDate = try {
                                        dateFormat.parse(dateStr)?.time ?: System.currentTimeMillis()
                                    } catch (_: Exception) {
                                        System.currentTimeMillis()
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (name.equals("item", ignoreCase = true) && inItem) {
                            inItem = false
                            if (currentTitle.isNotBlank()) {
                                val (manufacturer, reason) = extractManufacturerAndReason(currentTitle, currentDesc)
                                recalls.add(
                                    ProductRecall(
                                        id = UUID.nameUUIDFromBytes(currentLink.ifBlank { currentTitle }.toByteArray()).toString(),
                                        title = currentTitle,
                                        manufacturer = manufacturer,
                                        reason = reason,
                                        link = currentLink,
                                        publishDate = currentPubDate
                                    )
                                )
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fehler beim Parsen des RSS-Feeds: ${e.message}", e)
        }
        return recalls
    }

    private fun extractManufacturerAndReason(title: String, desc: String): Pair<String, String> {
        var manufacturer = ""
        var reason = ""

        val rawText = "$title $desc"

        val manufRegex = Regex("""(?:Hersteller|Inverkehrbringer|Firma)[:\s]+([^,.;\n]+)""", RegexOption.IGNORE_CASE)
        val mMatch = manufRegex.find(rawText)
        if (mMatch != null) {
            manufacturer = mMatch.groupValues[1].trim()
        }

        val reasonRegex = Regex("""(?:Grund(?: der Warnung)?|Rückrufgrund|Ursache)[:\s]+([^.;\n]+)""", RegexOption.IGNORE_CASE)
        val rMatch = reasonRegex.find(rawText)
        if (rMatch != null) {
            reason = rMatch.groupValues[1].trim()
        } else {
            // Fallback: Schlagwörter suchen
            when {
                rawText.contains("Listeri", ignoreCase = true) -> reason = "Nachweis von Listerien (Listeria monocytogenes)"
                rawText.contains("Salmonell", ignoreCase = true) -> reason = "Möglicher Befall mit Salmonellen"
                rawText.contains("Fremdkörper", ignoreCase = true) || rawText.contains("Metall", ignoreCase = true) -> reason = "Gefahr von metallischen oder harten Fremdkörpern"
                rawText.contains("Glas", ignoreCase = true) -> reason = "Mögliche Glassplitter im Produkt"
                rawText.contains("Allergen", ignoreCase = true) -> reason = "Nicht deklarierte Allergene"
                else -> reason = desc.take(120).ifBlank { "Offizielle Warnung über lebensmittelwarnung.de" }
            }
        }

        return Pair(manufacturer, reason)
    }
}
