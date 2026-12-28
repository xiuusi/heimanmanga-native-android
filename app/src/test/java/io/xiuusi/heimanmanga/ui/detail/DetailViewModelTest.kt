package io.xiuusi.heimanmanga.ui.detail

import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun favoriteCanBeAddedAndRemoved() = runTest {
        val favorites = FakeFavoritesRepository()
        val viewModel = DetailViewModel("m1", FakeMangaRepository(), NoOpProgressStore, favorites)
        advanceUntilIdle()

        viewModel.toggleFavorite()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isFavorite)
        assertTrue(favorites.items.containsKey("m1"))
        assertEquals("测试漫画", favorites.items.getValue("m1").title)

        viewModel.toggleFavorite()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isFavorite)
        assertFalse(favorites.items.containsKey("m1"))
    }

    @Test
    fun failedWriteKeepsPreviousStateAndShowsNotice() = runTest {
        val favorites = FakeFavoritesRepository().apply { failWrites = true }
        val viewModel = DetailViewModel("m1", FakeMangaRepository(), NoOpProgressStore, favorites)
        advanceUntilIdle()

        viewModel.toggleFavorite()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isFavorite)
        assertFalse(viewModel.uiState.value.favoriteToggling)
        assertEquals("收藏失败，请重试", viewModel.uiState.value.notice)
        assertFalse(favorites.items.containsKey("m1"))
    }

    @Test
    fun repeatedClicksShareOneWrite() = runTest {
        val favorites = FakeFavoritesRepository()
        favorites.addGate = CompletableDeferred()
        val viewModel = DetailViewModel("m1", FakeMangaRepository(), NoOpProgressStore, favorites)
        advanceUntilIdle()

        viewModel.toggleFavorite()
        viewModel.toggleFavorite()
        runCurrent()
        assertEquals(1, favorites.addCalls)

        favorites.addGate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isFavorite)
        assertEquals(1, favorites.addCalls)
    }

    @Test
    fun chapterStatusUsesIndependentReadFlagAndNinetyNinePercent() = runTest {
        val chapters = listOf(chapter("read-flag"), chapter("read-99"), chapter("reading"))
        val store = RecordingProgressStore()
        store.save(testManga(chapters), chapters[0], 0, 20)
        store.markChapterAsRead("m1", "read-flag", true)
        store.save(testManga(chapters), chapters[1], 19, 20)
        store.save(testManga(chapters), chapters[2], 3, 20)
        val viewModel = DetailViewModel("m1", FakeMangaRepository(testManga(chapters)), store, FakeFavoritesRepository())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isChapterRead("read-flag"))
        assertTrue(state.isChapterRead("read-99"))
        assertFalse(state.isChapterRead("reading"))
        assertEquals(0.2, state.chapterInProgress("reading") ?: 0.0, 0.0001)
        assertNull(state.chapterInProgress("read-99"))
    }

    @Test
    fun progressLoadsInBatchesAndFailedRefreshKeepsLastUsableState() = runTest {
        val chapters = List(1_001) { chapter("c$it", it + 1) }
        val manga = testManga(chapters)
        val store = RecordingProgressStore()
        store.save(manga, chapters.last(), 2, 10)
        val viewModel = DetailViewModel("m1", FakeMangaRepository(manga), store, FakeFavoritesRepository())
        advanceUntilIdle()

        assertEquals(listOf(500, 500, 1), store.batchSizes)
        assertEquals("c1000", viewModel.uiState.value.resume?.chapterId)
        assertEquals(2, viewModel.uiState.value.chapterProgress.getValue("c1000").currentPage)

        store.failReads = true
        viewModel.refreshProgress()
        advanceUntilIdle()

        assertEquals("c1000", viewModel.uiState.value.resume?.chapterId)
        assertEquals(2, viewModel.uiState.value.chapterProgress.getValue("c1000").currentPage)
    }

    @Test
    fun restartSavesPageZeroBeforeNavigationAndPreventsDuplicateActions() = runTest {
        val chapter = chapter("c1")
        val manga = testManga(listOf(chapter))
        val store = RecordingProgressStore().apply { saveGate = CompletableDeferred() }
        val viewModel = DetailViewModel("m1", FakeMangaRepository(manga), store, FakeFavoritesRepository())
        advanceUntilIdle()
        val callsBefore = store.saveCalls

        viewModel.restartFromBeginning(chapter)
        viewModel.restartFromBeginning(chapter)
        runCurrent()
        assertEquals(callsBefore + 1, store.saveCalls)
        assertNull(viewModel.uiState.value.chapterToOpen)

        store.saveGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(0, store.savedPages.last())
        assertEquals("c1", viewModel.uiState.value.chapterToOpen)
        assertNull(viewModel.uiState.value.chapterActionInProgress)
    }

    @Test
    fun failedRestartDoesNotNavigate() = runTest {
        val chapter = chapter("c1")
        val store = RecordingProgressStore().apply { failSaves = true }
        val viewModel = DetailViewModel(
            "m1",
            FakeMangaRepository(testManga(listOf(chapter))),
            store,
            FakeFavoritesRepository(),
        )
        advanceUntilIdle()

        viewModel.restartFromBeginning(chapter)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.chapterToOpen)
        assertEquals("操作失败，请重试", viewModel.uiState.value.notice)
        assertNull(viewModel.uiState.value.chapterActionInProgress)
    }

    @Test
    fun cancelReadUsesForceUnreadWithoutDeletingMangaHistory() = runTest {
        val chapter = chapter("c1")
        val manga = testManga(listOf(chapter))
        val store = RecordingProgressStore()
        store.save(manga, chapter, 9, 10)
        val viewModel = DetailViewModel("m1", FakeMangaRepository(manga), store, FakeFavoritesRepository())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isChapterRead("c1"))

        viewModel.cancelChapterRead(chapter)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isChapterRead("c1"))
        assertFalse(store.loadChapter("m1", "c1")!!.isMarkedAsRead)
        assertEquals(0, store.deleteCalls)

        viewModel.refreshProgress()
        advanceUntilIdle()
        assertEquals(1.0, viewModel.uiState.value.chapterProgress.getValue("c1").readingPercentage, 0.0)
        assertFalse(viewModel.uiState.value.isChapterRead("c1"))
        assertNull(viewModel.uiState.value.chapterInProgress("c1"))
    }
}

