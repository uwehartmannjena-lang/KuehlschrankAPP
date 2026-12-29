package com.example.myapplication

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.AppDatabase
import com.example.myapplication.data.ChefkochHelper
import com.example.myapplication.data.FridgeItem
import com.example.myapplication.data.MealPlan
import com.example.myapplication.data.MealPlanDao
import com.example.myapplication.data.ShoppingItem
import com.example.myapplication.data.ShoppingListDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.util.Calendar

class MealPlanViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val mealPlanDao: MealPlanDao = AppDatabase.getDatabase(application).mealPlanDao()
    private val shoppingListDao: ShoppingListDao = AppDatabase.getDatabase(application).shoppingListDao()

    val mealPlans: StateFlow<List<MealPlan>> = mealPlanDao.getAllMealPlans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Bereinigt Produktnamen für die Chefkoch-Suche (entfernt "Bio", "V F", "Frische", "Marke", Einheiten & Füllwörter).
     */
    fun cleanIngredient(rawName: String): String {
        return ChefkochHelper.cleanIngredientForChefkoch(rawName)
    }

    /**
     * Baut eine saubere Chefkoch-URL mit den 2 übergebenen Zutaten im Format:
     * https://www.chefkoch.de/rs/s0/{zutat1}+{zutat2}/Rezepte.html
     */
    fun buildChefkochUrl(ingredient1: String, ingredient2: String? = null): String {
        val list = mutableListOf(ingredient1)
        if (!ingredient2.isNullOrBlank()) {
            list.add(ingredient2)
        }
        return ChefkochHelper.buildChefkochSearchUrl(list)
    }

    /**
     * "MHD-Retter": Öffnet Chefkoch mit den 2 am dringendsten ablaufenden Artikeln.
     */
    fun openMhdRetter(context: Context, expiringItems: List<FridgeItem>) {
        val top2 = expiringItems
            .filter { it.expiryDate != null }
            .sortedBy { it.expiryDate }
            .take(2)

        if (top2.isEmpty()) {
            Toast.makeText(context, "Keine ablaufenden Vorräte vorhanden!", Toast.LENGTH_SHORT).show()
            return
        }

        val url = if (top2.size == 1) {
            buildChefkochUrl(top2[0].name)
        } else {
            buildChefkochUrl(top2[0].name, top2[1].name)
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Browser konnte nicht geöffnet werden.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * "Was koche ich?": Wählt 2 zufällige Artikel aus dem Gesamtbestand, wendet String-Cleaning an und öffnet Chefkoch.
     */
    fun openRandomCookIdea(context: Context, currentInventory: List<FridgeItem>) {
        if (currentInventory.isEmpty()) {
            Toast.makeText(context, "Kühlschrank ist leer!", Toast.LENGTH_SHORT).show()
            return
        }

        val randomTwo = currentInventory.shuffled().take(2)
        val url = if (randomTwo.size == 1) {
            buildChefkochUrl(randomTwo[0].name)
        } else {
            buildChefkochUrl(randomTwo[0].name, randomTwo[1].name)
        }

        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Browser konnte nicht geöffnet werden.", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Speichert eine geplante Mahlzeit und überträgt optionale fehlende Zutaten direkt in die Einkaufsliste.
     */
    fun addMealPlan(
        recipeTitle: String,
        date: Long,
        mealType: String = "Abendessen",
        missingIngredients: String = "",
        onComplete: (() -> Unit)? = null
    ) {
        val cleanTitle = recipeTitle.trim()
        if (cleanTitle.isBlank()) return

        viewModelScope.launch {
            val plan = MealPlan(
                date = date,
                recipeTitle = cleanTitle,
                mealType = mealType
            )
            mealPlanDao.insertMealPlan(plan)

            // Fehlende Zutaten (kommagetrennt) asynchron auf die Einkaufsliste setzen
            if (missingIngredients.isNotBlank()) {
                val ingredients = missingIngredients.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }

                ingredients.forEach { ingredient ->
                    val shoppingItem = ShoppingItem(
                        name = ingredient,
                        quantity = 1,
                        unit = "Stk.",
                        isChecked = false
                    )
                    shoppingListDao.insertShoppingItem(shoppingItem)
                }
            }

            withContext(Dispatchers.Main) {
                onComplete?.invoke()
            }
        }
    }

    fun deleteMealPlan(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            mealPlanDao.deleteMealPlan(id)
        }
    }
}
