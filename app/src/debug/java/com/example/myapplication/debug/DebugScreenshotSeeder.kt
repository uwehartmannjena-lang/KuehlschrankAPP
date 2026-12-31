package com.example.myapplication.debug

import android.content.Context
import android.util.Log
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.myapplication.ProductImageResolver
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.BudgetConfig
import com.example.myapplication.data.CachedProduct
import com.example.myapplication.data.ConsumedItem
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.PurchaseHistoryEntry
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.WastedItem
import com.example.myapplication.ui.AppImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Gekapselter Debug-Seeder (NUR src/debug/) für vermarktungsreife Play-Store-Screenshots.
 * Lädt echte Produktdaten und Produktfotos über Open Food Facts (ProductImageResolver)
 * und wärmt den lokalen Coil-Image-Cache vor, damit keine Lade-Spinner oder grauen Platzhalter erscheinen.
 */
object DebugScreenshotSeeder {
    private const val TAG = "DEMO_SEEDER"
    private const val DEMO_PREFIX = "demo_"

    private data class DemoSpec(
        val id: String,
        val name: String,
        val barcode: String?,
        val quantity: Int,
        val unit: String,
        val category: String,
        val storageLocation: String,
        val daysOffset: Int,
        val price: Double,
        val brand: String,
        val kcal: Int,
        val nutriScore: String,
        val ecoScore: String,
        val supermarket: String,
        val isOrganic: Boolean = false,
        val isFavorite: Boolean = false,
        val isVegan: Boolean = false,
        val isVegetarian: Boolean = false,
        val isOpened: Boolean = false,
        val minStock: Int = 0,
        val fallbackOffUrl: String? = null
    )

