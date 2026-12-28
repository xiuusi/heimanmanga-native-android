package io.xiuusi.heimanmanga

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.xiuusi.heimanmanga.data.local.AndroidFlutterLegacyDataSource
import io.xiuusi.heimanmanga.data.local.ChapterProgressEntity
import io.xiuusi.heimanmanga.data.local.FavoriteEntity
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.local.MangaProgressEntity
import io.xiuusi.heimanmanga.data.repository.RoomFlutterLegacyImportRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlutterLegacyImportDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var root: File
    private lateinit var sourceFile: File
    private lateinit var snapshotDirectory: File
    private lateinit var room: HeimanDatabase

    @Before fun setUp() {
        root = File(context.cacheDir, "flutter-legacy-test-${System.nanoTime()}")
        sourceFile = File(root, "source/reading_progress.db")
        snapshotDirectory = File(root, "snapshot")
        room = Room.inMemoryDatabaseBuilder(context, HeimanDatabase::class.java).build()
    }

    @After fun tearDown() {
        room.close()
        root.deleteRecursively()
    }

    @Test
    fun schema1ReadsSecondsDefaultsDurationAndImportIsIdempotent() = runTest {
        createLegacyDatabase(1).use { db ->
            insertManga(db, "m1", "旧漫画", 1_700L)
            insertChapter(db, "c1", "m1", schema = 1, page = 2, timestamp = 1_701L)
        }

        val data = requireNotNull(source().readDatabaseSnapshot())
        assertEquals(1_700_000L, data.manga.single().lastReadTime)
        assertEquals(1_701_000L, data.chapters.single().lastReadTime)
        assertEquals(0, data.chapters.single().readingDuration)
        assertTrue(data.favorites.isEmpty())

        val repository = RoomFlutterLegacyImportRepository(room)
        val firstImport = repository.import(data)
        assertEquals(1, firstImport.manga)
        assertEquals(1, firstImport.chapters)
        val secondImport = repository.import(data)
        assertEquals(0, secondImport.manga)
        assertEquals(0, secondImport.chapters)
        assertEquals(2, room.readingProgressDao().getChapter("m1", "c1")?.currentPage)
    }

    @Test
    fun schema3ConflictsKeepNativeRowsAndMissingRowsAreInserted() = runTest {
        room.favoriteDao().insertIfAbsent(FavoriteEntity("m1", "原生收藏", "原生作者", null, 9L))
        room.readingProgressDao().insertMangaIfAbsent(
            MangaProgressEntity("m1", "原生漫画", "原生作者", null, 9L),
        )
        room.readingProgressDao().insertChapterIfAbsent(
            ChapterProgressEntity(
                chapterId = "c1",
                mangaId = "m1",
                title = "原生章节",
                number = 1,
                currentPage = 8,
                totalPages = 20,
                readingPercentage = 0.45,
                isMarkedAsRead = true,
                lastReadTime = 9L,
                readingDuration = 99,
            ),
        )
        createLegacyDatabase(3).use { db ->
            insertFavorite(db, "m1", "旧收藏", 1_000L)
            insertFavorite(db, "m2", "新增收藏", 1_001L)
            insertManga(db, "m1", "旧漫画", 1_000L)
            insertChapter(db, "c1", "m1", schema = 3, page = 1, timestamp = 1_000L)
            insertManga(db, "m2", "新增漫画", 1_001L)
            insertChapter(db, "c2", "m2", schema = 3, page = 3, timestamp = 1_001L)
        }

        val counts = RoomFlutterLegacyImportRepository(room).import(
            requireNotNull(source().readDatabaseSnapshot()),
        )

        assertEquals(1, counts.favorites)
        assertEquals(1, counts.manga)
        assertEquals(1, counts.chapters)
        assertEquals("原生收藏", room.favoriteDao().getPage(10, 0).first { it.mangaId == "m1" }.title)
        assertEquals("原生漫画", room.readingProgressDao().getManga("m1")?.title)
        val nativeChapter = room.readingProgressDao().getChapter("m1", "c1")
        assertEquals(8, nativeChapter?.currentPage)
        assertEquals(99, nativeChapter?.readingDuration)
        assertEquals("新增漫画", room.readingProgressDao().getManga("m2")?.title)
    }

    @Test
    fun walOnlyCommittedRowsAreReadFromPrivateSnapshotWithoutModifyingSource() = runTest {
        createLegacyDatabase(3).use { db ->
            insertManga(db, "main", "主库记录", 100L)
        }
        val walDatabase = SQLiteDatabase.openDatabase(sourceFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            walDatabase.enableWriteAheadLogging()
            walDatabase.beginTransaction()
            try {
                insertManga(walDatabase, "wal", "WAL 独有记录", 101L)
                insertChapter(walDatabase, "wal-chapter", "wal", schema = 3, page = 4, timestamp = 101L)
                walDatabase.setTransactionSuccessful()
            } finally {
                walDatabase.endTransaction()
            }
            assertTrue(File(sourceFile.absolutePath + "-wal").length() > 0L)

            val data = requireNotNull(source().readDatabaseSnapshot())
            assertEquals(setOf("main", "wal"), data.manga.map { it.mangaId }.toSet())
            assertEquals("wal-chapter", data.chapters.single().chapterId)
            assertEquals(101_000L, data.manga.first { it.mangaId == "wal" }.lastReadTime)
            assertTrue(sourceFile.isFile)
            assertEquals(
                setOf("main", "wal"),
                walDatabase.rawQuery("SELECT manga_id FROM manga_progresses", null).use { cursor ->
                    buildSet {
                        while (cursor.moveToNext()) add(cursor.getString(0))
                    }
                },
            )
        } finally {
            walDatabase.close()
        }
    }

    @Test
    fun transactionFailureRollsBackFavoritesMangaAndChapters() = runTest {
        createLegacyDatabase(3).use { db ->
            insertFavorite(db, "m1", "收藏", 1_000L)
            insertManga(db, "m1", "漫画", 1_000L)
            insertChapter(db, "c1", "m1", schema = 3, page = 0, timestamp = 1_000L)
        }
        val data = requireNotNull(source().readDatabaseSnapshot())
        val repository = RoomFlutterLegacyImportRepository(room) {
            throw IOException("simulated crash before commit")
        }

        try {
            repository.import(data)
            fail("Expected rollback")
        } catch (_: IOException) {
        }

        assertFalse(room.favoriteDao().isFavorite("m1"))
        assertNull(room.readingProgressDao().getManga("m1"))
        assertNull(room.readingProgressDao().getChapter("m1", "c1"))
        assertEquals(3, RoomFlutterLegacyImportRepository(room).import(data).let {
            it.favorites + it.manga + it.chapters
        })
    }

    @Test
    fun unsupportedSchemaAndMissingColumnsAreRejected() = runTest {
        createLegacyDatabase(2, includeDuration = false).use { db ->
            insertManga(db, "m1", "漫画", 1_000L)
        }
        try {
            source().readDatabaseSnapshot()
            fail("Expected missing reading_duration to be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("reading_duration"))
        }

        root.deleteRecursively()
        createLegacyDatabase(3).use { it.execSQL("PRAGMA user_version = 4") }
        try {
            source().readDatabaseSnapshot()
            fail("Expected schema 4 to be rejected")
        } catch (error: IllegalArgumentException) {
            assertTrue(error.message.orEmpty().contains("schema version"))
        }
    }

    @Test
    fun corruptDatabaseIsRejectedAndSourceIsRetained() = runTest {
        sourceFile.parentFile?.mkdirs()
        sourceFile.writeBytes("not a sqlite database".toByteArray())
        try {
            source().readDatabaseSnapshot()
            fail("Expected corrupt database failure")
        } catch (_: Exception) {
        }
        assertTrue(sourceFile.isFile)
        assertEquals("not a sqlite database", sourceFile.readText())
    }

    private fun source() = AndroidFlutterLegacyDataSource(
        context = context,
        sourceDatabase = sourceFile,
        snapshotDirectory = snapshotDirectory,
    )

    private fun createLegacyDatabase(
        schema: Int,
        includeDuration: Boolean = schema >= 2,
        includeFavorites: Boolean = schema >= 3,
    ): SQLiteDatabase {
        sourceFile.parentFile?.mkdirs()
        val db = SQLiteDatabase.openOrCreateDatabase(sourceFile, null)
        db.execSQL(
            "CREATE TABLE manga_progresses (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, manga_id TEXT NOT NULL UNIQUE, " +
                "title TEXT NOT NULL, author TEXT NOT NULL, cover_path TEXT, last_read_time INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE chapter_progresses (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, chapter_id TEXT NOT NULL UNIQUE, " +
                "manga_id TEXT NOT NULL, title TEXT NOT NULL, number INTEGER NOT NULL, " +
                "current_page INTEGER NOT NULL, total_pages INTEGER NOT NULL, " +
                "reading_percentage REAL NOT NULL, is_marked_as_read INTEGER NOT NULL DEFAULT 0, " +
                "last_read_time INTEGER NOT NULL" +
                (if (includeDuration) ", reading_duration INTEGER NOT NULL DEFAULT 0" else "") + ")",
        )
        if (includeFavorites) {
            db.execSQL(
                "CREATE TABLE favorites (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, manga_id TEXT NOT NULL UNIQUE, " +
                    "title TEXT NOT NULL, author TEXT NOT NULL, cover_path TEXT, created_at INTEGER NOT NULL)",
            )
        }
        db.execSQL("PRAGMA user_version = $schema")
        return db
    }

    private fun insertManga(db: SQLiteDatabase, id: String, title: String, timestamp: Long) {
        db.execSQL(
            "INSERT INTO manga_progresses (manga_id, title, author, cover_path, last_read_time) " +
                "VALUES (?, ?, '作者', NULL, ?)",
            arrayOf(id, title, timestamp),
        )
    }

    private fun insertChapter(
        db: SQLiteDatabase,
        id: String,
        mangaId: String,
        schema: Int,
        page: Int,
        timestamp: Long,
    ) {
        val durationColumn = if (schema >= 2) ", reading_duration" else ""
        val durationValue = if (schema >= 2) ", 12" else ""
        db.execSQL(
            "INSERT INTO chapter_progresses (chapter_id, manga_id, title, number, current_page, " +
                "total_pages, reading_percentage, is_marked_as_read, last_read_time$durationColumn) " +
                "VALUES (?, ?, '第一章', 1, ?, 20, 0.5, 1, ?$durationValue)",
            arrayOf(id, mangaId, page, timestamp),
        )
    }

    private fun insertFavorite(db: SQLiteDatabase, id: String, title: String, timestamp: Long) {
        db.execSQL(
            "INSERT INTO favorites (manga_id, title, author, cover_path, created_at) " +
                "VALUES (?, ?, '作者', NULL, ?)",
            arrayOf(id, title, timestamp),
        )
    }
}
