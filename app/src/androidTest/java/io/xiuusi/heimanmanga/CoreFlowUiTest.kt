package io.xiuusi.heimanmanga

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import io.xiuusi.heimanmanga.data.local.ReadingPosition
import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.ui.detail.DetailScreen
import io.xiuusi.heimanmanga.ui.reader.ReaderScreen
import io.xiuusi.heimanmanga.ui.search.SearchScreen
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CoreFlowUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun searchSubmitsAndShowsManga() {
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                SearchScreen(FakeRepository, ThemeMode.LIGHT, {}, {}, {})
            }
        }

        composeRule.onNodeWithTag("search_input").performTextInput("测试")
        composeRule.onNodeWithTag("search_input").performImeAction()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("manga_m1").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithText("共 1 本").assertIsDisplayed()
    }

    @Test
    fun detailOpensSelectedChapter() {
        var openedChapter: String? = null
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                DetailScreen(
                    mangaId = "m1",
                    repository = FakeRepository,
                    progressStore = FakeProgressStore(),
                    favoritesRepository = FakeFavoritesRepository(),
                    onBack = {},
                    onRead = { _, chapterId -> openedChapter = chapterId },
                    tagRepository = FakeTagRepository(),
                    onOpenManga = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("chapter_c1").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("chapter_c1").performClick()
        assertEquals("c1", openedChapter)
    }

    @Test
    fun readerChangesPageAndUsesControls() {
        composeRule.setContent {
            ReaderScreen(
                mangaId = "m1",
                chapterId = "c1",
                repository = FakeRepository,
                progressStore = FakeProgressStore(),
                onExit = {},
            )
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("page_indicator").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithText("1 / 2").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("下一页").performClick()
        composeRule.onNodeWithText("2 / 2").assertIsDisplayed()
    }
}

private class FakeProgressStore : InMemoryReadingProgressStore() {
    private var position: ReadingPosition? = null
    override suspend fun load(mangaId: String): ReadingPosition? = position
    override suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int) {
        position = ReadingPosition(manga.id, chapter.id, page)
    }
}

private object FakeRepository : MangaRepository {
    private val manga = Manga(
        id = "m1",
        title = "测试漫画",
        author = "测试作者",
        description = "测试简介",
        chapters = listOf(
            Chapter(id = "c1", title = "第一章", number = 1),
            Chapter(id = "c2", title = "第二章", number = 2),
        ),
    )

    override suspend fun getMangaPage(page: Int, limit: Int) =
        MangaPage(data = listOf(manga), total = 1, totalPages = 1)

    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) =
        MangaPage(data = listOf(manga), total = 1, totalPages = 1)

    override suspend fun getManga(id: String) = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()
    override suspend fun getChapterFiles(mangaId: String, chapterId: String) =
        listOf("1.jpg", "2.jpg")
}
