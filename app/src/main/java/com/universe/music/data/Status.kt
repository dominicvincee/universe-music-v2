package com.universe.music.data

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

/** Peran khusus; hanya bisa diubah pemilik proyek lewat Firebase Console (koleksi roles). Urutan = urutan tertinggi dulu. */
enum class Role(val label: String, val key: String) {
    Owner("Owner", "owner"),
    Developer("Developer", "developer"),
    Moderator("Moderator", "moderator"),
    UiDesigner("UI Designer", "ui designer"),
    Tester("Tester", "tester"),
    ;

    companion object {
        /** Menerima satu peran atau beberapa dipisah koma; yang tertinggi menang. User biasa menghasilkan null. */
        fun parse(text: String?): Role? {
            val keys = text.orEmpty().lowercase(Locale.ROOT).split(',', ';').map { it.trim().replace('_', ' ') }
            return entries.firstOrNull { it.key in keys }
        }
    }
}

object Names {
    private val ignorable = Regex("[\\s\\u200B-\\u200F\\u2060\\uFEFF]")

    /** Nama tidak boleh meniru format "nama ~ as peran", termasuk lewat huruf Fraktur atau tilde yang mirip. */
    fun isAllowed(name: String): Boolean {
        val plain = Normalizer.normalize(name, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace('∼', '~').replace('˜', '~').replace('⁓', '~').replace('〜', '~')
            .replace(ignorable, "")
        return name.isNotBlank() && !plain.contains("~as")
    }
}

/** Huruf latin → huruf Fraktur (blok Mathematical Alphanumeric Symbols); karakter lain tidak berubah. */
object Fraktur {
    private val capitalExceptions = mapOf('C' to 0x212D, 'H' to 0x210C, 'I' to 0x2111, 'R' to 0x211C, 'Z' to 0x2128)

    fun convert(text: String): String {
        val out = StringBuilder()
        for (ch in text) {
            when (ch) {
                in 'A'..'Z' -> out.appendCodePoint(capitalExceptions[ch] ?: (0x1D504 + (ch - 'A')))
                in 'a'..'z' -> out.appendCodePoint(0x1D51E + (ch - 'a'))
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
}

enum class MonthTier(val label: String, val minHours: Int) {
    Bronze("Bronze", 0),
    Silver("Silver", 26),
    Diamond("Diamond", 51),
    Legends("Legends", 76),
}

enum class YearTier(val label: String, val minHours: Int) {
    EclipseVanguard("Eclipse Vanguard", 101),
    NebulaSovereign("Nebula Sovereign", 300),
    VoidFrequency("Void Frequency", 500),
}

/** Pangkat dari total waktu dengar. Jam dibulatkan ke bawah: 25,9 jam masih Bronze. */
object Tiers {
    private const val HOUR = 3_600_000L

    fun month(ms: Long): MonthTier = MonthTier.entries.last { ms / HOUR >= it.minHours }

    fun year(ms: Long): YearTier? = YearTier.entries.lastOrNull { ms / HOUR >= it.minHours }

    /** Tier berikutnya dan sisa milidetik menujunya; null kalau sudah di puncak. */
    fun nextMonth(ms: Long): Pair<MonthTier, Long>? {
        val next = MonthTier.entries.firstOrNull { it.minHours * HOUR > ms && ms / HOUR < it.minHours } ?: return null
        return next to (next.minHours * HOUR - ms)
    }

    fun nextYear(ms: Long): Pair<YearTier, Long>? {
        val next = YearTier.entries.firstOrNull { ms / HOUR < it.minHours } ?: return null
        return next to (next.minHours * HOUR - ms)
    }

    /** Ikon yang tampil di samping nama: tier tahunan kalau ada, kalau tidak tier bulanan (Bronze disembunyikan). */
    fun shown(monthMs: Long, yearMs: Long): Any? =
        year(yearMs) ?: month(monthMs).takeIf { it != MonthTier.Bronze }
}

class Badge(val id: String, val name: String, val how: String, val manual: Boolean = false)

object Badges {
    val all = listOf(
        Badge("first_orbit", "First Orbit", "Dengarkan musik total 1 jam"),
        Badge("night_owl", "Night Owl", "Lebih dari 10 jam jam 00.00-04.00 dalam sebulan"),
        Badge("marathon", "Marathon", "Lebih dari 5 jam dalam satu hari"),
        Badge("streak_7", "Streak 7", "Dengarkan musik 7 hari berturut-turut"),
        Badge("streak_30", "Streak 30", "Dengarkan musik 30 hari berturut-turut"),
        Badge("curator", "Curator", "Punya 5 playlist, masing-masing minimal 10 lagu"),
        Badge("heartbeat", "Heartbeat", "Punya 100 Liked Songs"),
        Badge("public_voice", "Public Voice", "Punya 1 playlist publik"),
        Badge("explorer", "Explorer", "Dengarkan 10 artis berbeda dalam sebulan"),
        Badge("rank_legends", "Rank Legends", "Pernah mencapai tier Legends"),
        Badge("top_listener_m", "Top Listener (Bulan)", "Jadi nomor 1 Top Listener bulanan"),
        Badge("top_listener_y", "Top Listener (Tahun)", "Jadi nomor 1 Top Listener tahunan"),
        Badge("early_supporter", "Early Supporter", "Diberikan oleh pemilik", manual = true),
        Badge("beta_tester", "Beta Tester", "Diberikan oleh pemilik", manual = true),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** Badge yang syaratnya terpenuhi saat ini, dari riwayat dengar dan koleksi. */
    fun evaluate(
        listens: List<Listen>,
        zone: ZoneId,
        likedCount: Int,
        playlistSizes: List<Int>,
        publicCount: Int,
    ): Set<String> {
        val out = HashSet<String>()
        val hour = 3_600_000L
        if (listens.sumOf { it.ms } >= hour) out += "first_orbit"
        val byDay = HashMap<LocalDate, Long>()
        val nightByMonth = HashMap<YearMonth, Long>()
        val msByMonth = HashMap<YearMonth, Long>()
        val artistsByMonth = HashMap<YearMonth, HashSet<String>>()
        for (l in listens) {
            val t = Instant.ofEpochMilli(l.at).atZone(zone)
            val ym = YearMonth.from(t)
            byDay.merge(t.toLocalDate(), l.ms, Long::plus)
            msByMonth.merge(ym, l.ms, Long::plus)
            if (t.hour in 0..3) nightByMonth.merge(ym, l.ms, Long::plus)
            if (l.artist.isNotBlank()) artistsByMonth.getOrPut(ym) { HashSet() }.add(l.artist.lowercase(Locale.ROOT))
        }
        if (byDay.values.any { it > 5 * hour }) out += "marathon"
        if (nightByMonth.values.any { it > 10 * hour }) out += "night_owl"
        if (artistsByMonth.values.any { it.size >= 10 }) out += "explorer"
        if (msByMonth.values.any { it / hour >= MonthTier.Legends.minHours }) out += "rank_legends"
        val longest = longestStreak(byDay.keys)
        if (longest >= 7) out += "streak_7"
        if (longest >= 30) out += "streak_30"
        if (playlistSizes.count { it >= 10 } >= 5) out += "curator"
        if (likedCount >= 100) out += "heartbeat"
        if (publicCount >= 1) out += "public_voice"
        return out
    }

    fun longestStreak(days: Set<LocalDate>): Int {
        var best = 0
        for (d in days) {
            if (days.contains(d.minusDays(1))) continue
            var n = 1
            while (days.contains(d.plusDays(n.toLong()))) n++
            if (n > best) best = n
        }
        return best
    }
}
