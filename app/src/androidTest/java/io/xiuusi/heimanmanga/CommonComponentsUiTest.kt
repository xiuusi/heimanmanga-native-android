package io.xiuusi.heimanmanga

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.ui.components.CoverHeroModifier
import io.xiuusi.heimanmanga.ui.components.DefaultMainTabs
import io.xiuusi.heimanmanga.ui.components.LocalCoverHeroModifier
import io.xiuusi.heimanmanga.ui.components.MainBottomBar
import io.xiuusi.heimanmanga.ui.components.MainNavigationRail
import io.xiuusi.heimanmanga.ui.components.MangaCard
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CommonComponentsUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bottomBarSupportsFourInjectableTabs() {
        var selectedRoute = ""
        val tabs = DefaultMainTabs.map { tab -> tab.copy(route = "test_${tab.route}") }
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                MainBottomBar(
                    currentRoute = "test_home",
                    onTabSelected = { tab -> selectedRoute = tab.route },
                    tabs = tabs,
                )
            }
        }

        composeRule.onNodeWithTag("main_bottom_bar").assertIsDisplayed()
        DefaultMainTabs.forEach { tab ->
            composeRule.onNodeWithText(tab.label).assertIsDisplayed()
        }
        composeRule.onNodeWithTag("main_tab_test_favorites").performClick()
        composeRule.runOnIdle { assertEquals("test_favorites", selectedRoute) }
    }

    @Test
    fun railSharesTabsAndKeepsSettingsAsAnAction() {
        var settingsClicks = 0
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                MainNavigationRail(
                    currentRoute = "home",
                    onTabSelected = {},
                    onSettingsClick = { settingsClicks++ },
                )
            }
        }

        composeRule.onNodeWithTag("main_navigation_rail").assertIsDisplayed()
        DefaultMainTabs.forEach { tab ->
            composeRule.onNodeWithTag("main_tab_${tab.route}").assertExists()
        }
        composeRule.onNodeWithTag("main_tab_settings").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.runOnIdle { assertEquals(1, settingsClicks) }
    }

    @Test
    fun cardMergesSemanticsAndHeroSafelyDegradesWithoutProvider() {
        var clicks = 0
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                MangaCard(
                    manga = Manga(id = "m1", title = "测试漫画", author = "作者"),
                    onClick = { clicks++ },
                    heroKey = mangaCoverHeroKey("m1"),
                )
            }
        }

        composeRule.onNodeWithTag("manga_m1").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("测试漫画").assertExists()
        composeRule.onNodeWithContentDescription("测试漫画").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun relatedCardDoesNotClaimHeroKeyUnlessExplicitlyProvided() {
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                CompositionLocalProvider(
                    LocalCoverHeroModifier provides CoverHeroModifier {
                        Modifier.testTag("hero_applied")
                    },
                ) {
                    MangaCard(manga = Manga(id = "m1", title = "相关漫画"), onClick = {})
                }
            }
        }

        composeRule.onNodeWithTag("manga_m1").assertIsDisplayed()
        composeRule.onNodeWithTag("hero_applied").assertDoesNotExist()
    }
}
