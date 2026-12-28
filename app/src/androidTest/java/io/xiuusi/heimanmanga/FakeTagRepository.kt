package io.xiuusi.heimanmanga

import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import io.xiuusi.heimanmanga.data.repository.TagRepository

class FakeTagRepository : TagRepository {
    var namespaces = listOf(
        TagNamespace(id = 1, name = "type", displayName = "创作类型", description = "漫画的创作类型"),
        TagNamespace(id = 4, name = "main", displayName = "主类型", description = "漫画的主要类型"),
    )
    var tags = listOf(
        Tag(id = 1, namespaceId = 1, namespaceName = "type", name = "同人", description = "同人说明", count = 8),
        Tag(id = 2, namespaceId = 4, namespaceName = "main", name = "东方Project", description = "东方说明", count = 8),
        Tag(id = 3, namespaceId = 4, namespaceName = "main", name = "日常", description = "日常说明", count = 2),
    )

    override suspend fun getNamespaces(): List<TagNamespace> = namespaces

    override suspend fun getTags(): List<Tag> = tags

    override suspend fun searchTags(query: String): List<Tag> =
        tags.filter { it.name.contains(query, ignoreCase = true) && it.count > 0 }

    override suspend fun getMangaByTag(tagId: Int, page: Int, limit: Int): MangaPage {
        val allItems = if (tagId == 1 || tagId == 2) {
            (1..8).map { index -> Manga(id = "m$index", title = "漫画$index", author = "作者") }
        } else {
            listOf(Manga(id = "daily", title = "日常漫画", author = "作者"))
        }
        val start = (page - 1) * limit
        val data = allItems.drop(start).take(limit)
        return MangaPage(
            data = data,
            total = allItems.size,
            page = page,
            limit = limit,
            totalPages = (allItems.size + limit - 1) / limit,
        )
    }
}
