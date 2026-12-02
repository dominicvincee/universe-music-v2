package com.universe.music.data

import android.content.Context
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Riwayat dengar untuk Recap, disimpan di HP saja: satu baris per potongan,
 * `waktu \t durasi \t kunci \t id \t judul \t artis \t cover`.
 */
object ListenLog {
    private lateinit var file: File
    private val io = Executors.newSingleThreadExecutor()

    fun init(context: Context) {
        file = File(context.filesDir, "listens.tsv")
    }

    private fun clean(text: String?) = text.orEmpty().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    fun append(l: Listen) {
        val line = "${l.at}\t${l.ms}\t${l.key}\t${clean(l.id)}\t${clean(l.title)}\t${clean(l.artist)}\t${clean(l.thumb)}\n"
        io.execute { runCatching { file.appendText(line) } }
    }

    fun clear() {
        io.execute { runCatching { file.delete() } }
    }

    suspend fun readAll(): List<Listen> = withContext(Dispatchers.IO) {
        // Baris rusak (mis. tulisan terpotong) dilewati.
        if (!file.exists()) return@withContext emptyList()
        file.useLines { lines ->
            lines.mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 7) return@mapNotNull null
                val at = p[0].toLongOrNull() ?: return@mapNotNull null
                val ms = p[1].toLongOrNull() ?: return@mapNotNull null
                val key = p[2].toLongOrNull() ?: return@mapNotNull null
                Listen(at, ms, key, p[3], p[4], p[5], p[6].ifEmpty { null })
            }.toList()
        }
    }
}
