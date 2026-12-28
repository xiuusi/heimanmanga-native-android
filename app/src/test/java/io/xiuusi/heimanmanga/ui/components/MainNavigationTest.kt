package io.xiuusi.heimanmanga.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MainNavigationTest {
    @Test
    fun defaultDestinationsContainFourMainTabs() {
        assertEquals(
            listOf("home", "search", "tags", "favorites"),
            DefaultMainTabs.map(MainTab::route),
        )
        assertEquals(listOf("首页", "搜索", "标签", "收藏"), DefaultMainTabs.map(MainTab::label))
        assertEquals(DefaultMainTabs.map(MainTab::route).toSet(), DefaultMainTabRoutes)
    }

    @Test
    fun settingsAndHistoryAreNotMainTabs() {
        assertEquals(4, DefaultMainTabs.size)
        assertFalse(DefaultMainTabRoutes.contains("settings"))
        assertFalse(DefaultMainTabRoutes.contains("history"))
    }
}
