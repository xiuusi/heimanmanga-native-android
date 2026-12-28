package io.xiuusi.heimanmanga.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPreloadPlanTest {
    @Test
    fun planContainsStableKeysAndAtMostThreeNextChapterImages() {
        val size = ReaderImageSize(800, 1200)
        val plan = ReaderPreloadPlanner.plan(
            mangaId = "m1",
            currentChapterId = "c1",
            currentUrls = listOf("a.jpg", "b.jpg"),
            currentPage = 0,
            size = size,
            nextChapterId = "c2",
            nextChapterUrls = listOf("n1.jpg", "n2.jpg", "n3.jpg", "n4.jpg"),
        )

        assertEquals(5, plan.size)
        assertEquals(ReaderChapterRole.CURRENT, plan[0].role)
        assertEquals("c1", plan[0].key.chapterId)
        assertEquals(size, plan[0].key.size)
        assertEquals(2, plan.count { it.role == ReaderChapterRole.CURRENT })
        assertEquals(3, plan.count { it.role == ReaderChapterRole.NEXT })
        assertEquals(listOf(0, 1, 2), plan.filter { it.role == ReaderChapterRole.NEXT }.map { it.key.pageIndex })
        assertTrue(plan.none { it.key.pageIndex == 2 && it.key.chapterId == "c1" })
    }

    @Test
    fun sizeAndChapterArePartOfTaskIdentity() {
        val first = ReaderPreloadTaskKey("m1", "c1", 0, ReaderImageSize(800, 1200))
        val otherSize = first.copy(size = ReaderImageSize(400, 600))
        val otherChapter = first.copy(chapterId = "c2")

        assertTrue(first != otherSize)
        assertTrue(first != otherChapter)
    }
}
