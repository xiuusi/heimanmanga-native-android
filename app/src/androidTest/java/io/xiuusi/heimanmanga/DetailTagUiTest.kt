package io.xiuusi.heimanmanga

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.xiuusi.heimanmanga.data.local.InMemoryReadingProgressStore
import io.xiuusi.heimanmanga.data.model.CarouselPage
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.MangaPage
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.ui.detail.DetailScreen
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DetailTagUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun tagExpandsInlineDescriptionSixItemPagesAndRelatedManga() {
        val tags = FakeTagRepository().tags
        var openedManga: String? = null
        composeRule.setContent {
            HeimanTheme(ThemeMode.LIGHT) {
                DetailScreen(
                    mangaId = "detail",
                    repository = DetailFakeRepository(tags),
                    progressStore = InMemoryReadingProgressStore(),
                    favoritesRepository = FakeFavoritesRepository(),
                    onBack = {},
                    onRead = { _, _ -> },
                    tagRepository = FakeTagRepository(),
                    onOpenManga = { openedManga = it },
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("detail_tag_1").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("detail_tag_1").performClick()
        composeRule.onNodeWithTag("detail_tag_section").assertIsDisplayed()
        composeRule.onNodeWithText("同人说明").assertIsDisplayed()
        composeRule.onNodeWithTag("manga_m6").assertExists()
        composeRule.onNodeWithTag("manga_m7").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_tag_next").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            runCatching { composeRule.onNodeWithTag("manga_m7").assertExists() }.isSuccess
        }
        composeRule.onNodeWithTag("manga_m7").performScrollTo().performClick()
        assertEquals("m7", openedManga)

        composeRule.onNodeWithTag("close_detail_tag").performScrollTo().performClick()
        composeRule.onNodeWithTag("detail_tag_section").assertDoesNotExist()
    }
}

private class DetailFakeRepository(
    private val tags: List<io.xiuusi.heimanmanga.data.model.Tag>,
) : MangaRepository {
    private val manga = Manga(
        id = "detail",
        title = "详情漫画",
        author = "作者",
        description = "详情简介",
        chapters = listOf(Chapter(id = "c1", title = "第一章", number = 1)),
        tags = tags,
    )

    override suspend fun getMangaPage(page: Int, limit: Int) = MangaPage()
    override suspend fun search(query: String, page: Int, limit: Int, type: SearchType) = MangaPage()
    override suspend fun getManga(id: String): Manga = manga
    override suspend fun getCarousel(page: Int, limit: Int) = CarouselPage()
    override suspend fun getChapterFiles(mangaId: String, chapterId: String) = listOf("1.jpg", "2.jpg")
}
