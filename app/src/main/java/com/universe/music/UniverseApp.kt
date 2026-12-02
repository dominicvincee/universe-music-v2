package com.universe.music

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.universe.music.R
import com.universe.music.data.Cloud
import com.universe.music.data.ListenLog
import com.universe.music.data.Store
import com.universe.music.source.HybridSource

class UniverseApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setApplicationId(getString(R.string.firebase_app_id))
                    .setApiKey(getString(R.string.firebase_api_key))
                    .setProjectId(getString(R.string.firebase_project_id))
                    .build(),
            )
        }
        Store.init(this)
        Cloud.init(this)
        ListenLog.init(this)
    }
}

/** Satu instance dipakai bersama UI dan service (cache stream dan status fallback ikut sama). */
object Sources {
    val music: HybridSource by lazy { HybridSource() }
}