    private val demoSpecs = listOf(
        // Kühlschrank (Mix aus ROT, GELB, GRÜN)
        DemoSpec(
            id = "demo_fridge_01",
            name = "Vegetarische Mühlen Frikadellen",
            barcode = "4000405002629",
            quantity = 1, unit = "Packung", category = "Fleischersatz",
            storageLocation = "Kühlschrank", daysOffset = -1, price = 2.99,
            brand = "Rügenwalder Mühle", kcal = 228, nutriScore = "d", ecoScore = "b",
            supermarket = "REWE", isVegetarian = true,
            fallbackOffUrl = "https://images.openfoodfacts.org/images/products/400/040/500/2629/front_de.27.400.jpg"
        ),
        DemoSpec(
            id = "demo_fridge_02",
            name = "Weihenstephan Frische Vollmilch 3,5%",
            barcode = "4008452010017",
            quantity = 2, unit = "L", category = "Milchprodukte",
            storageLocation = "Kühlschrank", daysOffset = 1, price = 1.49,
            brand = "Weihenstephan", kcal = 64, nutriScore = "c", ecoScore = "c",
            supermarket = "REWE", isFavorite = true, minStock = 1
        ),
        DemoSpec(
            id = "demo_fridge_03",
            name = "Président Butter",
            barcode = "3155251205500",
            quantity = 1, unit = "Packung", category = "Milchprodukte",
            storageLocation = "Kühlschrank", daysOffset = 2, price = 2.39,
            brand = "Président", kcal = 745, nutriScore = "e", ecoScore = "d",
            supermarket = "EDEKA", isOpened = true,
            fallbackOffUrl = "https://images.openfoodfacts.org/images/products/315/525/120/5500/front_fr.227.400.jpg"
        ),
        DemoSpec(
            id = "demo_fridge_04",
            name = "Alpro Haferdrink Ungesüßt",
            barcode = "5411188124702",
            quantity = 2, unit = "L", category = "Milchprodukte",
            storageLocation = "Kühlschrank", daysOffset = 8, price = 2.29,
            brand = "Alpro", kcal = 44, nutriScore = "c", ecoScore = "a",
            supermarket = "REWE", isVegan = true, isFavorite = true,
            fallbackOffUrl = "https://images.openfoodfacts.org/images/products/541/118/812/4702/front_de.84.400.jpg"
        ),
        DemoSpec(
            id = "demo_fridge_05",
            name = "Hohes C Milder Orangensaft",
            barcode = "4048517703355",
            quantity = 1, unit = "L", category = "Getränke",
            storageLocation = "Kühlschrank", daysOffset = 6, price = 2.49,
            brand = "Hohes C", kcal = 43, nutriScore = "c", ecoScore = "b",
            supermarket = "LIDL", isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_06",
            name = "fritz-kola Original",
            barcode = "4260107220015",
            quantity = 4, unit = "Flasche", category = "Getränke",
            storageLocation = "Kühlschrank", daysOffset = 45, price = 1.29,
            brand = "fritz-kola", kcal = 40, nutriScore = "e", ecoScore = "c",
            supermarket = "EDEKA", isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_07",
            name = "Erdbeeren frisch",
            barcode = null,
            quantity = 1, unit = "Schale", category = "Obst & Gemüse",
            storageLocation = "Kühlschrank", daysOffset = 1, price = 2.79,
            brand = "Regional", kcal = 32, nutriScore = "a", ecoScore = "a",
            supermarket = "LIDL", isOrganic = true, isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_08",
            name = "Bio Äpfel Elstar",
            barcode = null,
            quantity = 6, unit = "Stk.", category = "Obst & Gemüse",
            storageLocation = "Kühlschrank", daysOffset = 12, price = 2.49,
            brand = "Bio Regional", kcal = 52, nutriScore = "a", ecoScore = "a",
            supermarket = "REWE", isOrganic = true, isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_09",
            name = "Freilandeier Größe M",
            barcode = null,
            quantity = 10, unit = "Stk.", category = "Milchprodukte",
            storageLocation = "Kühlschrank", daysOffset = 14, price = 3.29,
            brand = "Bauernhof", kcal = 155, nutriScore = "a", ecoScore = "b",
            supermarket = "EDEKA", isVegetarian = true
        ),
        // Gefrierfach
        DemoSpec(
            id = "demo_fridge_10",
            name = "Iglo Rahm-Spinat",
            barcode = "4250241202886",
            quantity = 2, unit = "Packung", category = "Tiefkühl",
            storageLocation = "Gefrierfach", daysOffset = 120, price = 1.99,
            brand = "Iglo", kcal = 55, nutriScore = "b", ecoScore = "a",
            supermarket = "REWE", isVegetarian = true
        ),
        DemoSpec(
            id = "demo_fridge_11",
            name = "Ristorante Pizza Funghi",
            barcode = "4001724038931",
            quantity = 1, unit = "Packung", category = "Tiefkühl",
            storageLocation = "Gefrierfach", daysOffset = 90, price = 3.49,
            brand = "Dr. Oetker", kcal = 227, nutriScore = "c", ecoScore = "b",
            supermarket = "LIDL", isVegetarian = true,
            fallbackOffUrl = "https://images.openfoodfacts.org/images/products/400/172/403/8931/front_de.63.400.jpg"
        ),
        DemoSpec(
            id = "demo_fridge_12",
            name = "Ocean Sea Fischstäbchen",
            barcode = "20155087",
            quantity = 1, unit = "Packung", category = "Tiefkühl",
            storageLocation = "Gefrierfach", daysOffset = 150, price = 2.99,
            brand = "Ocean Sea", kcal = 185, nutriScore = "a", ecoScore = "b",
            supermarket = "LIDL"
        ),
        // Vorratskammer
        DemoSpec(
            id = "demo_fridge_13",
            name = "Mestemacher Bio Dinkel + Grünkern",
            barcode = "4000446001537",
            quantity = 1, unit = "Packung", category = "Brot & Backwaren",
            storageLocation = "Vorratskammer", daysOffset = -2, price = 2.19,
            brand = "Mestemacher", kcal = 199, nutriScore = "a", ecoScore = "a",
            supermarket = "REWE", isOrganic = true, isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_14",
            name = "Barilla Grünes Pesto alla Genovese",
            barcode = "8076809513753",
            quantity = 1, unit = "Glas", category = "Vorrat",
            storageLocation = "Vorratskammer", daysOffset = 2, price = 3.29,
            brand = "Barilla", kcal = 492, nutriScore = "e", ecoScore = "b",
            supermarket = "EDEKA", isOpened = true, isVegetarian = true
        ),
        DemoSpec(
            id = "demo_fridge_15",
            name = "Barilla Penne Rigate Nº73",
            barcode = "8076802085738",
            quantity = 2, unit = "Packung", category = "Vorrat",
            storageLocation = "Vorratskammer", daysOffset = 320, price = 1.99,
            brand = "Barilla", kcal = 359, nutriScore = "a", ecoScore = "a",
            supermarket = "REWE", isVegan = true, isFavorite = true, minStock = 1
        ),
        DemoSpec(
            id = "demo_fridge_16",
            name = "Barilla Spaghetti Nr. 5",
            barcode = "8076800195057",
            quantity = 2, unit = "Packung", category = "Vorrat",
            storageLocation = "Vorratskammer", daysOffset = 360, price = 1.99,
            brand = "Barilla", kcal = 359, nutriScore = "a", ecoScore = "a",
            supermarket = "REWE", isVegan = true,
            fallbackOffUrl = "https://images.openfoodfacts.org/images/products/807/680/019/5057/front_de.3589.400.jpg"
        ),
        DemoSpec(
            id = "demo_fridge_17",
            name = "Barilla Arrabbiata Sauce",
            barcode = "8076809513388",
            quantity = 1, unit = "Glas", category = "Vorrat",
            storageLocation = "Vorratskammer", daysOffset = 210, price = 2.79,
            brand = "Barilla", kcal = 60, nutriScore = "a", ecoScore = "a",
            supermarket = "EDEKA", isVegan = true
        ),
        DemoSpec(
            id = "demo_fridge_18",
            name = "Nutella Nuss-Nougat-Creme",
            barcode = "80177173",
            quantity = 1, unit = "Glas", category = "Süßes & Snacks",
            storageLocation = "Vorratskammer", daysOffset = 180, price = 3.79,
            brand = "Ferrero", kcal = 539, nutriScore = "e", ecoScore = "d",
            supermarket = "LIDL", isVegetarian = true
        ),
        DemoSpec(
            id = "demo_fridge_19",
            name = "Haferflocken Kernig",
            barcode = "3229820019307",
            quantity = 1, unit = "Packung", category = "Vorrat",
            storageLocation = "Vorratskammer", daysOffset = 240, price = 1.45,
            brand = "Bjorg", kcal = 362, nutriScore = "a", ecoScore = "a",
            supermarket = "dm", isOrganic = true, isVegan = true
        )
    )

