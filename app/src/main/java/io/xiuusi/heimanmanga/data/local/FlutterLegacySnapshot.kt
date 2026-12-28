package io.xiuusi.heimanmanga.data.local

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LEGACY_DATABASE_NAME = "reading_progress.db"

internal class AndroidFlutterLegacyDataSource(
    context: Context,
    private val sourceDatabase: File = File(
        context.applicationInfo.dataDir,
        "app_flutter/$LEGACY_DATABASE_NAME",
    ),
    private val snapshotDirectory: File = File(
        context.cacheDir,
        "flutter_legacy_import_snapshot",
    ),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FlutterLegacyDataSource {
    override suspend fun readDatabaseSnapshot(): FlutterLegacyData? = withContext(ioDispatcher) {
        if (!sourceDatabase.isFile) {
            if (sidecar("-wal").exists() || sidecar("-shm").exists()) {
                throw IOException("Flutter legacy database is missing but its WAL files exist")
            }
            return@withContext null
        }
        if (snapshotDirectory.exists() && !snapshotDirectory.deleteRecursively()) {
            throw IOException("Unable to clear old Flutter import snapshot")
        }
        if (!snapshotDirectory.mkdirs()) {
            throw IOException("Unable to create Flutter import snapshot directory")
        }

        try {
            val snapshot = File(snapshotDirectory, LEGACY_DATABASE_NAME)
            copyFile(sourceDatabase, snapshot)
            copySidecarIfPresent("-wal", snapshot)
            copySidecarIfPresent("-shm", snapshot)
            readValidatedSnapshot(snapshot)
        } finally {
            snapshotDirectory.deleteRecursively()
        }
    }

    private fun sidecar(suffix: String) = File(sourceDatabase.absolutePath + suffix)

    private fun copySidecarIfPresent(suffix: String, snapshot: File) {
        val source = sidecar(suffix)
        if (source.isFile) copyFile(source, File(snapshot.absolutePath + suffix))
    }

    private fun copyFile(source: File, destination: File) {
        source.inputStream().use { input ->
            FileOutputStream(destination).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
    }
}

private fun readValidatedSnapshot(snapshot: File): FlutterLegacyData {
    val database = SQLiteDatabase.openDatabase(
        snapshot.absolutePath,
        null,
        SQLiteDatabase.OPEN_READWRITE,
    )
    return database.use { db ->
        db.execSQL("PRAGMA query_only = ON")
        check(db.singleString("PRAGMA integrity_check") == "ok") {
            "Flutter legacy database failed its integrity check"
        }
        val schemaVersion = db.singleLong("PRAGMA user_version").toInt()
        require(schemaVersion in 1..3) {
            "Unsupported Flutter legacy schema version: $schemaVersion"
        }
        validateSchema(db, schemaVersion)

        val manga = db.queryRows("SELECT * FROM manga_progresses ORDER BY id") { cursor ->
            MangaProgressEntity(
                mangaId = cursor.requiredString("manga_id"),
                title = cursor.requiredString("title"),
                author = cursor.requiredString("author"),
                coverPath = cursor.nullableString("cover_path"),
                lastReadTime = cursor.legacyTimeMillis("last_read_time"),
            )
        }
        val chapters = db.queryRows("SELECT * FROM chapter_progresses ORDER BY id") { cursor ->
            val currentPage = cursor.requiredInt("current_page")
            val totalPages = cursor.requiredInt("total_pages")
            val readingDuration = cursor.optionalInt("reading_duration") ?: 0
            val percentage = cursor.requiredDouble("reading_percentage")
            require(currentPage >= 0 && totalPages >= 0 && readingDuration >= 0 && percentage.isFinite()) {
                "Invalid chapter progress in Flutter legacy database"
            }
            ChapterProgressEntity(
                chapterId = cursor.requiredString("chapter_id"),
                mangaId = cursor.requiredString("manga_id"),
                title = cursor.requiredString("title"),
                number = cursor.requiredInt("number"),
                currentPage = currentPage,
                totalPages = totalPages,
                readingPercentage = percentage,
                isMarkedAsRead = cursor.requiredLong("is_marked_as_read") != 0L,
                lastReadTime = cursor.legacyTimeMillis("last_read_time"),
                readingDuration = readingDuration,
            )
        }
        val favorites = if (db.hasTable("favorites")) {
            db.queryRows("SELECT * FROM favorites ORDER BY id") { cursor ->
                FavoriteEntity(
                    mangaId = cursor.requiredString("manga_id"),
                    title = cursor.requiredString("title"),
                    author = cursor.requiredString("author"),
                    coverPath = cursor.nullableString("cover_path"),
                    createdAt = cursor.legacyTimeMillis("created_at"),
                )
            }
        } else {
            emptyList()
        }
        FlutterLegacyData(favorites = favorites, manga = manga, chapters = chapters)
    }
}

private fun validateSchema(database: SQLiteDatabase, schemaVersion: Int) {
    database.requireColumns(
        "manga_progresses",
        setOf("id", "manga_id", "title", "author", "cover_path", "last_read_time"),
    )
    database.requireColumns(
        "chapter_progresses",
        buildSet {
            addAll(
                listOf(
                    "id",
                    "chapter_id",
                    "manga_id",
                    "title",
                    "number",
                    "current_page",
                    "total_pages",
                    "reading_percentage",
                    "is_marked_as_read",
                    "last_read_time",
                ),
            )
            if (schemaVersion >= 2) add("reading_duration")
        },
    )
    if (schemaVersion >= 3 || database.hasTable("favorites")) {
        database.requireColumns(
            "favorites",
            setOf("id", "manga_id", "title", "author", "cover_path", "created_at"),
        )
    }
}

private fun SQLiteDatabase.requireColumns(table: String, required: Set<String>) {
    require(hasTable(table)) { "Flutter legacy table is missing: $table" }
    val columns = mutableSetOf<String>()
    rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
        val nameIndex = cursor.getColumnIndexOrThrow("name")
        while (cursor.moveToNext()) columns += cursor.getString(nameIndex)
    }
    val missing = required - columns
    require(missing.isEmpty()) { "Flutter legacy table $table is missing columns: $missing" }
}

private fun SQLiteDatabase.hasTable(table: String): Boolean =
    rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(table)).use {
        it.moveToFirst()
    }

