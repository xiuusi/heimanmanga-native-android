package io.xiuusi.heimanmanga

import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository

class FakeFavoritesRepository : FavoritesRepository {
    val items = linkedMapOf<String, FavoriteManga>()
    var failReads = false
    var failWrites = false
    var addCalls = 0
    var removeCalls = 0

    override suspend fun isFavorite(mangaId: String): Boolean {
        if (failReads) error("read failed")
        return items.containsKey(mangaId)
    }

    override suspend fun add(manga: Manga) {
        addCalls += 1
        if (failWrites) error("write failed")
        items[manga.id] = FavoriteManga(
            mangaId = manga.id,
            title = manga.title,
            author = manga.author,
            coverPath = manga.coverPath,
            createdAt = System.currentTimeMillis(),
        )
    }

    override suspend fun remove(mangaId: String) {
        removeCalls += 1
        if (failWrites) error("write failed")
        items.remove(mangaId)
    }

    override suspend fun getPage(offset: Int, limit: Int): List<FavoriteManga> {
        if (failReads) error("read failed")
        return items.values.sortedWith(
            compareByDescending<FavoriteManga> { it.createdAt }.thenByDescending { it.mangaId },
        ).drop(offset).take(limit)
    }

    override suspend fun count(): Int {
        if (failReads) error("read failed")
        return items.size
    }
}
