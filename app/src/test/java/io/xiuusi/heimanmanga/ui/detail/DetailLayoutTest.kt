package io.xiuusi.heimanmanga.ui.detail

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailLayoutTest {
    @Test
    fun twoPaneRequiresTabletShortestEdgeAndWideOverallWindow() {
        assertTrue(shouldUseTwoPaneDetail(1_100.dp, 800.dp))
        assertTrue(shouldUseTwoPaneDetail(1_280.dp, 600.dp))
        assertFalse(shouldUseTwoPaneDetail(1_099.dp, 800.dp))
        assertFalse(shouldUseTwoPaneDetail(1_200.dp, 599.dp))
        assertFalse(shouldUseTwoPaneDetail(800.dp, 1_200.dp))
    }
}
