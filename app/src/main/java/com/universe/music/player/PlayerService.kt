package com.universe.music.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.universe.music.source.HybridSource
import java.io.IOException
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class PlayerService : MediaSessionService() {
    private val source by lazy { HybridSource() }
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // URI "um://track/<id>" diubah jadi URL stream asli saat mau diputar (thread loader).
        val dataSource = ResolvingDataSource.Factory(DefaultHttpDataSource.Factory()) { spec ->
            val id = spec.uri.lastPathSegment ?: throw IOException("ID lagu kosong")
            val stream = try {
                runBlocking { source.resolve(id) }
            } catch (e: Exception) {
                throw IOException("Gagal ambil stream", e)
            }
            spec.buildUpon()
                .setUri(Uri.parse(stream.url))
                .setHttpRequestHeaders(stream.headers)
                .build()
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId ?: return
                if (source.reportPlaybackFailure(id)) player.prepare()
            }
        })

        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map {
                        it.buildUpon().setUri("um://track/${Uri.encode(it.mediaId)}").build()
                    }.toMutableList(),
                )
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
