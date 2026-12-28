package io.xiuusi.heimanmanga

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.xiuusi.heimanmanga.data.local.ChapterProgressEntity
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.local.MangaProgressEntity
import io.xiuusi.heimanmanga.data.local.ReadingPosition
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.RoomReadingProgressRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingProgressDatabaseTest {
    private lateinit var database: HeimanDatabase
    private lateinit var repository: RoomReadingProgressRepository
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("native_reading_progress", Context.MODE_PRIVATE)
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
    fun savePreservesReadMarkAndDurationWhileUpdatingProgress() = runTest {
        val manga = Manga(id = "m1", title = "漫画一", author = "作者一", coverPath = "cover.jpg")
        val chapter = Chapter(id = "c1", mangaId = "m1", title = "第一章", number = 1)
        repository.save(manga, chapter, page = 1, totalPages = 4)
        repository.markChapterAsRead("m1", "c1", true)
        repository.updateReadingDuration("c1", 12)

        timestamp = 2_000L
        repository.save(manga, chapter.copy(title = "第一章（更新）"), page = 2, totalPages = 4)

        val progress = repository.loadChapter("m1", "c1")
        assertNotNull(progress)
        requireNotNull(progress)
        assertEquals("第一章（更新）", progress.chapterTitle)
        assertEquals(2, progress.currentPage)
        assertEquals(0.75, progress.readingPercentage, 0.0)
        assertTrue(progress.isMarkedAsRead)
        assertEquals(12, progress.readingDuration)
        assertEquals(2_000L, progress.lastReadTime)
        assertEquals(ReadingPosition("m1", "c1", 2), repository.load("m1"))
        assertEquals("漫画一", database.readingProgressDao().getManga("m1")?.title)

        timestamp = 3_000L
        repository.save(manga, chapter, page = 99, totalPages = 0)
        val zeroPages = repository.loadChapter("m1", "c1")
        assertEquals(0.0, zeroPages?.readingPercentage ?: -1.0, 0.0)
        assertTrue(zeroPages?.isMarkedAsRead == true)
        assertEquals(12, zeroPages?.readingDuration)
    }

    @Test
    fun batchReadDeleteAndClearUseMangaScope() = runTest {
        val firstManga = Manga(id = "m1", title = "漫画一")
        repository.save(firstManga, Chapter(id = "c1", title = "第一章", number = 1), 0, 3)
        timestamp = 2_000L
        repository.save(firstManga, Chapter(id = "c2", title = "第二章", number = 2), 1, 3)
        timestamp = 3_000L
        repository.save(Manga(id = "m2"), Chapter(id = "c3", title = "其他", number = 1), 0, 1)

        assertEquals("c2", repository.load("m1")?.chapterId)
        assertEquals(setOf("c1", "c2"), repository.loadForChapters("m1", listOf("c1", "c2")).keys)
        assertTrue(repository.loadForChapters("m1", emptyList()).isEmpty())

        repository.deleteMangaProgress("m1")
        assertNull(repository.load("m1"))
        assertEquals("c3", repository.load("m2")?.chapterId)

        repository.markChapterAsRead("m3", "unknown", true)
        assertTrue(repository.loadChapter("m3", "unknown")?.isMarkedAsRead == true)
        repository.markChapterAsRead("m3", "unknown", false)
        assertFalse(repository.loadChapter("m3", "unknown")?.isMarkedAsRead ?: true)

        repository.clearAll()
        assertNull(repository.load("m2"))
        assertNull(repository.load("m3"))
    }

    @Test
    fun legacyMigrationIsIdempotentAndExistingRoomRowsWin() = runTest {
        database.readingProgressDao().saveProgress(
            manga = MangaProgressEntity("m1", "原生漫画", "原生作者", null, 10L),
            chapter = ChapterProgressEntity(
                chapterId = "c1",
                mangaId = "m1",
                title = "原生章节",
                number = 1,
                currentPage = 1,
                totalPages = 10,
                readingPercentage = 0.2,
                isMarkedAsRead = true,
                lastReadTime = 10L,
                readingDuration = 8,
            ),
        )
        preferences.edit()
            .putString("m1:chapter", "c1")
            .putInt("m1:page", 7)
            .putString("m2:chapter", "c2")
            .putInt("m2:page", -4)
            .commit()

        assertEquals(1, repository.load("m1")?.page)
        val existing = repository.loadChapter("m1", "c1")
        assertEquals("原生章节", existing?.chapterTitle)
        assertTrue(existing?.isMarkedAsRead == true)
        assertEquals(8, existing?.readingDuration)
        assertEquals(0, repository.load("m2")?.page)
        assertTrue(preferences.contains("m1:chapter"))
        assertTrue(preferences.getBoolean("room_migration_complete", false))

        repository.deleteMangaProgress("m2")
        assertNull(repository.load("m2"))
        val secondRepository = RoomReadingProgressRepository(context, database) { timestamp + 1 }
        assertNull(secondRepository.load("m2"))
        assertEquals(1, secondRepository.load("m1")?.page)
    }
}
