package com.universe.music.player

import androidx.media3.datasource.DefaultDataSource
import com.universe.music.data.LocalMusic
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.snapshotFlow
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
import com.universe.music.Sources
import com.universe.music.data.Store
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class PlayerService : MediaSessionService() {
    private var listenTracker: ListenTracker? = null
    private val source get() = Sources.music
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var autoplayJob: Job? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // URI "um://track/<id>" diubah jadi URL stream asli saat mau diputar (thread loader).
        val dataSource = ResolvingDataSource.Factory(DefaultDataSource.Factory(this, DefaultHttpDataSource.Factory())) resolver@{ spec ->
            val id = spec.uri.lastPathSegment ?: throw IOException("ID lagu kosong")
            // File lokal langsung dibuka dari HP, tanpa sumber online.
            if (LocalMusic.isLocal(id)) {
                return@resolver spec.buildUpon().setUri(LocalMusic.uri(id)).build()
            }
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

        AudioSession.id = player.audioSessionId
        val tracker = ListenTracker().also { listenTracker = it }
        scope.launch { snapshotFlow { Store.skipSilence }.collect { player.skipSilenceEnabled = it } }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioSession.id = audioSessionId
            }

            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId ?: return
                if (!LocalMusic.isLocal(id) && source.reportPlaybackFailure(id)) player.prepare()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaItem?.let { Store.addRecent(it.toTrack()) }
                tracker.onItem(mediaItem, player.isPlaying)
                extendQueue(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) = tracker.onPlaying(isPlaying)

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    SleepTimer.state.value = Sleep.Off
                }
            }
        })

        scope.launch {
            SleepTimer.state.collectLatest { sleep ->
                player.pauseAtEndOfMediaItems = sleep == Sleep.EndOfTrack
                if (sleep is Sleep.At) {
                    // Dicek berkala dengan jam dinding supaya tidak meleset saat HP tidur.
                    while (System.currentTimeMillis() < sleep.endsAtMillis) delay(1000)
                    player.pause()
                    SleepTimer.state.value = Sleep.Off
                }
            }
        }

        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map {
                        it.buildUpon().setUri(streamUri(it.mediaId)).build()
                    }.toMutableList(),
                )
            })
            .build()
    }

    /** Autoplay: tambah lagu serupa saat antrean sampai di lagu terakhir. */
    private fun extendQueue(player: Player) {
        autoplayJob?.cancel()
        if (!Store.autoplay || player.repeatMode != Player.REPEAT_MODE_OFF) return
        if (player.mediaItemCount == 0 || player.currentMediaItemIndex < player.mediaItemCount - 1) return
        val seed = player.currentMediaItem?.toTrack() ?: return
        // Daftar lagu lokal tidak disambung dengan lagu online.
        if (LocalMusic.isLocal(seed.id)) return
        autoplayJob = scope.launch {
            try {
                val queued = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }.toSet()
                val next = source.radio(seed).filterNot { it.id in queued }.take(10)
                player.addMediaItems(next.map { it.toMediaItem() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PlayerService", "Autoplay gagal", e)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        listenTracker?.flush()
        scope.cancel()
        SleepTimer.state.value = Sleep.Off
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
