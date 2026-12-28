package io.xiuusi.heimanmanga.ui.reader

import io.xiuusi.heimanmanga.data.local.ReaderPageLayout

data class ReaderPageGroup(
    val pages: List<Int?>,
) {
    val firstRealPage: Int?
        get() = pages.firstOrNull { it != null }
}

object ReaderPageGrouping {
    fun resolveLayout(layout: ReaderPageLayout, isLandscape: Boolean): ReaderPageLayout =
        if (layout == ReaderPageLayout.AUTO) {
            if (isLandscape) ReaderPageLayout.DOUBLE else ReaderPageLayout.SINGLE
        } else {
            layout
        }

    fun groups(
        imageCount: Int,
        layout: ReaderPageLayout,
        shiftDoublePage: Boolean,
    ): List<ReaderPageGroup> {
        require(imageCount >= 0) { "Image count must not be negative" }
        require(layout != ReaderPageLayout.AUTO) { "Resolve AUTO before grouping pages" }
        if (imageCount == 0) return emptyList()
        if (layout == ReaderPageLayout.SINGLE) {
            return List(imageCount) { page -> ReaderPageGroup(listOf(page)) }
        }

        val offset = if (shiftDoublePage) 1 else 0
        val groupCount = (imageCount + offset + 1) / 2
        return List(groupCount) { groupIndex ->
            val pages = List(2) { slot ->
                val page = groupIndex * 2 + slot - offset
                page.takeIf { it in 0 until imageCount }
            }
            ReaderPageGroup(pages)
        }
    }

    fun groupIndex(
        page: Int,
        imageCount: Int,
        layout: ReaderPageLayout,
        shiftDoublePage: Boolean,
    ): Int {
        require(layout != ReaderPageLayout.AUTO) { "Resolve AUTO before mapping pages" }
        if (imageCount <= 0) return 0
        val safePage = page.coerceIn(0, imageCount - 1)
        if (layout == ReaderPageLayout.SINGLE) return safePage
        return (safePage + if (shiftDoublePage) 1 else 0) / 2
    }
}
