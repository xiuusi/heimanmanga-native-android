package io.xiuusi.heimanmanga.data.repository

import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.model.ReadingStats

interface ReadingHistoryRepository {
    suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryEntry>
    suspend fun getHistoryCount(): Int
    suspend fun getReadingStats(): ReadingStats
    suspend fun deleteMangaProgress(mangaId: String)
    suspend fun clearAll()
}
