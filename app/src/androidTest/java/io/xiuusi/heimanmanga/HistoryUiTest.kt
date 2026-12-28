package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.ui.history.HistoryScreen
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HistoryUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun historyRowContinuesReadingAndOpensDetail() {
        val repository = FakeReadingHistoryRepository()
        repository.items["m1"] = historyUiEntry("m1", "c1", "测试漫画")
        var continued: Pair<String, String>? = null
        var opened: String? = null
        composeRule.setContent {
            TestHistoryScreen(
                repository = repository,
                onContinue = { mangaId, chapterId -> continued = mangaId to chapterId },
                onOpen = { opened = it },
            )
        }

        composeRule.onNodeWithTag("history_entry_m1").assertIsDisplayed()
        composeRule.onNodeWithText("第1章·开篇").assertIsDisplayed()
        composeRule.onNodeWithText("3/10 页", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("history_entry_m1").performClick()
        assertEquals("m1" to "c1", continued)

        composeRule.onNodeWithTag("history_more_m1").performClick()
        composeRule.onNodeWithTag("history_detail_action").performClick()
        assertEquals("m1", opened)
    }

    @Test
    fun menuRemovalCanBeUndoneBeforeDatabaseWrite() {
        val repository = FakeReadingHistoryRepository()
        repository.items["m1"] = historyUiEntry("m1", "c1", "测试漫画")
        composeRule.setContent { TestHistoryScreen(repository) }

        composeRule.onNodeWithTag("history_more_m1").performClick()
        composeRule.onNodeWithTag("history_delete_action").performClick()
        composeRule.onNodeWithText("暂无阅读历史").assertIsDisplayed()
        composeRule.onNodeWithText("撤销").performClick()

        composeRule.onNodeWithTag("history_entry_m1").assertIsDisplayed()
        assertEquals(0, repository.deleteCalls)
        assertTrue(repository.items.containsKey("m1"))
    }

    @Test
    fun swipeRemovalUsesSameUndoWindow() {
        val repository = FakeReadingHistoryRepository()
        repository.items["m1"] = historyUiEntry("m1", "c1", "测试漫画")
        composeRule.setContent { TestHistoryScreen(repository) }

        composeRule.onNodeWithTag("history_swipe_m1").performTouchInput { swipeLeft() }
        composeRule.onNodeWithText("暂无阅读历史").assertIsDisplayed()
        composeRule.onNodeWithText("撤销").performClick()

        composeRule.onNodeWithTag("history_entry_m1").assertIsDisplayed()
        assertEquals(0, repository.deleteCalls)
    }

    @Test
    fun clearAllRequiresConfirmationAndCannotBeUndone() {
        val repository = FakeReadingHistoryRepository()
        repository.items["m1"] = historyUiEntry("m1", "c1", "测试漫画")
        composeRule.setContent { TestHistoryScreen(repository) }

        composeRule.onNodeWithContentDescription("清除所有历史").performClick()
        composeRule.onNodeWithTag("clear_history_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_history").performClick()

        composeRule.onNodeWithText("暂无阅读历史").assertIsDisplayed()
        composeRule.onNodeWithText("撤销").assertDoesNotExist()
        assertEquals(1, repository.clearCalls)
        assertTrue(repository.items.isEmpty())
    }

    @Test
    fun initialErrorCanRetry() {
        val repository = FakeReadingHistoryRepository().apply { failReads = true }
        repository.items["m1"] = historyUiEntry("m1", "c1", "测试漫画")
        composeRule.setContent { TestHistoryScreen(repository) }

        composeRule.onNodeWithTag("error_state").assertIsDisplayed()
        repository.failReads = false
        composeRule.onNodeWithText("重试").performClick()

        composeRule.onNodeWithTag("history_entry_m1").assertIsDisplayed()
    }

    @Test
    fun returningFromDetailLoadsLatestHistory() {
        val repository = FakeReadingHistoryRepository()
        repository.items["m1"] = historyUiEntry("m1", "c1", "修改前标题")
        var showDetail by mutableStateOf(false)
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                if (showDetail) {
                    Button(onClick = { showDetail = false }) { Text("返回历史") }
                } else {
                    HistoryScreen(
                        repository = repository,
                        themeMode = ThemeMode.LIGHT,
                        onThemeClick = {},
                        onSettingsClick = {},
                        onGoHome = {},
                        onContinueReading = { _, _ -> },
                        onOpenManga = { showDetail = true },
                        now = { 1_000L },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("history_more_m1").performClick()
        composeRule.onNodeWithTag("history_detail_action").performClick()
        composeRule.onNodeWithText("返回历史").assertIsDisplayed()
        repository.items["m1"] = historyUiEntry("m1", "c2", "返回后的漫画")
        composeRule.onNodeWithText("返回历史").performClick()

        composeRule.onNodeWithText("返回后的漫画").assertIsDisplayed()
        assertTrue(repository.pageReadCalls >= 2)
    }
}

@androidx.compose.runtime.Composable
private fun TestHistoryScreen(
    repository: FakeReadingHistoryRepository,
    onContinue: (String, String) -> Unit = { _, _ -> },
    onOpen: (String) -> Unit = {},
) {
    HeimanTheme(ThemeMode.LIGHT) {
        HistoryScreen(
            repository = repository,
            themeMode = ThemeMode.LIGHT,
            onThemeClick = {},
            onSettingsClick = {},
            onGoHome = {},
            onContinueReading = onContinue,
            onOpenManga = onOpen,
            now = { 1_000L },
        )
    }
}

private fun historyUiEntry(mangaId: String, chapterId: String, title: String) = ReadingHistoryEntry(
    mangaId = mangaId,
    title = title,
    author = "作者",
    coverPath = null,
    chapter = ChapterReadingProgress(
        mangaId = mangaId,
        chapterId = chapterId,
        chapterTitle = "开篇",
        chapterNumber = 1,
        currentPage = 2,
        totalPages = 10,
        readingPercentage = 0.3,
        isMarkedAsRead = false,
        lastReadTime = 1_000L,
        readingDuration = 0,
    ),
)
