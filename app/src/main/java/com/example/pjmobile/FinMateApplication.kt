package com.example.pjmobile

import android.app.Application
import com.example.pjmobile.di.AppContainer
import com.example.pjmobile.notifications.NotificationHelper
import com.example.pjmobile.notifications.ReminderScheduler

class FinMateApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
        ReminderScheduler.syncSchedules(this, container.preferencesManager)
    }
}
