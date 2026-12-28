package io.xiuusi.heimanmanga.ui.history

import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class HistoryDayGroup(val label: String) {
    TODAY("今天"),
    YESTERDAY("昨天"),
    RECENT_7_DAYS("近 7 天"),
    EARLIER("更早"),
}

data class HistoryDayBucket<T>(
    val group: HistoryDayGroup,
    val items: List<T>,
)

fun historyDayGroupOf(
    nowMillis: Long,
    timeMillis: Long,
    zone: TimeZone = TimeZone.getDefault(),
): HistoryDayGroup {
    val difference = localDayNumber(nowMillis, zone) - localDayNumber(timeMillis, zone)
    return when {
        difference <= 0L -> HistoryDayGroup.TODAY
        difference == 1L -> HistoryDayGroup.YESTERDAY
        difference < 7L -> HistoryDayGroup.RECENT_7_DAYS
        else -> HistoryDayGroup.EARLIER
    }
}

fun <T> groupHistoryByDay(
    items: List<T>,
    timeOf: (T) -> Long,
    nowMillis: Long,
    zone: TimeZone = TimeZone.getDefault(),
): List<HistoryDayBucket<T>> {
    val grouped = items.groupBy { historyDayGroupOf(nowMillis, timeOf(it), zone) }
    return HistoryDayGroup.entries.mapNotNull { group ->
        grouped[group]?.takeIf { it.isNotEmpty() }?.let { HistoryDayBucket(group, it) }
    }
}

fun formatHistoryTime(
    nowMillis: Long,
    timeMillis: Long,
    zone: TimeZone = TimeZone.getDefault(),
): String {
    val time = Calendar.getInstance(zone).apply { this.timeInMillis = timeMillis }
    return when (historyDayGroupOf(nowMillis, timeMillis, zone)) {
        HistoryDayGroup.TODAY -> "%02d:%02d".format(time[Calendar.HOUR_OF_DAY], time[Calendar.MINUTE])
        HistoryDayGroup.YESTERDAY -> "昨天"
        HistoryDayGroup.RECENT_7_DAYS -> {
            val days = localDayNumber(nowMillis, zone) - localDayNumber(timeMillis, zone)
            "$days 天前"
        }
        HistoryDayGroup.EARLIER -> {
            val now = Calendar.getInstance(zone).apply { this.timeInMillis = nowMillis }
            val prefix = if (time[Calendar.YEAR] == now[Calendar.YEAR]) {
                ""
            } else {
                "${time[Calendar.YEAR]}年"
            }
            "$prefix${time[Calendar.MONTH] + 1}月${time[Calendar.DAY_OF_MONTH]}日"
        }
    }
}

fun formatChapterLabel(chapterNumber: Int, chapterTitle: String): String {
    val title = chapterTitle.trim()
    val numberLabel = if (chapterNumber > 0) "第${chapterNumber}章" else ""
    if (title.isEmpty()) return numberLabel.ifEmpty { "未知章节" }
    if (numberLabel.isEmpty() || title.startsWith(numberLabel) || chapterPrefix.containsMatchIn(title)) {
        return title
    }
    return "$numberLabel·$title"
}

private val chapterPrefix = Regex("^第\\s*\\d+\\s*[章话回]")
private val utc = TimeZone.getTimeZone("UTC")

private fun localDayNumber(epochMillis: Long, zone: TimeZone): Long {
    val local = Calendar.getInstance(zone).apply { timeInMillis = epochMillis }
    val utcDay = Calendar.getInstance(utc).apply {
        clear()
        set(local[Calendar.YEAR], local[Calendar.MONTH], local[Calendar.DAY_OF_MONTH])
    }
    return Math.floorDiv(utcDay.timeInMillis, TimeUnit.DAYS.toMillis(1))
}
