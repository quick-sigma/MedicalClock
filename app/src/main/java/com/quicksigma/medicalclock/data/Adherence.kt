package com.quicksigma.medicalclock.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

data class ExpectedDose(
    val alarmId: Long,
    val treatmentId: Long,
    val medName: String,
    val doseLabel: String,
    val scheduledAt: Long,
    val status: String, // taken | skipped | missed | snoozed | upcoming
)

data class PeriodStats(
    val expected: Int,
    val taken: Int,
    val skipped: Int,
    val missed: Int,
    val pending: Int,
    val pct: Int?,
)

data class TreatmentStats(
    val total: PeriodStats,
    val last7: PeriodStats,
    val last30: PeriodStats,
    val streak: Int,
    val lastTaken: Long?,
)

data class DayInfo(
    val dayKey: Int,
    val day: Int,
    val inMonth: Boolean,
    val expected: Int,
    val taken: Int,
    val skipped: Int,
    val missed: Int,
    val upcoming: Int,
    val state: String, // none | taken | partial | missed | upcoming
)

object Adherence {
    const val DAY_MS = 86_400_000L
    private val LOCALE = Locale("es", "CL")

    fun startOfDay(ms: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun nextDayStart(ms: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = startOfDay(ms)
        c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    fun dayKey(ms: Long): Int {
        val c = Calendar.getInstance(); c.timeInMillis = ms
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
    }

    fun keyToStart(key: Int): Long {
        val c = Calendar.getInstance()
        c.set(key / 10000, (key / 100) % 100 - 1, key % 100, 0, 0, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun keyToIso(key: Int): String = String.format(Locale.US, "%04d-%02d-%02d", key / 10000, (key / 100) % 100, key % 100)

    fun isoToKey(iso: String?): Int? {
        if (iso.isNullOrBlank()) return null
        val p = iso.trim().split("-")
        if (p.size != 3) return null
        val y = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        val d = p[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return y * 10000 + m * 100 + d
    }

    fun formatIsoHuman(iso: String?): String {
        val key = isoToKey(iso) ?: return ""
        val c = Calendar.getInstance(); c.timeInMillis = keyToStart(key)
        return SimpleDateFormat("d MMM yyyy", LOCALE).format(Date(c.timeInMillis))
    }

    fun formatTime(ms: Long): String = SimpleDateFormat("HH:mm", LOCALE).format(Date(ms))

    fun formatMinute(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60)

    fun formatDayMs(ms: Long, now: Long): String {
        val d = dayKey(ms); val today = dayKey(now)
        return when {
            d == today -> "hoy"
            d == dayKey(now + DAY_MS) -> "mañana"
            d == dayKey(now - DAY_MS) -> "ayer"
            else -> SimpleDateFormat("d MMM", LOCALE).format(Date(ms))
        }
    }

    fun monthLabel(year: Int, month0: Int): String {
        val c = Calendar.getInstance(); c.set(year, month0, 1)
        val s = SimpleDateFormat("MMMM yyyy", LOCALE).format(Date(c.timeInMillis))
        return s.replaceFirstChar { if (it.isLowerCase()) it.titlecase(LOCALE) else it.toString() }
    }

    fun isSameDay(ms: Long, now: Long): Boolean = dayKey(ms) == dayKey(now)

    fun countdown(ms: Long, now: Long): String {
        var diff = ms - now
        if (diff <= 0) return "ahora"
        val days = diff / DAY_MS
        diff %= DAY_MS
        val hours = diff / 3_600_000L
        val mins = (diff % 3_600_000L) / 60_000L
        return when {
            days > 0 -> "en ${days} d ${hours} h"
            hours > 0 -> "en ${hours} h ${mins} min"
            mins > 0 -> "en ${mins} min"
            else -> "en menos de 1 min"
        }
    }

    // ---------- ocurrencias de una alarma ----------
    fun anchor(alarm: Alarm): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = startOfDay(alarm.createdAt)
        c.set(Calendar.HOUR_OF_DAY, alarm.startMinute / 60)
        c.set(Calendar.MINUTE, alarm.startMinute % 60)
        return c.timeInMillis
    }

    fun nextOccurrence(alarm: Alarm, now: Long): Long {
        val step = alarm.everyHours.coerceAtLeast(1) * 3_600_000L
        val anchor = anchor(alarm)
        if (anchor > now) return anchor
        val k = (now - anchor) / step + 1
        return anchor + k * step
    }

    /** Todas las ocurrencias esperadas de la alarma en [from, to), respetando su inicio y fin. */
    fun occurrences(alarm: Alarm, from: Long, to: Long): List<Long> {
        val step = alarm.everyHours.coerceIn(1, 72) * 3_600_000L
        val anchor = anchor(alarm)
        val startAt = maxOf(from, alarm.createdAt) // nunca se espera una toma anterior a la creación de la alarma
        val end = minOf(to, alarm.endedAt ?: Long.MAX_VALUE)
        if (end <= startAt || end <= anchor) return emptyList()
        var k = if (anchor >= startAt) 0L else ceil((startAt - anchor).toDouble() / step).toLong()
        if (k < 0) k = 0
        var t = anchor + k * step
        while (t < startAt) { k += 1; t = anchor + k * step }
        val out = ArrayList<Long>()
        while (t < end) {
            if (t >= startAt) out.add(t)
            k += 1
            t = anchor + k * step
        }
        return out
    }

    fun indexLogs(logs: List<DoseLog>): Map<Long, Map<Long, String>> {
        val m = HashMap<Long, HashMap<Long, String>>()
        for (l in logs) {
            m.getOrPut(l.alarmId) { HashMap() }[l.scheduledAt] = l.action
        }
        return m
    }

    fun statusOf(alarmId: Long, scheduledAt: Long, idx: Map<Long, Map<Long, String>>, now: Long): String {
        return when (val act = idx[alarmId]?.get(scheduledAt)) {
            "taken" -> "taken"
            "skipped" -> "skipped"
            "snoozed" -> "snoozed"
            else -> if (scheduledAt <= now) "missed" else "upcoming"
        }
    }

    fun normalized(status: String): String = if (status == "snoozed") "missed" else status

    fun periodStats(alarms: List<Alarm>, idx: Map<Long, Map<Long, String>>, from: Long, to: Long, now: Long): PeriodStats {
        var taken = 0; var skipped = 0; var missed = 0; var pending = 0
        for (a in alarms) {
            for (t in occurrences(a, from, to)) {
                val st = statusOf(a.id, t, idx, now)
                when (st) {
                    "taken" -> taken++
                    "skipped" -> skipped++
                    "missed", "snoozed" -> if (t <= now) missed++ else pending++
                    else -> pending++
                }
            }
        }
        val expected = taken + skipped + missed
        val pct = if (expected > 0) (taken * 100.0 / expected).roundToInt() else null
        return PeriodStats(expected, taken, skipped, missed, pending, pct)
    }

    fun streak(alarms: List<Alarm>, idx: Map<Long, Map<Long, String>>, now: Long): Int {
        if (alarms.isEmpty()) return 0
        var count = 0
        var dayStart = startOfDay(now)
        val cal = Calendar.getInstance()
        for (i in 0 until 366) {
            val dayEnd = nextDayStart(dayStart)
            var due = 0
            var taken = 0
            for (a in alarms) {
                for (t in occurrences(a, dayStart, dayEnd)) {
                    if (t <= now) {
                        due++
                        if (statusOf(a.id, t, idx, now) == "taken") taken++
                    }
                }
            }
            if (due > 0) {
                if (taken == due) count++ else break
            }
            cal.timeInMillis = dayStart
            cal.add(Calendar.DAY_OF_MONTH, -1)
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            dayStart = cal.timeInMillis
        }
        return count
    }

    fun bestStreak(alarms: List<Alarm>, logs: List<DoseLog>, now: Long): Int {
        if (alarms.isEmpty()) return 0
        val idx = indexLogs(logs)
        var cur = 0; var best = 0
        var dayStart = startOfDay(alarms.minOf { it.createdAt })
        val todayStart = startOfDay(now)
        var guard = 0
        while (dayStart <= todayStart && guard < 800) {
            guard++
            val dayEnd = nextDayStart(dayStart)
            var due = 0; var taken = 0
            for (a in alarms) {
                for (t in occurrences(a, dayStart, dayEnd)) {
                    if (t <= now) {
                        due++
                        if (statusOf(a.id, t, idx, now) == "taken") taken++
                    }
                }
            }
            if (due > 0) {
                if (taken == due) {
                    cur++
                    if (cur > best) best = cur
                } else cur = 0
            }
            dayStart = dayEnd
        }
        return best
    }

    fun treatmentStats(alarmsAll: List<Alarm>, logs: List<DoseLog>, now: Long): TreatmentStats {
        val idx = indexLogs(logs)
        val total = periodStats(alarmsAll, idx, 0L, now, now)
        val last7 = periodStats(alarmsAll, idx, now - 7 * DAY_MS, now, now)
        val last30 = periodStats(alarmsAll, idx, now - 30 * DAY_MS, now, now)
        val st = streak(alarmsAll, idx, now)
        val lastTaken = logs.filter { it.action == "taken" }.maxOfOrNull { it.actedAt }
        return TreatmentStats(total, last7, last30, st, lastTaken)
    }

    fun expectedDoses(pairs: List<ActiveAlarm>, logs: List<DoseLog>, from: Long, to: Long, now: Long): List<ExpectedDose> {
        val idx = indexLogs(logs)
        val out = ArrayList<ExpectedDose>()
        for (p in pairs) {
            for (t in occurrences(p.alarm, from, to)) {
                out.add(
                    ExpectedDose(
                        alarmId = p.alarm.id,
                        treatmentId = p.treatment.id,
                        medName = p.treatment.title.ifBlank { "Medicamento" },
                        doseLabel = p.alarm.doseLabel,
                        scheduledAt = t,
                        status = statusOf(p.alarm.id, t, idx, now),
                    )
                )
            }
        }
        out.sortBy { it.scheduledAt }
        return out
    }

    fun monthCells(year: Int, month0: Int, alarms: List<Alarm>, logs: List<DoseLog>, now: Long): List<DayInfo> {
        val idx = indexLogs(logs)
        val first = Calendar.getInstance().apply {
            set(year, month0, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDow = first.get(Calendar.DAY_OF_WEEK) // 1=domingo..7=sábado
        val offset = (firstDow + 5) % 7 // lunes = 0
        val cells = ArrayList<DayInfo>()
        for (i in 0 until offset) cells.add(DayInfo(0, 0, false, 0, 0, 0, 0, 0, "blank"))
        for (d in 1..daysInMonth) {
            val c = Calendar.getInstance().apply {
                set(year, month0, d, 0, 0, 0); set(Calendar.MILLISECOND, 0)
            }
            val ds = c.timeInMillis
            c.add(Calendar.DAY_OF_MONTH, 1)
            val de = c.timeInMillis
            var expected = 0; var taken = 0; var skipped = 0; var missed = 0; var upcoming = 0
            for (a in alarms) {
                for (t in occurrences(a, ds, de)) {
                    expected++
                    when (statusOf(a.id, t, idx, now)) {
                        "taken" -> taken++
                        "skipped" -> skipped++
                        "snoozed", "missed" -> { if (t <= now) missed++ else upcoming++ }
                        else -> upcoming++
                    }
                }
            }
            val state = when {
                expected == 0 -> "none"
                taken == expected -> "taken"
                taken > 0 -> "partial"
                skipped + missed > 0 -> if (upcoming > 0) "partial" else "missed"
                else -> "upcoming"
            }
            val key = year * 10000 + (month0 + 1) * 100 + d
            cells.add(DayInfo(key, d, true, expected, taken, skipped, missed, upcoming, state))
        }
        while (cells.size % 7 != 0) cells.add(DayInfo(0, 0, false, 0, 0, 0, 0, 0, "blank"))
        return cells
    }

    fun statusLabel(status: String): String = when (status) {
        "taken" -> "Tomada"
        "skipped" -> "Saltada"
        "missed" -> "Sin registro"
        "snoozed" -> "Pospuesta"
        "upcoming" -> "Programada"
        else -> status
    }
}
