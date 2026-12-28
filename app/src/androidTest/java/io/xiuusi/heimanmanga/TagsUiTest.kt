package io.xiuusi.heimanmanga

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.ui.tags.TagsScreen
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TagsUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun browseSearchResultPaginationAndBackWorkTogether() {
        var openedManga: String? = null
        val repository = FakeTagRepository()
        showTags(repository) { openedManga = it }

        composeRule.onNodeWithTag("tag_1").assertIsDisplayed()
        composeRule.onNodeWithTag("namespace_4").performClick()
        composeRule.onNodeWithTag("tag_2").assertIsDisplayed()
        composeRule.onNodeWithTag("namespace_1").performClick()

        composeRule.onNodeWithTag("tag_search_input").performTextInput("东方")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("tag_2").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithText("全站搜索「东方」").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("清空标签搜索").performClick()
        composeRule.onNodeWithTag("tag_1").assertIsDisplayed()

        composeRule.onNodeWithTag("tag_1").performClick()
        composeRule.onNodeWithTag("tag_result_bar").assertIsDisplayed()
        composeRule.onNodeWithText("共 8 本").assertIsDisplayed()
        composeRule.onNodeWithTag("manga_m1").assertIsDisplayed()
        composeRule.onNodeWithTag("manga_grid").performScrollToNode(hasTestTag("manga_m7"))
        composeRule.onNodeWithTag("manga_m7").performClick()
        assertEquals("m7", openedManga)

        composeRule.onNodeWithContentDescription("返回标签").performClick()
        composeRule.onNodeWithTag("tag_list").assertIsDisplayed()
        composeRule.onNodeWithTag("tag_result_bar").assertDoesNotExist()
    }

    @Test
    fun moreThanSixtyTagsCanExpandAndCollapse() {
        val repository = FakeTagRepository().apply {
            tags = (1..61).map { index ->
                Tag(id = index, namespaceId = 1, namespaceName = "type", name = "标签$index", count = 100 - index)
            }
        }
        showTags(repository) {}

        composeRule.onNodeWithTag("tags_browse_list").performScrollToNode(hasTestTag("toggle_all_tags"))
        composeRule.onNodeWithTag("tag_61").assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_all_tags").performClick()
        composeRule.onNodeWithTag("tag_61").assertExists()
        composeRule.onNodeWithTag("tags_browse_list").performScrollToNode(hasTestTag("toggle_all_tags"))
        composeRule.onNodeWithTag("toggle_all_tags").performClick()
        composeRule.onNodeWithTag("tag_61").assertDoesNotExist()
    }

    private fun showTags(repository: FakeTagRepository, onOpenManga: (String) -> Unit) {
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                TagsScreen(
                    repository = repository,
                    themeMode = ThemeMode.LIGHT,
                    onThemeClick = {},
                    onSettingsClick = {},
                    onOpenManga = onOpenManga,
                )
            }
        }
    }
}
