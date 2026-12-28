package io.xiuusi.heimanmanga

import android.app.Application
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.SingletonImageLoader
import io.xiuusi.heimanmanga.data.local.FlutterLegacyImportResult
import io.xiuusi.heimanmanga.data.local.FlutterLegacyImporter
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.remote.NetworkModule
import io.xiuusi.heimanmanga.data.repository.CoilImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import io.xiuusi.heimanmanga.data.repository.GitHubUpdateRepository
import io.xiuusi.heimanmanga.data.repository.ImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.data.repository.RoomFavoritesRepository
import io.xiuusi.heimanmanga.data.repository.RoomReadingProgressRepository
import io.xiuusi.heimanmanga.data.repository.UpdateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okio.Path.Companion.toOkioPath

class HeimanApplication : Application(), SingletonImageLoader.Factory {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val progressWriteCoordinator = ReadingProgressWriteCoordinator()
    private val database by lazy { HeimanDatabase.create(this) }
    private val roomReadingProgressRepository by lazy {
        RoomReadingProgressRepository(this, database)
    }
    val favoritesRepository: FavoritesRepository by lazy {
        RoomFavoritesRepository(database.favoriteDao())
    }
    val imageCacheRepository: ImageCacheRepository by lazy {
        CoilImageCacheRepository(this)
    }
    val updateRepository: UpdateRepository by lazy {
        GitHubUpdateRepository()
    }
    val flutterLegacyImporter: FlutterLegacyImporter by lazy {
        FlutterLegacyImporter(
            context = this,
            database = database,
            beforeImport = { roomReadingProgressRepository.ensureLegacyMigrated() },
        )
    }
    val readingProgressStore: ReadingProgressStore get() = roomReadingProgressRepository
    val readingHistoryRepository: ReadingHistoryRepository get() = roomReadingProgressRepository

    @Volatile
    private var legacyImportDeferred: Deferred<FlutterLegacyImportResult?>? = null

    override fun onCreate() {
        super.onCreate()
        startLegacyImport()
    }

    suspend fun awaitLegacyImport(): FlutterLegacyImportResult? =
        (legacyImportDeferred ?: startLegacyImport()).await()

    private fun startLegacyImport(): Deferred<FlutterLegacyImportResult?> {
        legacyImportDeferred?.let { return it }
        return synchronized(this) {
            legacyImportDeferred ?: applicationScope.async {
                try {
                    flutterLegacyImporter.importIfNeeded()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    Log.w(TAG, "Flutter legacy import failed; will retry on next launch", error)
                    null
                }
            }.also { legacyImportDeferred = it }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = NetworkModule.okHttpClient))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(256L * 1024L * 1024L)
                    .build()
            }
            .build()

    private companion object {
        const val TAG = "HeimanApplication"
    }
}
