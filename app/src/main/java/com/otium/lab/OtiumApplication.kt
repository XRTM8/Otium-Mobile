package com.otium.lab

import android.app.Application
import com.otium.lab.core.di.AppContainer

class OtiumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
