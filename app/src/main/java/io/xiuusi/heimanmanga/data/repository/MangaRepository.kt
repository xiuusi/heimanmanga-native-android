package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.remote.HeimanApi
import io.xiuusi.heimanmanga.data.remote.RemoteParser

object MangaPreviewCache {
    private const val MAX_ENTRIES = 200
    private val entries = LinkedHashMap<String, Manga>(64, 0.75f, true)

    @Synchronized
    fun put(manga: Manga) {
        if (manga.id.isBlank()) return
        entries[manga.id] = manga
        if (entries.size > MAX_ENTRIES) {
            val iterator = entries.entries.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
    }

    @Synchronized
    fun putAll(items: List<Manga>) {
        items.forEach(::put)
    }

    @Synchronized
    fun get(id: String): Manga? = entries[id]

    @Synchronized
    fun clear() {
        entries.clear()
    }
}

interface MangaRepository {
    suspend fun getMangaPage(page: Int, limit: Int = 20): MangaPage
    suspend fun search(
        query: String,
        page: Int,
        limit: Int = 21,
        type: SearchType,
    ): MangaPage
    suspend fun getManga(id: String): Manga
    suspend fun getCarousel(page: Int = 1, limit: Int = 10): CarouselPage
    suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String>
}

class RemoteMangaRepository(private val api: HeimanApi) : MangaRepository {
    override suspend fun getMangaPage(page: Int, limit: Int): MangaPage =
        RemoteParser.mangaPage(api.getMangaList(page, limit)).also {
            MangaPreviewCache.putAll(it.data)
        }

    override suspend fun search(
        query: String,
        page: Int,
        limit: Int,
        type: SearchType,
    ): MangaPage = RemoteParser.mangaPage(api.search(query, page, limit, type.apiValue)).also {
        MangaPreviewCache.putAll(it.data)
    }

    override suspend fun getManga(id: String): Manga =
        RemoteParser.manga(api.getManga(id)).also(MangaPreviewCache::put)

    override suspend fun getCarousel(page: Int, limit: Int): CarouselPage =
        RemoteParser.carouselPage(api.getCarousel(page, limit), page, limit)

    override suspend fun getChapterFiles(mangaId: String, chapterId: String): List<String> =
        RemoteParser.chapterFiles(api.getChapterFiles(mangaId, chapterId))
}
