package io.xiuusi.heimanmanga.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val mangaId: String,
    val title: String,
    val author: String,
    val coverPath: String?,
    val createdAt: Long,
)

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(favorite: FavoriteEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE mangaId = :mangaId)")
    suspend fun isFavorite(mangaId: String): Boolean

    @Query("SELECT * FROM favorites ORDER BY createdAt DESC, mangaId DESC LIMIT :limit OFFSET :offset")
    suspend fun getPage(limit: Int, offset: Int): List<FavoriteEntity>

    @Query("SELECT COUNT(*) FROM favorites")
    suspend fun count(): Int

    @Query("DELETE FROM favorites WHERE mangaId = :mangaId")
    suspend fun delete(mangaId: String): Int
}

@Database(
    entities = [FavoriteEntity::class, MangaProgressEntity::class, ChapterProgressEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class HeimanDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun readingProgressDao(): ReadingProgressDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `manga_progresses` (" +
                        "`mangaId` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, " +
                        "`coverPath` TEXT, `lastReadTime` INTEGER NOT NULL, PRIMARY KEY(`mangaId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chapter_progresses` (" +
                        "`chapterId` TEXT NOT NULL, `mangaId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`number` INTEGER NOT NULL, `currentPage` INTEGER NOT NULL, " +
                        "`totalPages` INTEGER NOT NULL, `readingPercentage` REAL NOT NULL, " +
                        "`isMarkedAsRead` INTEGER NOT NULL DEFAULT 0, " +
                        "`lastReadTime` INTEGER NOT NULL, " +
                        "`readingDuration` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`chapterId`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chapter_progresses_mangaId` " +
                        "ON `chapter_progresses` (`mangaId`)",
                )
            }
        }

        fun create(context: Context): HeimanDatabase = Room.databaseBuilder(
            context.applicationContext,
            HeimanDatabase::class.java,
            "heiman_native.db",
        ).addMigrations(MIGRATION_1_2).build()
    }
}
