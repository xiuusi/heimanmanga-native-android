package io.xiuusi.heimanmanga.data.repository

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImageCacheInfo(
    val sizeBytes: Long,
    val maxSizeBytes: Long,
)

interface ImageCacheRepository {
    suspend fun getInfo(): ImageCacheInfo
    suspend fun clear(): ImageCacheInfo
}

class CoilImageCacheRepository(
    context: Context,
    private val imageLoader: ImageLoader = SingletonImageLoader.get(context.applicationContext),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ImageCacheRepository {
    override suspend fun getInfo(): ImageCacheInfo = withContext(ioDispatcher) {
        readInfo()
    }

    override suspend fun clear(): ImageCacheInfo = withContext(ioDispatcher) {
        var failure: Throwable? = null
        try {
            imageLoader.memoryCache?.clear()
        } catch (error: Throwable) {
            failure = error
        }
        try {
            imageLoader.diskCache?.clear()
                ?: throw IllegalStateException("Coil disk cache is unavailable")
        } catch (error: Throwable) {
            if (failure == null) failure = error else failure.addSuppressed(error)
        }
        val info = readInfo()
        failure?.let { throw ImageCacheClearException(info, it) }
        info
    }

    private fun readInfo(): ImageCacheInfo {
        val diskCache = requireNotNull(imageLoader.diskCache) {
            "Coil disk cache is unavailable"
        }
        return ImageCacheInfo(
            sizeBytes = diskCache.size.coerceAtLeast(0L),
            maxSizeBytes = diskCache.maxSize.coerceAtLeast(0L),
        )
    }
}

class ImageCacheClearException(
    val cacheInfo: ImageCacheInfo,
    cause: Throwable,
) : IllegalStateException("Image cache could not be cleared completely", cause)
