package com.universe.music.source

import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout

/** InnerTubeX dulu, NewPipeExtractor kalau gagal. */
class HybridSource(
    private val primary: MusicSource = InnerTubeSource(),
    private val fallback: MusicSource = NewPipeSource(),
) : MusicSource {
    private data class Cached(val stream: AudioStreamUrl, val createdAt: Long)

    private val cache = ConcurrentHashMap<String, Cached>()

    // Lagu yang URL InnerTubeX-nya gagal diputar.
    private val useFallback: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun search(query: String): List<Track> {
        val result = attempt("search") { primary.search(query).ifEmpty { error("Hasil kosong") } }
        return result ?: fallback.search(query)
    }

    override suspend fun resolve(videoId: String): AudioStreamUrl {
        cache[videoId]
            ?.takeIf { System.currentTimeMillis() - it.createdAt < CACHE_MS }
            ?.let { return it.stream }

        val first = if (videoId in useFallback) null else attempt("resolve") { primary.resolve(videoId) }
        val stream = first ?: fallback.resolve(videoId)
        cache[videoId] = Cached(stream, System.currentTimeMillis())
        return stream
    }

    /** Lagu serupa; kalau gagal, pakai lagu lain dari artis yang sama. */
    suspend fun radio(seed: Track): List<Track> {
        val related = attempt("radio") {
            (fallback as? NewPipeSource)?.related(seed.id)?.ifEmpty { null } ?: error("Tidak ada lagu terkait")
        }
        return (related ?: search(seed.artist.ifBlank { seed.title }).shuffled())
            .filterNot { it.id == seed.id }
            .distinctBy { it.id }
    }

    fun clearCache() {
        cache.clear()
        useFallback.clear()
    }

    /** Dipanggil saat pemutaran error. False kalau cadangan sudah pernah dicoba. */
    fun reportPlaybackFailure(videoId: String): Boolean {
        cache.remove(videoId)
        return useFallback.add(videoId)
    }

    private suspend fun <T : Any> attempt(label: String, block: suspend () -> T): T? =
        try {
            withTimeout(TIMEOUT_MS) { block() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w(TAG, "Sumber $label timeout", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sumber $label gagal", e)
            null
        }

    private companion object {
        const val TAG = "HybridSource"
        const val TIMEOUT_MS = 20_000L
        const val CACHE_MS = 30 * 60 * 1000L
    }
}
