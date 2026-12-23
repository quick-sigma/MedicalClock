package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.Db

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmContract.ACTION_ALARM) return
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0) return
        val isSnooze = intent.getBooleanExtra(AlarmContract.EXTRA_IS_SNOOZE, false)
        val scheduledAt = intent.getLongExtra(AlarmContract.EXTRA_SCHEDULED_AT, System.currentTimeMillis())
        val originAt = intent.getLongExtra(AlarmContract.EXTRA_ORIGIN_AT, scheduledAt)
        val logicalAt = if (isSnooze) originAt else scheduledAt

        val pending = goAsync()
        Thread {
            try {
                val alarm = Db.getAlarm(alarmId) ?: return@Thread
                if (alarm.endedAt != null || !alarm.enabled) return@Thread
                val treatment = if (alarm.treatmentId > 0) Db.getTreatment(alarm.treatmentId) else null
                val medName = treatment?.title?.takeIf { it.isNotBlank() }
                    ?: alarm.title.takeIf { it.isNotBlank() }
                    ?: "Alarma"
                if (!isSnooze) {
                    // La próxima toma queda programada aunque la persona ignore este aviso.
                    AlarmScheduler.scheduleNext(app, alarm)
                }
                Notifications.showAlarm(
                    ctx = app,
                    alarmId = alarm.id,
                    treatmentId = alarm.treatmentId,
                    medName = medName,
                    doseLabel = alarm.doseLabel,
                    logicalAt = logicalAt,
                    isSnooze = isSnooze,
                )
            } finally {
                pending.finish()
            }
        }.start()
    }
}
