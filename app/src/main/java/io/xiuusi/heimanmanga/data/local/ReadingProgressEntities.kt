package io.xiuusi.heimanmanga.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "manga_progresses")
data class MangaProgressEntity(
    @PrimaryKey val mangaId: String,
    val title: String,
    val author: String,
    val coverPath: String?,
    val lastReadTime: Long,
)

@Entity(
    tableName = "chapter_progresses",
    indices = [Index("mangaId")],
)
data class ChapterProgressEntity(
    @PrimaryKey val chapterId: String,
    val mangaId: String,
    val title: String,
    val number: Int,
    val currentPage: Int,
    val totalPages: Int,
    val readingPercentage: Double,
    @ColumnInfo(defaultValue = "0") val isMarkedAsRead: Boolean = false,
    val lastReadTime: Long,
    @ColumnInfo(defaultValue = "0") val readingDuration: Int = 0,
)
