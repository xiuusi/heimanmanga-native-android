package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.ui.favorites.FavoritesScreen
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FavoritesUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun longPressRemovalCanBeUndone() {
        val repository = FakeFavoritesRepository()
        repository.items["m1"] = FavoriteManga("m1", "测试漫画", "测试作者", null, 1L)
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                FavoritesScreen(
                    repository = repository,
                    themeMode = ThemeMode.LIGHT,
                    onThemeClick = {},
                    onSettingsClick = {},
                    onGoHome = {},
                    onOpenManga = {},
                )
            }
        }

        composeRule.onNodeWithTag("manga_m1").assertIsDisplayed()
        composeRule.onNodeWithTag("manga_m1").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            up()
        }
        composeRule.onNodeWithTag("favorite_actions_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("remove_favorite_action").performClick()
        composeRule.onNodeWithText("还没有收藏").assertIsDisplayed()
        composeRule.onNodeWithText("撤销").performClick()

        composeRule.onNodeWithTag("manga_m1").assertIsDisplayed()
        assertTrue(runBlocking { repository.isFavorite("m1") })
        assertTrue(repository.removeCalls == 0)
    }
}
