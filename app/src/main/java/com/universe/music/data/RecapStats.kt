package com.universe.music.data

import com.universe.music.source.Track
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/** Satu potongan waktu mendengarkan; satu lagu yang dijeda lalu dilanjutkan punya [key] yang sama. */
data class Listen(
    val at: Long,
    val ms: Long,
    val key: Long,
    val id: String,
    val title: String,
    val artist: String,
    val thumb: String?,
)

enum class RecapKind { Monthly, Yearly }

data class RankedTrack(val track: Track, val plays: Int, val ms: Long)

data class RankedArtist(val name: String, val plays: Int, val ms: Long, val thumb: String?)

data class RecapReport(
    val kind: RecapKind,
    val year: Int,
    /** 1..12 untuk bulanan, 0 untuk tahunan. */
    val month: Int,
    val totalMs: Long,
    val previousMs: Long,
    val tracks: List<RankedTrack>,
    val artists: List<RankedArtist>,
    val songCount: Int,
    val playCount: Int,
    val activeDays: Int,
    /** Senin..Minggu. */
    val weekdayMs: List<Long>,
    /** Januari..Desember. */
    val monthMs: List<Long>,
)

object RecapStats {
    /** Lagu dihitung "diputar" kalau didengar minimal 30 detik. */
    const val PLAY_MIN_MS = 30_000L

    fun months(all: List<Listen>, zone: ZoneId): List<YearMonth> =
        all.map { YearMonth.from(Instant.ofEpochMilli(it.at).atZone(zone)) }.distinct().sortedDescending()

    fun years(all: List<Listen>, zone: ZoneId): List<Int> = months(all, zone).map { it.year }.distinct()

    fun compute(all: List<Listen>, kind: RecapKind, year: Int, month: Int, zone: ZoneId): RecapReport? {
        val m = if (kind == RecapKind.Yearly) 0 else month
        fun inPeriod(l: Listen, y: Int, mo: Int): Boolean {
            val d = Instant.ofEpochMilli(l.at).atZone(zone)
            return d.year == y && (mo == 0 || d.monthValue == mo)
        }

        val current = all.filter { inPeriod(it, year, m) }
        if (current.isEmpty()) return null
        val (prevYear, prevMonth) = if (kind == RecapKind.Yearly) {
            (year - 1) to 0
        } else {
            YearMonth.of(year, month).minusMonths(1).let { it.year to it.monthValue }
        }
        val previousMs = all.filter { inPeriod(it, prevYear, prevMonth) }.sumOf { it.ms }

        val tracks = current.groupBy { it.id }.map { (_, parts) ->
            val latest = parts.maxBy { it.at }
            val plays = parts.groupBy { it.key }.count { (_, p) -> p.sumOf { it.ms } >= PLAY_MIN_MS }
            RankedTrack(Track(latest.id, latest.title, latest.artist, latest.thumb), plays, parts.sumOf { it.ms })
        }.sortedWith(compareByDescending<RankedTrack> { it.plays }.thenByDescending { it.ms })

        val artists = tracks.groupBy { it.track.artist }.map { (name, list) ->
            RankedArtist(name, list.sumOf { it.plays }, list.sumOf { it.ms }, list.maxBy { it.ms }.track.thumbnailUrl)
        }.sortedWith(compareByDescending<RankedArtist> { it.plays }.thenByDescending { it.ms })

        val weekday = LongArray(7)
        val monthly = LongArray(12)
        val days = HashSet<LocalDate>()
        for (l in current) {
            val d = Instant.ofEpochMilli(l.at).atZone(zone)
            weekday[d.dayOfWeek.value - 1] += l.ms
            monthly[d.monthValue - 1] += l.ms
            days += d.toLocalDate()
        }
        return RecapReport(
            kind, year, m,
            totalMs = current.sumOf { it.ms },
            previousMs = previousMs,
            tracks = tracks.take(5),
            artists = artists.take(5),
            songCount = tracks.size,
            playCount = tracks.sumOf { it.plays },
            activeDays = days.size,
            weekdayMs = weekday.toList(),
            monthMs = monthly.toList(),
        )
    }
}

