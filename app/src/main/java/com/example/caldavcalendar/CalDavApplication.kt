package com.example.caldavcalendar

import android.app.Application
import com.example.caldavcalendar.sync.SyncScheduler

class CalDavApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncScheduler.rescheduleAll(this)
    }
}