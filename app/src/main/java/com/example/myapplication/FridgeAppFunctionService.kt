// FIX: AppFunctions für Android Auto Sprachsteuerung freigegeben
package com.example.myapplication

import android.content.Context
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.CategoryDetector
import com.example.myapplication.data.FridgeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AppFunction Service für Gemini-, Google Assistant- und Android Auto-Sprachbefehle.
 * Ermöglicht das direkte, freihändige Hinzufügen von Lebensmitteln, Zutaten und Einkaufsartikeln
 * (auch während der Fahrt über Android Auto / Car App Library Intents).
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(
    serviceName = "FridgeAppFunctionServiceImpl",
    appFunctionXmlFileName = "fridge_app_function_service"
)
abstract class FridgeAppFunctionService : AppFunctionService() {

    /**
     * Fügt ein neues Lebensmittel oder eine Zutat zum Kühlschrank oder Vorrat hinzu.
     * Unterstützt freihändige Sprachsteuerung über Gemini und Google Assistant in Android Auto während der Fahrt.
     *
     * @param name Name der Zutat oder des Lebensmittels (z. B. "Milch", "Tomaten", "Butter").
     * @param quantity Menge der Zutat (Standardwert ist 1).
     * @param unit Einheit der Menge (z. B. "Stk.", "Pack.", "g", "ml", "Flasche", Standardwert ist "Stk.").
     * @param category Kategorie des Artikels (z. B. "Molkerei", "Obst & Gemüse", "Fleisch", Standard ist "Sonstiges").
     * @param storageLocation Lagerort des Artikels (z. B. "Kühlschrank", "Gefrierfach", "Vorratskammer").
     * @param expiryDays Haltbarkeit in Tagen ab heute (Standardwert ist 7 Tage).
     * @return Gibt true zurück, wenn die Zutat erfolgreich in der Room-Datenbank gespeichert wurde.
     */
    @AppFunctionDeclaration(
        isDescribedByKDoc = true,
        isEnabled = true
    )
    suspend fun addIngredientToFridge(
        name: String,
        quantity: Int,
        unit: String,
        category: String,
        storageLocation: String,
        expiryDays: Int
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            if (name.isBlank()) {
                Log.w(TAG, "addIngredientToFridge: Zutatname ist leer.")
                return@withContext false
            }

            val safeQuantity = if (quantity <= 0) 1 else quantity
            val safeUnit = if (unit.isBlank()) "Stk." else unit.trim()
            val safeStorage = if (storageLocation.isBlank()) "Kühlschrank" else storageLocation.trim()
            val safeCategory = if (category.isBlank() || category.equals("Sonstiges", ignoreCase = true)) {
                CategoryDetector.detectCategory(name).displayName
            } else {
                category.trim()
            }
            val shelfDays = if (expiryDays <= 0) 7L else expiryDays.toLong()
            val expiryTimestamp = System.currentTimeMillis() + (shelfDays * 24 * 60 * 60 * 1000L)

            val context = applicationContext
            val db = AppDatabase.getDatabase(context)
            val dao = db.fridgeItemDao()

            val item = FridgeItem(
                name = name.trim(),
                quantity = safeQuantity.toDouble(),
                unit = safeUnit,
                category = safeCategory,
                storageLocation = safeStorage,
                expiryDate = expiryTimestamp,
                purchaseDate = System.currentTimeMillis()
            )

            dao.insertItem(item)
            Log.d(TAG, "Zutat per Gemini / Android Auto Sprachbefehl gespeichert: ${item.name} (${item.quantity} ${item.unit})")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Fehler beim Hinzufügen der Zutat per Sprachbefehl: ${e.message}", e)
            false
        }
    }

    /**
     * Schnelles Hinzufügen eines Artikels während der Fahrt über Android Auto mit minimalen Parametern.
     *
     * @param name Name des Lebensmittels oder Artikels (z. B. "Hafermilch", "Eier").
     * @param quantity Anzahl oder Menge des Artikels (Standardwert ist 1).
     * @return Gibt true zurück, wenn der Artikel erfolgreich hinzugefügt wurde.
     */
    @AppFunctionDeclaration(
        isDescribedByKDoc = true,
        isEnabled = true
    )
    suspend fun addItemFromAndroidAuto(
        name: String,
        quantity: Int
    ): Boolean = addIngredientToFridge(
        name = name,
        quantity = if (quantity <= 0) 1 else quantity,
        unit = "Stk.",
        category = "Sonstiges",
        storageLocation = "Kühlschrank",
        expiryDays = 7
    )

    companion object {
        private const val TAG = "FridgeAppFunctionService"

        /**
         * Statische Hilfsfunktion zum Hinzufügen einer Zutat mit Kontext.
         */
        suspend fun addIngredient(
            context: Context,
            name: String,
            quantity: Int = 1,
            unit: String = "Stk.",
            category: String = "Sonstiges",
            storageLocation: String = "Kühlschrank",
            expiryDays: Int = 7
        ): Boolean = withContext(Dispatchers.IO) {
            try {
                if (name.isBlank()) return@withContext false
                val safeQuantity = if (quantity <= 0) 1 else quantity
                val safeUnit = if (unit.isBlank()) "Stk." else unit.trim()
                val safeStorage = if (storageLocation.isBlank()) "Kühlschrank" else storageLocation.trim()
                val safeCategory = if (category.isBlank() || category.equals("Sonstiges", ignoreCase = true)) {
                    CategoryDetector.detectCategory(name).displayName
                } else {
                    category.trim()
                }
                val shelfDays = if (expiryDays <= 0) 7L else expiryDays.toLong()
                val expiryTimestamp = System.currentTimeMillis() + (shelfDays * 24 * 60 * 60 * 1000L)

                val db = AppDatabase.getDatabase(context)
                val dao = db.fridgeItemDao()

                val item = FridgeItem(
                    name = name.trim(),
                    quantity = safeQuantity.toDouble(),
                    unit = safeUnit,
                    category = safeCategory,
                    storageLocation = safeStorage,
                    expiryDate = expiryTimestamp,
                    purchaseDate = System.currentTimeMillis()
                )

                dao.insertItem(item)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Fehler in addIngredient: ${e.message}", e)
                false
            }
        }
    }
}
