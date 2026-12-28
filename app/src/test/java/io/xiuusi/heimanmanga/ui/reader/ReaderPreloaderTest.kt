package io.xiuusi.heimanmanga.ui.reader

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPreloaderTest {
    @Test
    fun rapidUpdatesOnlyExecuteTheLatestWindow() = runTest {
        val executor = RecordingExecutor(delayMs = 1)
        val preloader = ReaderPreloader(executor, this)
        preloader.update(listOf(task(0)))
        advanceTimeBy(ReaderPreloadPlanner.WINDOW_DEBOUNCE_MS - 1)
        preloader.update(listOf(task(1)))
        advanceTimeBy(ReaderPreloadPlanner.WINDOW_DEBOUNCE_MS - 1)
        assertTrue(executor.started.isEmpty())

        advanceTimeBy(1)
        advanceUntilIdle()

        assertEquals(listOf(1), executor.started.map { it.pageIndex })
        preloader.close()
    }

    @Test
    fun schedulerRunsAtMostTwoImagesAtOnce() = runTest {
        val executor = RecordingExecutor(delayMs = 100)
        val preloader = ReaderPreloader(executor, this)
        val plan = (0..5).map(::task)

        preloader.update(plan)
        advanceUntilIdle()

        assertEquals(plan.map { it.key.pageIndex }, executor.started.map { it.pageIndex })
        assertEquals(2, executor.maxRunning)
        assertEquals(6, executor.completed.size)
        preloader.close()
    }

    @Test
    fun updateRetainsCurrentTasksAndCancelsOnlyStaleTasks() = runTest {
        val executor = RecordingExecutor(awaitIndefinitely = true)
        val preloader = ReaderPreloader(executor, this)
        preloader.update(listOf(task(0), task(1)))
        advanceTimeBy(ReaderPreloadPlanner.WINDOW_DEBOUNCE_MS)
        runCurrent()

        preloader.update(listOf(task(0), task(2)))
        runCurrent()
        advanceTimeBy(ReaderPreloadPlanner.WINDOW_DEBOUNCE_MS)
        runCurrent()

        assertEquals(listOf(1), executor.cancelled.map { it.pageIndex }.distinct())
        assertEquals(listOf(0, 1, 2), executor.started.map { it.pageIndex })
        preloader.close()
        runCurrent()
        assertTrue(executor.cancelled.map { it.pageIndex }.containsAll(listOf(0, 2)))
    }

    @Test
    fun foregroundRefreshCanExecuteACompletedTaskAgain() = runTest {
        val executor = RecordingExecutor(delayMs = 1)
        val preloader = ReaderPreloader(executor, this)
        val plan = listOf(task(0))
        preloader.update(plan)
        advanceUntilIdle()

        preloader.update(plan, immediate = true)
        advanceUntilIdle()

        assertEquals(2, executor.completed.count { it.pageIndex == 0 })
        preloader.close()
    }
}

private val testImageSize = ReaderImageSize(widthPx = 800, heightPx = 1200)

private fun task(page: Int): ReaderPreloadTask = ReaderPreloadTask(
    key = ReaderPreloadTaskKey("m1", "c1", page, testImageSize),
    url = "https://example.test/$page.jpg",
    role = ReaderChapterRole.CURRENT,
)

private class RecordingExecutor(
    private val delayMs: Long = 0,
    private val awaitIndefinitely: Boolean = false,
) : ReaderImageExecutor {
    val started = mutableListOf<ReaderPreloadTaskKey>()
    val completed = mutableListOf<ReaderPreloadTaskKey>()
    val cancelled = mutableListOf<ReaderPreloadTaskKey>()
    private var running = 0
    var maxRunning = 0
        private set

    override suspend fun execute(task: ReaderPreloadTask): ReaderPreloadResult {
        started += task.key
        running++
        maxRunning = maxOf(maxRunning, running)
        return try {
            if (awaitIndefinitely) awaitCancellation()
            else delay(delayMs)
            completed += task.key
            ReaderPreloadResult(success = true, source = ReaderImageSource.NETWORK)
        } finally {
            if (!currentCoroutineContext().isActive) cancelled += task.key
            running--
        }
    }
}
