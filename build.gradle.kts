// Top-level build file where you can add configuration options common to all sub-projects/modules.
// FIX: K2 Compiler und Kotlin 2.3 für schnellere Builds und bessere Compose Type-Safety aktiviert
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("com.google.devtools.ksp") version "2.3.6" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.3.21" apply false
}