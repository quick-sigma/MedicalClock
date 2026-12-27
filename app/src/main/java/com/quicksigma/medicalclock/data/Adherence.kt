package com.quicksigma.medicalclock.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class ExpectedDose(
    val alarmId: Long,
    val treatmentId: Long,
    val medName: String,
    val doseLabel: String,
    val scheduledAt: Long,
    val status: String, // taken | skipped | missed | snoozed | due | upcoming
    val form: String = MedForm.COMPRIMIDO,
    val actedAt: Long? = null,
    val excused: Boolean = false,
    val reason: String = "",
)

/** Conteo de tomas saltadas por motivo dentro de un periodo. */
data class SkipReasonCount(
    val reason: String,
    val count: Int,
    val justified: Boolean,
)

data class PeriodStats(
    val expected: Int,
    val taken: Int,
    val skipped: Int,
    val missed: Int,
    val pending: Int,
    val pct: Int?,
    val late: Int = 0,
    val justifiedSkipped: Int = 0,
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

/** Índice de registros por alarma y hora programada. */
data class LogIndex(
    val action: Map<Long, Map<Long, String>>,
    val actedAt: Map<Long, Map<Long, Long>>,
    val logs: Map<Long, Map<Long, DoseLog>>,
) {
    operator fun get(alarmId: Long): Map<Long, String>? = action[alarmId]
    fun logOf(alarmId: Long, scheduledAt: Long): DoseLog? = logs[alarmId]?.get(scheduledAt)
    fun actionOf(alarmId: Long, scheduledAt: Long): String? = action[alarmId]?.get(scheduledAt)

    companion object {
        val EMPTY = LogIndex(emptyMap(), emptyMap(), emptyMap())
    }
}

object Adherence {
    const val DAY_MS = 86_400_000L
    private val LOCALE = Locale("es", "CL")

    fun startOfDay(ms: Long): Long = Schedule.startOfDay(ms)
    fun nextDayStart(ms: Long): Long = Schedule.nextDayStart(ms)
    fun anchor(alarm: Alarm): Long = Schedule.anchor(alarm)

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
    fun formatDate(ms: Long): String = SimpleDateFormat("d MMM yyyy", LOCALE).format(Date(ms))
    fun formatDateShort(ms: Long): String = SimpleDateFormat("d MMM", LOCALE).format(Date(ms))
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

    // ---------- pautas ----------
    fun nextOccurrence(alarm: Alarm, idx: LogIndex, now: Long): Long? = Schedule.nextOccurrence(alarm, idx, now)

    fun occurrences(alarm: Alarm, idx: LogIndex, from: Long, to: Long): List<Long> =
        Schedule.occurrences(alarm, idx, from, to)

    fun indexLogs(logs: List<DoseLog>): LogIndex {
        val act = HashMap<Long, HashMap<Long, String>>()
        val acted = HashMap<Long, HashMap<Long, Long>>()
        val full = HashMap<Long, HashMap<Long, DoseLog>>()
        for (l in logs) {
            act.getOrPut(l.alarmId) { HashMap() }[l.scheduledAt] = l.action
            acted.getOrPut(l.alarmId) { HashMap() }[l.scheduledAt] = l.actedAt
            full.getOrPut(l.alarmId) { HashMap() }[l.scheduledAt] = l
        }
        return LogIndex(act, acted, full)
    }

    // ---------- estados y motivos ----------
    fun isExcusedSkip(log: DoseLog?): Boolean =
        log != null && log.action == "skipped" && log.reason in SkipReasons.JUSTIFIED

    fun isLate(log: DoseLog?, lateAfterMin: Int = 60): Boolean =
        log != null && log.action == "taken" && log.actedAt - log.scheduledAt >= lateAfterMin * 60_000L

    fun statusOf(alarmId: Long, scheduledAt: Long, idx: LogIndex, now: Long, missedAfterMin: Int = 180): String {
        return when (idx.actionOf(alarmId, scheduledAt)) {
            "taken" -> "taken"
            "skipped" -> "skipped"
            "snoozed" -> "snoozed"
            else -> when {
                scheduledAt > now -> "upcoming"
                scheduledAt + missedAfterMin * 60_000L <= now -> "missed"
                else -> "due"
            }
        }
    }

    fun normalized(status: String): String = if (status == "snoozed") "missed" else status

    fun periodStats(
        alarms: List<Alarm>, idx: LogIndex, from: Long, to: Long, now: Long,
        missedAfterMin: Int = 180, lateAfterMin: Int = 60,
    ): PeriodStats {
        var taken = 0; var skipped = 0; var missed = 0; var pending = 0; var late = 0; var excused = 0
        for (a in alarms) {
            for (t in Schedule.occurrences(a, idx, from, to)) {
                val log = idx.logOf(a.id, t)
                val st = statusOf(a.id, t, idx, now, missedAfterMin)
                when (st) {
                    "taken" -> { taken++; if (isLate(log, lateAfterMin)) late++ }
                    "skipped" -> { skipped++; if (isExcusedSkip(log)) excused++ }
                    "missed", "snoozed" -> if (t <= now) missed++ else pending++
                    else -> pending++
                }
            }
        }
        val expected = taken + skipped + missed
        val pct = if (expected > 0) (taken * 100.0 / expected).roundToInt() else null
        return PeriodStats(expected, taken, skipped, missed, pending, pct, late, excused)
    }

    /** Reparto de tomas saltadas por motivo dentro de [from, to). */
    fun skipReasonCounts(
        alarms: List<Alarm>, idx: LogIndex, from: Long, to: Long, now: Long,
    ): List<SkipReasonCount> {
        val counts = LinkedHashMap<String, Int>()
        for (a in alarms) {
            for (t in Schedule.occurrences(a, idx, from, to)) {
                if (t > now) continue
                val log = idx.logOf(a.id, t) ?: continue
                if (log.action != "skipped") continue
                counts[log.reason] = (counts[log.reason] ?: 0) + 1
            }
        }
        val order = SkipReasons.ALL.withIndex().associate { it.value to it.index }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { order[it.key] ?: Int.MAX_VALUE }
                    .thenBy { it.key }
            )
            .map { SkipReasonCount(it.key, it.value, it.key in SkipReasons.JUSTIFIED) }
    }

    /** Devuelve (dosis confirmadas del día, si todas están ok). Las dosis dentro del margen de gracia no rompen la racha. */
    private fun daySummary(
        alarms: List<Alarm>, idx: LogIndex, dayStart: Long, now: Long, missedAfterMin: Int,
    ): Pair<Int, Boolean> {
        val dayEnd = Schedule.nextDayStart(dayStart)
        var confirmed = 0
        var ok = true
        for (a in alarms) {
            for (t in Schedule.occurrences(a, idx, dayStart, dayEnd)) {
                if (t > now) continue
                val log = idx.logOf(a.id, t)
                when (statusOf(a.id, t, idx, now, missedAfterMin)) {
                    "taken" -> confirmed++
                    "skipped" -> {
                        confirmed++
                        if (!isExcusedSkip(log)) ok = false
                    }
                    "missed" -> { confirmed++; ok = false }
                    "snoozed" -> if (t + missedAfterMin * 60_000L <= now) { confirmed++; ok = false }
                    else -> { /* dentro del margen de gracia: aún no cuenta */ }
                }
            }
        }
        return Pair(confirmed, ok)
    }

    fun streak(alarms: List<Alarm>, idx: LogIndex, now: Long, missedAfterMin: Int = 180): Int {
        if (alarms.isEmpty()) return 0
        var count = 0
        var dayStart = startOfDay(now)
        for (i in 0 until 400) {
            val (confirmed, ok) = daySummary(alarms, idx, dayStart, now, missedAfterMin)
            if (confirmed > 0) {
                if (ok) count++ else break
            }
            dayStart = shiftDay(dayStart, -1)
        }
        return count
    }

    fun bestStreak(alarms: List<Alarm>, logs: List<DoseLog>, now: Long, missedAfterMin: Int = 180): Int {
        if (alarms.isEmpty()) return 0
        val idx = indexLogs(logs)
        val earliest = alarms.minOf { maxOf(it.createdAt, it.startDate ?: Long.MIN_VALUE) }
        var dayStart = startOfDay(earliest)
        val todayStart = startOfDay(now)
        var cur = 0; var best = 0; var guard = 0
        while (dayStart <= todayStart && guard < 1500) {
            guard++
            val (confirmed, ok) = daySummary(alarms, idx, dayStart, now, missedAfterMin)
            if (confirmed > 0) {
                if (ok) { cur++; if (cur > best) best = cur } else cur = 0
            }
            dayStart = Schedule.nextDayStart(dayStart)
        }
        return best
    }

    private fun shiftDay(dayStart: Long, delta: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = dayStart
        c.add(Calendar.DAY_OF_MONTH, delta)
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun treatmentStats(
        alarmsAll: List<Alarm>, logs: List<DoseLog>, now: Long,
        missedAfterMin: Int = 180, lateAfterMin: Int = 60,
    ): TreatmentStats {
        val idx = indexLogs(logs)
        val total = periodStats(alarmsAll, idx, 0L, now, now, missedAfterMin, lateAfterMin)
        val last7 = periodStats(alarmsAll, idx, now - 7 * DAY_MS, now, now, missedAfterMin, lateAfterMin)
        val last30 = periodStats(alarmsAll, idx, now - 30 * DAY_MS, now, now, missedAfterMin, lateAfterMin)
        val st = streak(alarmsAll, idx, now, missedAfterMin)
        val lastTaken = logs.filter { it.action == "taken" }.maxOfOrNull { it.actedAt }
        return TreatmentStats(total, last7, last30, st, lastTaken)
    }

    fun expectedDoses(
        pairs: List<ActiveAlarm>, logs: List<DoseLog>, from: Long, to: Long, now: Long,
        missedAfterMin: Int = 180,
    ): List<ExpectedDose> {
        val idx = indexLogs(logs)
        val out = ArrayList<ExpectedDose>()
        for (p in pairs) {
            for (t in Schedule.occurrences(p.alarm, idx, from, to)) {
                val log = idx.logOf(p.alarm.id, t)
                out.add(
                    ExpectedDose(
                        alarmId = p.alarm.id,
                        treatmentId = p.treatment.id,
                        medName = p.treatment.title.takeIf { it.isNotBlank() }
                            ?: p.alarm.title.takeIf { it.isNotBlank() } ?: "Medicamento",
                        doseLabel = Schedule.doseLabelAt(p.alarm, idx, t),
                        scheduledAt = t,
                        status = statusOf(p.alarm.id, t, idx, now, missedAfterMin),
                        form = p.alarm.form,
                        actedAt = if (log?.action == "taken") log.actedAt else null,
                        excused = isExcusedSkip(log),
                        reason = log?.reason.orEmpty(),
                    )
                )
            }
        }
        out.sortBy { it.scheduledAt }
        return out
    }

    fun monthCells(
        year: Int, month0: Int, alarms: List<Alarm>, logs: List<DoseLog>, now: Long,
        missedAfterMin: Int = 180,
    ): List<DayInfo> {
        val idx = indexLogs(logs)
        val first = Calendar.getInstance().apply {
            set(year, month0, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0)
        }
        val daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstDow = first.get(Calendar.DAY_OF_WEEK)
        val offset = (firstDow + 5) % 7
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
                for (t in Schedule.occurrences(a, idx, ds, de)) {
                    expected++
                    when (statusOf(a.id, t, idx, now, missedAfterMin)) {
                        "taken" -> taken++
                        "skipped" -> skipped++
                        "snoozed", "missed" -> missed++
                        else -> upcoming++
                    }
                }
            }
            val state = when {
                expected == 0 -> "none"
                taken == expected -> "taken"
                taken > 0 -> "partial"
                missed + skipped > 0 -> if (upcoming > 0) "partial" else "missed"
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
        "due" -> "Pendiente"
        "upcoming" -> "Programada"
        else -> status
    }

    fun displayLabel(status: String, log: DoseLog?, lateAfterMin: Int = 60): String = when (status) {
        "taken" -> if (isLate(log, lateAfterMin)) "Tomada tarde" else "Tomada"
        "skipped" -> when {
            isExcusedSkip(log) -> "Saltada (justificada)"
            log?.reason == SkipReasons.DID_NOT_TAKE -> "No me lo tomé"
            log?.reason == SkipReasons.WONT_TAKE -> "No lo voy a tomar"
            else -> "Saltada"
        }
        else -> statusLabel(status)
    }
}