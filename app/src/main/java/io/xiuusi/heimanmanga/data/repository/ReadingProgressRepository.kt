package io.xiuusi.heimanmanga.data.repository

import android.content.Context
import androidx.room.withTransaction
import io.xiuusi.heimanmanga.data.local.ChapterProgressEntity
import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.local.HeimanDatabase
import io.xiuusi.heimanmanga.data.local.MangaProgressEntity
import io.xiuusi.heimanmanga.data.local.ReadingPosition
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.model.ReadingStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class RoomReadingProgressRepository(
    context: Context,
    private val database: HeimanDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReadingProgressStore, ReadingHistoryRepository {
    private val dao = database.readingProgressDao()
    private val preferences = context.applicationContext.getSharedPreferences(
        LEGACY_PREFERENCES,
        Context.MODE_PRIVATE,
    )
    private val migrationMutex = Mutex()
    @Volatile private var legacyMigrated = false

    suspend fun ensureLegacyMigrated() = migrateLegacy()

    override suspend fun load(mangaId: String): ReadingPosition? {
        migrateLegacy()
        return dao.getLatest(mangaId)?.toReadingPosition()
    }

    override suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryEntry> {
        migrateLegacy()
        return dao.getHistoryPage(offset, limit).map { row ->
            ReadingHistoryEntry(
                mangaId = row.mangaId,
                title = row.title,
                author = row.author,
                coverPath = row.coverPath,
                chapter = ChapterReadingProgress(
                    mangaId = row.mangaId,
                    chapterId = row.chapterId,
                    chapterTitle = row.chapterTitle,
                    chapterNumber = row.chapterNumber,
                    currentPage = row.currentPage,
                    totalPages = row.totalPages,
                    readingPercentage = row.readingPercentage,
                    isMarkedAsRead = row.isMarkedAsRead,
                    lastReadTime = row.lastReadTime,
                    readingDuration = row.readingDuration,
                ),
            )
        }
    }

    override suspend fun getHistoryCount(): Int {
        migrateLegacy()
        return dao.getHistoryCount()
    }

    override suspend fun getReadingStats(): ReadingStats {
        migrateLegacy()
        val stats = dao.getReadingStats()
        return ReadingStats(
            totalManga = stats.totalManga,
            totalPagesReached = stats.totalPagesReached,
            averageProgress = stats.averageProgress,
        )
    }

    override suspend fun loadChapter(mangaId: String, chapterId: String): ChapterReadingProgress? {
        migrateLegacy()
        return dao.getChapter(mangaId, chapterId)?.toReadingProgress()
    }

    override suspend fun loadForChapters(
        mangaId: String,
        chapterIds: List<String>,
    ): Map<String, ChapterReadingProgress> {
        migrateLegacy()
        if (chapterIds.isEmpty()) return emptyMap()
        return dao.getChapters(mangaId, chapterIds).associate { entity ->
            entity.chapterId to entity.toReadingProgress()
        }
    }

    override suspend fun save(manga: Manga, chapter: Chapter, page: Int, totalPages: Int) {
        migrateLegacy()
        val timestamp = clock()
        val safeTotalPages = totalPages.coerceAtLeast(0)
        val safePage = if (safeTotalPages > 0) {
            page.coerceIn(0, safeTotalPages - 1)
        } else {
            page.coerceAtLeast(0)
        }
        val percentage = if (safeTotalPages == 0) {
            0.0
        } else {
            (safePage + 1).toDouble() / safeTotalPages.toDouble()
        }
        dao.saveProgress(
            manga = MangaProgressEntity(
                mangaId = manga.id,
                title = manga.title,
                author = manga.author,
                coverPath = manga.coverPath.takeIf { it.isNotBlank() },
                lastReadTime = timestamp,
            ),
            chapter = ChapterProgressEntity(
                chapterId = chapter.id,
                mangaId = manga.id,
                title = chapter.title,
                number = chapter.number,
                currentPage = safePage,
                totalPages = safeTotalPages,
                readingPercentage = percentage,
                lastReadTime = timestamp,
            ),
        )
    }

    override suspend fun markChapterAsRead(mangaId: String, chapterId: String, isRead: Boolean) {
        migrateLegacy()
        val timestamp = clock()
        dao.markChapterAsRead(
            manga = MangaProgressEntity(
                mangaId = mangaId,
                title = "",
                author = "",
                coverPath = null,
                lastReadTime = timestamp,
            ),
            chapter = ChapterProgressEntity(
                chapterId = chapterId,
                mangaId = mangaId,
                title = "",
                number = 0,
                currentPage = 0,
                totalPages = 0,
                readingPercentage = 0.0,
                isMarkedAsRead = true,
                lastReadTime = timestamp,
            ),
            isRead = isRead,
        )
    }

    override suspend fun updateReadingDuration(chapterId: String, durationSeconds: Int) {
        migrateLegacy()
        dao.updateReadingDuration(chapterId, durationSeconds.coerceAtLeast(0).toLong())
    }

    override suspend fun deleteMangaProgress(mangaId: String) {
        migrateLegacy()
        dao.deleteMangaProgress(mangaId)
    }

    override suspend fun clearAll() {
        migrateLegacy()
        dao.clearAll()
    }

    suspend fun migrateLegacy() {
        if (legacyMigrated || preferences.getBoolean(KEY_LEGACY_MIGRATED, false)) {
            legacyMigrated = true
            return
        }
        migrationMutex.withLock {
            if (legacyMigrated || preferences.getBoolean(KEY_LEGACY_MIGRATED, false)) {
                legacyMigrated = true
                return
            }
            withContext(Dispatchers.IO) {
                val timestamp = clock()
                val preferenceSnapshot = preferences.all
                val legacyPositions = preferenceSnapshot.mapNotNull { (key, value) ->
                    val chapterId = value as? String ?: return@mapNotNull null
                    if (!key.endsWith(CHAPTER_SUFFIX)) return@mapNotNull null
                    val mangaId = key.removeSuffix(CHAPTER_SUFFIX)
                    if (mangaId.isBlank()) return@mapNotNull null
                    val page = (preferenceSnapshot["$mangaId$PAGE_SUFFIX"] as? Int) ?: 0
                    LegacyPosition(mangaId, chapterId, page.coerceAtLeast(0))
                }
                database.withTransaction {
                    legacyPositions.forEach { position ->
                        dao.insertMangaIfAbsent(
                            MangaProgressEntity(
                                mangaId = position.mangaId,
                                title = "",
                                author = "",
                                coverPath = null,
                                lastReadTime = timestamp,
                            ),
                        )
                        dao.insertChapterIfAbsent(
                            ChapterProgressEntity(
                                chapterId = position.chapterId,
                                mangaId = position.mangaId,
                                title = "",
                                number = 0,
                                currentPage = position.page,
                                totalPages = 0,
                                readingPercentage = 0.0,
                                lastReadTime = timestamp,
                            ),
                        )
                    }
                }
                check(preferences.edit().putBoolean(KEY_LEGACY_MIGRATED, true).commit()) {
                    "Unable to mark reading progress migration as complete"
                }
                legacyMigrated = true
            }
        }
    }

    private data class LegacyPosition(
        val mangaId: String,
        val chapterId: String,
        val page: Int,
    )

    private companion object {
        const val LEGACY_PREFERENCES = "native_reading_progress"
        const val KEY_LEGACY_MIGRATED = "room_migration_complete"
        const val CHAPTER_SUFFIX = ":chapter"
        const val PAGE_SUFFIX = ":page"
    }
}

private fun ChapterProgressEntity.toReadingPosition() = ReadingPosition(
    mangaId = mangaId,
    chapterId = chapterId,
    page = currentPage,
)

private fun ChapterProgressEntity.toReadingProgress() = ChapterReadingProgress(
    mangaId = mangaId,
    chapterId = chapterId,
    chapterTitle = title,
    chapterNumber = number,
    currentPage = currentPage,
    totalPages = totalPages,
    readingPercentage = readingPercentage,
    isMarkedAsRead = isMarkedAsRead,
    lastReadTime = lastReadTime,
    readingDuration = readingDuration,
)
