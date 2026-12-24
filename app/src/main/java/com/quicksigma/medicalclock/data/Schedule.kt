package com.quicksigma.medicalclock.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Motor de pautas de MedicalClock.
 * - legacy `interval`: cada N horas desde la primera toma (con ventana diaria y opción flotante).
 * - `times`: horas fijas del día (cada una con etiqueta y dosis opcional).
 * - `every_days`: cada N días a una hora.
 * - `plan`: pasos sucesivos de dosis (por días o por número de dosis) sobre el intervalo base.
 * Opciones comunes: días de la semana, ciclo activo/pausa, fecha de inicio y fecha de término.
 * No recomienda pautas: solo calcula las que la persona registra.
 */
object Schedule {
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

    private fun minuteOfDay(ms: Long): Int {
        val c = Calendar.getInstance(); c.timeInMillis = ms
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** 0 = lunes ... 6 = domingo. */
    private fun weekdayMon0(ms: Long): Int {
        val c = Calendar.getInstance(); c.timeInMillis = ms
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    fun fmtMinute(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60)

    // ---------- códec compacto (sin org.json, funciona en pruebas JVM) ----------
    private fun esc(s: String): String = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) { sb.append(s[i + 1]); i += 2 }
            else { sb.append(ch); i++ }
        }
        return sb.toString()
    }
    private fun splitEsc(s: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) { cur.append(ch).append(s[i + 1]); i += 2 }
            else if (ch == sep) { out.add(cur.toString()); cur.setLength(0); i++ }
            else { cur.append(ch); i++ }
        }
        out.add(cur.toString())
        return out
    }

    fun encodeTimes(list: List<TimeSlot>): String =
        list.sortedBy { it.minute }.joinToString(";") { "${it.minute},${esc(it.label)},${esc(it.dose)}" }

    fun parseTimes(json: String): List<TimeSlot> {
        if (json.isBlank()) return emptyList()
        val out = ArrayList<TimeSlot>()
        for (rec in splitEsc(json, ';')) {
            if (rec.isBlank()) continue
            val f = splitEsc(rec, ',')
            if (f.isEmpty()) continue
            val m = f[0].toIntOrNull()?.coerceIn(0, 1439) ?: continue
            out.add(TimeSlot(m, f.getOrNull(1)?.let { unesc(it) } ?: "", f.getOrNull(2)?.let { unesc(it) } ?: ""))
        }
        return out.sortedBy { it.minute }
    }

    fun encodePlan(steps: List<PlanStep>): String =
        steps.joinToString(";") { "${esc(it.dose)},${it.days},${it.doses}" }

    fun parsePlan(json: String): List<PlanStep> {
        if (json.isBlank()) return emptyList()
        val out = ArrayList<PlanStep>()
        for (rec in splitEsc(json, ';')) {
            if (rec.isBlank()) continue
            val f = splitEsc(rec, ',')
            val dose = f.getOrNull(0)?.let { unesc(it) } ?: continue
            if (dose.isBlank()) continue
            out.add(PlanStep(dose, f.getOrNull(1)?.toIntOrNull() ?: 0, f.getOrNull(2)?.toIntOrNull() ?: 0))
        }
        return out
    }

    fun times(alarm: Alarm): List<TimeSlot> {
        val parsed = parseTimes(alarm.timesJson)
        if (parsed.isNotEmpty()) return parsed
        return listOf(TimeSlot(alarm.startMinute, "", alarm.doseLabel))
    }

    // ---------- cálculo de ocurrencias ----------
    fun anchor(alarm: Alarm): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = startOfDay(alarm.startDate ?: alarm.createdAt)
        c.set(Calendar.HOUR_OF_DAY, alarm.startMinute / 60)
        c.set(Calendar.MINUTE, alarm.startMinute % 60)
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun intervalMs(alarm: Alarm): Long = alarm.everyHours.coerceIn(1, 72) * 3_600_000L

    private fun snapWindow(alarm: Alarm, t: Long): Long {
        val ws = alarm.windowStart ?: return t
        val we = alarm.windowEnd ?: return t
        if (ws == we) return t
        val m = minuteOfDay(t)
        if (ws < we) {
            return when {
                m < ws -> t + (ws - m) * 60_000L
                m > we -> t + (1440 - m + ws) * 60_000L
                else -> t
            }
        } else {
            // ventana que cruza medianoche, p. ej. 22:00–06:00
            return if (m >= ws || m <= we) t else t + (ws - m) * 60_000L
        }
    }

    fun allowed(alarm: Alarm, t: Long): Boolean {
        val mask = alarm.weekdaysMask
        if (mask in 0..127 && (mask and 127) != 127) {
            if ((mask and (1 shl weekdayMon0(t))) == 0) return false
        }
        if (alarm.cycleOn > 0 && alarm.cycleOff > 0) {
            val base = startOfDay(alarm.cycleStart ?: alarm.startDate ?: alarm.createdAt)
            val day = Math.floorDiv(startOfDay(t) - base, DAY_MS)
            if (day < 0) return false
            if ((day % (alarm.cycleOn + alarm.cycleOff).toLong()) >= alarm.cycleOn) return false
        }
        return true
    }

    private fun planInfo(alarm: Alarm): Triple<List<PlanStep>, Boolean, Long> {
        val steps = parsePlan(alarm.planJson).map {
            if (it.doses > 0) it.copy(doses = it.doses, days = 0) else it.copy(days = it.days.coerceAtLeast(1), doses = 0)
        }
        val byDoses = steps.any { it.doses > 0 }
        val planStart = startOfDay(alarm.startDate ?: alarm.createdAt)
        return Triple(steps, byDoses, planStart)
    }

    private fun endLimit(alarm: Alarm, to: Long): Long {
        var end = to
        if (alarm.endedAt != null) end = minOf(end, alarm.endedAt)
        if (alarm.endDate != null) end = minOf(end, alarm.endDate)
        return end
    }

    /**
     * Ocurrencias esperadas de la alarma en [from, to), con su desplazamiento por tomas reales
     * cuando el intervalo es flotante y respetando plan, ciclo, días y fechas.
     * El índice de logs permite calcular el intervalo flotante.
     */
    fun occurrences(alarm: Alarm, idx: LogIndex, from: Long, to: Long, limit: Int = 4000): List<Long> {
        val hardStart = maxOf(from, alarm.createdAt, alarm.startDate ?: Long.MIN_VALUE)
        val end = minOf(endLimit(alarm, to), Long.MAX_VALUE - 1)
        if (end <= hardStart) return emptyList()
        val out = ArrayList<Long>()
        when (alarm.scheduleType) {
            ScheduleType.TIMES -> {
                val slots = times(alarm)
                var day = startOfDay(maxOf(alarm.createdAt, alarm.startDate ?: alarm.createdAt))
                var guard = 0
                while (day < end && guard < 40_000) {
                    guard++
                    for (s in slots) {
                        val t = day + s.minute * 60_000L
                        if (t >= hardStart && t < end && t >= alarm.createdAt && allowed(alarm, t)) {
                            out.add(t)
                            if (out.size >= limit) return out
                        }
                    }
                    day = nextDayStart(day)
                }
            }
            ScheduleType.DAYS -> {
                val step = maxOf(1, alarm.everyDays) * DAY_MS
                val anc = anchor(alarm)
                var k = if (anc >= hardStart) 0L else ceil((hardStart - anc).toDouble() / step).toLong()
                var t = anc + k * step
                while (t < end && out.size < limit) {
                    if (t >= hardStart && t >= alarm.createdAt && allowed(alarm, t)) out.add(t)
                    k++; t = anc + k * step
                }
            }
            ScheduleType.PLAN -> {
                val (steps, byDoses, planStart) = planInfo(alarm)
                val anc = anchor(alarm)
                val step = intervalMs(alarm)
                if (steps.isEmpty()) {
                    // plan vacío: se comporta como intervalo simple
                    return intervalOccurrences(alarm, idx, hardStart, end, limit, anchorOverride = anc, stepOverride = step)
                }
                if (byDoses) {
                    val total = steps.sumOf { it.doses }.coerceAtLeast(1)
                    var k = 0
                    var produced = 0
                    while (produced < total && out.size < limit) {
                        val t = anc + k * step
                        if (t >= end) break
                        if (t >= alarm.createdAt && allowed(alarm, t)) {
                            if (t >= hardStart) out.add(t)
                            produced++
                        } else if (t >= alarm.createdAt) {
                            // fuera de días permitidos/ciclo también consume paso
                            produced++
                        }
                        k++
                        if (k > 300_000) break
                    }
                } else {
                    val totalDays = steps.sumOf { it.days }.coerceAtLeast(1)
                    val planEnd = minOf(end, planStart + totalDays * DAY_MS)
                    var k = if (anc >= hardStart) 0L else ceil((hardStart - anc).toDouble() / step).toLong()
                    var t = anc + k * step
                    while (t < planEnd && out.size < limit) {
                        if (t >= hardStart && t >= alarm.createdAt && allowed(alarm, t)) out.add(t)
                        k++; t = anc + k * step
                    }
                }
            }
            else -> return intervalOccurrences(alarm, idx, hardStart, end, limit)
        }
        return out
    }

    private fun intervalOccurrences(
        alarm: Alarm, idx: LogIndex, hardStart: Long, end: Long, limit: Int,
        anchorOverride: Long? = null, stepOverride: Long? = null,
    ): List<Long> {
        val anc = anchorOverride ?: anchor(alarm)
        val step = stepOverride ?: intervalMs(alarm)
        val out = ArrayList<Long>()
        if (alarm.floating) {
            // Cadena desde el ancla: cada toma confirmada desplaza la siguiente.
            var t = snapWindow(alarm, anc)
            var guard = 0
            while (t < end && guard < 120_000 && out.size < limit) {
                guard++
                if (t >= hardStart && t >= alarm.createdAt && allowed(alarm, t) && t != out.lastOrNull()) {
                    out.add(t)
                    if (out.size >= limit) return out
                }
                val log = idx.logOf(alarm.id, t)
                val base = if (log != null && log.action == "taken" && log.actedAt > t) log.actedAt + step else t + step
                var next = snapWindow(alarm, base)
                if (next <= t) next = t + step
                t = next
            }
            return out
        }
        var k = if (anc >= hardStart) 0L else ceil((hardStart - anc).toDouble() / step).toLong()
        if (k < 0) k = 0
        var guard = 0
        var lastAdded = Long.MIN_VALUE
        while (guard < 200_000 && out.size < limit) {
            guard++
            val raw = anc + k * step
            if (raw >= end) break
            val t = snapWindow(alarm, raw)
            if (t >= end) break
            if (t >= hardStart && t >= alarm.createdAt && allowed(alarm, t) && t != lastAdded) {
                out.add(t)
                lastAdded = t
                if (out.size >= limit) break
            }
            // avanzar al menos un paso (evita bucles si la ventana colapsa)
            k = maxOf(k + 1, if (t > raw) (t - anc) / step else k + 1)
        }
        return out
    }

    /** Próxima ocurrencia estrictamente posterior a [now], o null si la pauta terminó/está en pausa. */
    fun nextOccurrence(alarm: Alarm, idx: LogIndex, now: Long): Long? {
        if (!alarm.enabled || alarm.endedAt != null) return null
        if (alarm.endDate != null && alarm.endDate <= now) return null
        val horizon = maxOf(
            now + 800L * DAY_MS,
            (alarm.endDate ?: 0L) + DAY_MS,
            alarm.createdAt + 30L * DAY_MS,
        )
        return occurrences(alarm, idx, now + 1L, horizon, limit = 1).firstOrNull()
    }

    /** Etiqueta de dosis para una ocurrencia concreta (soporta dosis por horario y planes por pasos). */
    fun doseLabelAt(alarm: Alarm, idx: LogIndex, at: Long): String {
        when (alarm.scheduleType) {
            ScheduleType.TIMES -> {
                val m = minuteOfDay(at)
                val slot = times(alarm).firstOrNull { it.minute == m }
                val d = slot?.dose?.takeIf { it.isNotBlank() }
                if (d != null) return d
            }
            ScheduleType.PLAN -> {
                val (steps, byDoses, planStart) = planInfo(alarm)
                if (steps.isNotEmpty()) {
                    if (byDoses) {
                        val anc = anchor(alarm)
                        val step = intervalMs(alarm)
                        val k = Math.floorDiv(at - anc, step).coerceAtLeast(0)
                        var acc = 0
                        for (s in steps) {
                            acc += s.doses.coerceAtLeast(1)
                            if (k < acc) return s.dose
                        }
                        return steps.last().dose
                    } else {
                        val dayIdx = Math.floorDiv(startOfDay(at) - planStart, DAY_MS).coerceAtLeast(0)
                        var acc = 0L
                        for (s in steps) {
                            acc += s.days.coerceAtLeast(1)
                            if (dayIdx < acc) return s.dose
                        }
                        return steps.last().dose
                    }
                }
            }
        }
        return alarm.doseLabel.ifBlank { "Toma" }
    }

    /** Descripción breve y legible de la pauta (sin "próxima"). */
    fun describe(alarm: Alarm): String {
        val parts = ArrayList<String>()
        when (alarm.scheduleType) {
            ScheduleType.TIMES -> {
                val slots = times(alarm)
                parts.add(slots.joinToString(" · ") { s ->
                    val base = fmtMinute(s.minute)
                    if (s.label.isNotBlank()) "$base ${s.label}" else base
                })
            }
            ScheduleType.DAYS -> {
                val d = maxOf(1, alarm.everyDays)
                val when_ = when {
                    d == 1 -> "Cada día"
                    d == 7 -> "Cada semana"
                    d % 7 == 0 -> "Cada ${d / 7} semanas"
                    else -> "Cada $d días"
                }
                parts.add("$when_ · ${fmtMinute(alarm.startMinute)}")
            }
            ScheduleType.PLAN -> {
                val (steps, byDoses, _) = planInfo(alarm)
                val planTxt = if (steps.isEmpty()) "Sin pasos" else steps.joinToString(" → ") {
                    if (byDoses) "${it.dose} ×${it.doses} dosis" else "${it.dose} ×${it.days} d"
                }
                parts.add("Cada ${alarm.everyHours} h · Plan: $planTxt")
            }
            else -> {
                parts.add("Cada ${alarm.everyHours} h · desde ${fmtMinute(alarm.startMinute)}")
                val ws = alarm.windowStart
                val we = alarm.windowEnd
                if (ws != null && we != null && ws != we) parts.add("ventana ${fmtMinute(ws)}–${fmtMinute(we)}")
                if (alarm.floating) parts.add("desde última toma")
            }
        }
        val mask = alarm.weekdaysMask and 127
        if (mask != 127 && mask != 0) {
            val names = listOf("L", "M", "X", "J", "V", "S", "D")
            parts.add((0..6).filter { (mask and (1 shl it)) != 0 }.joinToString("") { names[it] })
        }
        if (alarm.cycleOn > 0 && alarm.cycleOff > 0) parts.add("ciclo ${alarm.cycleOn} sí / ${alarm.cycleOff} no")
        if (alarm.endDate != null) {
            val df = SimpleDateFormat("d MMM yyyy", LOCALE)
            parts.add("hasta ${df.format(Date(alarm.endDate))}")
        }
        return parts.joinToString(" · ")
    }

    /** Estimación de dosis por día para inventario/pedidos. */
    fun occurrencesPerDay(alarm: Alarm): Double {
        val mask = alarm.weekdaysMask and 127
        val activeDays = if (mask == 0 || mask == 127) 7.0 else Integer.bitCount(mask).toDouble()
        val weekdayFactor = activeDays / 7.0
        val cycleFactor = if (alarm.cycleOn > 0 && alarm.cycleOff > 0) alarm.cycleOn.toDouble() / (alarm.cycleOn + alarm.cycleOff) else 1.0
        val base = when (alarm.scheduleType) {
            ScheduleType.TIMES -> times(alarm).size.toDouble() * weekdayFactor
            ScheduleType.DAYS -> (1.0 / maxOf(1, alarm.everyDays)) * weekdayFactor
            else -> (24.0 / alarm.everyHours.coerceIn(1, 72)) * weekdayFactor
        }
        val capped = if (alarm.scheduleType == ScheduleType.PLAN) {
            val (steps, byDoses, _) = planInfo(alarm)
            if (steps.isNotEmpty() && !byDoses) minOf(base, steps.sumOf { it.days }.coerceAtLeast(1).toDouble()) else base
        } else base
        return capped * cycleFactor
    }

    fun weekdayLabels(mask: Int): String {
        val names = listOf("L", "M", "X", "J", "V", "S", "D")
        val m = mask and 127
        if (m == 127) return "Todos los días"
        if (m == 0) return "Ningún día"
        return (0..6).filter { (m and (1 shl it)) != 0 }.joinToString(" ") { names[it] }
    }
}