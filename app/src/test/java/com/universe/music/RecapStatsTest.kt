package com.universe.music

import com.universe.music.data.Listen
import com.universe.music.data.RecapKind
import com.universe.music.data.RecapStats
import com.universe.music.data.RecapText
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecapStatsTest {
    private val utc = ZoneId.of("UTC")
    private val minute = 60_000L

    private fun at(y: Int, m: Int, d: Int, hour: Int = 12) =
        LocalDate.of(y, m, d).atTime(hour, 0).atZone(utc).toInstant().toEpochMilli()

    private fun listen(time: Long, ms: Long, id: String, artist: String = "Artis $id", key: Long = time) =
        Listen(time, ms, key, id, "Lagu $id", artist, null)

    @Test
    fun totalsAndComparisonWithPreviousMonth() {
        val all = listOf(
            listen(at(2026, 3, 14), 10 * minute, "a"),
            listen(at(2026, 3, 20), 20 * minute, "b"),
            listen(at(2026, 2, 10), 15 * minute, "a"),
            listen(at(2025, 3, 10), 99 * minute, "a"),
        )
        val r = RecapStats.compute(all, RecapKind.Monthly, 2026, 3, utc)!!
        assertEquals(30 * minute, r.totalMs)
        assertEquals(15 * minute, r.previousMs)
        assertEquals("Naik 100%", RecapText.delta(r)!!.first)
        assertEquals("dari Februari", RecapText.delta(r)!!.second)
        assertEquals(2, r.activeDays)
    }

    @Test
    fun yearlyComparesWithLastYearAndFillsMonths() {
        val all = listOf(
            listen(at(2026, 1, 5), 60 * minute, "a"),
            listen(at(2026, 12, 1), 30 * minute, "a"),
            listen(at(2025, 6, 1), 180 * minute, "a"),
        )
        val r = RecapStats.compute(all, RecapKind.Yearly, 2026, 0, utc)!!
        assertEquals(90 * minute, r.totalMs)
        assertEquals("Turun 50%", RecapText.delta(r)!!.first)
        assertEquals("dari tahun lalu", RecapText.delta(r)!!.second)
        assertEquals(60 * minute, r.monthMs[0])
        assertEquals(30 * minute, r.monthMs[11])
    }

    @Test
    fun emptyPeriodHasNoRecap() {
        val all = listOf(listen(at(2026, 3, 14), minute, "a"))
        assertNull(RecapStats.compute(all, RecapKind.Monthly, 2026, 4, utc))
        assertNull(RecapStats.compute(emptyList(), RecapKind.Yearly, 2026, 0, utc))
        assertNotNull(RecapStats.compute(all, RecapKind.Yearly, 2026, 0, utc))
    }

    @Test
    fun noComparisonWhenPreviousPeriodIsEmpty() {
        val r = RecapStats.compute(listOf(listen(at(2026, 3, 14), minute, "a")), RecapKind.Monthly, 2026, 3, utc)!!
        assertNull(RecapText.delta(r))
    }

    @Test
    fun pausedSongCountsAsOnePlayAndShortSkipsDoNotCount() {
        val all = listOf(
            // Lagu a: dijeda, dua potongan 20 detik + 20 detik = satu putaran.
            listen(at(2026, 3, 1, 9), 20_000, "a", key = 1),
            listen(at(2026, 3, 1, 10), 20_000, "a", key = 1),
            // Lagu b: tiga kali lewat 5 detik, tidak dihitung diputar.
            listen(at(2026, 3, 2), 5_000, "b", key = 2),
            listen(at(2026, 3, 3), 5_000, "b", key = 3),
            listen(at(2026, 3, 4), 5_000, "b", key = 4),
        )
        val r = RecapStats.compute(all, RecapKind.Monthly, 2026, 3, utc)!!
        assertEquals(1, r.tracks.first { it.track.id == "a" }.plays)
        assertEquals(0, r.tracks.first { it.track.id == "b" }.plays)
        assertEquals(1, r.playCount)
        assertEquals(2, r.songCount)
        assertEquals("a", r.tracks.first().track.id)
    }

    @Test
    fun ranksByPlaysThenTimeAndGroupsArtists() {
        val all = buildList {
            repeat(3) { add(listen(at(2026, 3, 1 + it), 4 * minute, "x", artist = "Satu")) }
            repeat(2) { add(listen(at(2026, 3, 5 + it), 4 * minute, "y", artist = "Dua")) }
            repeat(2) { add(listen(at(2026, 3, 8 + it), 5 * minute, "z", artist = "Dua")) }
        }
        val r = RecapStats.compute(all, RecapKind.Monthly, 2026, 3, utc)!!
        assertEquals(listOf("x", "z", "y"), r.tracks.map { it.track.id })
        // Artis "Dua" punya 4 putaran, "Satu" 3.
        assertEquals(listOf("Dua", "Satu"), r.artists.map { it.name })
    }

    @Test
    fun weekdayBucketsUseLocalDay() {
        // 14 Maret 2026 adalah hari Sabtu.
        val r = RecapStats.compute(listOf(listen(at(2026, 3, 14), 7 * 60 * minute, "a")), RecapKind.Monthly, 2026, 3, utc)!!
        assertEquals(7 * 60 * minute, r.weekdayMs[5])
        assertEquals(0L, r.weekdayMs[0])
        // Zona waktu mengubah hari: 23:30 UTC adalah Minggu 06:30 di Jakarta.
        val late = listen(LocalDate.of(2026, 3, 14).atTime(23, 30).atZone(utc).toInstant().toEpochMilli(), minute, "a")
        val jakarta = RecapStats.compute(listOf(late), RecapKind.Monthly, 2026, 3, ZoneId.of("Asia/Jakarta"))!!
        assertEquals(minute, jakarta.weekdayMs[6])
    }

    @Test
    fun periodsAreListedNewestFirst() {
        val all = listOf(listen(at(2025, 11, 1), minute, "a"), listen(at(2026, 3, 1), minute, "a"), listen(at(2026, 1, 1), minute, "a"))
        assertEquals(listOf(YearMonth.of(2026, 3), YearMonth.of(2026, 1), YearMonth.of(2025, 11)), RecapStats.months(all, utc))
        assertEquals(listOf(2026, 2025), RecapStats.years(all, utc))
    }

    @Test
    fun textFormatting() {
        assertEquals("37 jam 24 menit", RecapText.duration((37 * 60 + 24) * minute))
        assertEquals("37 jam\n24 menit", RecapText.duration((37 * 60 + 24) * minute, lines = true))
        assertEquals("24 menit", RecapText.duration(24 * minute))
        assertEquals("30 detik", RecapText.duration(30_000))
        assertEquals("1.990.389", RecapText.grouped(1_990_389))
        assertEquals("3j", RecapText.short(3 * 60 * minute))
        assertEquals("45m", RecapText.short(45 * minute))
        assertTrue(RecapText.equivalent(36 * 60 * minute).contains("1,5 hari"))
    }
}
