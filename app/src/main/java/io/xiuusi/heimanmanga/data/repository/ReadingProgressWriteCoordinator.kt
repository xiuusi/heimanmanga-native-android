package io.xiuusi.heimanmanga.data.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class ReadingProgressWriteToken internal constructor(
    internal val mangaId: String,
    internal val mangaGeneration: Long,
    internal val globalGeneration: Long,
)

class ReadingProgressWriteCoordinator {
    private val mutex = Mutex()
    private val globalGeneration = AtomicLong(0)
    private val mangaGenerations = ConcurrentHashMap<String, Long>()

    fun snapshot(mangaId: String): ReadingProgressWriteToken = ReadingProgressWriteToken(
        mangaId = mangaId,
        mangaGeneration = mangaGenerations[mangaId] ?: 0L,
        globalGeneration = globalGeneration.get(),
    )

    suspend fun <T> read(block: suspend () -> T): T = mutex.withLock { block() }

    suspend fun <T> write(token: ReadingProgressWriteToken, block: suspend () -> T): T? =
        mutex.withLock {
            val currentMangaGeneration = mangaGenerations[token.mangaId] ?: 0L
            if (token.mangaGeneration != currentMangaGeneration ||
                token.globalGeneration != globalGeneration.get()
            ) {
                null
            } else {
                block()
            }
        }

    suspend fun <T> invalidateAndWrite(mangaId: String?, block: suspend () -> T): T =
        mutex.withLock {
            if (mangaId == null) {
                globalGeneration.incrementAndGet()
                mangaGenerations.clear()
            } else {
                mangaGenerations.merge(mangaId, 1L, Long::plus)
            }
            block()
        }
}
