package com.ytma.app.media

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Cache LRU de audio en disco (256 MB) como singleton de proceso para evitar
 * conflictos de bloqueo de directorio en `SimpleCache`.
 */
@OptIn(UnstableApi::class)
object AudioDiskCache {
    private const val CACHE_DIR_NAME = "ytma_audio_cache"
    private const val MAX_CACHE_BYTES = 256L * 1024L * 1024L

    @Volatile
    private var instance: SimpleCache? = null

    fun getOrCreate(context: Context): SimpleCache {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val databaseProvider = StandaloneDatabaseProvider(appContext)
                SimpleCache(cacheDir, evictor, databaseProvider).also { instance = it }
            }
        }
    }

    fun buildCachedDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): DataSource.Factory = CacheDataSource.Factory()
        .setCache(getOrCreate(context))
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
}
