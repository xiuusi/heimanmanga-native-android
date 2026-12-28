package io.xiuusi.heimanmanga.data.local

import io.xiuusi.heimanmanga.data.repository.FlutterLegacyImportCounts
import io.xiuusi.heimanmanga.data.repository.FlutterLegacyImportRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FlutterLegacyImporterTest {
    @Test
    fun successfulImportRunsCallbackFirstAndWritesCompletionLast() = runTest {
        val events = mutableListOf<String>()
        val data = legacyData()
        val source = FakeSource(data, events)
        val repository = FakeRepository(events)
        val preferences = FakePreferences(events, LegacyPreferenceMergeResult(true, 4))
        val status = FakeStatus(events)
        val importer = FlutterLegacyImporter(
            source,
            repository,
            preferences,
            status,
            beforeImport = { events += "before" },
            ioDispatcher = Dispatchers.Unconfined,
        )

        val result = importer.importIfNeeded()
        assertEquals(FlutterLegacyImportStatus.IMPORTED, result.status)
        assertEquals(1, result.importedFavorites)
        assertEquals(4, result.importedPreferences)
        assertEquals(listOf("before", "source", "database", "preferences", "complete"), events)
        assertTrue(status.complete)

        val second = importer.importIfNeeded()
        assertEquals(FlutterLegacyImportStatus.ALREADY_IMPORTED, second.status)
        assertEquals(5, events.size)
    }

    @Test
    fun failedDatabaseAttemptDoesNotCompleteAndCanBeReplayed() = runTest {
        val events = mutableListOf<String>()
        val repository = FakeRepository(events).apply { failures = 1 }
        val status = FakeStatus(events)
        val importer = FlutterLegacyImporter(
            FakeSource(legacyData(), events),
            repository,
            FakePreferences(events, LegacyPreferenceMergeResult(true, 1)),
            status,
            beforeImport = { events += "before" },
            ioDispatcher = Dispatchers.Unconfined,
        )

        try {
            importer.importIfNeeded()
            fail("Expected first import to fail")
        } catch (_: IOException) {
        }
        assertFalse(status.complete)
        assertFalse(events.contains("preferences"))

        val retry = importer.importIfNeeded()
        assertEquals(FlutterLegacyImportStatus.IMPORTED, retry.status)
        assertTrue(status.complete)
        assertEquals(2, repository.calls)
        assertEquals(2, events.count { it == "before" })
    }

    @Test
    fun crashAfterPreferencesBeforeMarkerReplaysIdempotently() = runTest {
        val events = mutableListOf<String>()
        val status = FakeStatus(events).apply { failures = 1 }
        val preferences = FakePreferences(events, LegacyPreferenceMergeResult(true, 2))
        val repository = FakeRepository(events)
        val importer = FlutterLegacyImporter(
            FakeSource(legacyData(), events),
            repository,
            preferences,
            status,
            beforeImport = {},
            ioDispatcher = Dispatchers.Unconfined,
        )

        try {
            importer.importIfNeeded()
            fail("Expected marker failure")
        } catch (_: IOException) {
        }
        assertFalse(status.complete)
        val retry = importer.importIfNeeded()
        assertEquals(FlutterLegacyImportStatus.IMPORTED, retry.status)
        assertEquals(2, repository.calls)
        assertEquals(2, preferences.calls)
        assertTrue(status.complete)
    }

    @Test
    fun noLegacyFilesStillCompletesWithoutMarkingAsImportedData() = runTest {
        val events = mutableListOf<String>()
        val status = FakeStatus(events)
        val importer = FlutterLegacyImporter(
            FakeSource(null, events),
            FakeRepository(events),
            FakePreferences(events, LegacyPreferenceMergeResult(false, 0)),
            status,
            beforeImport = {},
            ioDispatcher = Dispatchers.Unconfined,
        )

        assertEquals(FlutterLegacyImportStatus.NO_LEGACY_DATA, importer.importIfNeeded().status)
        assertTrue(status.complete)
        assertEquals(listOf("source", "preferences", "complete"), events)
    }

    private fun legacyData() = FlutterLegacyData(
        favorites = listOf(FavoriteEntity("m1", "漫画", "作者", null, 1_000L)),
        manga = listOf(MangaProgressEntity("m1", "漫画", "作者", null, 1_000L)),
        chapters = listOf(
            ChapterProgressEntity(
                chapterId = "c1",
                mangaId = "m1",
                title = "第一章",
                number = 1,
                currentPage = 0,
                totalPages = 10,
                readingPercentage = 0.1,
                lastReadTime = 1_000L,
            ),
        ),
    )
}

private class FakeSource(
    private val data: FlutterLegacyData?,
    private val events: MutableList<String>,
) : FlutterLegacyDataSource {
    override suspend fun readDatabaseSnapshot(): FlutterLegacyData? {
        events += "source"
        return data
    }
}

private class FakeRepository(
    private val events: MutableList<String>,
) : FlutterLegacyImportRepository {
    var failures = 0
    var calls = 0

    override suspend fun import(data: FlutterLegacyData): FlutterLegacyImportCounts {
        calls++
        events += "database"
        if (failures > 0) {
            failures--
            throw IOException("simulated rollback")
        }
        return FlutterLegacyImportCounts(data.favorites.size, data.manga.size, data.chapters.size)
    }
}

private class FakePreferences(
    private val events: MutableList<String>,
    private val result: LegacyPreferenceMergeResult,
) : FlutterLegacyPreferenceStore {
    var calls = 0

    override fun mergeFlutterValues(): LegacyPreferenceMergeResult {
        calls++
        events += "preferences"
        return result
    }
}

private class FakeStatus(
    private val events: MutableList<String>,
) : FlutterLegacyImportStatusStore {
    var failures = 0
    override var complete: Boolean = false
        private set

    override fun markComplete() {
        if (failures > 0) {
            failures--
            throw IOException("simulated crash before marker")
        }
        events += "complete"
        complete = true
    }
}
