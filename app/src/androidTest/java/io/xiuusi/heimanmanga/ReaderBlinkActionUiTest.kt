package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.xiuusi.heimanmanga.data.local.InMemoryReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.ui.reader.LocalReaderBlinkTriggers
import io.xiuusi.heimanmanga.ui.reader.ReaderScreen
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Rule
import org.junit.Test

/**
 * 用注入的触发源替代真实相机，验证眨眼触发后的翻页路径与保护条件。
 */
class ReaderBlinkActionUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun horizontalTriggerTurnsToNextPage() {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            pageLayout = ReaderPageLayout.SINGLE
            blinkPageTurnEnabled = true
        }
        val triggers = MutableSharedFlow<Unit>(replay = 1)
        showReader(settings, triggers)
        awaitText("1 / 4")

        composeRule.runOnIdle { triggers.tryEmit(Unit) }

        awaitText("2 / 4")
        composeRule.onNodeWithText("2 / 4").assertIsDisplayed()
    }

    @Test
    fun verticalModeIgnoresTriggerAndHidesBlinkIndicator() {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            readingDirection = ReadingDirection.VERTICAL
            blinkPageTurnEnabled = true
        }
        val triggers = MutableSharedFlow<Unit>(replay = 1)
        showReader(settings, triggers)
        awaitText("1 / 4")
        composeRule.onNodeWithTag("reader_vertical_list").assertIsDisplayed()
        composeRule.onNodeWithTag("reader_blink_indicator").assertDoesNotExist()

        composeRule.runOnIdle { triggers.tryEmit(Unit) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 / 4").assertIsDisplayed()
    }

    @Test
    fun triggerIsIgnoredWhileSettingsSheetIsOpen() {
        val settings = InMemoryReaderSettingsStore().apply {
            autoHideSeconds = 0
            pageLayout = ReaderPageLayout.SINGLE
            blinkPageTurnEnabled = true
        }
        val triggers = MutableSharedFlow<Unit>(replay = 1)
        showReader(settings, triggers)
        awaitText("1 / 4")

        composeRule.onNodeWithContentDescription("阅读设置").performClick()
        composeRule.onNodeWithTag("reader_settings_sheet").assertIsDisplayed()
        composeRule.runOnIdle { triggers.tryEmit(Unit) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reader_settings_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1 / 4").assertIsDisplayed()
    }

    private fun showReader(
        settings: InMemoryReaderSettingsStore,
        triggers: MutableSharedFlow<Unit>,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalReaderBlinkTriggers provides triggers) {
                ReaderScreen(
                    mangaId = "m1",
                    chapterId = "c1",
                    repository = BlinkFakeRepository,
                    progressStore = InMemoryReadingProgressStore(),
                    settingsStore = settings,
                    onExit = {},
                )
            }
        }
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithText(text).assertIsDisplayed() }.isSuccess
        }
    }

}

private object BlinkFakeRepository : MangaRepository {
    private val manga = Manga(
        id = "m1",
        title = "眨眼测试",
        chapters = listOf(Chapter(id = "c1", title = "第一章", number = 1)),
    )

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()
    override suspend fun getChapterFiles(mangaId: String, chapterId: String) =
        listOf("1.jpg", "2.jpg", "3.jpg", "4.jpg")
}
