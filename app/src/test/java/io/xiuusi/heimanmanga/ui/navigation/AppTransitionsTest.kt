package io.xiuusi.heimanmanga.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import io.xiuusi.heimanmanga.ui.components.DefaultMainTabRoutes
import io.xiuusi.heimanmanga.ui.theme.MotionSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class AppTransitionsTest {
    private val transitions = AppTransitions(MotionSettings(), DefaultMainTabRoutes)

    @Test
    fun switchingBetweenAnyTwoMainTabsHasNoAnimation() {
        assertEquals(AppTransitionKind.NONE, transitions.kind("home", "search"))
        assertEquals(AppTransitionKind.NONE, transitions.kind("favorites", "tags"))
        assertEquals(EnterTransition.None, transitions.enter("home", "search"))
        assertEquals(ExitTransition.None, transitions.exit("home", "search"))
    }

    @Test
    fun regularPagesUseSharedAxisAndReaderUsesFade() {
        assertEquals(AppTransitionKind.SHARED_AXIS_X, transitions.kind("home", "detail/{mangaId}"))
        assertEquals(AppTransitionKind.SHARED_AXIS_X, transitions.kind("settings", "about"))
        assertEquals(AppTransitionKind.SHARED_AXIS_X, transitions.kind("settings", "history"))
        assertEquals(AppTransitionKind.FADE, transitions.kind("detail/{mangaId}", "reader/{mangaId}/{chapterId}"))
        assertEquals(AppTransitionKind.FADE, transitions.kind("reader/{mangaId}/{chapterId}", "history"))
    }

    @Test
    fun reducedMotionReturnsImmediateTransitions() {
        val reduced = AppTransitions(
            MotionSettings(durationScale = 0f),
            DefaultMainTabRoutes,
        )

        assertEquals(EnterTransition.None, reduced.enter("home", "detail/{mangaId}"))
        assertEquals(ExitTransition.None, reduced.exit("home", "detail/{mangaId}"))
        assertEquals(EnterTransition.None, reduced.enter("history", "reader/{mangaId}/{chapterId}"))
    }
}
