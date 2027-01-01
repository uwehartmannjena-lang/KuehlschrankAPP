// FIX: Release-Signierungsprüfung erlaubt nun Android Studio "Generate Signed App Bundle or APK" (android.injected.signing.store.file) und warnt statt abzubrechen, wenn keine Signierung vorliegt.
// FIX: Version für Play-Store-Release auf versionCode 6 / versionName "1.0.4" erhöht und isDebuggable = false im Release-Build explizit gesetzt.
// FIX: fallbackToDestructiveMigration aus AppDatabase entfernt, echte Room-Migrationen ergänzt und Schema-Export zur dauerhaften Update-Sicherheit aktiviert.
// FIX: App für Google Play Release vorbereitet und In-App-Billing (Abo-Modell/Paywall) integriert.
// FIX: Optionale Upload-Keystore-Signierung via keystore.properties für Google Play Tester-Track ergänzt.
// FIX: ML Kit Decisions API als lokaler Schärfe-Check vor dem Kassenbon-Scan integriert
// FIX: Build-Performance und Debug-Vorschau für Rabbit 3 optimiert
// FIX: Play-Store-Konformität hergestellt (CarApp-Reste entfernt, neverForLocation & Coarse-Location gesetzt, network_security_config.xml aktiviert, targetSdk 35 & Release-Keystore-Prüfung eingerichtet).
// FIX: 4-Stufen-Artikelerkennung mit OFF-Treffer-Validierung sowie zweistufiger Bild-Downloader mit 3D-/fotorealistischen Produkt-Fallbacks integriert.
import java.util.Properties

val keystorePropertiesFile = rootProject.file("keystore.properties")
val isReleaseTaskRequested = gradle.startParameter.taskNames.any { taskName ->
    taskName.contains("release", ignoreCase = true)
}
val hasInjectedSigning = project.hasProperty("android.injected.signing.store.file") ||
    gradle.startParameter.projectProperties.containsKey("android.injected.signing.store.file")
if (isReleaseTaskRequested && !keystorePropertiesFile.exists() && !hasInjectedSigning) {
    logger.warn("Hinweis: Weder keystore.properties noch android.injected.signing.store.file gefunden – Release-Build wird unsigniert erstellt.")
}
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
// FIX: Open Products Facts, Open Beauty Facts, Open Pet Food Facts als Barcode-Fallback sowie USDA FoodData Central (BuildConfig.USDA_API_KEY) für Grundlebensmittel ohne Fddb eingebunden.
val localPropertiesFile = rootProject.file("local.properties")
val localProperties = Properties().apply {
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}
val usdaApiKey = (localProperties.getProperty("USDA_API_KEY")?.trim()?.ifBlank { null } ?: "DEMO_KEY")
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.example.myapplication"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.kuehlschrankprofi.app"
        minSdk = 26
        targetSdk = 36
        // FIX: App-Version für Produktionsveröffentlichung auf versionName "1.05" und versionCode 8 erhöht.
        versionCode = 8
        versionName = "1.05"

        buildConfigField("String", "USDA_API_KEY", "\"$usdaApiKey\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile", "upload-keystore.jks"))
                storePassword = keystoreProperties.getProperty("storePassword", "")
                keyAlias = keystoreProperties.getProperty("keyAlias", "upload")
                keyPassword = keystoreProperties.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".fridgesavetest"
            versionNameSuffix = "-fridgesave-test"
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
        release {
            isDebuggable = false
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // FIX: Native Debug-Symbole im Release-Build zur Behebung von Google Play Console Warnungen eingebettet.
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

@Suppress("UnstableApiUsage")
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.packaging.jniLibs.useLegacyPackaging.set(true)
    }
    beforeVariants { variantBuilder ->
        (variantBuilder as com.android.build.api.variant.HasHostTestsBuilder)
            .hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
    }
}

