package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-programa las alarmas tras reiniciar, cambiar hora/zona horaria o actualizar la app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
            )
        ) return
        val app = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                Notifications.ensureChannels(app)
                for (alarm in com.quicksigma.medicalclock.data.Db.activeAlarms()) {
                    AlarmScheduler.scheduleNext(app, alarm)
                }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
