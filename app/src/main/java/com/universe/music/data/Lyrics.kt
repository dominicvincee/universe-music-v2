package com.universe.music.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** timeMs null berarti lirik tidak tersinkron. */
data class LyricLine(val timeMs: Long?, val text: String)

/** Lirik dari LRCLIB (https://lrclib.net). List kosong berarti tidak ditemukan. */
object LyricsRepository {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val cache = ConcurrentHashMap<String, List<LyricLine>>()
    private val noise = Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|lirik|visualizer|remaster|feat\.?|ft\.)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val timeTag = Regex("""\[(\d+):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun clear() = cache.clear()

    suspend fun get(id: String, title: String, artist: String, durationMs: Long): List<LyricLine> {
        cache[id]?.let { return it }
        val cleanTitle = title.replace(noise, "").trim()
        val cleanArtist = artist.removeSuffix(" - Topic").split(",", " & ", " dan ").first().trim()
        val lines = runInterruptible(Dispatchers.IO) {
            val exact = search("track_name" to cleanTitle, "artist_name" to cleanArtist)
            val results = if (exact.length() > 0) exact else search("q" to "$cleanTitle $cleanArtist")
            pick(results, durationMs / 1000.0)
        }
        cache[id] = lines
        return lines
    }

    private fun search(vararg params: Pair<String, String>): JSONArray {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
        params.forEach { url.addQueryParameter(it.first, it.second) }
        val request = Request.Builder().url(url.build())
            .header("User-Agent", "UniverseMusic/0.2 (https://github.com/dominicvincee/universe-music-v2)")
            .build()
        client.newCall(request).execute().use {
            check(it.isSuccessful) { "LRCLIB HTTP ${it.code}" }
            return JSONArray(it.body.string())
        }
    }

    private fun pick(results: JSONArray, seconds: Double): List<LyricLine> {
        val all = List(results.length()) { results.getJSONObject(it) }
        // Durasi yang beda jauh biasanya versi lain, jadi waktunya tidak cocok.
        val close = all.filter { seconds <= 0 || abs(it.optDouble("duration", 0.0) - seconds) <= 7 }
            .sortedBy { abs(it.optDouble("duration", 0.0) - seconds) }
        close.firstNotNullOfOrNull { it.text("syncedLyrics") }?.let { return parseSynced(it) }
        val plain = close.firstNotNullOfOrNull { it.text("plainLyrics") }
            ?: all.firstNotNullOfOrNull { it.text("plainLyrics") }
        return plain?.lines()?.map { LyricLine(null, it) }.orEmpty()
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) null else optString(key).ifBlank { null }

    private fun parseSynced(lrc: String): List<LyricLine> = lrc.lines().flatMap { raw ->
        val tags = timeTag.findAll(raw).toList()
        val text = raw.replace(timeTag, "").trim()
        tags.map {
            val (min, sec, fraction) = it.destructured
            val ms = fraction.padEnd(3, '0').toLong()
            LyricLine(min.toLong() * 60_000 + sec.toLong() * 1000 + ms, text.ifEmpty { "♪" })
        }
    }.sortedBy { it.timeMs }
}
