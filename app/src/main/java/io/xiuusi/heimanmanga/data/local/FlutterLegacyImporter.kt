package io.xiuusi.heimanmanga.data.local

import android.content.Context
import io.xiuusi.heimanmanga.data.repository.FlutterLegacyImportCounts
import io.xiuusi.heimanmanga.data.repository.FlutterLegacyImportRepository
import io.xiuusi.heimanmanga.data.repository.RoomFlutterLegacyImportRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val IMPORT_STATUS_PREFERENCES = "native_flutter_legacy_import"
private const val IMPORT_COMPLETE = "complete"

enum class FlutterLegacyImportStatus {
    IMPORTED,
    NO_LEGACY_DATA,
    ALREADY_IMPORTED,
}

data class FlutterLegacyImportResult(
    val status: FlutterLegacyImportStatus,
    val importedFavorites: Int = 0,
    val importedManga: Int = 0,
    val importedChapters: Int = 0,
    val importedPreferences: Int = 0,
)

internal interface FlutterLegacyImportStatusStore {
    val complete: Boolean
    fun markComplete()
}

class FlutterLegacyImporter internal constructor(
    private val source: FlutterLegacyDataSource,
    private val repository: FlutterLegacyImportRepository,
    private val preferenceStore: FlutterLegacyPreferenceStore,
    private val statusStore: FlutterLegacyImportStatusStore,
    private val beforeImport: suspend () -> Unit,
    private val ioDispatcher: CoroutineDispatcher,
) {
    constructor(
        context: Context,
        database: HeimanDatabase,
        beforeImport: suspend () -> Unit = {},
    ) : this(
        source = AndroidFlutterLegacyDataSource(context),
        repository = RoomFlutterLegacyImportRepository(database),
        preferenceStore = SharedPreferencesFlutterLegacyPreferenceStore(context),
        statusStore = SharedPreferencesFlutterLegacyImportStatusStore(context),
        beforeImport = beforeImport,
        ioDispatcher = Dispatchers.IO,
    )

    private val importMutex = Mutex()

    suspend fun importIfNeeded(): FlutterLegacyImportResult {
        if (statusStore.complete) return FlutterLegacyImportResult(FlutterLegacyImportStatus.ALREADY_IMPORTED)
        return importMutex.withLock {
            if (statusStore.complete) {
                return@withLock FlutterLegacyImportResult(FlutterLegacyImportStatus.ALREADY_IMPORTED)
            }
            beforeImport()
            withContext(ioDispatcher) {
                val legacyData = source.readDatabaseSnapshot()
                val counts = legacyData?.let { repository.import(it) } ?: FlutterLegacyImportCounts()
                val preferences = preferenceStore.mergeFlutterValues()
                statusStore.markComplete()
                val found = legacyData != null || preferences.legacyValuesFound
                FlutterLegacyImportResult(
                    status = if (found) {
                        FlutterLegacyImportStatus.IMPORTED
                    } else {
                        FlutterLegacyImportStatus.NO_LEGACY_DATA
                    },
                    importedFavorites = counts.favorites,
                    importedManga = counts.manga,
                    importedChapters = counts.chapters,
                    importedPreferences = preferences.valuesWritten,
                )
            }
        }
    }
}

internal class SharedPreferencesFlutterLegacyImportStatusStore(
    context: Context,
) : FlutterLegacyImportStatusStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        IMPORT_STATUS_PREFERENCES,
        Context.MODE_PRIVATE,
    )

    override val complete: Boolean
        get() = preferences.getBoolean(IMPORT_COMPLETE, false)

    override fun markComplete() {
        check(preferences.edit().putBoolean(IMPORT_COMPLETE, true).commit()) {
            "Unable to mark Flutter legacy import as complete"
        }
    }
}
