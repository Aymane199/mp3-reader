package app.pulse

import app.pulse.data.LogRow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class StatsTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 3, 10, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun log(daysAgo: Int, hour: Int, ms: Long, id: String = "a", kind: String = "MUSIC") =
        LogRow(mediaId = id, ts = ZonedDateTime.of(2026, 3, 10, hour, 0, 0, 0, zone).minusDays(daysAgo.toLong()).toInstant().toEpochMilli(),
            ms = ms, kind = kind, title = "T$id", artist = "Art$id")

    @Test fun streakTodaysAndTotals() {
        val logs = listOf(log(0, 20, 600_000), log(1, 8, 300_000, "b"), log(2, 9, 120_000, "a", "PODCAST"), log(4, 9, 500_000))
        val s = StatsCalc.compute(logs, logs.sumOf { it.ms }, now, zone)
        assertEquals(600_000, s.todayMs)
        assertEquals(3, s.streak)               // today, yesterday, 2 days ago; gap at 3
        assertEquals(1_520_000, s.weekMs)
        assertEquals(7, s.last7.size)
        assertEquals(600_000, s.last7.last().second)
        assertEquals(120_000, s.podcastMs)
        assertEquals(1_520_000, s.topTracks.sumOf { it.third })
    }

    @Test fun streakSurvivesIfTodayEmpty() {
        val logs = listOf(log(1, 8, 300_000), log(2, 8, 300_000))
        assertEquals(2, StatsCalc.compute(logs, 0, now, zone).streak)
    }

    @Test fun noLogs() {
        val s = StatsCalc.compute(emptyList(), 0, now, zone)
        assertEquals(0, s.streak); assertEquals(0, s.todayMs)
    }
}