    data class SeedReport(
        val itemsInserted: Int,
        val imagesLoadedFromOff: Int,
        val imagesCachedInCoil: Int,
        val missingImages: List<String>
    )

    suspend fun seed(context: Context): SeedReport = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        val dao = db.fridgeItemDao()
        val imageLoader = AppImageLoader.build(context)
        val now = System.currentTimeMillis()
        val dayMs = TimeUnit.DAYS.toMillis(1)

        var offHits = 0
        var cachedCount = 0
        val missingImages = mutableListOf<String>()

        data class PreparedDemo(
            val spec: DemoSpec,
            val resolvedName: String?,
            val resolvedBrand: String?,
            val resolvedNutri: String?,
            val resolvedKcal: Int?,
            val imageUrl: String?,
            val cached: Boolean
        )

        val prepared = coroutineScope {
            demoSpecs.map { spec ->
                async(Dispatchers.IO) {
                    val resolved = if (spec.barcode != null || spec.name.isNotBlank()) {
                        try {
                            ProductImageResolver.resolveOffProductDetails(spec.name, spec.barcode)
                        } catch (e: Throwable) {
                            Log.w(TAG, "OFF-Lookup fehlgeschlagen für ${spec.name}: ${e.message}")
                            null
                        }
                    } else null

                    val imageUrl = resolved?.imageUrl?.takeIf { it.startsWith("http") }
                        ?: spec.fallbackOffUrl?.takeIf { it.startsWith("http") }
                    var cached = false
                    if (imageUrl != null) {
                        try {
                            val req = ImageRequest.Builder(context)
                                .data(imageUrl)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .allowHardware(false)
                                .build()
                            val result = imageLoader.execute(req)
                            if (result.drawable != null) {
                                cached = true
                                Log.i(TAG, "IMAGE_OK | ${spec.name} | $imageUrl")
                            } else {
                                Log.w(TAG, "IMAGE_FAIL | ${spec.name} | $imageUrl")
                            }
                        } catch (e: Throwable) {
                            Log.w(TAG, "IMAGE_ERR | ${spec.name} | ${e.message}")
                        }
                    } else {
                        Log.w(TAG, "NO_OFF_IMG | ${spec.name}")
                    }
                    PreparedDemo(
                        spec = spec,
                        resolvedName = resolved?.validatedName,
                        resolvedBrand = resolved?.brand,
                        resolvedNutri = resolved?.nutriScore,
                        resolvedKcal = resolved?.kcal,
                        imageUrl = imageUrl,
                        cached = cached
                    )
                }
            }.awaitAll()
        }

