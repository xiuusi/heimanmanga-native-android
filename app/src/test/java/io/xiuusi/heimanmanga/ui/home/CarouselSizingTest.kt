package io.xiuusi.heimanmanga.ui.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class CarouselSizingTest {
    @Test
    fun portraitPhoneKeepsWidthBasedSize() {
        val size = carouselCardSize(maxWidth = 392.dp, screenHeight = 877.dp)

        assertEquals(392f, size.first.value, 0.01f)
        assertEquals(196f, size.second.value, 0.01f)
    }

    @Test
    fun tabletLandscapeCapsHeightAtFortyPercentOfScreen() {
        val size = carouselCardSize(maxWidth = 1024.dp, screenHeight = 640.dp)

        assertEquals(256f, size.second.value, 0.01f)
        assertEquals(256f * 2f, size.first.value, 0.01f)
    }

    @Test
    fun largePortraitKeepsExistingMaximumWidth() {
        val size = carouselCardSize(maxWidth = 800.dp, screenHeight = 1280.dp)

        assertEquals(720f, size.first.value, 0.01f)
        assertEquals(360f, size.second.value, 0.01f)
    }

    @Test
    fun logicalIndexWrapsInBothDirections() {
        assertEquals(0, carouselLogicalIndex(page = 5000, itemCount = 5))
        assertEquals(1, carouselLogicalIndex(page = 5001, itemCount = 5))
        assertEquals(4, carouselLogicalIndex(page = 4999, itemCount = 5))
    }
}
