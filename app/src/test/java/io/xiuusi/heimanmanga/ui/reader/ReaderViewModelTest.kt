package io.xiuusi.heimanmanga.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.local.ReadingPosition
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class ReaderViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun savedProgressWaitsForImagesThenPromptsOnceAndClampsToRealPage() = runTest {
        val store = FakeProgressStore(progress(page = 20))
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.currentPage)
        assertNull(viewModel.uiState.value.resumePrompt)
        viewModel.onImagesReady("c1")
        assertEquals(1, viewModel.uiState.value.resumePrompt?.page)
        assertEquals(2, viewModel.uiState.value.resumePrompt?.displayPage)

        viewModel.onImagesReady("c1")
        viewModel.acceptResumeProgress()
        viewModel.onImagesReady("c1")

        assertEquals(1, viewModel.uiState.value.currentPage)
        assertEquals(2, viewModel.uiState.value.imageFiles.size)
        assertNull(viewModel.uiState.value.resumePrompt)
        assertFalse(viewModel.uiState.value.loading)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun initialChapterIsNotRestoredFromAnotherChaptersRecentRecord() = runTest {
        val store = FakeProgressStore(progress(chapterId = "c2", page = 1, totalPages = 1))
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()

        viewModel.onImagesReady("c1")

        assertEquals(listOf("c1"), store.chapterLoads)
        assertEquals(0, viewModel.uiState.value.currentPage)
        assertNull(viewModel.uiState.value.resumePrompt)
    }

    @Test
    fun restartChoicePersistsFirstRealPage() = runTest {
        val store = FakeProgressStore(progress(page = 1))
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()
        viewModel.onImagesReady("c1")

        viewModel.restartFromBeginning()
        advanceUntilIdle()

        assertEquals(0, viewModel.uiState.value.currentPage)
        assertEquals(ReadingPosition("m1", "c1", 0), store.position)
        assertNull(viewModel.uiState.value.resumePrompt)
    }

    @Test
    fun lastRealPageMarksReadOnceAndChapterEndDoesNotPersistAnExtraPage() = runTest {
        val store = FakeProgressStore()
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()
        viewModel.onImagesReady("c1")

        viewModel.onPageChanged(1)
        viewModel.onPageChanged(2)
        viewModel.onPageChanged(1)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.currentPage)
        assertEquals(1, store.savedPages.last())
        assertEquals(1, store.markCalls)
        assertTrue(store.loadChapter("m1", "c1")!!.isMarkedAsRead)
    }

    @Test
    fun switchesChapterAndResetsPage() = runTest {
        val store = FakeProgressStore(progress(page = 1))
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()
        viewModel.onImagesReady("c1")
        viewModel.acceptResumeProgress()

        viewModel.nextChapter()
        advanceUntilIdle()

        assertEquals("c2", viewModel.uiState.value.currentChapter?.id)
        assertEquals(0, viewModel.uiState.value.currentPage)
        assertEquals(listOf("next-1.jpg"), viewModel.uiState.value.imageFiles)
        assertEquals("c2", store.position?.chapterId)
    }

    @Test
    fun rapidPageChangesSaveSnapshotsInOrder() = runTest {
        val store = FakeProgressStore().apply { saveDelay = 50 }
        val viewModel = ReaderViewModel("m1", "c1", FakeRepository(), store)
        advanceUntilIdle()

        viewModel.onPageChanged(1)
        viewModel.onPageChanged(0)
        advanceUntilIdle()

        assertEquals(listOf(1, 0), store.savedPages)
    }

    @Test
    fun applicationScopeCompletesSaveWhenViewModelIsCleared() = runTest {
        val store = FakeProgressStore()
        val viewModelStore = ViewModelStore()
        val provider = ViewModelProvider(
            viewModelStore,
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T = requireNotNull(
                    modelClass.cast(
                        ReaderViewModel(
                            mangaId = "m1",
                            initialChapterId = "c1",
                            repository = FakeRepository(),
                            progressStore = store,
                            progressSaveScope = backgroundScope,
                        ),
                    ),
                )
            },
        )
        val viewModel = provider[ReaderViewModel::class.java]
        advanceUntilIdle()
        viewModel.onPageChanged(1)
        val callsBeforeClear = store.saveCalls

        viewModelStore.clear()
        advanceUntilIdle()

        assertEquals(callsBeforeClear + 1, store.saveCalls)
        assertEquals(ReadingPosition("m1", "c1", 1), store.position)
    }

    @Test
    fun chapterSheetBlocksVolumeAndSameChapterSelectionDoesNotReload() = runTest {
        val repository = FakeRepository()
        val store = FakeProgressStore()
        val viewModel = ReaderViewModel("m1", "c1", repository, store)
        advanceUntilIdle()
        val initialRequests = repository.fileRequests("c1")

        viewModel.openChapterList()
        viewModel.onVolumeKey(android.view.KeyEvent.KEYCODE_VOLUME_DOWN)
        viewModel.selectChapter(0)

        assertEquals(0, viewModel.uiState.value.currentPage)
        assertFalse(viewModel.uiState.value.chapterListOpen)
        assertEquals(initialRequests, repository.fileRequests("c1"))

        viewModel.openChapterList()
        viewModel.selectChapter(1)
        advanceUntilIdle()
        assertEquals("c2", viewModel.uiState.value.currentChapter?.id)
        assertEquals(1, repository.fileRequests("c2"))
    }

    @Test
    fun resumeAndChapterDialogsBlockAutoHide() = runTest {
        val settings = io.xiuusi.heimanmanga.data.local.InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 1
        }
        val store = FakeProgressStore(progress(page = 1))
        val viewModel = ReaderViewModel(
            mangaId = "m1",
            initialChapterId = "c1",
            repository = FakeRepository(),
            progressStore = store,
            settingsStore = settings,
        )
        runCurrent()
        viewModel.onImagesReady("c1")

        advanceTimeBy(5_000L)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)

        viewModel.restartFromBeginning()
        advanceTimeBy(1_000L)
        runCurrent()
        assertFalse(viewModel.uiState.value.controlsVisible)

        viewModel.openChapterList()
        advanceTimeBy(5_000L)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)
        viewModel.closeChapterList()
        advanceTimeBy(1_000L)
        runCurrent()
        assertFalse(viewModel.uiState.value.controlsVisible)
    }

    @Test
    fun durationUsesExistingValueCheckpointAndPause() = runTest {
        var now = 0L
        val store = FakeProgressStore(progress(page = 0, duration = 10))
        val viewModel = ReaderViewModel(
            mangaId = "m1",
            initialChapterId = "c1",
            repository = FakeRepository(),
            progressStore = store,
            monotonicClockMs = { now },
        )
        advanceUntilIdle()
        viewModel.onImagesReady("c1")
        viewModel.onResume()

        now = 30_000L
        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(40, store.durationUpdates.last())

        now = 35_000L
        viewModel.onPause()
        runCurrent()
        assertEquals(45, store.durationUpdates.last())
    }

    @Test
    fun durationExcludesTimeSpentPaused() = runTest {
        var now = 0L
        val store = FakeProgressStore()
        val viewModel = ReaderViewModel(
            mangaId = "m1",
            initialChapterId = "c1",
            repository = FakeRepository(),
            progressStore = store,
            monotonicClockMs = { now },
        )
        advanceUntilIdle()
        viewModel.onImagesReady("c1")
        viewModel.onResume()

        now = 5_000L
        viewModel.onPause()
        now = 1_005_000L
        viewModel.onResume()
        now = 1_010_000L
        viewModel.onPause()
        runCurrent()

        assertEquals(listOf(5, 10), store.durationUpdates)
    }

    @Test
    fun failedDurationWriteKeepsUnwrittenSliceForNextFlush() = runTest {
        var now = 0L
        val store = FakeProgressStore(progress(page = 0, duration = 7)).apply {
            failDurationWrites = true
        }
        val viewModel = ReaderViewModel(
            mangaId = "m1",
            initialChapterId = "c1",
            repository = FakeRepository(),
            progressStore = store,
            monotonicClockMs = { now },
        )
        advanceUntilIdle()
        viewModel.onImagesReady("c1")
        viewModel.onResume()

        now = 10_000L
        viewModel.onPause()
        runCurrent()
        assertTrue(store.durationUpdates.isEmpty())

        store.failDurationWrites = false
        now = 20_000L
        viewModel.onResume()
        now = 35_000L
        viewModel.onPause()
        runCurrent()

        assertEquals(32, store.durationUpdates.last())
        assertEquals(32, store.loadChapter("m1", "c1")?.readingDuration)
    }

    @Test
    fun rapidChapterSwitchKeepsPendingDurationOnOriginalChapter() = runTest {
        var now = 0L
        val store = FakeProgressStore().apply { durationGate = CompletableDeferred() }
        val viewModel = ReaderViewModel(
            mangaId = "m1",
            initialChapterId = "c1",
            repository = FakeRepository(),
            progressStore = store,
            monotonicClockMs = { now },
        )
        advanceUntilIdle()
        viewModel.onImagesReady("c1")
        viewModel.onResume()
        now = 8_000L

        viewModel.nextChapter()
        runCurrent()
        assertTrue(store.durationUpdates.isEmpty())
        store.durationGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals("c1" to 8, store.durationWrites.single())
        assertEquals("c2", viewModel.uiState.value.currentChapter?.id)
        assertEquals(0, viewModel.uiState.value.currentPage)
    }

    @Test
    fun fineProgressUsesRealPagesAndReachesOneAtChapterEnd() {
        assertEquals(0.25f, ReaderPageMath.readingProgress(0, 4))
        assertEquals(0.75f, ReaderPageMath.readingProgress(2, 4))
        assertEquals(1f, ReaderPageMath.readingProgress(3, 4))
        assertEquals(1f, ReaderPageMath.readingProgress(4, 4))
        assertEquals(0f, ReaderPageMath.readingProgress(0, 0))
    }
}

