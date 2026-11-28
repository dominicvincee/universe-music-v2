package com.universe.music.source

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class InnerTubeSource : MusicSource {
    private val client = InnerTube(httpClient = HttpClient(OkHttp))

    private val extractor by lazy {
        val configStore = RemotePlayerConfigStore(
            httpClient = client.httpClient,
            repository = PlayerConfigRepository.disabled(),
        )
        val cipher = YouTubeCipherService(client.httpClient, configStore)
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(client.httpClient, client, configStore, cipherService = cipher),
            cipherService = cipher,
            innerTube = client,
        )
    }

    override suspend fun search(query: String): List<Track> {
        val response = client.search(
            YouTubeClient.WEB_REMIX,
            query = query,
            params = FILTER_SONGS,
            setLogin = false,
        )
        check(response.status.isSuccess()) { "Search gagal: HTTP ${response.status.value}" }
        return Json.parseToJsonElement(response.bodyAsText())
            .findAll("musicResponsiveListItemRenderer")
            .mapNotNull { it.toTrack() }
            .distinctBy { it.id }
    }

    override suspend fun resolve(videoId: String): AudioStreamUrl {
        // SABR, HLS, dan range chunk butuh data source khusus, jadi dimatikan dulu.
        val stream = extractor.extract(
            videoId = videoId,
            hints = ContentHints(wantVideo = false).withStreamCapabilities(
                allowHls = false,
                allowSabr = false,
                allowBoundedRange = false,
            ),
            audioQuality = when (AudioPrefs.quality) {
                Quality.LOW -> AudioQuality.LOW
                Quality.AUTO -> AudioQuality.AUTO
                Quality.HIGH -> AudioQuality.HIGH
            },
        ) ?: error("InnerTubeX tidak menemukan stream")
        return AudioStreamUrl(stream.audioUrl, stream.headers)
    }

    private fun JsonObject.toTrack(): Track? {
        val id = path("playlistItemData", "videoId").text() ?: return null
        val columns = this["flexColumns"] as? JsonArray ?: return null
        fun runs(index: Int): List<String> {
            val runs = (columns.getOrNull(index) as? JsonObject)
                ?.path("musicResponsiveListItemFlexColumnRenderer", "text", "runs") as? JsonArray
            return runs.orEmpty().mapNotNull { (it as? JsonObject)?.get("text").text() }
        }
        val title = runs(0).joinToString("").ifBlank { return null }
        val artist = runs(1).takeWhile { it != " • " }.joinToString("")
        val thumbnails = path("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails") as? JsonArray
        val thumbnail = (thumbnails?.lastOrNull() as? JsonObject)?.get("url").text()
        return Track(id, title, artist, thumbnail)
    }

    private fun JsonObject.path(vararg keys: String): JsonElement? =
        keys.fold(this as JsonElement?) { node, key -> (node as? JsonObject)?.get(key) }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.content

    private fun JsonElement.findAll(key: String): List<JsonObject> = when (this) {
        is JsonObject -> entries.flatMap { (name, value) ->
            if (name == key && value is JsonObject) listOf(value) else value.findAll(key)
        }
        is JsonArray -> flatMap { it.findAll(key) }
        else -> emptyList()
    }

    private companion object {
        const val FILTER_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
    }
}
