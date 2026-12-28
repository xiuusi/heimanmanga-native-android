package io.xiuusi.heimanmanga.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverImageTest {
    @Test
    fun mangaHeroKeyIsStableAndRejectsBlankIds() {
        assertEquals("manga-cover:manga-1", mangaCoverHeroKey(" manga-1 "))
        assertNull(mangaCoverHeroKey(""))
        assertNull(mangaCoverHeroKey("   "))
    }
}
