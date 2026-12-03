package com.sorto.app

import android.app.Application
import com.sorto.app.di.AppContainer

class SortoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
