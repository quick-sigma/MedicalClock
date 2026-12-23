package com.quicksigma.medicalclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.ui.MainActivity

object AlarmScheduler {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun alarmIntent(ctx: Context, alarmId: Long, isSnooze: Boolean): Intent =
        Intent(ctx, AlarmReceiver::class.java).apply {
            action = AlarmContract.ACTION_ALARM
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_IS_SNOOZE, isSnooze)
        }

    private fun pending(ctx: Context, alarmId: Long, isSnooze: Boolean, triggerAt: Long = 0L, originAt: Long = 0L): PendingIntent? {
        val req = alarmId.toInt() + if (isSnooze) AlarmContract.SNOOZE_REQ_OFFSET else 0
        val intent = alarmIntent(ctx, alarmId, isSnooze).apply {
            if (isSnooze) {
                putExtra(AlarmContract.EXTRA_ORIGIN_AT, originAt)
                putExtra(AlarmContract.EXTRA_SCHEDULED_AT, triggerAt)
            } else {
                putExtra(AlarmContract.EXTRA_SCHEDULED_AT, triggerAt)
            }
        }
        return PendingIntent.getBroadcast(ctx, req, intent, FLAGS)
    }

    fun canScheduleExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun hasNotificationPermission(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun setAt(ctx: Context, alarmId: Long, triggerAt: Long, isSnooze: Boolean, originAt: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, alarmId, isSnooze, triggerAt, originAt) ?: return
        val showIntent = PendingIntent.getActivity(
            ctx, alarmId.toInt(), Intent(ctx, MainActivity::class.java),
            FLAGS
        )
        if (canScheduleExact(ctx)) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pi)
        } else {
            // Sin permiso de alarmas exactas: se usa el mejor esfuerzo del sistema (puede atrasarse).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    /** Programa la próxima ocurrencia de una alarma activa. Devuelve el timestamp o null. */
    fun scheduleNext(ctx: Context, alarm: Alarm): Long? {
        if (!alarm.enabled || alarm.endedAt != null) return null
        val next = Adherence.nextOccurrence(alarm, System.currentTimeMillis() + 1500L)
        setAt(ctx, alarm.id, next, false, 0L)
        return next
    }

    fun scheduleSnooze(ctx: Context, alarmId: Long, originAt: Long) {
        val trigger = System.currentTimeMillis() + com.quicksigma.medicalclock.data.Prefs.snoozeMin * 60_000L
        setAt(ctx, alarmId, trigger, true, originAt)
    }

    fun cancel(ctx: Context, alarmId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        for (isSnooze in listOf(false, true)) {
            val req = alarmId.toInt() + if (isSnooze) AlarmContract.SNOOZE_REQ_OFFSET else 0
            val intent = alarmIntent(ctx, alarmId, isSnooze)
            val pi = PendingIntent.getBroadcast(ctx, req, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        Notifications.cancel(ctx, alarmId)
    }
}
