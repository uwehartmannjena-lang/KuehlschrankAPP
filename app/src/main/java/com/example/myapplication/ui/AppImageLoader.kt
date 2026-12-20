package com.example.myapplication.ui

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.util.DebugLogger
import com.example.myapplication.BuildConfig

object AppImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun build(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            val appContext = context.applicationContext
            val loader = ImageLoader.Builder(appContext)
                // Memory Limit: Max. 15% des verfügbaren RAMs
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(0.15)
                        .build()
                }
                // Großzügiger Disk Cache für Open Food Facts Bilder mit 50MB Cap
                .diskCache {
                    DiskCache.Builder()
                        .directory(appContext.cacheDir.resolve("image_cache"))
                        .maxSizeBytes(50L * 1024L * 1024L)
                        .maxSizePercent(0.05)
                        .build()
                }
                .crossfade(true)
                .apply {
                    if (BuildConfig.DEBUG) {
                        logger(DebugLogger())
                    }
                }
                .build()
            instance = loader
            loader
        }
    }
}
