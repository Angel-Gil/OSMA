package com.osma.app.media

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
 * Cache LRU de audio en disco adaptativo (512 MB con >= 4 GB libres, 256 MB en caso contrario).
 */
@OptIn(UnstableApi::class)
object AudioDiskCache {
    private const val CACHE_DIR_NAME = "osma_audio_cache"
    private const val MIN_FREE_SPACE_FOR_LARGE_CACHE_BYTES = 4L * 1024L * 1024L * 1024L
    private const val DEFAULT_CACHE_BYTES = 256L * 1024L * 1024L
    private const val LARGE_CACHE_BYTES = 512L * 1024L * 1024L

    @Volatile
    private var instance: SimpleCache? = null

    fun getOrCreate(context: Context): SimpleCache {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: run {
                val appContext = context.applicationContext
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                val cacheBytes = if (cacheDir.usableSpace >= MIN_FREE_SPACE_FOR_LARGE_CACHE_BYTES) {
                    LARGE_CACHE_BYTES
                } else {
                    DEFAULT_CACHE_BYTES
                }
                val evictor = LeastRecentlyUsedCacheEvictor(cacheBytes)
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
