package com.universe.music.player

import kotlinx.coroutines.flow.MutableStateFlow

sealed interface Sleep {
    data object Off : Sleep
    data class At(val endsAtMillis: Long) : Sleep
    data object EndOfTrack : Sleep
}

/** Diatur dari UI, dijalankan oleh PlayerService (satu proses). */
object SleepTimer {
    val state = MutableStateFlow<Sleep>(Sleep.Off)

    fun minutes(minutes: Int) {
        state.value = Sleep.At(System.currentTimeMillis() + minutes * 60_000L)
    }
}
