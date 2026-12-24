package com.quicksigma.medicalclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Prueba de confiabilidad: notificación con el tono elegido 1 minuto después de pedirla. */
class TestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            AlarmContract.ACTION_TEST_ALARM -> Notifications.showTest(app)
            AlarmContract.ACTION_TEST_STOP -> Notifications.cancelTest(app)
        }
    }
}