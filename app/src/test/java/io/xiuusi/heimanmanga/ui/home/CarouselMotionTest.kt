package io.xiuusi.heimanmanga.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselMotionTest {
    @Test
    fun autoPlayRequiresMultipleVisibleItemsAndForegroundLifecycle() {
        assertTrue(
            shouldAutoPlayCarousel(
                itemCount = 2,
                isResumed = true,
                reduceMotion = false,
                touchExplorationEnabled = false,
            ),
        )
        assertFalse(
            shouldAutoPlayCarousel(1, isResumed = true, reduceMotion = false, touchExplorationEnabled = false),
        )
        assertFalse(
            shouldAutoPlayCarousel(2, isResumed = false, reduceMotion = false, touchExplorationEnabled = false),
        )
    }

    @Test
    fun reducedMotionAndTalkBackBothStopAutoPlay() {
        assertFalse(
            shouldAutoPlayCarousel(3, isResumed = true, reduceMotion = true, touchExplorationEnabled = false),
        )
        assertFalse(
            shouldAutoPlayCarousel(3, isResumed = true, reduceMotion = false, touchExplorationEnabled = true),
        )
    }
}
