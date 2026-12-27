# FIX: R8/ProGuard-Regeln für Room, Gson, Kotlinx Serialization, ML Kit, Coil, WorkManager und Release-Log-Bereinigung gehärtet.
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# App-Datenmodelle, Navigation-Routen & Worker
# FIX: Gson liest diese Modelle anhand ihrer Feldnamen. Room und Kotlinx
# behalten ihre eigenen Regeln und die Consumer-Regeln der Bibliotheken.
-keep class com.example.myapplication.data.UnconfirmedReceiptItem { *; }
-keep class com.example.myapplication.data.StoreOffer { *; }
-keep class com.example.myapplication.data.Product { *; }
-keep class com.example.myapplication.data.UiAppearanceConfig { *; }
-keep enum com.example.myapplication.data.* { *; }
-keep class com.example.myapplication.data.GeminiRepository$Gemini* { *; }
-keep class com.example.myapplication.data.ReceiptScannerService$Gemini* { *; }
-keep class com.example.myapplication.data.ProductResponse { *; }
-keep class com.example.myapplication.data.ProductData { *; }
-keep class com.example.myapplication.data.SearchResponse { *; }
-keep class com.example.myapplication.data.NutrimentsData { *; }
-keep interface com.example.myapplication.data.OpenFoodFactsApi { *; }
-keep class com.example.myapplication.MarketDictionaryEntry { *; }
-keep class com.example.myapplication.FoodDictionaryEntry { *; }
-keep class com.example.myapplication.KassenzettelParser$SupermarketProfile { *; }
-keep class com.example.myapplication.FridgeViewModel$LexiconEntry { *; }
-keep @kotlinx.serialization.Serializable class com.example.myapplication.data.** { *; }
-keep class com.example.myapplication.navigation.** { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }

# Gson
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapter
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class **$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# ML Kit, Coil, Ktor, Retrofit, Billing
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-keep class coil.** { *; }
-keep class io.ktor.** { *; }
-keep class retrofit2.** { *; }
-keep class com.android.billingclient.** { *; }

-dontwarn com.gemalto.jp2.JP2Decoder
-dontwarn java.lang.management.**
-dontwarn com.tom_roush.pdfbox.**
-dontwarn io.ktor.**
-dontwarn coil.**

# Debug-/Verbose-/Info-Logs im Release entfernen
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
