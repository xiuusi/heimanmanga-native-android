package io.xiuusi.heimanmanga.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

data class ReadingHistoryRow(
    val mangaId: String,
    val title: String,
    val author: String,
    val coverPath: String?,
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

data class ReadingStatsRow(
    val totalManga: Int,
    val totalPagesReached: Long,
    val averageProgress: Double,
)

@Dao
interface ReadingProgressDao {
    @Query(
        "SELECT * FROM chapter_progresses WHERE mangaId = :mangaId " +
            "ORDER BY lastReadTime DESC, number DESC, chapterId DESC LIMIT 1",
    )
    suspend fun getLatest(mangaId: String): ChapterProgressEntity?

    @Query("SELECT * FROM chapter_progresses WHERE mangaId = :mangaId AND chapterId = :chapterId")
    suspend fun getChapter(mangaId: String, chapterId: String): ChapterProgressEntity?

    @Query("SELECT * FROM chapter_progresses WHERE mangaId = :mangaId AND chapterId IN (:chapterIds)")
    suspend fun getChapters(mangaId: String, chapterIds: List<String>): List<ChapterProgressEntity>

    @Query(
        "SELECT chapter.mangaId AS mangaId, " +
            "COALESCE(manga.title, '') AS title, COALESCE(manga.author, '') AS author, " +
            "manga.coverPath AS coverPath, chapter.chapterId AS chapterId, " +
            "chapter.title AS chapterTitle, chapter.number AS chapterNumber, " +
            "chapter.currentPage AS currentPage, chapter.totalPages AS totalPages, " +
            "chapter.readingPercentage AS readingPercentage, " +
            "chapter.isMarkedAsRead AS isMarkedAsRead, chapter.lastReadTime AS lastReadTime, " +
            "chapter.readingDuration AS readingDuration " +
            "FROM chapter_progresses AS chapter " +
            "LEFT JOIN manga_progresses AS manga ON manga.mangaId = chapter.mangaId " +
            "WHERE chapter.chapterId = (" +
            "SELECT candidate.chapterId FROM chapter_progresses AS candidate " +
            "WHERE candidate.mangaId = chapter.mangaId " +
            "ORDER BY candidate.lastReadTime DESC, candidate.number DESC, candidate.chapterId DESC " +
            "LIMIT 1) " +
            "ORDER BY chapter.lastReadTime DESC, chapter.number DESC, chapter.chapterId DESC " +
            "LIMIT :limit OFFSET :offset",
    )
    suspend fun getHistoryPage(offset: Int, limit: Int): List<ReadingHistoryRow>

    @Query("SELECT COUNT(DISTINCT mangaId) FROM chapter_progresses")
    suspend fun getHistoryCount(): Int

    @Query(
        "SELECT COUNT(DISTINCT mangaId) AS totalManga, " +
            "COALESCE(SUM(currentPage + 1), 0) AS totalPagesReached, " +
            "COALESCE(AVG(readingPercentage), 0.0) AS averageProgress " +
            "FROM chapter_progresses",
    )
    suspend fun getReadingStats(): ReadingStatsRow

    @Query("SELECT * FROM manga_progresses WHERE mangaId = :mangaId")
    suspend fun getManga(mangaId: String): MangaProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManga(manga: MangaProgressEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMangaIfAbsent(manga: MangaProgressEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChapterIfAbsent(chapter: ChapterProgressEntity): Long

    @Query(
        "UPDATE chapter_progresses SET title = :title, number = :number, " +
            "currentPage = :currentPage, totalPages = :totalPages, " +
            "readingPercentage = :readingPercentage, lastReadTime = :lastReadTime " +
            "WHERE chapterId = :chapterId",
    )
    suspend fun updateChapterProgress(
        chapterId: String,
        title: String,
        number: Int,
        currentPage: Int,
        totalPages: Int,
        readingPercentage: Double,
        lastReadTime: Long,
    )

    @Transaction
    suspend fun saveProgress(manga: MangaProgressEntity, chapter: ChapterProgressEntity) {
        upsertManga(manga)
        val inserted = insertChapterIfAbsent(chapter)
        if (inserted == -1L) {
            updateChapterProgress(
                chapterId = chapter.chapterId,
                title = chapter.title,
                number = chapter.number,
                currentPage = chapter.currentPage,
                totalPages = chapter.totalPages,
                readingPercentage = chapter.readingPercentage,
                lastReadTime = chapter.lastReadTime,
            )
        }
    }

    @Query(
        "UPDATE chapter_progresses SET isMarkedAsRead = :isRead, lastReadTime = :lastReadTime " +
            "WHERE mangaId = :mangaId AND chapterId = :chapterId",
    )
    suspend fun updateReadMark(mangaId: String, chapterId: String, isRead: Boolean, lastReadTime: Long): Int

    @Transaction
    suspend fun markChapterAsRead(
        manga: MangaProgressEntity,
        chapter: ChapterProgressEntity,
        isRead: Boolean,
    ) {
        val updated = updateReadMark(
            mangaId = manga.mangaId,
            chapterId = chapter.chapterId,
            isRead = isRead,
            lastReadTime = chapter.lastReadTime,
        )
        if (updated == 0 && isRead) {
            insertMangaIfAbsent(manga)
            insertChapterIfAbsent(chapter)
        }
    }

    @Query(
        "UPDATE chapter_progresses SET readingDuration = :durationSeconds " +
            "WHERE chapterId = :chapterId",
    )
    suspend fun updateReadingDuration(chapterId: String, durationSeconds: Long): Int

    @Query("DELETE FROM chapter_progresses WHERE mangaId = :mangaId")
    suspend fun deleteChapters(mangaId: String)

    @Query("DELETE FROM manga_progresses WHERE mangaId = :mangaId")
    suspend fun deleteManga(mangaId: String)

    @Transaction
    suspend fun deleteMangaProgress(mangaId: String) {
        deleteChapters(mangaId)
        deleteManga(mangaId)
    }

    @Query("DELETE FROM chapter_progresses")
    suspend fun deleteAllChapters()

    @Query("DELETE FROM manga_progresses")
    suspend fun deleteAllManga()

    @Transaction
    suspend fun clearAll() {
        deleteAllChapters()
        deleteAllManga()
    }
}
