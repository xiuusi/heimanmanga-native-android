package io.xiuusi.heimanmanga.ui.favorites

import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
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
class FavoritesViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun undoRestoresItemWithoutDeleting() = runTest {
        val favorite = favorite(1)
        val repository = FakeFavoritesRepository(listOf(favorite))
        val viewModel = FavoritesViewModel(repository, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(favorite)
        assertTrue(viewModel.uiState.value.items.isEmpty())
        assertEquals(0, viewModel.uiState.value.totalCount)
        advanceTimeBy(FAVORITE_UNDO_WINDOW_MS - 1)
        runCurrent()
        assertEquals(0, repository.removeCalls)

        viewModel.undoRemoval()
        advanceTimeBy(FAVORITE_UNDO_WINDOW_MS + 1)
        runCurrent()

        assertEquals(listOf(favorite), viewModel.uiState.value.items)
        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(0, repository.removeCalls)
        assertTrue(repository.items.containsKey(favorite.mangaId))
    }

    @Test
    fun committedRemovalAdjustsOffsetBeforeNextPage() = runTest {
        val favorites = (0 until 25).map(::favorite)
        val repository = FakeFavoritesRepository(favorites)
        val viewModel = FavoritesViewModel(repository, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.offset)

        viewModel.requestRemoval(viewModel.uiState.value.items.first())
        viewModel.commitPendingRemoval()
        advanceUntilIdle()

        assertEquals(19, viewModel.uiState.value.offset)
        assertEquals(1, repository.removeCalls)
        assertEquals(24, viewModel.uiState.value.totalCount)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(24, viewModel.uiState.value.items.size)
        assertEquals((0 until 24).map { "m$it" }.toSet(), viewModel.uiState.value.items.map { it.mangaId }.toSet())
        assertEquals(24, viewModel.uiState.value.offset)
        assertFalse(viewModel.uiState.value.hasMore)
    }

    @Test
    fun failedRemovalRollsBackItemAndCount() = runTest {
        val favorite = favorite(1)
        val repository = FakeFavoritesRepository(listOf(favorite)).apply { failWrites = true }
        val viewModel = FavoritesViewModel(repository, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()

        viewModel.requestRemoval(favorite)
        advanceTimeBy(FAVORITE_UNDO_WINDOW_MS)
        advanceUntilIdle()

        assertEquals(listOf(favorite), viewModel.uiState.value.items)
        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(1, viewModel.uiState.value.offset)
        assertEquals("取消收藏失败，请稍后重试", viewModel.uiState.value.notice)
        assertNull(viewModel.uiState.value.pendingRemoval)
        assertTrue(repository.items.containsKey(favorite.mangaId))
    }

    @Test
    fun staleRefreshCannotReplaceNewerContent() = runTest {
        val oldFavorite = favorite(1)
        val newFavorite = favorite(2)
        val repository = FakeFavoritesRepository(listOf(oldFavorite))
        val viewModel = FavoritesViewModel(repository, dispatcher)
        val gate = CompletableDeferred<Unit>()
        repository.delayedRead = gate to listOf(oldFavorite)

        viewModel.refresh()
        runCurrent()
        repository.items.clear()
        repository.items[newFavorite.mangaId] = newFavorite
        viewModel.refresh()
        runCurrent()
        assertEquals(listOf(newFavorite), viewModel.uiState.value.items)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(newFavorite), viewModel.uiState.value.items)
        assertEquals(1, viewModel.uiState.value.totalCount)
    }

    @Test
    fun loadMoreFailureKeepsItemsAndCanRetry() = runTest {
        val repository = FakeFavoritesRepository((0 until 25).map(::favorite))
        val viewModel = FavoritesViewModel(repository, dispatcher)
        viewModel.refresh()
        advanceUntilIdle()
        repository.failNextPage = true

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.items.size)
        assertTrue(viewModel.uiState.value.loadMoreFailed)

        repository.failNextPage = false
        viewModel.retryLoadMore()
        advanceUntilIdle()
        assertEquals(25, viewModel.uiState.value.items.size)
        assertFalse(viewModel.uiState.value.loadMoreFailed)
    }

    @Test
    fun initialReadFailureShowsRetryableError() = runTest {
        val repository = FakeFavoritesRepository().apply { failReads = true }
        val viewModel = FavoritesViewModel(repository, dispatcher)

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.initialError)
        assertFalse(viewModel.uiState.value.initialLoading)
        assertFalse(viewModel.uiState.value.refreshing)
    }
}

private fun favorite(index: Int) = FavoriteManga(
    mangaId = "m$index",
    title = "漫画 $index",
    author = "作者",
    coverPath = null,
    createdAt = index.toLong(),
)

private class FakeFavoritesRepository(initial: List<FavoriteManga> = emptyList()) : FavoritesRepository {
    val items = initial.associateBy { it.mangaId }.toMutableMap()
    var failReads = false
    var failWrites = false
    var failNextPage = false
    var removeCalls = 0
    var delayedRead: Pair<CompletableDeferred<Unit>, List<FavoriteManga>>? = null

    override suspend fun isFavorite(mangaId: String): Boolean = items.containsKey(mangaId)

    override suspend fun add(manga: Manga) {
        items[manga.id] = FavoriteManga(
            manga.id,
            manga.title,
            manga.author,
            manga.coverPath,
            (items.values.maxOfOrNull { it.createdAt } ?: 0L) + 1L,
        )
    }

    override suspend fun remove(mangaId: String) {
        removeCalls += 1
        if (failWrites) error("write failed")
        items.remove(mangaId)
    }

    override suspend fun getPage(offset: Int, limit: Int): List<FavoriteManga> {
        delayedRead?.let { delayed ->
            delayedRead = null
            delayed.first.await()
            return delayed.second
        }
        if (failReads || (failNextPage && offset > 0)) error("read failed")
        return items.values.sortedWith(
            compareByDescending<FavoriteManga> { it.createdAt }.thenByDescending { it.mangaId },
        ).drop(offset).take(limit)
    }

    override suspend fun count(): Int {
        if (failReads) error("read failed")
        return items.size
    }
}
