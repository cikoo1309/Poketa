package com.poketa.app

import android.app.Application
import com.poketa.app.di.AppContainer

class PoketaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.initializeAsync()
    }
}
