package io.xiuusi.heimanmanga

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.RoomFavoritesRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FavoritesDatabaseTest {
    private lateinit var database: HeimanDatabase

    @Before
    fun createDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HeimanDatabase::class.java,
        ).build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun repositorySupportsUpsertPaginationAndDelete() = runTest {
        val repository = RoomFavoritesRepository(database.favoriteDao())
        val first = Manga(id = "m1", title = "漫画一", author = "作者一")
        val second = Manga(id = "m2", title = "漫画二", author = "作者二")

        repository.add(first)
        repository.add(second)
        repository.add(first.copy(title = "漫画一（更新）"))

        assertEquals(2, repository.count())
        assertTrue(repository.isFavorite("m1"))
        val firstPage = repository.getPage(offset = 0, limit = 1)
        val secondPage = repository.getPage(offset = 1, limit = 1)
        assertEquals(1, firstPage.size)
        assertEquals(1, secondPage.size)
        assertNotEquals(firstPage.single().mangaId, secondPage.single().mangaId)
        assertEquals("漫画一（更新）", repository.getPage(0, 2).first { it.mangaId == "m1" }.title)

        repository.remove("m1")
        assertFalse(repository.isFavorite("m1"))
        assertEquals(1, repository.count())
    }
}
