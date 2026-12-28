package io.xiuusi.heimanmanga.ui.reader

import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderNextChapterPreloadTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun nearEndPrefetchesOnceAndChapterSwitchConsumesCache() = runTest {
        val repository = CountingRepository()
        val viewModel = ReaderViewModel("m1", "c1", repository, NoOpProgressStore)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.nextChapterPreload)
        assertEquals(0, repository.fileRequests("c2"))

        viewModel.onPageChanged(2)
        advanceUntilIdle()
        viewModel.onPageChanged(3)
        advanceUntilIdle()

        assertEquals("c2", viewModel.uiState.value.nextChapterPreload?.chapterId)
        assertEquals(1, repository.fileRequests("c2"))

        viewModel.nextChapter()
        advanceUntilIdle()

        assertEquals("c2", viewModel.uiState.value.currentChapter?.id)
        assertEquals(listOf("next-1.jpg", "next-2.jpg"), viewModel.uiState.value.imageFiles)
        assertEquals(1, repository.fileRequests("c2"))
    }

    @Test
    fun nextChapterPrefetchIsDebouncedAndCancelledWhenLeavingThreshold() = runTest {
        val repository = CountingRepository()
        val viewModel = ReaderViewModel("m1", "c1", repository, NoOpProgressStore)
        advanceUntilIdle()

        viewModel.onPageChanged(2)
        advanceTimeBy(ReaderPreloadPlanner.NEXT_CHAPTER_DEBOUNCE_MS - 1)
        assertEquals(0, repository.fileRequests("c2"))

        viewModel.onPageChanged(1)
        advanceTimeBy(ReaderPreloadPlanner.NEXT_CHAPTER_DEBOUNCE_MS)
        assertEquals(0, repository.fileRequests("c2"))

        viewModel.onPageChanged(2)
        advanceTimeBy(ReaderPreloadPlanner.NEXT_CHAPTER_DEBOUNCE_MS)
        advanceUntilIdle()
        assertEquals(1, repository.fileRequests("c2"))
    }
}

private val NoOpProgressStore get() = InMemoryReadingProgressStore()

private class CountingRepository : MangaRepository {
    private val manga = Manga(
        id = "m1",
        chapters = listOf(
            Chapter(id = "c1", title = "第一章", number = 1),
            Chapter(id = "c2", title = "第二章", number = 2),
        ),
    )
    private val requests = mutableMapOf<String, Int>()

    fun fileRequests(chapterId: String): Int = requests[chapterId] ?: 0

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()

    override suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String> {
        requests[chapterId] = fileRequests(chapterId) + 1
        return if (chapterId == "c1") listOf("1.jpg", "2.jpg", "3.jpg", "4.jpg", "5.jpg")
        else listOf("next-1.jpg", "next-2.jpg")
    }
}
