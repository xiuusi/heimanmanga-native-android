package io.xiuusi.heimanmanga.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginationTest {
    @Test
    fun firstPageAdvancesCursor() {
        val cursor = PageCursor().afterFirst(
            MangaPage(data = listOf(Manga(id = "1")), total = 30, totalPages = 3),
        )

        assertEquals(2, cursor.nextPage)
        assertTrue(cursor.hasMore)
    }

    @Test
    fun emptyPageStopsFurtherRequests() {
        val cursor = PageCursor(nextPage = 2, totalPages = 3).afterNext(
            MangaPage(data = emptyList(), total = 20, totalPages = 3),
            loadedPage = 2,
        )

        assertFalse(cursor.hasMore)
        assertEquals(4, cursor.nextPage)
    }

    @Test
    fun appendDistinctKeepsExistingOrderAndRemovesPageBoundaryDuplicates() {
        val result = listOf(Manga(id = "1"), Manga(id = "2")).appendDistinct(
            listOf(Manga(id = "2"), Manga(id = "3")),
        )

        assertEquals(listOf("1", "2", "3"), result.map(Manga::id))
    }
}
