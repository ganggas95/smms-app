package com.alhikmah.smms

import android.app.Application
import com.alhikmah.smms.platform.AppContainer

class SmmsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.warmUp()
    }
}
