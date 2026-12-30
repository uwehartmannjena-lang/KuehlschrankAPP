package com.example.myapplication.ui

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.util.DebugLogger
import com.example.myapplication.BuildConfig

object AppImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun build(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            val appContext = context.applicationContext
            val loader = ImageLoader.Builder(appContext)
                // Memory Limit: Max. 20% des verfügbaren RAMs
                .memoryCache {
                    MemoryCache.Builder(appContext)
                        .maxSizePercent(0.20)
                        .build()
                }
                // Dauerhafter Disk Cache in filesDir (wird vom OS nicht automatisch gelöscht) mit 200MB Cap
                .diskCache {
                    DiskCache.Builder()
                        .directory(appContext.filesDir.resolve("product_images_coil"))
                        .maxSizeBytes(200L * 1024L * 1024L)
                        .build()
                }
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .networkCachePolicy(CachePolicy.ENABLED)
                .crossfade(150)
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
