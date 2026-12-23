package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.Db

/** Acciones "Ya la tomé" y "Posponer" (desde la notificación, el reloj o la pantalla de alarma). */
class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != AlarmContract.ACTION_TAKEN && action != AlarmContract.ACTION_SNOOZE) return
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
        val treatmentId = intent.getLongExtra(AlarmContract.EXTRA_TREATMENT_ID, -1L)
        val medName = intent.getStringExtra(AlarmContract.EXTRA_MED_NAME) ?: "Medicamento"
        val doseLabel = intent.getStringExtra(AlarmContract.EXTRA_DOSE_LABEL) ?: ""
        val logicalAt = intent.getLongExtra(AlarmContract.EXTRA_LOGICAL_AT, System.currentTimeMillis())
        if (alarmId <= 0) return

        val pending = goAsync()
        Thread {
            try {
                if (action == AlarmContract.ACTION_TAKEN) {
                    Db.logDose(alarmId, treatmentId, medName, doseLabel, logicalAt, "taken")
                } else {
                    Db.logDose(alarmId, treatmentId, medName, doseLabel, logicalAt, "snoozed")
                    AlarmScheduler.scheduleSnooze(app, alarmId, logicalAt)
                }
                Notifications.cancel(app, alarmId)
                val done = Intent(AlarmContract.ACTION_DOSE_DONE).setPackage(app.packageName).apply {
                    putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmContract.EXTRA_LOGICAL_AT, logicalAt)
                }
                app.sendBroadcast(done)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
