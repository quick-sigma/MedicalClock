package com.quicksigma.medicalclock.alarm

import android.content.Context
import android.content.Intent
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.LogIndex
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.widget.WidgetAndOngoing

/** Operaciones de confirmar/posponer dosis, incluyendo grupos de tomas a la misma hora. */
object DoseActions {
    fun medNameOf(alarm: Alarm): String {
        if (alarm.treatmentId > 0) {
            Db.getTreatment(alarm.treatmentId)?.title?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return alarm.title.takeIf { it.isNotBlank() } ?: "Medicamento"
    }

    private fun itemFor(alarm: Alarm, at: Long, idx: LogIndex): GroupItem = GroupItem(
        alarmId = alarm.id,
        treatmentId = if (alarm.treatmentId > 0) alarm.treatmentId else 0L,
        medName = medNameOf(alarm),
        doseLabel = Schedule.doseLabelAt(alarm, idx, at),
        scheduledAt = at,
    )

    /** Tomas que corresponden al mismo momento (misma hora programada) y siguen sin registro. */
    fun groupAt(primary: Alarm, logicalAt: Long, idx: LogIndex): List<GroupItem> {
        val out = ArrayList<GroupItem>()
        out.add(itemFor(primary, logicalAt, idx))
        for (a in Db.activeAlarms()) {
            if (a.id == primary.id) continue
            val occ = Schedule.occurrences(a, idx, logicalAt - 2500L, logicalAt + 2500L, limit = 1).firstOrNull() ?: continue
            if (Math.abs(occ - logicalAt) > 2500L) continue
            val act = idx.actionOf(a.id, occ)
            if (act == "taken" || act == "skipped") continue
            out.add(itemFor(a, occ, idx))
        }
        out.sortBy { it.medName.lowercase() }
        return out
    }

    private fun broadcastDone(ctx: Context, alarmId: Long, logicalAt: Long) {
        val done = Intent(AlarmContract.ACTION_DOSE_DONE).setPackage(ctx.packageName).apply {
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_LOGICAL_AT, logicalAt)
        }
        ctx.sendBroadcast(done)
    }

    /** Marca como tomadas todas las dosis del grupo (o solo la principal si es única). */
    fun take(ctx: Context, alarmId: Long, logicalAt: Long) {
        val primary = Db.getAlarm(alarmId) ?: return
        val idx = Adherence.indexLogs(Db.allLogs())
        val group = groupAt(primary, logicalAt, idx)
        val now = System.currentTimeMillis()
        for (g in group) {
            Db.logDose(g.alarmId, g.treatmentId, g.medName, g.doseLabel, g.scheduledAt, "taken", now)
            AlarmScheduler.cancelFollowups(ctx, g.alarmId)
            Notifications.cancel(ctx, g.alarmId)
            val updated = Db.getAlarm(g.alarmId)
            if (updated != null) AlarmScheduler.scheduleNext(ctx, updated)
        }
        Notifications.cancelGroup(ctx, logicalAt)
        broadcastDone(ctx, alarmId, logicalAt)
        InventoryAlerts.checkAndNotify(ctx)
        WidgetAndOngoing.update(ctx)
    }

    /** Pospone una o varias dosis del grupo. */
    fun snooze(ctx: Context, alarmId: Long, logicalAt: Long) {
        val primary = Db.getAlarm(alarmId) ?: return
        val idx = Adherence.indexLogs(Db.allLogs())
        val group = groupAt(primary, logicalAt, idx)
        val now = System.currentTimeMillis()
        for (g in group) {
            Db.logDose(g.alarmId, g.treatmentId, g.medName, g.doseLabel, g.scheduledAt, "snoozed", now)
            AlarmScheduler.cancelFollowups(ctx, g.alarmId)
            Notifications.cancel(ctx, g.alarmId)
            AlarmScheduler.scheduleSnooze(ctx, g.alarmId, g.scheduledAt)
        }
        Notifications.cancelGroup(ctx, logicalAt)
        broadcastDone(ctx, alarmId, logicalAt)
        WidgetAndOngoing.update(ctx)
    }

    /** Marca el grupo como saltado ("no me lo tomé" / "no lo voy a tomar") y lo guarda en las estadísticas. */
    fun skip(ctx: Context, alarmId: Long, logicalAt: Long, reason: String = SkipReasons.DID_NOT_TAKE, note: String = "") {
        val primary = Db.getAlarm(alarmId) ?: return
        val idx = Adherence.indexLogs(Db.allLogs())
        val group = groupAt(primary, logicalAt, idx)
        val now = System.currentTimeMillis()
        for (g in group) {
            Db.logDose(
                g.alarmId, g.treatmentId, g.medName, g.doseLabel, g.scheduledAt,
                "skipped", now, reason = reason, note = note,
            )
            AlarmScheduler.cancelFollowups(ctx, g.alarmId)
            Notifications.cancel(ctx, g.alarmId)
            val updated = Db.getAlarm(g.alarmId)
            if (updated != null) AlarmScheduler.scheduleNext(ctx, updated)
        }
        Notifications.cancelGroup(ctx, logicalAt)
        broadcastDone(ctx, alarmId, logicalAt)
        WidgetAndOngoing.update(ctx)
    }
}