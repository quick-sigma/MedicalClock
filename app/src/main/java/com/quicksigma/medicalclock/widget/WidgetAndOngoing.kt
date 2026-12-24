package com.quicksigma.medicalclock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmContract
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.DoseActions
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.ui.MainActivity

data class NextInfo(
    val alarmId: Long = 0L,
    val treatmentId: Long = 0L,
    val logicalAt: Long = 0L,
    val medName: String = "",
    val doseLabel: String = "",
    val displayAt: Long? = null,
    val due: Boolean = false,
) {
    val hasDose: Boolean get() = displayAt != null
    fun oneLine(now: Long): String = if (!hasDose) "Sin tomas pendientes" else {
        val prefix = if (due) "Ahora" else Adherence.countdown(displayAt!!, now)
        "$prefix · ${Adherence.formatTime(displayAt!!)} · $medName" + if (doseLabel.isNotBlank()) " ($doseLabel)" else ""
    }
    fun tileText(now: Long): String = if (!hasDose) "Sin tomas pendientes" else {
        (if (due) "Tomar " else "Próx. ") + Adherence.formatTime(displayAt!!) + " · " + medName
    }
}

/** Calcula la próxima toma y actualiza widget, notificación persistente y (si aplica) el mosaico rápido. */
object WidgetAndOngoing {
    fun compute(): NextInfo {
        val now = System.currentTimeMillis()
        val alarms = Db.activeAlarms()
        if (alarms.isEmpty()) return NextInfo()
        val idx = Adherence.indexLogs(Db.allLogs())
        var bestAt: Long? = null
        var best: NextInfo? = null
        var dueAt: Long? = null
        var due: NextInfo? = null
        val grace = Prefs.missedAfterMin * 60_000L
        for (a in alarms) {
            val next = Schedule.nextOccurrence(a, idx, now) ?: continue
            if (bestAt == null || next < bestAt) {
                bestAt = next
                best = NextInfo(a.id, if (a.treatmentId > 0) a.treatmentId else 0L, next, DoseActions.medNameOf(a), Schedule.doseLabelAt(a, idx, next), next, false)
            }
            val occ = Schedule.occurrences(a, idx, now - grace, now + 60_000L, limit = 4)
            for (t in occ) {
                val st = Adherence.statusOf(a.id, t, idx, now, Prefs.missedAfterMin)
                if (st == "due" || st == "missed") {
                    if (dueAt == null || t < dueAt) {
                        dueAt = t
                        due = NextInfo(a.id, if (a.treatmentId > 0) a.treatmentId else 0L, t, DoseActions.medNameOf(a), Schedule.doseLabelAt(a, idx, t), t, true)
                    }
                    break
                }
            }
        }
        return due ?: best ?: NextInfo()
    }

    fun update(ctx: Context) {
        try {
            val info = compute()
            val now = System.currentTimeMillis()
            val ongoing = if (info.hasDose) {
                (if (info.due) "Toma pendiente: " else "Próxima toma: ") + Adherence.formatTime(info.displayAt!!) + " · " + info.medName +
                    (if (info.doseLabel.isNotBlank()) " · " + info.doseLabel else "") +
                    (if (!info.due) " (" + Adherence.countdown(info.displayAt!!, now) + ")" else "")
            } else null
            Notifications.updateOngoing(ctx, ongoing)
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, MedicalClockWidgetProvider::class.java))
            for (id in ids) pushWidget(ctx, mgr, id, info, now)
        } catch (_: Exception) {
        }
    }

    private fun flags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun pushWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int, info: NextInfo, now: Long) {
        val views = RemoteViews(ctx.packageName, R.layout.widget_medicalclock)
        val openIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(ctx, AlarmContract.OPEN_REQ + 10, openIntent, flags())
        views.setOnClickPendingIntent(R.id.widgetRoot, openPi)
        if (!info.hasDose) {
            views.setTextViewText(R.id.tvWidgetLabel, "MEDICALCLOCK")
            views.setTextViewText(R.id.tvWidgetTime, "—")
            views.setTextViewText(R.id.tvWidgetMed, "Sin tomas pendientes")
            views.setTextViewText(R.id.tvWidgetDose, "Agrega una alarma en la app")
            views.setViewVisibility(R.id.btnWidgetTake, View.GONE)
        } else {
            views.setTextViewText(R.id.tvWidgetLabel, if (info.due) "PARA TOMAR · AHORA" else "PRÓXIMA TOMA · " + Adherence.countdown(info.displayAt!!, now).uppercase(java.util.Locale("es", "CL")))
            views.setTextViewText(R.id.tvWidgetTime, Adherence.formatTime(info.displayAt!!))
            views.setTextViewText(R.id.tvWidgetMed, info.medName)
            views.setTextViewText(R.id.tvWidgetDose, info.doseLabel.ifBlank { "Toma programada" })
            views.setViewVisibility(R.id.btnWidgetTake, if (info.due) View.VISIBLE else View.GONE)
            if (info.due) {
                val takeIntent = Intent(ctx, com.quicksigma.medicalclock.alarm.DoseActionReceiver::class.java).apply {
                    action = AlarmContract.ACTION_TAKEN
                    putExtra(AlarmContract.EXTRA_ALARM_ID, info.alarmId)
                    putExtra(AlarmContract.EXTRA_TREATMENT_ID, info.treatmentId)
                    putExtra(AlarmContract.EXTRA_MED_NAME, info.medName)
                    putExtra(AlarmContract.EXTRA_DOSE_LABEL, info.doseLabel)
                    putExtra(AlarmContract.EXTRA_LOGICAL_AT, info.logicalAt)
                }
                val req = (info.alarmId.toInt() * 31 + (info.logicalAt / 60_000L).toInt()) and 0x00ffffff
                val takePi = PendingIntent.getBroadcast(ctx, 2_000_000 + req, takeIntent, flags())
                views.setOnClickPendingIntent(R.id.btnWidgetTake, takePi)
            }
        }
        mgr.updateAppWidget(widgetId, views)
    }
}