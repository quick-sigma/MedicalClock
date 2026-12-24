package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.widget.WidgetAndOngoing

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmContract.ACTION_ALARM) return
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0) return
        val isSnooze = intent.getBooleanExtra(AlarmContract.EXTRA_IS_SNOOZE, false)
        val isRepeat = intent.getBooleanExtra(AlarmContract.EXTRA_IS_REPEAT, false)
        val attempt = intent.getIntExtra(AlarmContract.EXTRA_REPEAT_ATTEMPT, 0)
        val scheduledAt = intent.getLongExtra(AlarmContract.EXTRA_SCHEDULED_AT, System.currentTimeMillis())
        val originAt = intent.getLongExtra(AlarmContract.EXTRA_ORIGIN_AT, scheduledAt)
        val logicalAt = if (isSnooze || isRepeat) originAt else scheduledAt

        val pending = goAsync()
        Thread {
            try {
                val alarm = Db.getAlarm(alarmId) ?: return@Thread
                if (alarm.endedAt != null || !alarm.enabled) return@Thread
                val idx = Adherence.indexLogs(Db.allLogs())
                val existing = idx.actionOf(alarmId, logicalAt)
                if (isRepeat) {
                    if (existing == "taken" || existing == "skipped") return@Thread
                }
                val treatment = if (alarm.treatmentId > 0) Db.getTreatment(alarm.treatmentId) else null
                val medName = treatment?.title?.takeIf { it.isNotBlank() }
                    ?: alarm.title.takeIf { it.isNotBlank() } ?: "Alarma"
                val doseLabel = Schedule.doseLabelAt(alarm, idx, logicalAt)
                val group = DoseActions.groupAt(alarm, logicalAt, idx)

                if (!isSnooze && !isRepeat) {
                    // La próxima toma queda programada aunque la persona ignore este aviso.
                    AlarmScheduler.scheduleNext(app, alarm)
                    AlarmScheduler.scheduleRepeat(app, alarmId, 1, logicalAt)
                } else if (isRepeat) {
                    AlarmScheduler.scheduleRepeat(app, alarmId, attempt + 1, logicalAt)
                }
                Notifications.showAlarm(
                    ctx = app,
                    alarmId = alarm.id,
                    treatmentId = alarm.treatmentId,
                    medName = medName,
                    doseLabel = doseLabel,
                    logicalAt = logicalAt,
                    isSnooze = isSnooze || isRepeat,
                    isRepeat = isRepeat,
                    group = group,
                )
                WidgetAndOngoing.update(app)
            } finally {
                pending.finish()
            }
        }.start()
    }
}