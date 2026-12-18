package com.example.pjmobile

import android.app.Application
import com.example.pjmobile.di.AppContainer

class FinMateApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
