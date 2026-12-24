package com.quicksigma.medicalclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.ui.MainActivity

object AlarmScheduler {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private const val KIND_NORMAL = 0
    private const val KIND_SNOOZE = 1
    private const val KIND_REPEAT = 2

    private fun offsetFor(kind: Int, attempt: Int): Int = when (kind) {
        KIND_SNOOZE -> AlarmContract.SNOOZE_REQ_OFFSET
        KIND_REPEAT -> if (attempt >= 2) AlarmContract.REPEAT2_REQ_OFFSET else AlarmContract.REPEAT1_REQ_OFFSET
        else -> 0
    }

    private fun alarmIntent(ctx: Context, alarmId: Long, kind: Int, attempt: Int, originAt: Long, scheduledAt: Long): Intent =
        Intent(ctx, AlarmReceiver::class.java).apply {
            action = AlarmContract.ACTION_ALARM
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_IS_SNOOZE, kind == KIND_SNOOZE)
            putExtra(AlarmContract.EXTRA_IS_REPEAT, kind == KIND_REPEAT)
            putExtra(AlarmContract.EXTRA_REPEAT_ATTEMPT, attempt)
            putExtra(AlarmContract.EXTRA_ORIGIN_AT, originAt)
            putExtra(AlarmContract.EXTRA_SCHEDULED_AT, scheduledAt)
        }

    private fun pending(ctx: Context, alarmId: Long, kind: Int, attempt: Int, originAt: Long, scheduledAt: Long): PendingIntent {
        val req = alarmId.toInt() + offsetFor(kind, attempt)
        return PendingIntent.getBroadcast(
            ctx, req, alarmIntent(ctx, alarmId, kind, attempt, originAt, scheduledAt),
            FLAGS,
        )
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

    private fun setAt(ctx: Context, alarmId: Long, triggerAt: Long, kind: Int, attempt: Int, originAt: Long, scheduledAt: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, alarmId, kind, attempt, originAt, scheduledAt)
        val showIntent = PendingIntent.getActivity(
            ctx, alarmId.toInt(), Intent(ctx, MainActivity::class.java),
            FLAGS
        )
        if (canScheduleExact(ctx)) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pi)
        } else {
            // Sin permiso de alarmas exactas: mejor esfuerzo del sistema (puede atrasarse).
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }
    }

    private fun indexNow() = Adherence.indexLogs(Db.allLogs())

    /** Programa la próxima ocurrencia de una alarma activa (soporta flotantes, planes y fin de curso). Devuelve el timestamp o null. */
    fun scheduleNext(ctx: Context, alarm: Alarm): Long? {
        if (!alarm.enabled || alarm.endedAt != null) return null
        val next = Schedule.nextOccurrence(alarm, indexNow(), System.currentTimeMillis() + 1500L) ?: return null
        setAt(ctx, alarm.id, next, KIND_NORMAL, 0, next, next)
        return next
    }

    fun scheduleSnooze(ctx: Context, alarmId: Long, originAt: Long) {
        val trigger = System.currentTimeMillis() + Prefs.snoozeMin * 60_000L
        setAt(ctx, alarmId, trigger, KIND_SNOOZE, 0, originAt, trigger)
    }

    /** Repetición automática si la dosis no se confirma (5, 10 o 5 y 10 minutos según Ajustes). */
    fun scheduleRepeat(ctx: Context, alarmId: Long, attempt: Int, originAt: Long) {
        val mode = Prefs.repeatMode
        if (mode == "off") return
        val delayMin: Int
        if (attempt <= 1) {
            if (mode !in setOf("5", "10", "5_10")) return
            delayMin = if (mode == "10") 10 else 5
        } else {
            if (mode != "5_10") return
            delayMin = 5
        }
        val trigger = System.currentTimeMillis() + delayMin * 60_000L
        setAt(ctx, alarmId, trigger, KIND_REPEAT, attempt.coerceIn(1, 2), originAt, originAt)
    }

    /** Cancela posponer y repeticiones pendientes (sin tocar la próxima ocurrencia normal). */
    fun cancelFollowups(ctx: Context, alarmId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        cancelPi(am, ctx, alarmId, KIND_SNOOZE, 0, 0L, 0L)
        cancelPi(am, ctx, alarmId, KIND_REPEAT, 1, 0L, 0L)
        cancelPi(am, ctx, alarmId, KIND_REPEAT, 2, 0L, 0L)
    }

    private fun cancelPi(am: AlarmManager, ctx: Context, alarmId: Long, kind: Int, attempt: Int, originAt: Long, scheduledAt: Long) {
        val req = alarmId.toInt() + offsetFor(kind, attempt)
        val pi = PendingIntent.getBroadcast(
            ctx, req, alarmIntent(ctx, alarmId, kind, attempt, originAt, scheduledAt),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun cancel(ctx: Context, alarmId: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        cancelPi(am, ctx, alarmId, KIND_NORMAL, 0, 0L, 0L)
        cancelFollowups(ctx, alarmId)
        Notifications.cancel(ctx, alarmId)
    }

    // ---------- prueba de confiabilidad ----------
    fun scheduleTest(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, AlarmContract.TEST_ALARM_REQ,
            Intent(ctx, TestAlarmReceiver::class.java).apply { action = AlarmContract.ACTION_TEST_ALARM },
            FLAGS,
        )
        val showIntent = PendingIntent.getActivity(ctx, AlarmContract.TEST_ALARM_REQ, Intent(ctx, MainActivity::class.java), FLAGS)
        val trigger = System.currentTimeMillis() + 60_000L
        if (canScheduleExact(ctx)) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, showIntent), pi)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        } else {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    fun cancelTest(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, AlarmContract.TEST_ALARM_REQ,
            Intent(ctx, TestAlarmReceiver::class.java).apply { action = AlarmContract.ACTION_TEST_ALARM },
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) { am.cancel(pi); pi.cancel() }
        Notifications.cancelTest(ctx)
    }
}