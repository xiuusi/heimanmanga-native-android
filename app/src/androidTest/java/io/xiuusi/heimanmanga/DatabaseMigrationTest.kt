package io.xiuusi.heimanmanga

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        HeimanDatabase::class.java,
    )

    @Test
    fun migration1To2KeepsFavoritesAndCreatesProgressTables() {
        val databaseName = "heiman-migration-test"
        helper.createDatabase(databaseName, 1).apply {
            execSQL(
                "INSERT INTO favorites (mangaId, title, author, coverPath, createdAt) " +
                    "VALUES ('m1', '漫画一', '作者一', NULL, 123)",
            )
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            2,
            true,
            HeimanDatabase.MIGRATION_1_2,
        ).apply {
            query("SELECT mangaId, title, author, createdAt FROM favorites").use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals("m1", cursor.getString(0))
                assertEquals("漫画一", cursor.getString(1))
                assertEquals("作者一", cursor.getString(2))
                assertEquals(123L, cursor.getLong(3))
            }
            query("SELECT COUNT(*) FROM manga_progresses").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            query("SELECT COUNT(*) FROM chapter_progresses").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            close()
        }
    }
}
