package com.example.myapplication.ui

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.util.DebugLogger

object AppImageLoader {
    fun build(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            // Memory Limit: Max. 15% des verfuegbaren RAMs
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15)
                    .build()
            }
            // Grosszuegiger Disk Cache fuer Open Food Facts Bilder
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.05) // Max 5% vom Speicherplatz
                    .build()
            }
            .crossfade(true)
            .logger(DebugLogger())
            .build()
    }
}
