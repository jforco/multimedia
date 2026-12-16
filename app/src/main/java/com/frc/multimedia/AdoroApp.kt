package com.frc.multimedia

import android.app.Application
import com.frc.multimedia.data.AppContainer

class AdoroApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}