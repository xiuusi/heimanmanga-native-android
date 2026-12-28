package io.xiuusi.heimanmanga.ui.history

import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.model.ReadingStats
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class HistoryViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun undoRestoresItemWithoutDeleting() = runTest {
        val entry = historyEntry(1)
        val repository = FakeReadingHistoryRepository(listOf(entry))
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(entry)
        assertTrue(viewModel.uiState.value.items.isEmpty())
        advanceTimeBy(HISTORY_UNDO_WINDOW_MS - 1)
        runCurrent()
        assertEquals(0, repository.deleteCalls)

        viewModel.undoRemoval()
        advanceTimeBy(HISTORY_UNDO_WINDOW_MS + 1)
        runCurrent()

        assertEquals(listOf(entry), viewModel.uiState.value.items)
        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(0, repository.deleteCalls)
        assertTrue(repository.items.containsKey(entry.mangaId))
    }

    @Test
    fun timeoutDeletesAndInvalidatesOlderReaderSnapshot() = runTest {
        val entry = historyEntry(1)
        val repository = FakeReadingHistoryRepository(listOf(entry))
        val coordinator = ReadingProgressWriteCoordinator()
        val viewModel = HistoryViewModel(repository, coordinator, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        val oldSnapshot = coordinator.snapshot(entry.mangaId)

        viewModel.requestRemoval(entry)
        advanceTimeBy(HISTORY_UNDO_WINDOW_MS)
        advanceUntilIdle()

        assertEquals(1, repository.deleteCalls)
        assertFalse(repository.items.containsKey(entry.mangaId))
        assertNull(viewModel.uiState.value.pendingRemoval)
        assertNull(coordinator.write(oldSnapshot) { "stale" })
    }

    @Test
    fun consecutiveRemovalCommitsPreviousBeforeStartingNextUndoWindow() = runTest {
        val entries = listOf(historyEntry(0), historyEntry(1))
        val repository = FakeReadingHistoryRepository(entries)
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(entries[0])
        viewModel.requestRemoval(entries[1])
        runCurrent()

        assertEquals(listOf(entries[0].mangaId), repository.deletedIds)
        assertEquals(entries[1], viewModel.uiState.value.pendingRemoval?.item)
        assertTrue(repository.items.containsKey(entries[1].mangaId))

        advanceTimeBy(HISTORY_UNDO_WINDOW_MS - 1)
        runCurrent()
        assertTrue(repository.items.containsKey(entries[1].mangaId))
        advanceTimeBy(1)
        advanceUntilIdle()
        assertFalse(repository.items.containsKey(entries[1].mangaId))
        assertTrue(viewModel.uiState.value.items.isEmpty())
    }

    @Test
    fun failedPreviousRemovalAndNextUndoPreserveOriginalOrder() = runTest {
        val entries = listOf(historyEntry(0), historyEntry(1), historyEntry(2))
        val repository = FakeReadingHistoryRepository(entries).apply { failWrites = true }
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(entries[0])
        viewModel.requestRemoval(entries[1])
        runCurrent()
        assertEquals(listOf(entries[0], entries[2]), viewModel.uiState.value.items)

        viewModel.undoRemoval()
        assertEquals(entries, viewModel.uiState.value.items)
        assertEquals(3, viewModel.uiState.value.totalCount)
    }

    @Test
    fun failedRemovalRollsBackOriginalIndexCountAndOffset() = runTest {
        val entries = listOf(historyEntry(0), historyEntry(1), historyEntry(2))
        val repository = FakeReadingHistoryRepository(entries).apply { failWrites = true }
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(entries[1])
        advanceTimeBy(HISTORY_UNDO_WINDOW_MS)
        advanceUntilIdle()

        assertEquals(entries, viewModel.uiState.value.items)
        assertEquals(3, viewModel.uiState.value.totalCount)
        assertEquals(3, viewModel.uiState.value.offset)
        assertEquals("删除失败，请稍后重试", viewModel.uiState.value.notice)
        assertNull(viewModel.uiState.value.pendingRemoval)
    }

    @Test
    fun committedRemovalAdjustsRawOffsetBeforeNextPage() = runTest {
        val entries = (0 until 25).map(::historyEntry)
        val repository = FakeReadingHistoryRepository(entries)
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.offset)

        viewModel.requestRemoval(viewModel.uiState.value.items.first())
        viewModel.commitPendingRemoval()
        advanceUntilIdle()

        assertEquals(19, viewModel.uiState.value.offset)
        assertEquals(24, viewModel.uiState.value.totalCount)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(24, viewModel.uiState.value.items.size)
        assertEquals(entries.map { it.mangaId }.toSet() - entries.first().mangaId,
            viewModel.uiState.value.items.map { it.mangaId }.toSet())
        assertEquals(24, viewModel.uiState.value.offset)
        assertFalse(viewModel.uiState.value.hasMore)
    }

    @Test
    fun refreshDuringCommittedRemovalCannotResurrectDeletedRow() = runTest {
        val entry = historyEntry(1)
        val repository = FakeReadingHistoryRepository(listOf(entry))
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        val gate = CompletableDeferred<Unit>()
        repository.delayedRead = gate to listOf(entry)

        viewModel.refresh()
        runCurrent()
        viewModel.requestRemoval(entry)
        viewModel.commitPendingRemoval()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.items.isEmpty())
        assertEquals(0, viewModel.uiState.value.totalCount)
        assertFalse(repository.items.containsKey(entry.mangaId))
    }

    @Test
    fun clearAllCancelsPendingUndoAndInvalidatesEverySnapshot() = runTest {
        val entries = listOf(historyEntry(0), historyEntry(1))
        val repository = FakeReadingHistoryRepository(entries)
        val coordinator = ReadingProgressWriteCoordinator()
        val viewModel = HistoryViewModel(repository, coordinator, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        val oldSnapshot = coordinator.snapshot(entries[1].mangaId)

        viewModel.requestRemoval(entries[0])
        viewModel.clearAll()
        advanceUntilIdle()

        assertEquals(0, repository.deleteCalls)
        assertEquals(1, repository.clearCalls)
        assertTrue(repository.items.isEmpty())
        assertTrue(viewModel.uiState.value.items.isEmpty())
        assertEquals(0, viewModel.uiState.value.offset)
        assertNull(viewModel.uiState.value.pendingRemoval)
        assertNull(coordinator.write(oldSnapshot) { "stale" })
    }

    @Test
    fun failedClearReloadsActualRowsAndShowsNotice() = runTest {
        val entries = listOf(historyEntry(0), historyEntry(1))
        val repository = FakeReadingHistoryRepository(entries).apply { failWrites = true }
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.clearAll()
        advanceUntilIdle()

        assertEquals(entries, viewModel.uiState.value.items)
        assertFalse(viewModel.uiState.value.clearing)
        assertEquals("清除失败，请稍后重试", viewModel.uiState.value.notice)
    }

    @Test
    fun readsWaitForCoordinatedWrites() = runTest {
        val oldEntry = historyEntry(0)
        val newEntry = historyEntry(1)
        val repository = FakeReadingHistoryRepository(listOf(oldEntry))
        val coordinator = ReadingProgressWriteCoordinator()
        val viewModel = HistoryViewModel(repository, coordinator, dispatcher)
        val gate = CompletableDeferred<Unit>()
        launch(dispatcher) {
            coordinator.invalidateAndWrite(null) {
                repository.items.clear()
                repository.items[newEntry.mangaId] = newEntry
                gate.await()
            }
        }
        runCurrent()

        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.uiState.value.initialLoading)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(newEntry), viewModel.uiState.value.items)
    }

    @Test
    fun loadMoreFailureCanRetryWithoutLosingRows() = runTest {
        val repository = FakeReadingHistoryRepository((0 until 25).map(::historyEntry))
        val viewModel = HistoryViewModel(repository, ioDispatcher = dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        repository.failNextPage = true

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.items.size)
        assertTrue(viewModel.uiState.value.loadMoreFailed)

        repository.failNextPage = false
        viewModel.retryLoadMore()
        advanceUntilIdle()
        assertEquals(25, viewModel.uiState.value.items.size)
        assertFalse(viewModel.uiState.value.loadMoreFailed)
    }
}

