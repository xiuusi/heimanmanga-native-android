package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.ui.HeimanApp
import org.junit.Rule
import org.junit.Test

class AppShellUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tagsIsTheOnlyAddedMainTab() {
        showApp()

        listOf("首页", "搜索", "标签", "收藏").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("历史").assertDoesNotExist()
        composeRule.onNodeWithText("标签").performClick()
        composeRule.onNodeWithTag("tags_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("tag_list").assertIsDisplayed()
        composeRule.onNodeWithText("标签功能待迁移").assertDoesNotExist()
    }

    @Test
    fun aboutAndLicenseReturnToTagsWithoutMainBar() {
        showApp()
        composeRule.onNodeWithText("标签").performClick()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_bar").assertDoesNotExist()

        composeRule.onNodeWithTag("about_entry").performScrollTo().performClick()
        composeRule.onNodeWithTag("about_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("about_version").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_bar").assertDoesNotExist()

        composeRule.onNodeWithTag("about_license").performClick()
        composeRule.onNodeWithTag("license_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithTag("about_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithTag("tags_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_bar").assertIsDisplayed()
    }

    @Test
    fun settingsHistoryRouteReturnsToSettings() {
        showApp()
        composeRule.onNodeWithText("历史").assertDoesNotExist()
        composeRule.onNodeWithText("收藏").performClick()
        composeRule.onNodeWithTag("favorites_screen").assertIsDisplayed()
        composeRule.onNodeWithText("还没有收藏").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithText("显示").assertIsDisplayed()
        composeRule.onNodeWithText("主题").assertIsDisplayed()

        composeRule.onNodeWithTag("history_entry").performScrollTo().performClick()
        composeRule.onNodeWithTag("history_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("main_bottom_bar").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.onNodeWithTag("favorites_screen").assertIsDisplayed()
    }

    private fun showApp() {
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            HeimanApp(
                favoritesRepository = FakeFavoritesRepository(),
                progressStore = InMemoryReadingProgressStore(),
                progressSaveScope = scope,
                tagRepository = FakeTagRepository(),
                historyRepository = FakeReadingHistoryRepository(),
            )
        }
    }
}
