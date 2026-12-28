package io.xiuusi.heimanmanga.data.local

internal data class FlutterLegacyData(
    val favorites: List<FavoriteEntity> = emptyList(),
    val manga: List<MangaProgressEntity> = emptyList(),
    val chapters: List<ChapterProgressEntity> = emptyList(),
)

internal interface FlutterLegacyDataSource {
    suspend fun readDatabaseSnapshot(): FlutterLegacyData?
}
