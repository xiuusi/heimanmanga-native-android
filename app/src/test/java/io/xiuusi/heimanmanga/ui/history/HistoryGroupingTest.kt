package io.xiuusi.heimanmanga.ui.history

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HistoryGroupingTest {
    private val zone: TimeZone = TimeZone.getTimeZone("America/New_York")

    @Test
    fun naturalDayBoundariesAndFutureTimesUseLocalDates() {
        val now = local(2026, Calendar.OCTOBER, 17, 12, 0)
        val todayEarly = local(2026, Calendar.OCTOBER, 17, 0, 5)
        val yesterdayLate = local(2026, Calendar.OCTOBER, 16, 23, 55)

        assertEquals(HistoryDayGroup.TODAY, historyDayGroupOf(now, todayEarly, zone))
        assertEquals(HistoryDayGroup.YESTERDAY, historyDayGroupOf(now, yesterdayLate, zone))
        assertEquals(
            HistoryDayGroup.TODAY,
            historyDayGroupOf(now, local(2026, Calendar.OCTOBER, 18, 0, 5), zone),
        )
        assertEquals(
            HistoryDayGroup.RECENT_7_DAYS,
            historyDayGroupOf(now, local(2026, Calendar.OCTOBER, 11, 23, 55), zone),
        )
        assertEquals(
            HistoryDayGroup.EARLIER,
            historyDayGroupOf(now, local(2026, Calendar.OCTOBER, 10, 0, 5), zone),
        )
    }

    @Test
    fun daylightSavingTransitionsStillCountNaturalDays() {
        val afterFallBack = local(2026, Calendar.NOVEMBER, 2, 12, 0)
        assertEquals(
            HistoryDayGroup.YESTERDAY,
            historyDayGroupOf(
                afterFallBack,
                local(2026, Calendar.NOVEMBER, 1, 23, 30),
                zone,
            ),
        )
        assertEquals(
            HistoryDayGroup.RECENT_7_DAYS,
            historyDayGroupOf(
                afterFallBack,
                local(2026, Calendar.OCTOBER, 27, 12, 0),
                zone,
            ),
        )
        assertEquals(
            HistoryDayGroup.EARLIER,
            historyDayGroupOf(
                afterFallBack,
                local(2026, Calendar.OCTOBER, 26, 12, 0),
                zone,
            ),
        )

        val afterSpringForward = local(2026, Calendar.MARCH, 9, 12, 0)
        assertEquals(
            HistoryDayGroup.YESTERDAY,
            historyDayGroupOf(
                afterSpringForward,
                local(2026, Calendar.MARCH, 8, 23, 30),
                zone,
            ),
        )
    }

    @Test
    fun bucketsKeepInputOrderAndOmitEmptyGroups() {
        val now = local(2026, Calendar.OCTOBER, 17, 12, 0)
        val items = listOf(
            TestEntry("t1", local(2026, Calendar.OCTOBER, 17, 9, 0)),
            TestEntry("r1", local(2026, Calendar.OCTOBER, 14, 9, 0)),
            TestEntry("e1", local(2026, Calendar.OCTOBER, 8, 9, 0)),
            TestEntry("t2", local(2026, Calendar.OCTOBER, 17, 8, 0)),
            TestEntry("r2", local(2026, Calendar.OCTOBER, 15, 9, 0)),
        )

        val buckets = groupHistoryByDay(items, TestEntry::time, now, zone)

        assertEquals(
            listOf(HistoryDayGroup.TODAY, HistoryDayGroup.RECENT_7_DAYS, HistoryDayGroup.EARLIER),
            buckets.map { it.group },
        )
        assertEquals(listOf("t1", "t2"), buckets[0].items.map { it.id })
        assertEquals(listOf("r1", "r2"), buckets[1].items.map { it.id })
        assertEquals(listOf("e1"), buckets[2].items.map { it.id })
        assertEquals(emptyList<HistoryDayBucket<TestEntry>>(), groupHistoryByDay(emptyList(), TestEntry::time, now, zone))
    }

    @Test
    fun rowTimeAndChapterLabelsMatchHistoryContract() {
        val now = local(2026, Calendar.OCTOBER, 17, 12, 0)
        assertEquals(
            "00:05",
            formatHistoryTime(now, local(2026, Calendar.OCTOBER, 17, 0, 5), zone),
        )
        assertEquals(
            "昨天",
            formatHistoryTime(now, local(2026, Calendar.OCTOBER, 16, 23, 55), zone),
        )
        assertEquals(
            "3 天前",
            formatHistoryTime(now, local(2026, Calendar.OCTOBER, 14, 12, 0), zone),
        )
        assertEquals(
            "10月8日",
            formatHistoryTime(now, local(2026, Calendar.OCTOBER, 8, 12, 0), zone),
        )
        assertEquals(
            "2025年12月27日",
            formatHistoryTime(now, local(2025, Calendar.DECEMBER, 27, 12, 0), zone),
        )

        assertEquals("第5章", formatChapterLabel(5, " "))
        assertEquals("未知章节", formatChapterLabel(0, ""))
        assertEquals("第5话 开篇", formatChapterLabel(5, "第5话 开篇"))
        assertEquals("第5章·开篇", formatChapterLabel(5, " 开篇 "))
        assertEquals("番外", formatChapterLabel(0, "番外"))
    }

    private fun local(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month, day, hour, minute)
        }.timeInMillis

    private data class TestEntry(val id: String, val time: Long)
}
