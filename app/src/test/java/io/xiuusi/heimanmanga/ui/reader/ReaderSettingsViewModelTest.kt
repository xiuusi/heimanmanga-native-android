package io.xiuusi.heimanmanga.ui.reader

import android.view.KeyEvent
import io.xiuusi.heimanmanga.data.local.InMemoryReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import io.xiuusi.heimanmanga.data.local.ReadingDirection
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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderSettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsAndPersistsEverySetting() = runTest {
        val settings = InMemoryReaderSettingsStore().apply {
            readingDirection = ReadingDirection.VERTICAL
            pageLayout = ReaderPageLayout.DOUBLE
            pageAnimation = ReaderPageAnimation.SLIDE
            shiftDoublePage = true
            brightness = 0.6f
            autoHideSeconds = 5
            volumeButtonNavigation = false
        }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()

        assertEquals(ReadingDirection.VERTICAL, viewModel.uiState.value.readingDirection)
        assertEquals(ReaderPageLayout.DOUBLE, viewModel.uiState.value.pageLayout)
        assertEquals(ReaderPageAnimation.SLIDE, viewModel.uiState.value.pageAnimation)
        assertTrue(viewModel.uiState.value.shiftDoublePage)
        assertEquals(0.6f, viewModel.uiState.value.brightness)
        assertEquals(5, viewModel.uiState.value.autoHideSeconds)
        assertFalse(viewModel.uiState.value.volumeButtonNavigation)

        viewModel.setReadingDirection(ReadingDirection.WEBTOON)
        viewModel.setPageLayout(ReaderPageLayout.SINGLE)
        viewModel.setPageAnimation(ReaderPageAnimation.COVER)
        viewModel.setShiftDoublePage(false)
        viewModel.setAutoHideSeconds(0)
        viewModel.setVolumeButtonNavigation(true)
        viewModel.setKeepScreenOn(true)

        assertEquals(ReadingDirection.WEBTOON, settings.readingDirection)
        assertEquals(ReaderPageLayout.SINGLE, settings.pageLayout)
        assertEquals(ReaderPageAnimation.COVER, settings.pageAnimation)
        assertFalse(settings.shiftDoublePage)
        assertEquals(0, settings.autoHideSeconds)
        assertTrue(settings.volumeButtonNavigation)
        assertTrue(settings.keepScreenOn)
    }

    @Test
    fun brightnessPreviewsImmediatelyAndPersistsOnFinish() = runTest {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()

        viewModel.setBrightness(0.4f)
        assertEquals(0.4f, viewModel.uiState.value.brightness)
        assertEquals(1f, settings.brightness)
        viewModel.saveBrightness()
        assertEquals(0.4f, settings.brightness)

        viewModel.setBrightness(0f)
        assertEquals(0.1f, viewModel.uiState.value.brightness)
    }

    @Test
    fun autoHidePausesForSettingsAndSlider() = runTest {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 3 }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)

        advanceTimeBy(2_999)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)
        advanceTimeBy(1)
        runCurrent()
        assertFalse(viewModel.uiState.value.controlsVisible)

        viewModel.openSettings()
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)
        viewModel.closeSettings()
        advanceTimeBy(3_000)
        runCurrent()
        assertFalse(viewModel.uiState.value.controlsVisible)

        viewModel.toggleControls()
        viewModel.onSliderDragStart()
        advanceTimeBy(5_000)
        runCurrent()
        assertTrue(viewModel.uiState.value.controlsVisible)
        viewModel.onSliderDragEnd()
        advanceTimeBy(3_000)
        runCurrent()
        assertFalse(viewModel.uiState.value.controlsVisible)
    }

    @Test
    fun alwaysVisibleDisablesAutoHide() = runTest {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()

        advanceTimeBy(10_000)
        runCurrent()

        assertTrue(viewModel.uiState.value.controlsVisible)
    }

    @Test
    fun volumeKeysNavigateOnlyWhenAllowed() = runTest {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()

        assertTrue(viewModel.onVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(1, viewModel.uiState.value.currentPage)
        assertTrue(viewModel.onVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.ACTION_UP))
        assertEquals(1, viewModel.uiState.value.currentPage)

        viewModel.openSettings()
        assertTrue(viewModel.onVolumeKey(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertEquals(1, viewModel.uiState.value.currentPage)
        viewModel.closeSettings()
        viewModel.setVolumeButtonNavigation(false)
        assertFalse(viewModel.onVolumeKey(KeyEvent.KEYCODE_VOLUME_UP))
        assertEquals(1, viewModel.uiState.value.currentPage)
        assertFalse(viewModel.onVolumeKey(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun doubleModeTurnsGroupsAndReturnsFromChapterEnd() = runTest {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            pageLayout = ReaderPageLayout.DOUBLE
        }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()
        viewModel.onActualLayoutChanged(ReaderPageLayout.DOUBLE)

        viewModel.nextPage()
        assertEquals(2, viewModel.uiState.value.currentPage)
        viewModel.nextPage()
        assertEquals(4, viewModel.uiState.value.currentPage)
        viewModel.previousPage()
        assertEquals(2, viewModel.uiState.value.currentPage)
    }

    @Test
    fun disabledPreloadAlsoBlocksNextChapterRequests() = runTest {
        val repository = SettingsRepository()
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            preloadEnabled = false
        }
        val viewModel = ReaderViewModel("m1", "c1", repository, NoOpProgress, settings)
        advanceUntilIdle()
        viewModel.onPageChanged(3)
        advanceUntilIdle()
        assertEquals(0, repository.nextChapterRequests)

        viewModel.setPreloadEnabled(true)
        advanceUntilIdle()
        assertEquals(1, repository.nextChapterRequests)
    }

    @Test
    fun blinkPageTurnIsPersistedAndGuideBlocksTurnsUntilDismissed() = runTest {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            blinkPageTurnEnabled = true
        }
        val viewModel = ReaderViewModel("m1", "c1", SettingsRepository(), NoOpProgress, settings)
        runCurrent()
        assertTrue(viewModel.uiState.value.blinkPageTurnEnabled)

        viewModel.setBlinkPageTurnEnabled(false)
        assertFalse(settings.blinkPageTurnEnabled)
        assertFalse(viewModel.uiState.value.blinkPageTurnEnabled)
        viewModel.setBlinkPageTurnEnabled(true)
        assertTrue(settings.blinkPageTurnEnabled)

        viewModel.showBlinkGuideIfNeeded()
        assertTrue(viewModel.uiState.value.blinkGuideVisible)
        assertTrue(viewModel.uiState.value.hasBlockingDialog)
        viewModel.nextPage()
        assertEquals(0, viewModel.uiState.value.currentPage)

        viewModel.dismissBlinkGuide()
        assertFalse(viewModel.uiState.value.blinkGuideVisible)
        assertFalse(viewModel.uiState.value.hasBlockingDialog)
        assertTrue(settings.blinkPageTurnGuideSeen)
        viewModel.nextPage()
        assertEquals(1, viewModel.uiState.value.currentPage)

        viewModel.showBlinkGuideIfNeeded()
        assertFalse("引导只应出现一次", viewModel.uiState.value.blinkGuideVisible)
    }
}

private val NoOpProgress get() = InMemoryReadingProgressStore()

private class SettingsRepository : MangaRepository {
    var nextChapterRequests = 0
    private val manga = Manga(
        id = "m1",
        title = "漫画",
        chapters = listOf(
            Chapter(id = "c1", title = "第一章", number = 1),
            Chapter(id = "c2", title = "第二章", number = 2),
        ),
    )

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()

    override suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String> {
        if (chapterId == "c2") nextChapterRequests++
        return if (chapterId == "c1") {
            listOf("1.jpg", "2.jpg", "3.jpg", "4.jpg")
        } else {
            listOf("next-1.jpg")
        }
    }
}
