package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import io.xiuusi.heimanmanga.data.model.CarouselItem
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.ui.components.MangaGrid
import io.xiuusi.heimanmanga.ui.home.CarouselSection
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Rule
import org.junit.Test

class HomeUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun carouselHasNoManualPlaybackButton() {
        val items = listOf(
            CarouselItem(id = 1, title = "推荐一"),
            CarouselItem(id = 2, title = "推荐二"),
        )
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                CarouselSection(items, loading = false, failed = false, onRetry = {}, onOpenManga = {})
            }
        }

        composeRule.onNodeWithTag("carousel").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("暂停轮播").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("播放轮播").assertDoesNotExist()
    }

    @Test
    fun gridSkeletonIsReplacedByRealCards() {
        val loading = mutableStateOf(true)
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                MangaGrid(
                    items = if (loading.value) emptyList() else listOf(Manga(id = "m1", title = "漫画")),
                    cursor = PageCursor(nextPage = 2, totalPages = 1, total = 1),
                    initialLoading = loading.value,
                    initialError = false,
                    loadingMore = false,
                    loadMoreFailed = false,
                    onRetry = {},
                    onLoadMore = {},
                    onOpen = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching {
                composeRule.onAllNodesWithTag("manga_skeleton_card").fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
        composeRule.runOnUiThread { loading.value = false }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("manga_m1").assertIsDisplayed() }.isSuccess
        }
        composeRule.onAllNodesWithTag("manga_skeleton_card").assertCountEquals(0)
    }
}
