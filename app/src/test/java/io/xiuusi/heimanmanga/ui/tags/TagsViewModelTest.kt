package io.xiuusi.heimanmanga.ui.tags

import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import io.xiuusi.heimanmanga.data.repository.FakeTagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TagsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun browseFiltersSortsAndExpandsBeyondSixtyTags() = runTest {
        val repository = FakeTagRepository().apply {
            namespaces = listOf(namespace(1, "type"), namespace(2, "artist"))
            tags = (1..61).map { index ->
                tag(index, namespaceId = 1, namespace = "type", count = index)
            } + tag(100, namespaceId = 1, namespace = "type", count = 0)
        }
        val viewModel = TagsViewModel(repository)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.selectedNamespaceId)
        assertEquals(61, viewModel.uiState.value.browseTags.first().count)
        assertEquals(60, viewModel.uiState.value.visibleTags.size)
        assertFalse(viewModel.uiState.value.browseTags.any { it.count == 0 })

        viewModel.toggleShowAllTags()
        assertEquals(61, viewModel.uiState.value.visibleTags.size)

        viewModel.updateSearchInput("东方")
        viewModel.selectNamespace(2)
        assertEquals("", viewModel.uiState.value.searchQuery)
        assertEquals(2, viewModel.uiState.value.selectedNamespaceId)
        assertFalse(viewModel.uiState.value.showAllTags)
    }

    @Test
    fun searchDebouncesSubmitsImmediatelyAndClears() = runTest {
        val repository = FakeTagRepository().apply {
            namespaces = listOf(namespace(1, "type"))
            searchResultsByQuery["东"] = listOf(tag(1, name = "东方", count = 2))
            searchResultsByQuery["东方"] = listOf(tag(2, name = "东方Project", count = 3))
        }
        val viewModel = TagsViewModel(repository)
        advanceUntilIdle()

        viewModel.updateSearchInput("东")
        advanceTimeBy(299)
        assertTrue(repository.searchCalls.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("东"), repository.searchCalls)

        viewModel.updateSearchInput("东方")
        viewModel.submitSearch()
        advanceUntilIdle()
        assertEquals(listOf("东", "东方"), repository.searchCalls)
        assertEquals("东方Project", viewModel.uiState.value.searchResults.single().name)

        viewModel.clearSearch()
        assertEquals("", viewModel.uiState.value.searchInput)
        assertTrue(viewModel.uiState.value.searchResults.isEmpty())
        assertFalse(viewModel.uiState.value.searchMode)
    }

    @Test
    fun staleSearchCannotOverwriteNewerQuery() = runTest {
        val oldGate = CompletableDeferred<List<Tag>>()
        val repository = FakeTagRepository().apply {
            namespaces = listOf(namespace(1, "type"))
            searchGates["旧"] = oldGate
            nonCancellableSearches += "旧"
            searchResultsByQuery["新"] = listOf(tag(2, name = "新结果", count = 1))
        }
        val viewModel = TagsViewModel(repository)
        advanceUntilIdle()

        viewModel.updateSearchInput("旧")
        advanceTimeBy(300)
        runCurrent()
        viewModel.updateSearchInput("新")
        advanceTimeBy(300)
        runCurrent()
        assertEquals("新结果", viewModel.uiState.value.searchResults.single().name)

        oldGate.complete(listOf(tag(1, name = "旧结果", count = 1)))
        advanceUntilIdle()
        assertEquals("新结果", viewModel.uiState.value.searchResults.single().name)
        assertEquals("新", viewModel.uiState.value.searchQuery)
    }

    @Test
    fun resultPaginationDedupesAndBackRestoresBrowse() = runTest {
        val selected = tag(1, name = "东方", count = 3)
        val repository = FakeTagRepository().apply {
            namespaces = listOf(namespace(1, "type"))
            tags = listOf(selected)
            mangaResponses[1 to 1] = MangaPage(
                data = listOf(Manga(id = "m1"), Manga(id = "m2")),
                total = 3,
                totalPages = 2,
            )
            mangaResponses[1 to 2] = MangaPage(
                data = listOf(Manga(id = "m2"), Manga(id = "m3")),
                total = 3,
                totalPages = 2,
            )
        }
        val viewModel = TagsViewModel(repository)
        advanceUntilIdle()

        viewModel.openTag(selected)
        advanceUntilIdle()
        assertEquals(TagsPhase.RESULT, viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.resultCursor.nextPage)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(listOf("m1", "m2", "m3"), viewModel.uiState.value.resultItems.map(Manga::id))
        assertFalse(viewModel.uiState.value.resultCursor.hasMore)
        assertEquals(21, repository.mangaCalls.single { it.second == 1 }.third)

        viewModel.backToBrowse()
        assertEquals(TagsPhase.BROWSE, viewModel.uiState.value.phase)
        assertNull(viewModel.uiState.value.selectedTag)
        assertTrue(viewModel.uiState.value.resultItems.isEmpty())
    }

    @Test
    fun searchAndResultExposeRetryableErrors() = runTest {
        val repository = FakeTagRepository().apply {
            namespaces = listOf(namespace(1, "type"))
            tags = listOf(tag(1))
            failSearch = true
            failManga = true
        }
        val viewModel = TagsViewModel(repository)
        advanceUntilIdle()

        viewModel.updateSearchInput("失败")
        viewModel.submitSearch()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.searchError)

        viewModel.clearSearch()
        viewModel.openTag(repository.tags.single())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.resultError)
        assertTrue(viewModel.uiState.value.resultItems.isEmpty())
    }
}

private fun namespace(id: Int, name: String) = TagNamespace(
    id = id,
    name = name,
    displayName = name,
    description = "说明$name",
)

private fun tag(
    id: Int,
    namespaceId: Int = 1,
    namespace: String = "type",
    name: String = "标签$id",
    count: Int = 1,
) = Tag(
    id = id,
    namespaceId = namespaceId,
    namespaceName = namespace,
    name = name,
    count = count,
)