private fun SQLiteDatabase.singleString(sql: String): String = rawQuery(sql, null).use { cursor ->
    check(cursor.moveToFirst()) { "SQLite pragma returned no value: $sql" }
    cursor.getString(0)
}

private fun SQLiteDatabase.singleLong(sql: String): Long = rawQuery(sql, null).use { cursor ->
    check(cursor.moveToFirst()) { "SQLite pragma returned no value: $sql" }
    cursor.getLong(0)
}

private fun <T> SQLiteDatabase.queryRows(sql: String, transform: (Cursor) -> T): List<T> =
    rawQuery(sql, null).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(transform(cursor))
        }
    }

private fun Cursor.requiredString(column: String): String {
    val index = getColumnIndexOrThrow(column)
    require(!isNull(index)) { "Unexpected NULL in Flutter legacy column: $column" }
    return getString(index)
}

private fun Cursor.nullableString(column: String): String? {
    val index = getColumnIndexOrThrow(column)
    return if (isNull(index)) null else getString(index)
}

private fun Cursor.requiredLong(column: String): Long {
    val index = getColumnIndexOrThrow(column)
    require(!isNull(index)) { "Unexpected NULL in Flutter legacy column: $column" }
    return getLong(index)
}

private fun Cursor.requiredInt(column: String): Int = Math.toIntExact(requiredLong(column))

private fun Cursor.optionalInt(column: String): Int? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return Math.toIntExact(getLong(index))
}

private fun Cursor.requiredDouble(column: String): Double {
    val index = getColumnIndexOrThrow(column)
    require(!isNull(index)) { "Unexpected NULL in Flutter legacy column: $column" }
    return getDouble(index)
}

private fun Cursor.legacyTimeMillis(column: String): Long =
    Math.multiplyExact(requiredLong(column), 1_000L)
