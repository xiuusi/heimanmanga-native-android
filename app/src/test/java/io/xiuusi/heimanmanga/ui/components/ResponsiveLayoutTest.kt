package io.xiuusi.heimanmanga.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsiveLayoutTest {
    @Test
    fun breakpointsUseExactBoundaries() {
        assertEquals(WindowWidthSizeClass.COMPACT, responsiveLayoutInfo(599.dp).widthSizeClass)
        assertEquals(WindowWidthSizeClass.MEDIUM, responsiveLayoutInfo(600.dp).widthSizeClass)
        assertEquals(WindowWidthSizeClass.MEDIUM, responsiveLayoutInfo(839.dp).widthSizeClass)
        assertEquals(WindowWidthSizeClass.EXPANDED, responsiveLayoutInfo(840.dp).widthSizeClass)
        assertEquals(WindowWidthSizeClass.EXPANDED, responsiveLayoutInfo(1199.dp).widthSizeClass)
        assertEquals(WindowWidthSizeClass.LARGE, responsiveLayoutInfo(1200.dp).widthSizeClass)
    }

    @Test
    fun pagePaddingAndRailFollowWindowWidth() {
        assertEquals(16.dp, responsiveLayoutInfo(360.dp).horizontalPadding)
        assertEquals(24.dp, responsiveLayoutInfo(600.dp).horizontalPadding)
        assertEquals(32.dp, responsiveLayoutInfo(840.dp).horizontalPadding)
        assertEquals(32.dp, responsiveLayoutInfo(1440.dp).horizontalPadding)
        assertFalse(responsiveLayoutInfo(599.dp).useNavigationRail)
        assertTrue(responsiveLayoutInfo(600.dp).useNavigationRail)
        assertEquals(DefaultMaxContentWidth, responsiveLayoutInfo(1600.dp).maxContentWidth)
    }

    @Test
    fun gridMetricsDependOnlyOnWindowWidth() {
        assertEquals(2, gridMetrics(360.dp).columns)
        assertEquals(3, gridMetrics(600.dp).columns)
        assertEquals(4, gridMetrics(840.dp).columns)
        assertEquals(5, gridMetrics(1200.dp).columns)
        assertEquals(16.dp, gridMetrics(360.dp).gutter)
        assertEquals(20.dp, gridMetrics(840.dp).gutter)
        assertEquals(24.dp, gridMetrics(1200.dp).gutter)
    }

    @Test
    fun negativeWindowWidthSafelyFallsBackToCompact() {
        val info = responsiveLayoutInfo((-1).dp)

        assertEquals(0.dp, info.windowWidth)
        assertEquals(WindowWidthSizeClass.COMPACT, info.widthSizeClass)
    }
}
