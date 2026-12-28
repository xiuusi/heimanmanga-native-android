package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import io.xiuusi.heimanmanga.data.remote.HeimanApi
import io.xiuusi.heimanmanga.data.remote.RemoteParser

interface TagRepository {
    suspend fun getNamespaces(): List<TagNamespace>
    suspend fun getTags(): List<Tag>
    suspend fun searchTags(query: String): List<Tag>
    suspend fun getMangaByTag(tagId: Int, page: Int, limit: Int): MangaPage
}

class RemoteTagRepository(private val api: HeimanApi) : TagRepository {
    override suspend fun getNamespaces(): List<TagNamespace> =
        RemoteParser.tagNamespaces(api.getTagNamespaces())

    override suspend fun getTags(): List<Tag> = RemoteParser.tags(api.getTags())

    override suspend fun searchTags(query: String): List<Tag> =
        RemoteParser.tags(api.searchTags(query))

    override suspend fun getMangaByTag(tagId: Int, page: Int, limit: Int): MangaPage =
        RemoteParser.mangaPage(api.getMangaList(page = page, limit = limit, tag = tagId))
}
