package com.universe.music.player

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import com.universe.music.data.Listen
import com.universe.music.data.Cloud
import com.universe.music.data.RecapCloud
import com.universe.music.data.Store
import com.universe.music.source.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val recapWriteScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Mengukur waktu lagu benar-benar terdengar (bukan saat jeda atau buffering) untuk Recap. */
class ListenTracker {
    private var track: Track? = null
    private var playKey = 0L
    private var segmentStart = 0L
    private var segmentWall = 0L
    private var segmentUid: String? = null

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
        val account = Cloud.account
        if (account == null) {
            Log.w("ListenTracker", "Sesi lagu tidak mulai dicatat: akun aplikasi belum login")
            return
        }
        segmentUid = account.uid
        segmentStart = SystemClock.elapsedRealtime()
        segmentWall = System.currentTimeMillis()
        Log.i("ListenTracker", "Mulai mencatat sesi lagu untuk UID ${account.uid}, track=${track?.title.orEmpty()}")
    }

    fun flush() {
        if (segmentStart == 0L) return
        val ms = SystemClock.elapsedRealtime() - segmentStart
        segmentStart = 0L
        val ownerUid = segmentUid
        segmentUid = null
        val t = track ?: run {
            Log.w("ListenTracker", "Sesi tidak disimpan: track kosong")
            return
        }
        if (ms < 1000) {
            Log.i("ListenTracker", "Sesi terlalu singkat untuk dicatat: ${ms}ms")
            return
        }
        if (Store.privateSession) {
            Log.i("ListenTracker", "Sesi tidak disimpan karena Private Session aktif")
            return
        }
        if (ownerUid == null || Cloud.account?.uid != ownerUid) {
            Log.w("ListenTracker", "Sesi tidak disimpan karena akun berubah/tidak login; ownerUid=$ownerUid currentUid=${Cloud.account?.uid}")
            return
        }
        val listen = Listen(segmentWall, ms, playKey, t.id, t.title, t.artist, t.thumbnailUrl)
        val uid = ownerUid
        recapWriteScope.launch {
            runCatching { RecapCloud.append(listen, uid) }
                .onFailure { error -> Log.e("ListenTracker", "Gagal mencatat sesi lagu ke Recap", error) }
        }
    }
}
