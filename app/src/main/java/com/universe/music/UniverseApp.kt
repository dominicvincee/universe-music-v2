package com.universe.music

import android.app.Application
import com.universe.music.data.Cloud
import com.universe.music.data.ListenLog
import com.universe.music.data.Store
import com.universe.music.source.HybridSource

class UniverseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Cloud.init(this)
        ListenLog.init(this)
    }
}

/** Satu instance dipakai bersama UI dan service (cache stream dan status fallback ikut sama). */
object Sources {
    val music: HybridSource by lazy { HybridSource() }
}
