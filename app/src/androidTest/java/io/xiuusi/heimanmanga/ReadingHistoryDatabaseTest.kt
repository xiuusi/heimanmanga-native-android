package io.xiuusi.heimanmanga

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.xiuusi.heimanmanga.data.local.ChapterProgressEntity
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.local.MangaProgressEntity
import io.xiuusi.heimanmanga.data.model.ReadingStats
import io.xiuusi.heimanmanga.data.repository.RoomReadingProgressRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingHistoryDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("native_reading_progress", Context.MODE_PRIVATE)
    private lateinit var database: HeimanDatabase
    private lateinit var repository: RoomReadingProgressRepository
    private var timestamp = 1_000L

    @Before
    fun createDatabase() {
        preferences.edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, HeimanDatabase::class.java).build()
        repository = RoomReadingProgressRepository(context, database) { timestamp }
    }

    @After
    fun closeDatabase() {
        database.close()
        preferences.edit().clear().commit()
    }

    @Test
    fun emptyHistoryAndStatsReturnZeroes() = runTest {
        assertTrue(repository.getHistoryPage(0, 20).isEmpty())
        assertEquals(0, repository.getHistoryCount())
        assertEquals(ReadingStats(), repository.getReadingStats())
    }

    @Test
    fun latestChapterStableSortingPaginationAndMetadataFallback() = runTest {
        val dao = database.readingProgressDao()
        dao.saveProgress(meta("m1", "漫画一", 100), chapter("c1", "m1", 1, 100, 0, 0.1))
        dao.saveProgress(meta("m1", "漫画一", 200), chapter("c2", "m1", 2, 200, 1, 0.2))
        dao.insertChapterIfAbsent(chapter("c3", "m2", 3, 200, 2, 0.3))
        dao.saveProgress(meta("m3", "漫画三", 200), chapter("c4", "m3", 3, 200, 3, 0.4))
        dao.saveProgress(meta("m3", "漫画三", 200), chapter("c5", "m3", 3, 200, 4, 0.5))

        val firstPage = repository.getHistoryPage(0, 20)
        assertEquals(listOf("c5", "c3", "c2"), firstPage.map { it.chapter.chapterId })
        assertEquals(listOf("m3", "m2", "m1"), firstPage.map { it.mangaId })
        assertEquals("漫画三", firstPage[0].title)
        assertEquals("", firstPage[1].title)
        assertEquals("", firstPage[1].author)
        assertEquals(3, repository.getHistoryCount())
        assertEquals(listOf("c3"), repository.getHistoryPage(1, 1).map { it.chapter.chapterId })
        assertEquals(listOf("c2"), repository.getHistoryPage(2, 1).map { it.chapter.chapterId })
        assertTrue(repository.getHistoryPage(3, 1).isEmpty())
    }

    @Test
    fun historyPagesContainTwentyMangaRatherThanChapters() = runTest {
        val dao = database.readingProgressDao()
        repeat(25) { index ->
            val mangaId = "m$index"
            dao.saveProgress(
                meta(mangaId, "漫画 $index", index.toLong()),
                chapter("c${index}a", mangaId, 1, index.toLong(), 0, 0.1),
            )
            dao.saveProgress(
                meta(mangaId, "漫画 $index", index.toLong()),
                chapter("c${index}b", mangaId, 2, index.toLong(), 1, 0.2),
            )
        }

        val first = repository.getHistoryPage(0, 20)
        val second = repository.getHistoryPage(20, 20)

        assertEquals(20, first.size)
        assertEquals(5, second.size)
        assertEquals(25, repository.getHistoryCount())
        assertEquals(25, (first + second).map { it.mangaId }.toSet().size)
        assertTrue((first + second).all { it.chapter.chapterId.endsWith("b") })
    }

    @Test
    fun statsAggregateEveryChapterAndUseFractionAverage() = runTest {
        val dao = database.readingProgressDao()
        dao.saveProgress(meta("m1", "漫画一", 100), chapter("c1", "m1", 1, 100, 1, 0.25))
        dao.saveProgress(meta("m1", "漫画一", 200), chapter("c2", "m1", 2, 200, 3, 0.75))
        dao.saveProgress(meta("m2", "漫画二", 300), chapter("c3", "m2", 1, 300, 4, 0.5))

        assertEquals(
            ReadingStats(totalManga = 2, totalPagesReached = 11L, averageProgress = 0.5),
            repository.getReadingStats(),
        )

        repository.clearAll()
        assertEquals(ReadingStats(), repository.getReadingStats())
        assertEquals(0, repository.getHistoryCount())
    }

    @Test
    fun historyQueriesMigrateLegacyDataAndPublicMigrationIsIdempotent() = runTest {
        preferences.edit()
            .putString("legacy:chapter", "old-chapter")
            .putInt("legacy:page", 4)
            .commit()

        repository.migrateLegacy()
        repository.migrateLegacy()
        val history = repository.getHistoryPage(0, 20)

        assertEquals(1, history.size)
        assertEquals("legacy", history.single().mangaId)
        assertEquals("old-chapter", history.single().chapter.chapterId)
        assertEquals(4, history.single().chapter.currentPage)
        assertEquals(1, repository.getHistoryCount())
        assertEquals(
            ReadingStats(totalManga = 1, totalPagesReached = 5L, averageProgress = 0.0),
            repository.getReadingStats(),
        )
        assertTrue(preferences.contains("legacy:chapter"))
        assertTrue(preferences.getBoolean("room_migration_complete", false))

        repository.deleteMangaProgress("legacy")
        val secondRepository = RoomReadingProgressRepository(context, database) { timestamp + 1 }
        assertTrue(secondRepository.getHistoryPage(0, 20).isEmpty())
    }

    private fun meta(mangaId: String, title: String, lastReadTime: Long) = MangaProgressEntity(
        mangaId = mangaId,
        title = title,
        author = "作者 $mangaId",
        coverPath = null,
        lastReadTime = lastReadTime,
    )

    private fun chapter(
        chapterId: String,
        mangaId: String,
        number: Int,
        lastReadTime: Long,
        currentPage: Int,
        percentage: Double,
    ) = ChapterProgressEntity(
        chapterId = chapterId,
        mangaId = mangaId,
        title = "章节 $chapterId",
        number = number,
        currentPage = currentPage,
        totalPages = 10,
        readingPercentage = percentage,
        isMarkedAsRead = false,
        lastReadTime = lastReadTime,
        readingDuration = 0,
    )
}
