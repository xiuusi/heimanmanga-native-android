package io.xiuusi.heimanmanga.data.local

import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga

data class ReadingPosition(
    val mangaId: String,
    val chapterId: String,
    val page: Int,
)

data class ChapterReadingProgress(
    val mangaId: String,
    val chapterId: String,
    val chapterTitle: String,
    val chapterNumber: Int,
    val currentPage: Int,
    val totalPages: Int,
    val readingPercentage: Double,
    val isMarkedAsRead: Boolean,
    val lastReadTime: Long,
    val readingDuration: Int,
)

interface ReadingProgressStore {
    suspend fun load(mangaId: String): ReadingPosition?
    suspend fun loadChapter(mangaId: String, chapterId: String): ChapterReadingProgress?
    suspend fun loadForChapters(mangaId: String, chapterIds: List<String>): Map<String, ChapterReadingProgress>
    suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int)
    suspend fun markChapterAsRead(mangaId: String, chapterId: String, isRead: Boolean)
    suspend fun updateReadingDuration(chapterId: String, durationSeconds: Int)
    suspend fun deleteMangaProgress(mangaId: String)
    suspend fun clearAll()
}

open class InMemoryReadingProgressStore : ReadingProgressStore {
    private val chapters = mutableMapOf<String, ChapterReadingProgress>()

    open override suspend fun load(mangaId: String): ReadingPosition? = chapters.values
        .filter { it.mangaId == mangaId }
        .sortedWith(
            compareByDescending<ChapterReadingProgress> { it.lastReadTime }
                .thenByDescending { it.chapterNumber }
                .thenByDescending { it.chapterId },
        )
        .firstOrNull()
        ?.let { ReadingPosition(it.mangaId, it.chapterId, it.currentPage) }

    open override suspend fun loadChapter(mangaId: String, chapterId: String): ChapterReadingProgress? =
        chapters[chapterId]?.takeIf { it.mangaId == mangaId }

    open override suspend fun loadForChapters(
        mangaId: String,
        chapterIds: List<String>,
    ): Map<String, ChapterReadingProgress> = chapterIds.mapNotNull { chapterId ->
        loadChapter(mangaId, chapterId)?.let { chapterId to it }
    }.toMap()

    open override suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(0)
        val safePage = if (safeTotal > 0) page.coerceIn(0, safeTotal - 1) else page.coerceAtLeast(0)
        val previous = chapters[chapter.id]
        chapters[chapter.id] = ChapterReadingProgress(
            mangaId = manga.id,
            chapterId = chapter.id,
            chapterTitle = chapter.title,
            chapterNumber = chapter.number,
            currentPage = safePage,
            totalPages = safeTotal,
            readingPercentage = if (safeTotal == 0) 0.0 else (safePage + 1).toDouble() / safeTotal,
            isMarkedAsRead = previous?.isMarkedAsRead ?: false,
            lastReadTime = System.currentTimeMillis(),
            readingDuration = previous?.readingDuration ?: 0,
        )
    }

    open override suspend fun markChapterAsRead(mangaId: String, chapterId: String, isRead: Boolean) {
        val current = chapters[chapterId]
        if (current == null && !isRead) return
        chapters[chapterId] = if (current == null) {
            ChapterReadingProgress(
                mangaId = mangaId,
                chapterId = chapterId,
                chapterTitle = "",
                chapterNumber = 0,
                currentPage = 0,
                totalPages = 0,
                readingPercentage = 0.0,
                isMarkedAsRead = true,
                lastReadTime = System.currentTimeMillis(),
                readingDuration = 0,
            )
        } else {
            current.copy(isMarkedAsRead = isRead, lastReadTime = System.currentTimeMillis())
        }
    }

    open override suspend fun updateReadingDuration(chapterId: String, durationSeconds: Int) {
        val current = chapters[chapterId] ?: return
        chapters[chapterId] = current.copy(readingDuration = durationSeconds.coerceAtLeast(0))
    }

    open override suspend fun deleteMangaProgress(mangaId: String) {
        chapters.values.removeAll { it.mangaId == mangaId }
    }

    open override suspend fun clearAll() {
        chapters.clear()
    }
}
