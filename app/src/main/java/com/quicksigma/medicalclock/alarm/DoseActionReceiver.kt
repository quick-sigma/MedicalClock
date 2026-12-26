package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.widget.WidgetAndOngoing

/** Acciones "Ya la tomé", "Tomar todas", "No me lo tomé" y "Posponer" (notificación, reloj, widget o pantalla de alarma). */
class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != AlarmContract.ACTION_TAKEN && action != AlarmContract.ACTION_TAKEN_ALL &&
            action != AlarmContract.ACTION_SNOOZE && action != AlarmContract.ACTION_SKIPPED) return
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
        val logicalAt = intent.getLongExtra(AlarmContract.EXTRA_LOGICAL_AT, System.currentTimeMillis())
        if (alarmId <= 0) return

        val pending = goAsync()
        Thread {
            try {
                if (action == AlarmContract.ACTION_SNOOZE) {
                    DoseActions.snooze(app, alarmId, logicalAt)
                } else if (action == AlarmContract.ACTION_SKIPPED) {
                    DoseActions.skip(app, alarmId, logicalAt, SkipReasons.DID_NOT_TAKE)
                } else {
                    DoseActions.take(app, alarmId, logicalAt)
                }
                WidgetAndOngoing.update(app)
            } finally {
                pending.finish()
            }
        }.start()
    }
}