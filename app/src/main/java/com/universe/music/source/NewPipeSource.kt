package com.universe.music.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

private const val USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private class OkHttpDownloader : Downloader() {
    private val client = OkHttpClient()

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val data = request.dataToSend()
        val body = data?.toRequestBody() ?: if (method == "POST") ByteArray(0).toRequestBody() else null
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(method, body)
            .header("User-Agent", USER_AGENT)
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("Terlalu banyak request", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body.string(),
                response.request.url.toString(),
            )
        }
    }
}

class NewPipeSource : MusicSource {
    init {
        NewPipe.init(OkHttpDownloader())
    }

    override suspend fun search(query: String): List<Track> = runInterruptible(Dispatchers.IO) {
        val youtube = ServiceList.YouTube
        val handler = youtube.searchQHFactory.fromQuery(
            query,
            listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            "",
        )
        SearchInfo.getInfo(youtube, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                Track(
                    id = youtube.streamLHFactory.getId(item.url),
                    title = item.name,
                    artist = item.uploaderName.orEmpty(),
                    thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                )
            }
    }

    /** Lagu terkait dari halaman video, disaring ke durasi yang wajar untuk lagu. */
    suspend fun related(videoId: String): List<Track> = runInterruptible(Dispatchers.IO) {
        val youtube = ServiceList.YouTube
        StreamInfo.getInfo(youtube, "https://www.youtube.com/watch?v=$videoId").relatedItems
            .filterIsInstance<StreamInfoItem>()
            .filter { it.duration in 60..600 }
            .map { item ->
                Track(
                    id = youtube.streamLHFactory.getId(item.url),
                    title = item.name,
                    artist = item.uploaderName.orEmpty().removeSuffix(" - Topic"),
                    thumbnailUrl = item.thumbnails.lastOrNull()?.url,
                )
            }
    }

    override suspend fun resolve(videoId: String): AudioStreamUrl = runInterruptible(Dispatchers.IO) {
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val streams = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedBy { it.averageBitrate }
        val audio = when (AudioPrefs.quality) {
            Quality.LOW -> streams.firstOrNull()
            Quality.AUTO -> streams.getOrNull(streams.size / 2)
            Quality.HIGH -> streams.lastOrNull()
        } ?: error("NewPipe tidak menemukan stream audio")
        AudioStreamUrl(audio.content)
    }
}