private val NoOpProgressStore get() = InMemoryReadingProgressStore()

private fun chapter(id: String, number: Int = 1) = Chapter(id = id, title = id, number = number)

private fun testManga(chapters: List<Chapter> = emptyList()) = Manga(
    id = "m1",
    title = "测试漫画",
    author = "测试作者",
    chapters = chapters,
)

private class FakeMangaRepository(
    private val manga: Manga = testManga(),
) : MangaRepository {
    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()
    override suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String> = emptyList()
}

private class RecordingProgressStore : InMemoryReadingProgressStore() {
    val batchSizes = mutableListOf<Int>()
    val savedPages = mutableListOf<Int>()
    var saveCalls = 0
    var deleteCalls = 0
    var failReads = false
    var failSaves = false
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun loadForChapters(
        mangaId: String,
        chapterIds: List<String>,
    ): Map<String, ChapterReadingProgress> {
        if (failReads) error("read failed")
        batchSizes += chapterIds.size
        return super.loadForChapters(mangaId, chapterIds)
    }

    override suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int) {
        saveCalls++
        saveGate?.await()
        if (failSaves) error("write failed")
        savedPages += page
        super.save(manga, chapter, page, totalPages)
    }

    override suspend fun deleteMangaProgress(mangaId: String) {
        deleteCalls++
        super.deleteMangaProgress(mangaId)
    }
}

private class FakeFavoritesRepository : FavoritesRepository {
    val items = mutableMapOf<String, FavoriteManga>()
    var failWrites = false
    var addCalls = 0
    var addGate: CompletableDeferred<Unit>? = null

    override suspend fun isFavorite(mangaId: String): Boolean = items.containsKey(mangaId)

    override suspend fun add(manga: Manga) {
        addCalls += 1
        addGate?.await()
        if (failWrites) error("write failed")
        items[manga.id] = FavoriteManga(manga.id, manga.title, manga.author, manga.coverPath, 1L)
    }

    override suspend fun remove(mangaId: String) {
        if (failWrites) error("write failed")
        items.remove(mangaId)
    }

    override suspend fun getPage(offset: Int, limit: Int): List<FavoriteManga> =
        items.values.drop(offset).take(limit)

    override suspend fun count(): Int = items.size
}