        for (p in prepared) {
            val spec = p.spec
            val imageUrl = p.imageUrl
            if (imageUrl != null) {
                offHits++
                if (p.cached) cachedCount++ else missingImages.add("${spec.name} (Download fehlgeschlagen)")
            } else {
                missingImages.add("${spec.name} (kein OFF-Foto)")
            }

            val expiryMillis = now + spec.daysOffset * dayMs
            val item = FridgeItem(
                id = spec.id,
                name = spec.name,
                quantity = spec.quantity.toDouble(),
                unit = spec.unit,
                category = spec.category,
                expiryDate = expiryMillis,
                minStock = spec.minStock,
                storageLocation = spec.storageLocation,
                price = spec.price,
                brand = p.resolvedBrand ?: spec.brand,
                kcal = p.resolvedKcal?.takeIf { it > 0 } ?: spec.kcal,
                calories = (p.resolvedKcal?.takeIf { it > 0 } ?: spec.kcal).toString(),
                nutriScore = p.resolvedNutri?.takeIf { it.length == 1 } ?: spec.nutriScore,
                ecoScore = spec.ecoScore,
                isOrganic = spec.isOrganic,
                isFavorite = spec.isFavorite,
                imageUrl = imageUrl,
                barcode = spec.barcode,
                purchaseDate = now - 3 * dayMs,
                isFrozen = spec.storageLocation == "Gefrierfach",
                isOpened = spec.isOpened,
                openedDate = if (spec.isOpened) now - dayMs else null,
                isVegan = spec.isVegan,
                isVegetarian = spec.isVegetarian,
                supermarket = spec.supermarket,
                importHash = "demo_hash_${spec.id}",
                isDeleted = false,
                lastModified = now
            )
            dao.insertItem(item)

            if (spec.barcode != null && imageUrl != null) {
                dao.insertCachedProduct(
                    CachedProduct(
                        barcode = spec.barcode,
                        name = p.resolvedName ?: spec.name,
                        brand = p.resolvedBrand ?: spec.brand,
                        imageUrl = imageUrl,
                        imageSmallUrl = imageUrl,
                        kcal = p.resolvedKcal?.takeIf { it > 0 } ?: spec.kcal,
                        nutriScore = p.resolvedNutri ?: spec.nutriScore,
                        allergens = "",
                        ecoScore = spec.ecoScore,
                        categories = spec.category,
                        sugar = 0.0,
                        salt = 0.0,
                        protein = 0.0,
                        fat = 0.0
                    )
                )
            }
        }

        // Einkaufsliste über mehrere Supermärkte
        val shoppingItems = listOf(
            ShoppingItem("demo_shop_01", "Naturjoghurt 3,5%", 2, "Becher", false, 1.29, "REWE", "Cremig", "HIGH", "Milchprodukte", true),
            ShoppingItem("demo_shop_02", "Gouda jung in Scheiben", 1, "Packung", false, 2.49, "REWE", null, "NORMAL", "Milchprodukte", false),
            ShoppingItem("demo_shop_03", "Bio Bananen", 1, "Bund", false, 1.89, "LIDL", null, "NORMAL", "Obst & Gemüse", true),
            ShoppingItem("demo_shop_04", "Cocktail-Tomaten", 1, "Schale", false, 2.29, "LIDL", "Angebot!", "HIGH", "Obst & Gemüse", false),
            ShoppingItem("demo_shop_05", "Vollkorn-Brötchen", 4, "Stk.", false, 1.79, "EDEKA", "Frischtheke", "NORMAL", "Brot & Backwaren", false),
            ShoppingItem("demo_shop_06", "Kaffeebohnen Crema", 1, "Packung", false, 11.99, "EDEKA", null, "NORMAL", "Getränke", true),
            ShoppingItem("demo_shop_07", "Haferflocken Kernig", 1, "Packung", true, 1.45, "dm", null, "LOW", "Vorrat", false),
            ShoppingItem("demo_shop_08", "Spülmittel Eco", 1, "Flasche", false, 2.15, "dm", null, "LOW", "Haushalt", false)
        )
        shoppingItems.forEach { dao.insertShoppingItem(it) }

        // Monatsbudget
        val monthKey = SimpleDateFormat("yyyy-MM", Locale.ROOT).format(Date(now))
        dao.setBudgetConfig(BudgetConfig(monthYear = monthKey, limit = 320.0))

