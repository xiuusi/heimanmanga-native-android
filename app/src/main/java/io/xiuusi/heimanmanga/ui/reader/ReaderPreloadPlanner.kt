package io.xiuusi.heimanmanga.ui.reader

import kotlin.math.abs

data class ReaderImageSize(val widthPx: Int, val heightPx: Int)

data class ReaderPreloadTaskKey(
    val mangaId: String,
    val chapterId: String,
    val pageIndex: Int,
    val size: ReaderImageSize,
)

enum class ReaderChapterRole { CURRENT, NEXT }

data class ReaderPreloadTask(
    val key: ReaderPreloadTaskKey,
    val url: String,
    val role: ReaderChapterRole,
)

object ReaderPreloadPlanner {
    const val PAGE_RANGE = 5
    const val NEXT_CHAPTER_THRESHOLD = 3
    const val NEXT_CHAPTER_IMAGE_COUNT = 3
    const val WINDOW_DEBOUNCE_MS = 120L
    const val NEXT_CHAPTER_DEBOUNCE_MS = 500L

    fun plan(
        mangaId: String,
        currentChapterId: String,
        currentUrls: List<String>,
        currentPage: Int,
        size: ReaderImageSize,
        nextChapterId: String? = null,
        nextChapterUrls: List<String> = emptyList(),
    ): List<ReaderPreloadTask> {
        val current = pages(currentPage, currentUrls.size).map { page ->
            ReaderPreloadTask(
                key = ReaderPreloadTaskKey(mangaId, currentChapterId, page, size),
                url = currentUrls[page],
                role = ReaderChapterRole.CURRENT,
            )
        }
        val next = if (nextChapterId == null) emptyList() else {
            nextChapterUrls.take(NEXT_CHAPTER_IMAGE_COUNT).mapIndexed { page, url ->
                ReaderPreloadTask(
                    key = ReaderPreloadTaskKey(mangaId, nextChapterId, page, size),
                    url = url,
                    role = ReaderChapterRole.NEXT,
                )
            }
        }
        return current + next
    }

    fun pages(currentPage: Int, imageCount: Int, range: Int = PAGE_RANGE): List<Int> {
        if (imageCount <= 0) return emptyList()
        val lastPage = imageCount - 1
        val anchor = currentPage.coerceIn(0, lastPage)
        val start = (anchor - range).coerceAtLeast(0)
        val end = (anchor + range).coerceAtMost(lastPage)
        return (start..end).sortedWith(
            compareBy<Int> { abs(it - currentPage) }
                .thenBy { it < currentPage }
                .thenBy { it },
        )
    }

    fun shouldPreloadNextChapter(currentPage: Int, imageCount: Int): Boolean =
        imageCount > 0 && currentPage >= (imageCount - NEXT_CHAPTER_THRESHOLD).coerceAtLeast(0)
}