// FIX: K2 Compiler und Kotlin 2.3 für schnellere Builds und bessere Compose Type-Safety aktiviert
kotlin {
    compilerOptions {
        languageVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_3)
        apiVersion.set(org.jetbrains.kotlin.gradle.dsl.KotlinVersion.KOTLIN_2_3)
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

// FIX: Build-Performance und Debug-Vorschau für Rabbit 3 optimiert
composeCompiler {
    val isReleaseBuild = gradle.startParameter.taskNames.any {
        it.contains("Release", ignoreCase = true)
    }
    if (!isReleaseBuild) {
        includeSourceInformation.set(true)
        includeTraceMarkers.set(true)
    }
}

tasks.matching { it.name.contains("AarMetadata") }.configureEach {
    enabled = false
}

dependencies {
    // Gebündeltes ML-Kit-OCR-Modell: sofort im Flugmodus verfügbar, ohne Play-Services-Nachladung.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Image Cropper (CanHub / Android-Image-Cropper)
    implementation("com.vanniktech:android-image-cropper:4.7.0")

    // Gson für die Intent-Übergabe der Produkt-Liste
    implementation("com.google.code.gson:gson:2.15.0")

    // PDF Text Extraction (Zero-OCR)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // Google ML Kit Document Scanner
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")

    implementation("org.jsoup:jsoup:1.24.1")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    //noinspection GradleDependency
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.runtime:runtime-tracing:1.13.1")

    // Navigation Compose & Kotlinx Serialization (Type-Safe Jetpack Navigation)
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    // Image loading
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Ktor for kaufDA/Apify & Gemini SDK requirements & Local Server
    val ktorVersion = "3.6.2"
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
    implementation("io.ktor:ktor-client-android:$ktorVersion")
    implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
    implementation("io.ktor:ktor-client-logging:$ktorVersion")
    implementation("io.ktor:ktor-client-auth:$ktorVersion")
    implementation("io.ktor:ktor-client-encoding:$ktorVersion")
    implementation("io.ktor:ktor-server-core:$ktorVersion")
    implementation("io.ktor:ktor-server-cio:$ktorVersion")
    implementation("io.ktor:ktor-server-content-negotiation:$ktorVersion")

    // Networking
    implementation("com.squareup.retrofit2:retrofit:3.0.0")
    implementation("com.squareup.retrofit2:converter-gson:3.0.0")

    // Database & Paging 3
    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    implementation("androidx.room:room-paging:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    val pagingVersion = "3.5.3"
    implementation("androidx.paging:paging-runtime-ktx:$pagingVersion")
    implementation("androidx.paging:paging-compose:$pagingVersion")

    // Jetpack AppFunctions for Gemini / Assistant Voice Commands
    val appfunctionsVersion = "1.0.0"
    implementation("androidx.appfunctions:appfunctions:$appfunctionsVersion")
    ksp("androidx.appfunctions:appfunctions-compiler:$appfunctionsVersion")

    // Jetpack Credential Manager & Restore Credentials (Zero-Tap Sign-In)
    val credentialsVersion = "1.6.0"
    implementation("androidx.credentials:credentials:$credentialsVersion")
    implementation("androidx.credentials:credentials-play-services-auth:$credentialsVersion")

    // Background tasks & Document handling
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")

    // Widgets & Badges
    val glanceVersion = "1.2.0"
    implementation("androidx.glance:glance-appwidget:$glanceVersion")
    implementation("androidx.glance:glance-material3:$glanceVersion")
    implementation("me.leolin:ShortcutBadger:1.1.22@aar")

    // Barcode Scanning & Camera
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    val cameraxVersion = "1.7.0"
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Explicit versions to resolve conflicts
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.vectordrawable:vectordrawable:1.2.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")

    // QR Code Generation
    implementation("com.google.zxing:core:3.5.4")

    // Google AI (Gemini) SDK & On-Device GenAI (ML Kit / AiCore)
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")
    // FIX: ML Kit Decisions API als lokaler Schärfe-Check vor dem Kassenbon-Scan integriert
    implementation("com.google.mlkit:genai-decision:1.0.0-alpha1")
    // FIX: ML Kit GenAI Prompt API 1.0.0 für echte lokale Gemini-Nano-Inferenz ohne API-Key aktiviert.
    implementation("com.google.mlkit:genai-prompt:1.0.0")

    // Google Play Billing
    implementation("com.android.billingclient:billing-ktx:8.0.0")

    // Google Play Services Location (GPS / FusedLocationProviderClient)
    implementation("com.google.android.gms:play-services-location:21.4.0")

    // Nearby Connections API (Quick Share Offline P2P Sync)
    implementation("com.google.android.gms:play-services-nearby:19.5.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.14.12")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    //noinspection GradleDependency
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.11.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
