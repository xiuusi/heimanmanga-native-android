package io.xiuusi.heimanmanga.ui.reader

internal data class ReadingDurationWrite(
    val chapterId: String,
    val totalSeconds: Int,
    val claimedSeconds: Int,
)

internal class ReadingDurationTracker(
    val chapterId: String,
    initialSeconds: Int,
) {
    private var persistedSeconds = initialSeconds.coerceAtLeast(0)
    private var pendingMillis = 0L
    private var resumedAtMs: Long? = null
    private var writeInFlight = false

    @Synchronized
    fun resume(nowMs: Long) {
        if (resumedAtMs == null) resumedAtMs = nowMs
    }

    @Synchronized
    fun pause(nowMs: () -> Long) {
        if (resumedAtMs == null) return
        accrue(nowMs())
        resumedAtMs = null
    }

    @Synchronized
    fun claimWrite(nowMs: () -> Long): ReadingDurationWrite? {
        if (resumedAtMs == null && pendingMillis < 1_000L) return null
        accrue(nowMs())
        if (writeInFlight) return null
        val seconds = pendingMillis / 1_000L
        if (seconds <= 0L) return null
        val claimedSeconds = seconds.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        pendingMillis -= claimedSeconds * 1_000L
        writeInFlight = true
        return ReadingDurationWrite(
            chapterId = chapterId,
            totalSeconds = (persistedSeconds.toLong() + claimedSeconds)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt(),
            claimedSeconds = claimedSeconds,
        )
    }

    @Synchronized
    fun completeWrite(write: ReadingDurationWrite, success: Boolean) {
        writeInFlight = false
        if (success) {
            persistedSeconds = maxOf(persistedSeconds, write.totalSeconds)
        } else {
            pendingMillis = (pendingMillis + write.claimedSeconds * 1_000L)
                .coerceAtMost(Long.MAX_VALUE / 2L)
        }
    }

    private fun accrue(nowMs: Long) {
        val startedAt = resumedAtMs ?: return
        pendingMillis = (pendingMillis + (nowMs - startedAt).coerceAtLeast(0L))
            .coerceAtMost(Long.MAX_VALUE / 2L)
        resumedAtMs = nowMs
    }
}
