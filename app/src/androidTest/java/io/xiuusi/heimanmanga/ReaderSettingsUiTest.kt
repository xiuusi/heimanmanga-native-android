package io.xiuusi.heimanmanga

import android.Manifest
import android.content.pm.PackageManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.content.ContextCompat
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
import io.xiuusi.heimanmanga.ui.reader.ReaderScreen
import io.xiuusi.heimanmanga.ui.reader.ReaderVolumeKeyController
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkIslandIndicator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeFalse

class ReaderSettingsUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsButtonOpensSheetAndAppliesEveryChoice() {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        showReader(settings)
        awaitReader()

        composeRule.onNodeWithContentDescription("上一章").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_settings_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_direction_LEFT_TO_RIGHT").performClick()
        composeRule.onNodeWithTag("reader_layout_DOUBLE").performClick()
        composeRule.onNodeWithTag("reader_animation_COVER").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_shift_double_page_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_brightness_slider").performScrollTo()
        composeRule.onNodeWithTag("reader_brightness_slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.4f) }
        composeRule.onNodeWithTag("reader_auto_hide_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_volume_navigation_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_preload_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_keep_screen_on_switch").performScrollTo().performClick()

        assertEquals(ReadingDirection.LEFT_TO_RIGHT, settings.readingDirection)
        assertEquals(ReaderPageLayout.DOUBLE, settings.pageLayout)
        assertEquals(ReaderPageAnimation.COVER, settings.pageAnimation)
        assertTrue(settings.shiftDoublePage)
        assertEquals(0.4f, settings.brightness, 0.001f)
        assertEquals(5, settings.autoHideSeconds)
        assertFalse(settings.volumeButtonNavigation)
        assertFalse(settings.preloadEnabled)
        assertTrue(settings.keepScreenOn)

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("reader_settings_sheet").assertDoesNotExist()
        composeRule.onNodeWithTag("reader_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一页").performClick()
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
    }

    @Test
    fun directionDoublePageAndBrightnessChangeActualContent() {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            pageLayout = ReaderPageLayout.SINGLE
            pageAnimation = ReaderPageAnimation.COVER
            brightness = 0.4f
        }
        showReader(settings)
        awaitReader()
        composeRule.onNodeWithTag("reader_brightness_dim").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_direction_VERTICAL").performClick()
        composeRule.onNodeWithTag("reader_settings_close").performClick()
        composeRule.onNodeWithTag("reader_vertical_list").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_pager").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_direction_RIGHT_TO_LEFT").performClick()
        composeRule.onNodeWithTag("reader_layout_DOUBLE").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_shift_double_page_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_settings_close").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_double_page_0").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_blank_page").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("下一页").performClick()
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一页").performClick()
        composeRule.onNodeWithText("本章已读完").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_brightness_dim").assertDoesNotExist()
    }

    @Test
    fun volumeControllerNavigatesAndHonorsSettings() {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        val volumeController = ReaderVolumeKeyController()
        showReader(settings, volumeController)
        awaitReader()

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        assertTrue(volumeController.dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_settings_close").performClick()

        assertTrue(volumeController.dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
        assertTrue(volumeController.dispatch(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN)))
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_volume_navigation_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("reader_settings_close").performClick()
        assertFalse(volumeController.dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
    }

    @Test
    fun blinkToggleExplainsCameraUseBeforeRequestingPermission() {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        showReader(settings)
        awaitReader()

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_blink_page_turn_switch")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("blink_permission_continue").assertIsDisplayed()
        composeRule.onNodeWithText("眨眼翻页需要使用前置摄像头。画面仅在本机用于判断睁眼/闭眼，不保存、不上传。")
            .assertIsDisplayed()
        composeRule.onNodeWithTag("blink_permission_cancel").performClick()
        composeRule.onNodeWithTag("blink_permission_continue").assertDoesNotExist()
        assertFalse(settings.blinkPageTurnEnabled)
        composeRule.onNodeWithTag("reader_blink_indicator").assertDoesNotExist()
    }

    @Test
    fun blinkIndicatorIsHiddenWhenDisabled() {
        val settings = InMemoryReaderSettingsStore().apply { autoHideSeconds = 0 }
        showReader(settings)
        awaitReader()
        composeRule.onNodeWithTag("reader_blink_indicator").assertDoesNotExist()
    }

    @Test
    fun blinkIndicatorShowsUnavailableWhenEnabledWithoutCameraPermission() {
        val context = composeRule.activity
        assumeFalse(
            "测试进程已有相机权限，跳过无权限场景",
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            blinkPageTurnEnabled = true
        }
        showReader(settings)
        awaitReader()
        composeRule.onNodeWithTag("reader_blink_indicator").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("眨眼翻页不可用").assertIsDisplayed()
    }

    @Test
    fun blinkIslandIndicatorRendersWithoutCutout() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize()) {
                BlinkIslandIndicator(
                    cutoutBounds = null,
                    windowWidthPx = 1000,
                    pulse = 0,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
        }
        composeRule.onNodeWithTag("reader_blink_island").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("眨眼翻页检测中").assertIsDisplayed()
    }

    private fun showReader(
        settings: InMemoryReaderSettingsStore,
        volumeController: ReaderVolumeKeyController? = null,
    ) {
        composeRule.setContent {
            ReaderScreen(
                mangaId = "m1",
                chapterId = "c1",
                repository = SettingsFakeRepository,
                progressStore = NoOpProgressStore,
                settingsStore = settings,
                volumeKeyController = volumeController,
                onExit = {},
            )
        }
    }

    private fun awaitReader() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("page_indicator").assertIsDisplayed() }.isSuccess
        }
    }
}

private val NoOpProgressStore get() = InMemoryReadingProgressStore()

private object SettingsFakeRepository : MangaRepository {
    private val manga = Manga(
        id = "m1",
        title = "测试漫画",
        chapters = listOf(
            Chapter(id = "c1", title = "第一章", number = 1),
            Chapter(id = "c2", title = "第二章", number = 2),
        ),
    )

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()
    override suspend fun getChapterFiles(mangaId: String, chapterId: String) =
        listOf("1.jpg", "2.jpg")
}
