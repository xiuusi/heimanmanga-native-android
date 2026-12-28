package io.xiuusi.heimanmanga.ui.detail

import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.repository.FakeTagRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TagDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun detailUsesSixItemsAndHonorsPageBoundaries() = runTest {
        val selected = Tag(id = 1, name = "东方")
        val repository = FakeTagRepository().apply {
            mangaResponses[1 to 1] = MangaPage(
                data = (1..6).map { Manga(id = "m$it") },
                total = 8,
                totalPages = 2,
            )
            mangaResponses[1 to 2] = MangaPage(
                data = listOf(Manga(id = "m7"), Manga(id = "m8")),
                total = 8,
                totalPages = 2,
            )
        }
        val viewModel = TagDetailViewModel(repository)

        viewModel.openTag(selected)
        advanceUntilIdle()
        assertEquals(6, viewModel.uiState.value.items.size)
        assertEquals(Triple(1, 1, 6), repository.mangaCalls.single())

        viewModel.previousPage()
        assertEquals(1, repository.mangaCalls.size)
        viewModel.nextPage()
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.page)
        assertEquals(listOf("m7", "m8"), viewModel.uiState.value.items.map(Manga::id))

        viewModel.nextPage()
        assertEquals(2, repository.mangaCalls.size)
        viewModel.previousPage()
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.page)

        viewModel.close()
        assertNull(viewModel.uiState.value.selectedTag)
        assertTrue(viewModel.uiState.value.items.isEmpty())
    }

    @Test
    fun slowPreviousSelectionCannotReplaceLatestTag() = runTest {
        val firstGate = CompletableDeferred<MangaPage>()
        val secondGate = CompletableDeferred<MangaPage>()
        val first = Tag(id = 1, name = "第一")
        val second = Tag(id = 2, name = "第二")
        val repository = FakeTagRepository().apply {
            mangaGates[1 to 1] = firstGate
            mangaGates[2 to 1] = secondGate
            nonCancellableManga += 1 to 1
            nonCancellableManga += 2 to 1
        }
        val viewModel = TagDetailViewModel(repository)

        viewModel.openTag(first)
        runCurrent()
        viewModel.openTag(second)
        runCurrent()
        secondGate.complete(MangaPage(data = listOf(Manga(id = "new")), totalPages = 1))
        advanceUntilIdle()
        firstGate.complete(MangaPage(data = listOf(Manga(id = "old")), totalPages = 1))
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.selectedTag?.id)
        assertEquals("new", viewModel.uiState.value.items.single().id)
    }

    @Test
    fun errorRetriesSameTagAndPage() = runTest {
        val repository = FakeTagRepository().apply { failManga = true }
        val viewModel = TagDetailViewModel(repository)
        viewModel.openTag(Tag(id = 7, name = "失败"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.error)

        repository.failManga = false
        repository.mangaResponses[7 to 1] = MangaPage(data = listOf(Manga(id = "ok")), totalPages = 1)
        viewModel.retry()
        advanceUntilIdle()

        assertEquals("ok", viewModel.uiState.value.items.single().id)
        assertEquals(1, viewModel.uiState.value.page)
        assertTrue(repository.mangaCalls.all { it.third == 6 })
    }
}
