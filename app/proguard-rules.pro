# FIX: R8/ProGuard-Regeln für Room, Gson, Kotlinx Serialization, ML Kit, Coil, WorkManager und Release-Log-Bereinigung gehärtet.
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# App-Datenmodelle, Navigation-Routen & Worker
-keep class com.example.myapplication.data.** { *; }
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
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