/** Teks Indonesia untuk tampilan Recap. */
object RecapText {
    val months = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )
    val monthsShort = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    val days = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    val daysShort = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
    private val id = Locale.forLanguageTag("id-ID")

    /** "37 jam 24 menit"; [lines] memecahnya jadi dua baris. */
    fun duration(ms: Long, lines: Boolean = false): String {
        val minutes = ms / 60_000
        val sep = if (lines) "\n" else " "
        return when {
            minutes >= 60 -> "${minutes / 60} jam$sep${minutes % 60} menit"
            minutes >= 1 -> "$minutes menit"
            else -> "${ms / 1000} detik"
        }
    }

    /** Angka besar di Recap: bulanan dihitung dalam detik, tahunan dalam menit. */
    fun bigCount(r: RecapReport): Long =
        if (r.kind == RecapKind.Yearly) r.totalMs / 60_000 else r.totalMs / 1000

    fun bigUnit(r: RecapReport): String = if (r.kind == RecapKind.Yearly) "menit" else "detik"

    /** Angka besar lengkap dengan satuan, mis. "1.234.567 detik" atau "45.210 menit". */
    fun headline(r: RecapReport): String = "${grouped(bigCount(r))} ${bigUnit(r)}"

    /** Kalimat pembanding di bawah angka besar. */
    fun scale(r: RecapReport): String {
        val days = r.totalMs / 86_400_000
        val tail = if (days >= 1) ", atau lebih dari $days hari non-stop" else ""
        return if (r.kind == RecapKind.Yearly) {
            "Itu setara dengan sekitar ${grouped(r.totalMs / 3_600_000)} jam$tail mendengarkan musik!"
        } else {
            "Itu setara dengan sekitar ${grouped(r.totalMs / 60_000)} menit$tail mendengarkan musik!"
        }
    }

    /** Label singkat untuk sumbu grafik: "3j" atau "45m". */
    fun short(ms: Long): String = if (ms >= 3_600_000) "${ms / 3_600_000}j" else "${ms / 60_000}m"

    fun grouped(n: Long): String = String.format(id, "%,d", n)

    private fun decimal(x: Double): String = String.format(Locale.US, "%.1f", x)

    fun periodName(r: RecapReport): String =
        if (r.kind == RecapKind.Yearly) "${r.year}" else "${months[r.month - 1]} ${r.year}"

    fun equivalent(ms: Long): String {
        val days = ms / 86_400_000.0
        if (days >= 1) return "Setara dengan\n${decimal(days)} hari penuh!"
        val songs = ms / 210_000
        return if (songs >= 1) "Setara dengan sekitar\n$songs lagu!" else "Ini baru permulaan!"
    }

    /** Judul dan keterangan perbandingan dengan periode sebelumnya; null kalau tidak ada pembanding. */
    fun delta(r: RecapReport): Pair<String, String>? {
        if (r.previousMs <= 0) return null
        val pct = ((r.totalMs - r.previousMs) * 100.0 / r.previousMs).roundToInt()
        val from = if (r.kind == RecapKind.Yearly) {
            "tahun lalu"
        } else {
            months[(r.month + 10) % 12]
        }
        val head = when {
            pct > 0 -> "Naik $pct%"
            pct < 0 -> "Turun ${-pct}%"
            else -> "Sama seperti"
        }
        return head to (if (pct == 0) from else "dari $from")
    }
}

/** Data contoh untuk melihat tampilan Recap; bukan riwayat dengar pengguna. */
object RecapSample {
    fun listens(nowMs: Long, zone: ZoneId): List<Listen> {
        val songs = List(8) { Triple("sample:$it", "Lagu Contoh ${it + 1}", "Artis Contoh ${'A' + it % 5}") }
        val rnd = Random(42)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return buildList {
            for (back in 0 until 400) {
                val date = today.minusDays(back.toLong())
                // Tahun sebelumnya dibuat lebih jarang supaya ada perbandingan naik.
                if (date.year < today.year && rnd.nextInt(3) == 0) continue
                val weekend = date.dayOfWeek.value >= 6
                repeat(rnd.nextInt(0, if (weekend) 7 else 4)) {
                    val s = songs[(rnd.nextDouble().let { it * it } * songs.size).toInt()]
                    val start = date.atTime(7 + rnd.nextInt(15), rnd.nextInt(60)).atZone(zone).toInstant().toEpochMilli()
                    add(Listen(start, 120_000L + rnd.nextInt(150_000), start, s.first, s.second, s.third, null))
                }
            }
        }
    }
}
