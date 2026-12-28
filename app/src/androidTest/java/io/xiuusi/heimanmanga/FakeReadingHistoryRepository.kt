package io.xiuusi.heimanmanga

import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.model.ReadingStats
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository

class FakeReadingHistoryRepository : ReadingHistoryRepository {
    val items = linkedMapOf<String, ReadingHistoryEntry>()
    var failReads = false
    var failWrites = false
    var deleteCalls = 0
    var clearCalls = 0
    var pageReadCalls = 0

    override suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryEntry> {
        pageReadCalls += 1
        if (failReads) error("read failed")
        return items.values.sortedWith(
            compareByDescending<ReadingHistoryEntry> { it.lastReadTime }
                .thenByDescending { it.chapter.chapterNumber }
                .thenByDescending { it.chapter.chapterId },
        ).drop(offset).take(limit)
    }

    override suspend fun getHistoryCount(): Int {
        if (failReads) error("read failed")
        return items.size
    }

    override suspend fun getReadingStats(): ReadingStats = ReadingStats(totalManga = items.size)

    override suspend fun deleteMangaProgress(mangaId: String) {
        deleteCalls += 1
        if (failWrites) error("write failed")
        items.remove(mangaId)
    }

    override suspend fun clearAll() {
        clearCalls += 1
        if (failWrites) error("write failed")
        items.clear()
    }
}
