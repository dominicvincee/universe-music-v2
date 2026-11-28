package com.universe.music.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.universe.music.source.Track

fun streamUri(id: String): String = "um://track/${Uri.encode(id)}"

fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(streamUri(id))
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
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
