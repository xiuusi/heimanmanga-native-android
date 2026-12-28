package io.xiuusi.heimanmanga.data.model

import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress

data class ReadingHistoryEntry(
    val mangaId: String,
    val title: String,
    val author: String,
    val coverPath: String?,
    val chapter: ChapterReadingProgress,
) {
    val lastReadTime: Long get() = chapter.lastReadTime
}

data class ReadingStats(
    val totalManga: Int = 0,
    val totalPagesReached: Long = 0L,
    val averageProgress: Double = 0.0,
)
