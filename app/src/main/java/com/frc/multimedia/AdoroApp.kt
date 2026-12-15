package com.frc.multimedia

import android.app.Application
import com.frc.multimedia.data.AppContainer

class AdoroApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
    }

    companion object {
        lateinit var instance: AdoroApp
            private set
    }
}