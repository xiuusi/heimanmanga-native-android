package io.xiuusi.heimanmanga.data.model

data class PageCursor(
    val nextPage: Int = 1,
    val totalPages: Int = 0,
    val total: Int = 0,
) {
    val hasMore: Boolean
        get() = nextPage <= totalPages

    fun afterFirst(response: MangaPage): PageCursor = PageCursor(
        nextPage = if (response.data.isEmpty()) response.totalPages + 1 else 2,
        totalPages = response.totalPages,
        total = response.total,
    )

    fun afterNext(response: MangaPage, loadedPage: Int): PageCursor = copy(
        nextPage = if (response.data.isEmpty()) response.totalPages + 1 else loadedPage + 1,
        totalPages = response.totalPages,
        total = response.total,
    )
}

fun List<Manga>.appendDistinct(items: List<Manga>): List<Manga> {
    val ids = mapTo(mutableSetOf()) { it.id }
    return this + items.filter { ids.add(it.id) }
}
