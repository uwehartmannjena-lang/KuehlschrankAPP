package com.example.myapplication.data

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

// FIX: Architektur-Upgrade auf TextFieldState, typsicheres R8 @Keep und ungebündeltes GMS ML Kit implementiert.
// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
enum class OpenFactsSource(
    val type: String,
    val displayName: String,
    val baseUrl: String,
    val fallbackCategory: String
) {
    FOOD(
        type = "FOOD",
        displayName = "Open Food Facts",
        baseUrl = "https://world.openfoodfacts.org/",
        fallbackCategory = "Lebensmittel"
    ),
    NON_FOOD(
        type = "NON_FOOD",
        displayName = "Open Products Facts",
        baseUrl = "https://world.openproductsfacts.org/",
        fallbackCategory = "Haushalt"
    ),
    BEAUTY(
        type = "BEAUTY",
        displayName = "Open Beauty Facts",
        baseUrl = "https://world.openbeautyfacts.org/",
        fallbackCategory = "Kosmetik & Pflege"
    ),
    PET_FOOD(
        type = "PET_FOOD",
        displayName = "Open Pet Food Facts",
        baseUrl = "https://world.openpetfoodfacts.org/",
        fallbackCategory = "Tierfutter"
    )
}

@Keep
data class ProductResponse(
    val status: Int? = 0, // 1 = gefunden, 0 = nicht gefunden
    val product: ProductData? = null
)

@Keep
data class ProductData(
    val code: String? = null,
    @SerializedName("product_name") val productName: String? = null,
    @SerializedName("brands") val marke: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("image_front_url") val imageFrontUrl: String? = null,
    @SerializedName("image_front_small_url") val imageSmallUrl: String? = null,
    @SerializedName("nutriscore_grade") val nutriScore: String? = null,
    @SerializedName("ecoscore_grade") val ecoScore: String? = null,
    @SerializedName("allergens") val allergens: String? = null,
    @SerializedName("allergens_tags") val allergensTags: List<String>? = null,
    @SerializedName("additives_tags") val additivesTags: List<String>? = null,
    @SerializedName("categories") val categories: String? = null,
    @SerializedName("categories_tags") val categoriesTags: List<String>? = null,
    @SerializedName("quantity") val quantity: String? = null,
    @SerializedName("ingredients_text") val ingredientsText: String? = null,
    val nutriments: NutrimentsData? = null,
    val sourceName: String? = null,
    val sourceType: String? = null
)

@Keep
data class SearchResponse(
    val count: Int? = 0,
    val products: List<ProductData>? = emptyList()
)

@Keep
data class NutrimentsData(
    @SerializedName("energy-kcal_100g") val kcal100g: Double? = null,
    @SerializedName("energy-kcal_serving") val kcalServing: Double? = null,
    @SerializedName("proteins_100g") val proteins100g: Double? = null,
    @SerializedName("sugars_100g") val sugars100g: Double? = null,
    @SerializedName("salt_100g") val salt100g: Double? = null,
    @SerializedName("fat_100g") val fat100g: Double? = null,
    @SerializedName("saturated-fat_100g") val saturatedFat100g: Double? = null,
    @SerializedName("carbohydrates_100g") val carbohydrates100g: Double? = null
)
