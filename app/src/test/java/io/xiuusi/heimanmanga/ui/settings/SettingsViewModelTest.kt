package io.xiuusi.heimanmanga.ui.settings

import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.model.ReadingStats
import io.xiuusi.heimanmanga.data.repository.ImageCacheInfo
import io.xiuusi.heimanmanga.data.repository.ImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.NativeRelease
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.data.repository.UpdateCheckResult
import io.xiuusi.heimanmanga.data.repository.UpdateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun statsLoadFailureCanRetry() = runTest {
        val history = FakeHistoryRepository().apply { failReads = true }
        val viewModel = viewModel(history)

        viewModel.refreshStats()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.statsError)
        assertFalse(viewModel.uiState.value.statsLoading)

        history.failReads = false
        history.stats = ReadingStats(2, 17, 0.625)
        viewModel.refreshStats()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.statsError)
        assertEquals(ReadingStats(2, 17, 0.625), viewModel.uiState.value.stats)
    }

    @Test
    fun clearHistoryInvalidatesStaleWritesAndRefreshesZeroStats() = runTest {
        val history = FakeHistoryRepository().apply {
            stats = ReadingStats(3, 30, 0.5)
        }
        val coordinator = ReadingProgressWriteCoordinator()
        val staleToken = coordinator.snapshot("m1")
        val viewModel = viewModel(history, coordinator)
        viewModel.refreshStats()
        advanceUntilIdle()

        viewModel.clearHistory()
        advanceUntilIdle()

        assertEquals(1, history.clearCalls)
        assertEquals(ReadingStats(), viewModel.uiState.value.stats)
        assertEquals("阅读历史已清除，收藏不受影响", viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.clearingHistory)
        assertNull(coordinator.write(staleToken) { "stale" })
    }

    @Test
    fun failedHistoryClearKeepsStatsAndReportsFailure() = runTest {
        val original = ReadingStats(1, 8, 0.25)
        val history = FakeHistoryRepository().apply {
            stats = original
            failClear = true
        }
        val viewModel = viewModel(history)
        viewModel.refreshStats()
        advanceUntilIdle()

        viewModel.clearHistory()
        advanceUntilIdle()

        assertEquals(original, viewModel.uiState.value.stats)
        assertEquals("清除阅读历史失败，请稍后重试", viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.clearingHistory)
    }

    @Test
    fun cacheClearUsesReturnedRealSizeAndFailuresRemainRetryable() = runTest {
        val cache = FakeImageCacheRepository()
        val viewModel = viewModel(cache = cache)
        viewModel.refreshCacheInfo()
        advanceUntilIdle()
        assertEquals(ImageCacheInfo(2048, 4096), viewModel.uiState.value.cacheInfo)

        viewModel.clearImageCache()
        advanceUntilIdle()
        assertEquals(1, cache.clearCalls)
        assertEquals(ImageCacheInfo(0, 4096), viewModel.uiState.value.cacheInfo)
        assertFalse(viewModel.uiState.value.clearingCache)

        cache.failReads = true
        viewModel.refreshCacheInfo()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.cacheError)
        cache.failReads = false
        viewModel.refreshCacheInfo()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.cacheError)
    }

    @Test
    fun updateStatesDistinguishNoReleaseFailureAndAvailableRelease() = runTest {
        val updates = FakeUpdateRepository()
        val viewModel = viewModel(updates = updates)
        updates.results += UpdateCheckResult.NoNativeRelease
        viewModel.checkForUpdates()
        advanceUntilIdle()
        assertEquals(UpdatePhase.NO_NATIVE_RELEASE, viewModel.uiState.value.updatePhase)

        updates.results += UpdateCheckResult.UpToDate
        viewModel.checkForUpdates()
        advanceUntilIdle()
        assertEquals(UpdatePhase.UP_TO_DATE, viewModel.uiState.value.updatePhase)

        val release = NativeRelease("native-v0.2.0", "0.2.0", "https://example.test")
        updates.results += UpdateCheckResult.UpdateAvailable(release)
        viewModel.checkForUpdates()
        advanceUntilIdle()
        assertEquals(UpdatePhase.UPDATE_AVAILABLE, viewModel.uiState.value.updatePhase)
        assertEquals(release, viewModel.uiState.value.availableRelease)
        assertTrue(viewModel.uiState.value.updateDialogVisible)
        viewModel.dismissUpdateDialog()
        assertFalse(viewModel.uiState.value.updateDialogVisible)
    }

    @Test
    fun byteFormattingUsesBinaryUnits() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.5 MB", formatBytes(1024L * 1024L + 512L * 1024L))
        assertEquals("1.0 GB", formatBytes(1024L * 1024L * 1024L))
    }

    private fun viewModel(
        history: FakeHistoryRepository = FakeHistoryRepository(),
        coordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
        cache: FakeImageCacheRepository = FakeImageCacheRepository(),
        updates: FakeUpdateRepository = FakeUpdateRepository(),
    ) = SettingsViewModel(
        historyRepository = history,
        writeCoordinator = coordinator,
        imageCacheRepository = cache,
        updateRepository = updates,
        currentVersion = "0.1.28-native",
        autoLoad = false,
    )
}

private class FakeHistoryRepository : ReadingHistoryRepository {
    var stats = ReadingStats()
    var failReads = false
    var failClear = false
    var clearCalls = 0

    override suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryEntry> = emptyList()
    override suspend fun getHistoryCount(): Int = stats.totalManga

    override suspend fun getReadingStats(): ReadingStats {
        if (failReads) error("read failed")
        return stats
    }

    override suspend fun deleteMangaProgress(mangaId: String) = Unit

    override suspend fun clearAll() {
        clearCalls++
        if (failClear) error("clear failed")
        stats = ReadingStats()
    }
}

private class FakeImageCacheRepository : ImageCacheRepository {
    var info = ImageCacheInfo(2048, 4096)
    var failReads = false
    var clearCalls = 0

    override suspend fun getInfo(): ImageCacheInfo {
        if (failReads) error("cache read failed")
        return info
    }

    override suspend fun clear(): ImageCacheInfo {
        clearCalls++
        info = info.copy(sizeBytes = 0)
        return info
    }
}

private class FakeUpdateRepository : UpdateRepository {
    val results = ArrayDeque<UpdateCheckResult>()

    override suspend fun check(currentVersion: String): UpdateCheckResult =
        if (results.isEmpty()) UpdateCheckResult.NoNativeRelease else results.removeFirst()
}
