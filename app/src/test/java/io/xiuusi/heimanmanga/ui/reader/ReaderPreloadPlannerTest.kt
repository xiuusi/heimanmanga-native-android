package io.xiuusi.heimanmanga.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPreloadPlannerTest {
    @Test
    fun firstPageOnlyLoadsForwardWindow() {
        assertEquals(listOf(0, 1, 2, 3, 4, 5), ReaderPreloadPlanner.pages(0, 12))
    }

    @Test
    fun middlePageSortsByDistanceAndPrefersNextOnTies() {
        assertEquals(
            listOf(6, 7, 5, 8, 4, 9, 3, 10, 2, 11, 1),
            ReaderPreloadPlanner.pages(6, 14),
        )
    }

    @Test
    fun chapterEndNeverIncludesTransitionPage() {
        val pages = ReaderPreloadPlanner.pages(currentPage = 14, imageCount = 14)

        assertEquals(listOf(13, 12, 11, 10, 9, 8), pages)
        assertFalse(pages.contains(14))
    }

    @Test
    fun emptyChapterHasNoPreloadWork() {
        assertTrue(ReaderPreloadPlanner.pages(0, 0).isEmpty())
        assertFalse(ReaderPreloadPlanner.shouldPreloadNextChapter(0, 0))
    }

    @Test
    fun nextChapterStartsWithinThreePagesOfTheEnd() {
        assertFalse(ReaderPreloadPlanner.shouldPreloadNextChapter(1, 5))
        assertTrue(ReaderPreloadPlanner.shouldPreloadNextChapter(2, 5))
        assertTrue(ReaderPreloadPlanner.shouldPreloadNextChapter(0, 2))
    }
}
