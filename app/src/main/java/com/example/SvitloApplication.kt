package com.example

import android.app.Application
import com.example.data.repository.ScheduleRepository
import com.example.notifications.OutageNotificationHelper

class SvitloApplication : Application() {

    lateinit var repository: ScheduleRepository
        private set

    override fun onCreate() {
        super.onCreate()
        OutageNotificationHelper.ensureChannel(this)
        repository = ScheduleRepository(this)
    }
}
