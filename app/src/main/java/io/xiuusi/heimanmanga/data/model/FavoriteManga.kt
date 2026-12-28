package io.xiuusi.heimanmanga.data.model

data class FavoriteManga(
    val mangaId: String,
    val title: String,
    val author: String,
    val coverPath: String?,
    val createdAt: Long,
) {
    fun toManga() = Manga(
        id = mangaId,
        title = title,
        author = author,
        coverPath = coverPath.orEmpty(),
    )
}
