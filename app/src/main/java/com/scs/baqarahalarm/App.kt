package com.scs.baqarahalarm

import android.app.Application

class App : Application() {
    companion object {
        lateinit var appCtx: App
            private set
    }

    override fun onCreate() {
        super.onCreate()
        appCtx = this
    }
}
