package com.universe.music.source

enum class Quality(val label: String) { LOW("Hemat data"), AUTO("Otomatis"), HIGH("Tinggi") }

object AudioPrefs {
    @Volatile
    var quality = Quality.HIGH
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
)

data class AudioStreamUrl(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
)

interface MusicSource {
    suspend fun search(query: String): List<Track>
    suspend fun resolve(videoId: String): AudioStreamUrl
}