private fun progress(
    chapterId: String = "c1",
    page: Int = 0,
    totalPages: Int = 2,
    duration: Int = 0,
    marked: Boolean = false,
) = ChapterReadingProgress(
    mangaId = "m1",
    chapterId = chapterId,
    chapterTitle = chapterId,
    chapterNumber = if (chapterId == "c1") 1 else 2,
    currentPage = page,
    totalPages = totalPages,
    readingPercentage = if (totalPages > 0) (page + 1).toDouble() / totalPages else 0.0,
    isMarkedAsRead = marked,
    lastReadTime = 1L,
    readingDuration = duration,
)

private class FakeProgressStore(initial: ChapterReadingProgress? = null) : ReadingProgressStore {
    private val records = mutableMapOf<String, ChapterReadingProgress>()
    private var timestamp = 1L
    var saveDelay = 0L
    var saveCalls = 0
    var markCalls = 0
    var failDurationWrites = false
    var durationGate: CompletableDeferred<Unit>? = null
    val savedPages = mutableListOf<Int>()
    val chapterLoads = mutableListOf<String>()
    val durationUpdates = mutableListOf<Int>()
    val durationWrites = mutableListOf<Pair<String, Int>>()

    init {
        initial?.let { records[it.chapterId] = it }
    }

    val position: ReadingPosition?
        get() = records.values.sortedWith(
            compareByDescending<ChapterReadingProgress> { it.lastReadTime }
                .thenByDescending { it.chapterNumber }
                .thenByDescending { it.chapterId },
        ).firstOrNull()?.let { ReadingPosition(it.mangaId, it.chapterId, it.currentPage) }

