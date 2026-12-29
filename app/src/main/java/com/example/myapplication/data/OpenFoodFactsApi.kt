package com.example.myapplication.data

// FIX: Altes Branding („Kühlschrank Profi“) durch „FoodRadar“ ersetzt und Angebots-Radar-Start bis nach Abschluss des Onboardings verzögert.
// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.

import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface OpenFoodFactsApi {

    @GET("https://world.openfoodfacts.org/api/v0/product/{barcode}.json")
    suspend fun getProduktByBarcode(
        @Path("barcode") barcode: String
    ): ProductResponse

    @GET
    suspend fun getProduktByUrl(
        @Url url: String
    ): ProductResponse

    @GET
    suspend fun getProduktResponseByUrl(
        @Url url: String
    ): Response<ProductResponse>

    @GET("cgi/search.pl?search_simple=1&action=process&json=1&page_size=10&lc=de")
    suspend fun searchProduktByName(
        @Query("search_terms") name: String
    ): SearchResponse

    @GET
    suspend fun searchProduktByUrl(
        @Url url: String
    ): SearchResponse

    companion object {
        private const val BASE_URL = "https://de.openfoodfacts.org/"
        private const val PRIMARY_HOST = "de.openfoodfacts.org"
        private const val FALLBACK_HOST = "world.openfoodfacts.org"
        // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
        const val USER_AGENT = "FridgeSave-Android/1.0"

        fun create(): OpenFoodFactsApi {
            val okHttpClient = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val originalRequest = chain.request()
                    val requestWithHeaders = originalRequest.newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json")
                        .build()

                    var response = chain.proceed(requestWithHeaders)

                    // Retry mit Fallback-Host nur für Open Food Facts selbst (Schwesterprojekte nicht auf world.openfoodfacts.org umbiegen).
                    val currentHost = requestWithHeaders.url.host
                    val isPrimaryOpenFoodFacts = currentHost.equals(PRIMARY_HOST, ignoreCase = true) ||
                        currentHost.equals(FALLBACK_HOST, ignoreCase = true)

                    if (isPrimaryOpenFoodFacts && !response.isSuccessful && response.code in listOf(503, 502, 504, 429)) {
                        response.close()

                        val fallbackUrl = requestWithHeaders.url.newBuilder()
                            .host(FALLBACK_HOST)
                            .build()
                        val fallbackRequest = requestWithHeaders.newBuilder()
                            .url(fallbackUrl)
                            .build()

                        try {
                            Thread.sleep(500)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                        }

                        response = chain.proceed(fallbackRequest)

                        if (!response.isSuccessful && response.code in listOf(503, 502, 504, 429)) {
                            response.close()
                            try {
                                Thread.sleep(1000)
                            } catch (_: InterruptedException) {
                                Thread.currentThread().interrupt()
                            }
                            response = chain.proceed(fallbackRequest)
                        }
                    }
                    response
                }
                .build()

            val lenientGson = GsonBuilder()
                .registerTypeAdapter(Double::class.javaObjectType,
                    JsonDeserializer<Double?> { json, _, _ ->
                        try {
                            if (json == null || json.isJsonNull) null
                            else if (json.isJsonPrimitive) {
                                val prim = json.asJsonPrimitive
                                if (prim.isNumber) prim.asDouble
                                else if (prim.isString) prim.asString.toDoubleOrNull()
                                else null
                            } else null
                        } catch (_: Exception) { null }
                    })
                .registerTypeAdapter(Double::class.java, JsonDeserializer<Double> { json, _, _ ->
                    try {
                        if (json != null && json.isJsonPrimitive) {
                            val prim = json.asJsonPrimitive
                            if (prim.isNumber) prim.asDouble
                            else prim.asString.toDoubleOrNull() ?: 0.0
                        } else 0.0
                    } catch (_: Exception) { 0.0 }
                })
                .registerTypeAdapter(String::class.java, JsonDeserializer<String?> { json, _, _ ->
                    try {
                        if (json == null || json.isJsonNull) null
                        else if (json.isJsonPrimitive) json.asString
                        else null
                    } catch (_: Exception) { null }
                })
                .create()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(lenientGson))
                .build()
                .create(OpenFoodFactsApi::class.java)
        }
    }
}