        // FIX: Demo-Verbrauchs- und Abfalldaten auf Double-Mengen angepasst
        val consumed = listOf(
            ConsumedItem("demo_cons_01", "Weihenstephan Vollmilch", 1.0, "L", "Milchprodukte", 640, now - 1 * dayMs),
            ConsumedItem("demo_cons_02", "Bio Äpfel Elstar", 4.0, "Stk.", "Obst & Gemüse", 310, now - 2 * dayMs),
            ConsumedItem("demo_cons_03", "Barilla Penne Rigate", 1.0, "Packung", "Vorrat", 1795, now - 3 * dayMs),
            ConsumedItem("demo_cons_04", "Naturjoghurt 3,5%", 2.0, "Becher", "Milchprodukte", 250, now - 4 * dayMs),
            ConsumedItem("demo_cons_05", "Iglo Rahm-Spinat", 1.0, "Packung", "Tiefkühl", 248, now - 5 * dayMs),
            ConsumedItem("demo_cons_06", "Vollkornbrot", 1.0, "Packung", "Brot & Backwaren", 995, now - 6 * dayMs),
            ConsumedItem("demo_cons_07", "Tomatensauce Arrabbiata", 1.0, "Glas", "Vorrat", 240, now - 8 * dayMs),
            ConsumedItem("demo_cons_08", "Freilandeier", 6.0, "Stk.", "Milchprodukte", 540, now - 10 * dayMs),
            ConsumedItem("demo_cons_09", "Haferdrink Ungesüßt", 1.0, "L", "Milchprodukte", 440, now - 12 * dayMs),
            ConsumedItem("demo_cons_10", "Gouda jung", 1.0, "Packung", "Milchprodukte", 580, now - 14 * dayMs),
            ConsumedItem("demo_cons_11", "Orangensaft", 1.0, "L", "Getränke", 430, now - 16 * dayMs),
            ConsumedItem("demo_cons_12", "Fischstäbchen", 1.0, "Packung", "Tiefkühl", 830, now - 18 * dayMs)
        )
        consumed.forEach { dao.insertConsumedItem(it) }

        val wasted = listOf(
            WastedItem("demo_waste_01", "Feldsalat", 1.0, "Beutel", "Obst & Gemüse", 1.79, now - 9 * dayMs, "Abgelaufen", "Regional", 0.3),
            WastedItem("demo_waste_02", "Kräuterquark", 1.0, "Becher", "Milchprodukte", 1.19, now - 15 * dayMs, "Geöffnet vergessen", "Milram", 0.6)
        )
        wasted.forEach { dao.insertWastedItem(it) }

        // Preishistorie für Spar-Radar
        val dateFmt = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)
        val purchaseHistory = listOf(
            PurchaseHistoryEntry("demo_ph_01", "Weihenstephan Vollmilch 3,5%", dateFmt.format(Date(now - 2 * dayMs)), "REWE", 1.49, now - 2 * dayMs),
            PurchaseHistoryEntry("demo_ph_02", "Weihenstephan Vollmilch 3,5%", dateFmt.format(Date(now - 14 * dayMs)), "EDEKA", 1.69, now - 14 * dayMs),
            PurchaseHistoryEntry("demo_ph_03", "Barilla Penne Rigate", dateFmt.format(Date(now - 4 * dayMs)), "LIDL", 1.49, now - 4 * dayMs),
            PurchaseHistoryEntry("demo_ph_04", "Barilla Penne Rigate", dateFmt.format(Date(now - 20 * dayMs)), "REWE", 1.99, now - 20 * dayMs),
            PurchaseHistoryEntry("demo_ph_05", "Alpro Haferdrink", dateFmt.format(Date(now - 5 * dayMs)), "REWE", 2.29, now - 5 * dayMs),
            PurchaseHistoryEntry("demo_ph_06", "Kerrygold Butter", dateFmt.format(Date(now - 7 * dayMs)), "LIDL", 2.19, now - 7 * dayMs)
        )
        purchaseHistory.forEach { dao.insertPurchaseHistoryEntry(it) }

        SeedReport(
            itemsInserted = demoSpecs.size,
            imagesLoadedFromOff = offHits,
            imagesCachedInCoil = cachedCount,
            missingImages = missingImages
        )
    }

    suspend fun clear(context: Context) = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        db.openHelper.writableDatabase.apply {
            execSQL("DELETE FROM fridge_items WHERE id LIKE '$DEMO_PREFIX%'")
            execSQL("DELETE FROM shopping_list WHERE id LIKE '$DEMO_PREFIX%'")
            execSQL("DELETE FROM consumed_items WHERE id LIKE '$DEMO_PREFIX%'")
            execSQL("DELETE FROM wasted_items WHERE id LIKE '$DEMO_PREFIX%'")
            execSQL("DELETE FROM purchase_history WHERE id LIKE '$DEMO_PREFIX%'")
        }
    }
}
