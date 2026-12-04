package com.otium.lab

import android.app.Application
import android.content.ComponentCallbacks2
import com.otium.lab.core.di.AppContainer
import com.otium.lab.library.util.PdfThumbnailLoader

class OtiumApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            PdfThumbnailLoader.trimMemory()
        }
    }
}
