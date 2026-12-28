package io.xiuusi.heimanmanga.data.repository

import androidx.room.withTransaction
import io.xiuusi.heimanmanga.data.local.FlutterLegacyData
import io.xiuusi.heimanmanga.data.local.HeimanDatabase

internal data class FlutterLegacyImportCounts(
    val favorites: Int = 0,
    val manga: Int = 0,
    val chapters: Int = 0,
)

internal interface FlutterLegacyImportRepository {
    suspend fun import(data: FlutterLegacyData): FlutterLegacyImportCounts
}

internal class RoomFlutterLegacyImportRepository(
    private val database: HeimanDatabase,
    private val beforeCommit: suspend () -> Unit = {},
) : FlutterLegacyImportRepository {
    override suspend fun import(data: FlutterLegacyData): FlutterLegacyImportCounts =
        database.withTransaction {
            val favoriteDao = database.favoriteDao()
            val progressDao = database.readingProgressDao()
            var favorites = 0
            var manga = 0
            var chapters = 0
            data.favorites.forEach {
                if (favoriteDao.insertIfAbsent(it) != -1L) favorites++
            }
            data.manga.forEach {
                if (progressDao.insertMangaIfAbsent(it) != -1L) manga++
            }
            data.chapters.forEach {
                if (progressDao.insertChapterIfAbsent(it) != -1L) chapters++
            }
            beforeCommit()
            FlutterLegacyImportCounts(favorites, manga, chapters)
        }
}
