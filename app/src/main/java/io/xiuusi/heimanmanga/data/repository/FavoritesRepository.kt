package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.local.FavoriteDao
import io.xiuusi.heimanmanga.data.local.FavoriteEntity
import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.model.Manga

interface FavoritesRepository {
    suspend fun isFavorite(mangaId: String): Boolean
    suspend fun add(manga: Manga)
    suspend fun remove(mangaId: String)
    suspend fun getPage(offset: Int, limit: Int): List<FavoriteManga>
    suspend fun count(): Int
}

class RoomFavoritesRepository(private val dao: FavoriteDao) : FavoritesRepository {
    override suspend fun isFavorite(mangaId: String): Boolean = dao.isFavorite(mangaId)

    override suspend fun add(manga: Manga) {
        dao.upsert(
            FavoriteEntity(
                mangaId = manga.id,
                title = manga.title,
                author = manga.author,
                coverPath = manga.coverPath.takeIf { it.isNotBlank() },
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun remove(mangaId: String) {
        dao.delete(mangaId)
    }

    override suspend fun getPage(offset: Int, limit: Int): List<FavoriteManga> =
        dao.getPage(limit = limit, offset = offset).map { entity ->
            FavoriteManga(
                mangaId = entity.mangaId,
                title = entity.title,
                author = entity.author,
                coverPath = entity.coverPath,
                createdAt = entity.createdAt,
            )
        }

    override suspend fun count(): Int = dao.count()
}
