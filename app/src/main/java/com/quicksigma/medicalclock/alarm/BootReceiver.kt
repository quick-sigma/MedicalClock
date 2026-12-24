package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.widget.WidgetAndOngoing

/** Re-programa las alarmas tras reiniciar, cambiar la hora, cambiar de zona horaria o actualizar la app. */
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
        // Modo viaje "conservar momento original": al cambiar de zona no se mueven las alarmas ya programadas.
        if (action == Intent.ACTION_TIMEZONE_CHANGED && Prefs.tzMode == "original") return
        val pending = goAsync()
        Thread {
            try {
                Notifications.ensureChannels(app)
                for (alarm in Db.activeAlarms()) {
                    AlarmScheduler.scheduleNext(app, alarm)
                }
                WidgetAndOngoing.update(app)
            } finally {
                pending.finish()
            }
        }.start()
    }
}