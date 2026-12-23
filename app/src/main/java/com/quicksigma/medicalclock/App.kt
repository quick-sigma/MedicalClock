package com.quicksigma.medicalclock

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Prefs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        Prefs.init(this)
        Db.init(this)
        Notifications.ensureChannels(this)
    }
}