    override suspend fun load(mangaId: String): ReadingPosition? = position?.takeIf { it.mangaId == mangaId }

    override suspend fun loadChapter(mangaId: String, chapterId: String): ChapterReadingProgress? {
        chapterLoads += chapterId
        return records[chapterId]?.takeIf { it.mangaId == mangaId }
    }

    override suspend fun loadForChapters(
        mangaId: String,
        chapterIds: List<String>,
    ): Map<String, ChapterReadingProgress> = chapterIds.mapNotNull { id ->
        loadChapter(mangaId, id)?.let { id to it }
    }.toMap()

    override suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int) {
        delay(saveDelay)
        saveCalls++
        savedPages += page
        val previous = records[chapter.id]
        val safePage = page.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        records[chapter.id] = ChapterReadingProgress(
            mangaId = manga.id,
            chapterId = chapter.id,
            chapterTitle = chapter.title,
            chapterNumber = chapter.number,
            currentPage = safePage,
            totalPages = totalPages,
            readingPercentage = if (totalPages > 0) (safePage + 1).toDouble() / totalPages else 0.0,
            isMarkedAsRead = previous?.isMarkedAsRead ?: false,
            lastReadTime = ++timestamp,
            readingDuration = previous?.readingDuration ?: 0,
        )
    }

    override suspend fun markChapterAsRead(mangaId: String, chapterId: String, isRead: Boolean) {
        markCalls++
        val current = records[chapterId]
        if (current == null && !isRead) return
        records[chapterId] = (current ?: progress(chapterId = chapterId)).copy(
            mangaId = mangaId,
            isMarkedAsRead = isRead,
            lastReadTime = ++timestamp,
        )
    }

    override suspend fun updateReadingDuration(chapterId: String, durationSeconds: Int) {
        durationGate?.await()
        if (failDurationWrites) error("duration write failed")
        val current = records[chapterId] ?: return
        records[chapterId] = current.copy(readingDuration = durationSeconds)
        durationUpdates += durationSeconds
        durationWrites += chapterId to durationSeconds
    }

    override suspend fun deleteMangaProgress(mangaId: String) {
        records.values.removeAll { it.mangaId == mangaId }
    }

    override suspend fun clearAll() = records.clear()
}

private class FakeRepository : MangaRepository {
    private val manga = Manga(
        id = "m1",
        title = "漫画",
        chapters = listOf(
            Chapter(id = "c1", title = "第一章", number = 1),
            Chapter(id = "c2", title = "第二章", number = 2),
        ),
    )
    private val requests = mutableMapOf<String, Int>()

    fun fileRequests(chapterId: String) = requests[chapterId] ?: 0

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String): Manga = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()

    override suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String> {
        requests[chapterId] = fileRequests(chapterId) + 1
        return if (chapterId == "c1") listOf("1.jpg", "2.jpg") else listOf("next-1.jpg")
    }
}
