package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class FakeTagRepository : TagRepository {
    var namespaces: List<TagNamespace> = emptyList()
    var tags: List<Tag> = emptyList()
    var searchResults: List<Tag> = emptyList()
    val searchResultsByQuery = mutableMapOf<String, List<Tag>>()
    val mangaResponses = mutableMapOf<Pair<Int, Int>, MangaPage>()
    val searchCalls = mutableListOf<String>()
    val mangaCalls = mutableListOf<Triple<Int, Int, Int>>()
    val searchGates = mutableMapOf<String, CompletableDeferred<List<Tag>>>()
    val mangaGates = mutableMapOf<Pair<Int, Int>, CompletableDeferred<MangaPage>>()
    val nonCancellableSearches = mutableSetOf<String>()
    val nonCancellableManga = mutableSetOf<Pair<Int, Int>>()
    var failBrowse = false
    var failSearch = false
    var failManga = false

    override suspend fun getNamespaces(): List<TagNamespace> {
        if (failBrowse) error("browse failed")
        return namespaces
    }

    override suspend fun getTags(): List<Tag> {
        if (failBrowse) error("browse failed")
        return tags
    }

    override suspend fun searchTags(query: String): List<Tag> {
        searchCalls += query
        if (failSearch) error("search failed")
        val gate = searchGates[query]
        if (gate != null) {
            return if (query in nonCancellableSearches) {
                withContext(NonCancellable) { gate.await() }
            } else {
                gate.await()
            }
        }
        return searchResultsByQuery[query] ?: searchResults
    }

    override suspend fun getMangaByTag(tagId: Int, page: Int, limit: Int): MangaPage {
        mangaCalls += Triple(tagId, page, limit)
        if (failManga) error("manga failed")
        val key = tagId to page
        val gate = mangaGates[key]
        if (gate != null) {
            return if (key in nonCancellableManga) {
                withContext(NonCancellable) { gate.await() }
            } else {
                gate.await()
            }
        }
        return mangaResponses[key] ?: MangaPage()
    }
}
