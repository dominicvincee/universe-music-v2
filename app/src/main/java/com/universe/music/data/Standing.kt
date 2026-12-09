package com.universe.music.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.ZoneId

/** Kartu Top Listener di Home: hasil periode yang baru selesai. */
data class TopCard(val yearly: Boolean, val label: String, val entries: List<LeaderEntry>)

/** Status pemakai sendiri: total dengar periode ini, tier, badge, peran, dan penyetoran ke papan Top Listener. */
object Standing {
    var monthMs by mutableStateOf(0L)
        private set
    var yearMs by mutableStateOf(0L)
        private set
    var role by mutableStateOf<Role?>(null)
        private set
    var granted by mutableStateOf<List<String>>(emptyList())
        private set

    fun applyOffset(ms: Long, offset: Long?): Long = (ms + (offset ?: 0L)).coerceAtLeast(0L)

    val isAdmin: Boolean get() = role == Role.Owner || role == Role.Developer

    fun monthPeriod(d: LocalDate) = "m-%04d-%02d".format(d.year, d.monthValue)

    fun yearPeriod(d: LocalDate) = "y-%04d".format(d.year)

    /** Minggu pertama bulan baru menampilkan bulan lalu; 2 minggu pertama tahun baru menampilkan tahun lalu. */
    fun monthlyWindow(today: LocalDate): LocalDate? = today.takeIf { it.dayOfMonth <= 7 }?.minusMonths(1)

    fun yearlyWindow(today: LocalDate): Int? = if (today.monthValue == 1 && today.dayOfMonth <= 14) today.year - 1 else null

    /** Hitung ulang dari riwayat di HP, buka badge baru, lalu setor kalau pengguna ikut Top Listener. */
    suspend fun refresh(zone: ZoneId = ZoneId.systemDefault()) {
        val today = LocalDate.now(zone)
        // Recap kini disimpan per akun di cloud; tanpa login hanya ada riwayat lokal lama.
        val listens = if (Cloud.account != null) {
            runCatching { RecapCloud.readAll() }.getOrNull() ?: return
        } else {
            ListenLog.readAll()
        }
        val currentMonth = RecapStats.compute(listens, RecapKind.Monthly, today.year, today.monthValue, zone)
        val currentYear = RecapStats.compute(listens, RecapKind.Yearly, today.year, 0, zone)
        var rawMonth = currentMonth?.totalMs ?: 0L
        var rawYear = currentYear?.totalMs ?: 0L
        // Penyesuaian dari admin ikut dihitung di tier, badge, dan Top Listener.
        Cloud.account?.let { me ->
            val offsets = runCatching { Cloud.getOffsets(me.uid) }.getOrNull()
            if (offsets != null) {
                rawMonth = applyOffset(rawMonth, offsets[monthPeriod(today)])
                rawYear = applyOffset(rawYear, offsets[yearPeriod(today)])
            }
        }
        monthMs = rawMonth
        yearMs = rawYear
        Store.addEarned(
            Badges.evaluate(
                listens, zone,
                likedCount = Store.liked.size,
                playlistSizes = Store.playlists.map { it.tracks.size },
                publicCount = Store.playlists.count { it.isPublic },
            ),
        )
        val user = Cloud.account ?: run {
            role = null
            granted = emptyList()
            return
        }
        role = runCatching { Cloud.getRole(user.uid) }.getOrDefault(role)
        granted = runCatching { Cloud.getGrantedBadges(user.uid) }.getOrDefault(granted)
        if (Store.topOptIn) {
            val name = Store.creatorName.ifBlank { Store.name.ifBlank { Store.DEFAULT_NAME } }
            if (monthMs > 0) Cloud.putEntry(monthPeriod(today), name, monthMs, currentMonth?.tracks?.firstOrNull()?.track?.thumbnailUrl)
            if (yearMs > 0) Cloud.putEntry(yearPeriod(today), name, yearMs, currentYear?.tracks?.firstOrNull()?.track?.thumbnailUrl)
        }
        runCatching { Cloud.putEquippedBadges(Store.equipped.toList()) }
    }

    /** Hapus setoran saat pengguna berhenti ikut atau keluar. */
    suspend fun withdraw(zone: ZoneId = ZoneId.systemDefault()) {
        val today = LocalDate.now(zone)
        for (p in listOf(monthPeriod(today), monthPeriod(today.minusMonths(1)), yearPeriod(today), yearPeriod(today.minusYears(1)))) {
            runCatching { Cloud.deleteEntry(p) }
        }
    }

    /** Kartu yang sedang boleh tampil; kosong di luar jendela waktunya atau kalau belum ada yang ikut. */
    suspend fun cards(zone: ZoneId = ZoneId.systemDefault()): List<TopCard> {
        val today = LocalDate.now(zone)
        val out = ArrayList<TopCard>()
        monthlyWindow(today)?.let { prev ->
            val list = runCatching { Cloud.topEntries(monthPeriod(prev)) }.getOrDefault(emptyList())
            if (list.isNotEmpty()) out += TopCard(false, "${RecapText.months[prev.monthValue - 1]} ${prev.year}", list)
        }
        yearlyWindow(today)?.let { year ->
            val list = runCatching { Cloud.topEntries("y-%04d".format(year)) }.getOrDefault(emptyList())
            if (list.isNotEmpty()) out += TopCard(true, "$year", list)
        }
        val me = Cloud.account?.uid
        if (me != null) {
            out.firstOrNull { !it.yearly }?.takeIf { it.entries.first().uid == me }?.let { Store.addEarned(listOf("top_listener_m")) }
            out.firstOrNull { it.yearly }?.takeIf { it.entries.first().uid == me }?.let { Store.addEarned(listOf("top_listener_y")) }
        }
        return out
    }
}
