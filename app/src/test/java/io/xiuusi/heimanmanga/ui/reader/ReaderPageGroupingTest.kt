package io.xiuusi.heimanmanga.ui.reader

import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderPageGroupingTest {
    @Test
    fun autoLayoutUsesDoubleOnlyInLandscape() {
        assertEquals(
            ReaderPageLayout.SINGLE,
            ReaderPageGrouping.resolveLayout(ReaderPageLayout.AUTO, isLandscape = false),
        )
        assertEquals(
            ReaderPageLayout.DOUBLE,
            ReaderPageGrouping.resolveLayout(ReaderPageLayout.AUTO, isLandscape = true),
        )
        assertEquals(
            ReaderPageLayout.DOUBLE,
            ReaderPageGrouping.resolveLayout(ReaderPageLayout.DOUBLE, isLandscape = false),
        )
    }

    @Test
    fun singleAndDoubleGroupsContainRealPageIndices() {
        assertEquals(
            listOf(listOf(0), listOf(1), listOf(2)),
            ReaderPageGrouping.groups(3, ReaderPageLayout.SINGLE, false).map { it.pages },
        )
        assertEquals(
            listOf(listOf(0, 1), listOf(2, null)),
            ReaderPageGrouping.groups(3, ReaderPageLayout.DOUBLE, false).map { it.pages },
        )
    }

    @Test
    fun shiftedDoublePagesInsertBlankAtStart() {
        val groups = ReaderPageGrouping.groups(3, ReaderPageLayout.DOUBLE, true)

        assertEquals(
            listOf(listOf(null, 0), listOf(1, 2)),
            groups.map { it.pages },
        )
        assertEquals(null, groups[0].pages[0])
        assertEquals(0, groups[0].firstRealPage)
    }

    @Test
    fun realPagesMapToCorrectGroupsWithAndWithoutShift() {
        assertEquals(0, ReaderPageGrouping.groupIndex(1, 4, ReaderPageLayout.DOUBLE, false))
        assertEquals(1, ReaderPageGrouping.groupIndex(2, 4, ReaderPageLayout.DOUBLE, false))
        assertEquals(0, ReaderPageGrouping.groupIndex(0, 4, ReaderPageLayout.DOUBLE, true))
        assertEquals(1, ReaderPageGrouping.groupIndex(1, 4, ReaderPageLayout.DOUBLE, true))
        assertEquals(2, ReaderPageGrouping.groupIndex(3, 4, ReaderPageLayout.DOUBLE, true))
    }
}