internal fun historyEntry(index: Int, timestamp: Long = 10_000L - index): ReadingHistoryEntry =
    ReadingHistoryEntry(
        mangaId = "m$index",
        title = "漫画 $index",
        author = "作者 $index",
        coverPath = null,
        chapter = ChapterReadingProgress(
            mangaId = "m$index",
            chapterId = "c$index",
            chapterTitle = "开篇",
            chapterNumber = index + 1,
            currentPage = 2,
            totalPages = 10,
            readingPercentage = 0.3,
            isMarkedAsRead = false,
            lastReadTime = timestamp,
            readingDuration = 0,
        ),
    )

internal class FakeReadingHistoryRepository(
    initial: List<ReadingHistoryEntry> = emptyList(),
) : ReadingHistoryRepository {
    val items = initial.associateBy { it.mangaId }.toMutableMap()
    val deletedIds = mutableListOf<String>()
    var failReads = false
    var failWrites = false
    var failNextPage = false
    var deleteCalls = 0
    var clearCalls = 0
    var pageReadCalls = 0
    var delayedRead: Pair<CompletableDeferred<Unit>, List<ReadingHistoryEntry>>? = null

    override suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryEntry> {
        pageReadCalls += 1
        delayedRead?.let { delayed ->
            delayedRead = null
            delayed.first.await()
            return delayed.second.drop(offset).take(limit)
        }
        if (failReads || (failNextPage && offset > 0)) error("read failed")
        return items.values.sortedWith(historyComparator).drop(offset).take(limit)
    }

    override suspend fun getHistoryCount(): Int {
        if (failReads) error("read failed")
        return items.size
    }

    override suspend fun getReadingStats(): ReadingStats = ReadingStats(totalManga = items.size)

    override suspend fun deleteMangaProgress(mangaId: String) {
        deleteCalls += 1
        deletedIds += mangaId
        if (failWrites) error("write failed")
        items.remove(mangaId)
    }

    override suspend fun clearAll() {
        clearCalls += 1
        if (failWrites) error("write failed")
        items.clear()
    }

    private companion object {
        val historyComparator =
            compareByDescending<ReadingHistoryEntry> { it.lastReadTime }
                .thenByDescending { it.chapter.chapterNumber }
                .thenByDescending { it.chapter.chapterId }
    }
}
