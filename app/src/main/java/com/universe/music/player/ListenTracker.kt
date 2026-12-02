package com.universe.music.player

import android.os.SystemClock
import androidx.media3.common.MediaItem
import com.universe.music.data.Listen
import com.universe.music.data.Cloud
import com.universe.music.data.ListenLog
import com.universe.music.data.Store
import com.universe.music.source.Track

/** Mengukur waktu lagu benar-benar terdengar (bukan saat jeda atau buffering) untuk Recap. */
class ListenTracker {
    private var track: Track? = null
    private var playKey = 0L
    private var segmentStart = 0L
    private var segmentWall = 0L

    fun onItem(item: MediaItem?, playing: Boolean) {
        flush()
        track = item?.toTrack()
        playKey = System.currentTimeMillis()
        if (playing) begin()
    }

    fun onPlaying(playing: Boolean) {
        if (playing) {
            if (segmentStart == 0L) begin()
        } else {
            flush()
        }
    }

    private fun begin() {
        if (Cloud.account == null) return
        segmentStart = SystemClock.elapsedRealtime()
        segmentWall = System.currentTimeMillis()
    }

    fun flush() {
        if (segmentStart == 0L) return
        val ms = SystemClock.elapsedRealtime() - segmentStart
        segmentStart = 0L
        val t = track ?: return
        if (ms < 1000 || Store.privateSession || Cloud.account == null) return
        ListenLog.append(Listen(segmentWall, ms, playKey, t.id, t.title, t.artist, t.thumbnailUrl))
    }
}
