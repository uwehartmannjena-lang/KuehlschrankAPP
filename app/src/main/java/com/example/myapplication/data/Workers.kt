package com.example.myapplication.data

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.myapplication.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.net.URL
import me.leolin.shortcutbadger.ShortcutBadger
import java.util.concurrent.TimeUnit

class DealWorker(private val context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val dao = AppDatabase.getDatabase(context).fridgeItemDao()
            val favorites = dao.getAllFridgeItems().first().filter { it.isFavorite }
            val method = inputData.getInt("METHOD", 0)

            if (favorites.isEmpty() || method == 0) return@withContext Result.success()

            for (item in favorites) {
                var dealFound = false
                var source = ""
                var retailer = ""

                if (method == 1) {
                    try {
                        val encodedName = Uri.encode(item.name)
                        val text = URL("https://www.google.de/search?q=angebote+$encodedName").readText()
                        if (text.contains("€") || text.contains("Angebot")) {
                            dealFound = true
                            source = "Online Suche"
                            retailer = "Händler"
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                } else if (method == 2) {
                    try {
                        val rssText = URL("https://www.mydealz.de/rss/search?q=${Uri.encode(item.name)}").readText()
                        if (rssText.contains("<item>")) {
                            dealFound = true
                            source = "MyDealz"
                            retailer = "MyDealz"
                        }
                    } catch (e: Exception) { e.printStackTrace() }
                }

                if (dealFound) {
                    sendNotification(item.name, source, retailer)
                    break 
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun sendNotification(itemName: String, source: String, retailer: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("OPEN_OFFER_RETAILER", retailer)
            putExtra("OPEN_OFFER_PRODUCT", itemName)
        }
        
        val pendingIntent = android.app.PendingIntent.getActivity(
            context, 
            0, 
            intent, 
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, "DEAL_ALERTS")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Angebot entdeckt! 🛒")
            .setContentText("Dein Favorit '$itemName' ist bei $source im Angebot.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify((System.currentTimeMillis() % 10000).toInt(), builder.build())
        }
    }
}

class ExpiryWorker(private val context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val dao = AppDatabase.getDatabase(context).fridgeItemDao()
            val now = System.currentTimeMillis()
            val twoDaysMs = TimeUnit.DAYS.toMillis(2)
            
            val items = dao.getAllFridgeItems().first()
            val expiringInNext2Days = items.filter { item ->
                item.expiryDate != null && (item.expiryDate!! - now) in 0..twoDaysMs
            }
            val alreadyExpired = items.filter { item ->
                item.expiryDate != null && (item.expiryDate!! - now) < 0
            }
            
            val todayStart = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
            }.timeInMillis
            val tomorrowStart = todayStart + TimeUnit.DAYS.toMillis(1)
            
            val expiringTodayCount = items.count { item ->
                item.expiryDate != null && item.expiryDate!! in todayStart..tomorrowStart
            }
            
            try {
                if (expiringTodayCount > 0) {
                    me.leolin.shortcutbadger.ShortcutBadger.applyCount(context, expiringTodayCount)
                } else {
                    me.leolin.shortcutbadger.ShortcutBadger.removeCount(context)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            
            if (expiringInNext2Days.isNotEmpty() || alreadyExpired.isNotEmpty()) {
                val title = if (expiringInNext2Days.isNotEmpty()) {
                    "MHD-Erinnerung: ${expiringInNext2Days.size} Artikel bald fällig!"
                } else {
                    "MHD-Warnung: ${alreadyExpired.size} Artikel abgelaufen!"
                }
                
                val previewList = (expiringInNext2Days + alreadyExpired).take(3).map { it.name }
                val count = expiringInNext2Days.size + alreadyExpired.size
                val msg = if (count <= 3) {
                    previewList.joinToString(", ")
                } else {
                    "${previewList.joinToString(", ")} und ${count - 3} weitere"
                }
                sendNotification(title, msg, count)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun sendNotification(title: String, message: String, badgeCount: Int) {
        val intent = Intent(context, com.example.myapplication.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // FIX: Direkt-Aktion "Reste-Rezept anzeigen" in der Benachrichtigung
        val recipeIntent = Intent(context, com.example.myapplication.MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra("OPEN_TAB", "PLAN")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val recipePendingIntent = PendingIntent.getActivity(
            context,
            1,
            recipeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, "EXPIRY_ALERTS")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_compass, "Reste-Rezept anzeigen", recipePendingIntent)
            .setAutoCancel(true)

        if (badgeCount > 0) {
            builder.setNumber(badgeCount)
        }

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(202, builder.build())
        }
    }
}

class WebserviceSyncWorker(private val context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val dao = AppDatabase.getDatabase(context).fridgeItemDao()
            val synced = SyncManager.syncWithWebservice(context, dao)
            if (synced) Result.success() else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

class EnrichmentWorker(private val context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getDatabase(context)
            val dao = db.fridgeItemDao()
            val marketDb = MarketProductDatabase.getInstance(context)
            val productRepo = ProductRepository(
                dao = dao,
                marketProductDao = marketDb.marketProductDao(),
                productDao = marketDb.productDao()
            )

            // Hole alle Items, die kein Bild oder 0 kcal haben
            val itemsToEnrich = dao.getAllFridgeItems().first().filter { it.imageUrl == null || it.kcal == 0 }.take(10) // Max 10 pro Durchlauf um API zu schonen

            var updatedCount = 0
            for (item in itemsToEnrich) {
                var updated = false
                var newImg = item.imageUrl
                var newKcal = item.kcal
                var newNutri = item.nutriScore
                var newBrand = item.brand

                val bcode = item.barcode?.trim()
                if (!bcode.isNullOrBlank()) {
                    val res = productRepo.lookupBarcode(bcode)
                    if (res is BarcodeScanResult.Success) {
                        newImg = res.imageUrl ?: newImg
                        newKcal = res.caloriesKcal?.toInt() ?: newKcal
                        newNutri = res.nutriScore ?: newNutri
                        newBrand = res.brand ?: newBrand
                        updated = true
                    }
                }

                if (!updated) {
                    val matches = productRepo.searchFoodsWithUsdaFallback(item.name)
                    if (matches.isNotEmpty()) {
                        val p = matches.first()
                        newImg = p.imageFrontUrl ?: p.imageUrl ?: newImg
                        newKcal = p.nutriments?.kcal100g?.toInt() ?: newKcal
                        newNutri = p.nutriScore ?: newNutri
                        newBrand = p.marke ?: newBrand
                        updated = true
                    }
                }

                if (updated && (newImg != item.imageUrl || newKcal != item.kcal)) {
                    dao.updateItem(item.copy(imageUrl = newImg, kcal = newKcal, nutriScore = newNutri, brand = newBrand))
                    updatedCount++
                }
            }
            
            Log.d("EnrichmentWorker", "Hintergrund-Suche abgeschlossen: $updatedCount Artikel aktualisiert")
            Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.retry()
        }
    }
}
