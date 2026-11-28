package com.universe.music.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.universe.music.source.Track

fun streamUri(id: String): String = "um://track/${Uri.encode(id)}"

private const val QUEUED = "queued"

/** Lagu yang dimasukkan pengguna ke antrean (bukan bagian dari daftar yang diputar). */
val MediaItem.isQueued: Boolean get() = mediaMetadata.extras?.getBoolean(QUEUED) == true

fun Track.toMediaItem(queued: Boolean = false): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(streamUri(id))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setExtras(Bundle().apply { putBoolean(QUEUED, queued) })
            .setArtworkUri(thumbnailUrl?.let { Uri.parse(largeArtwork(it)) })
            .build(),
    )
    .build()

fun MediaItem.toTrack() = Track(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    thumbnailUrl = mediaMetadata.artworkUri?.toString(),
)

/** Thumbnail YouTube Music bisa diminta dalam ukuran lebih besar. */
fun largeArtwork(url: String): String = url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
