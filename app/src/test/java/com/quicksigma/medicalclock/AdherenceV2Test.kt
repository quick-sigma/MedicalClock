package com.quicksigma.medicalclock

import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.LogIndex
import com.quicksigma.medicalclock.data.SkipReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Pruebas de registro honesto: gracia, umbrales, saltos justificados, tarde y flotantes. */
class AdherenceV2Test {
    private fun local(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance()
        c.set(y, mo - 1, d, h, mi, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun alarm(id: Long = 1, created: Long, startMinute: Int = 480, everyHours: Int = 24, floating: Boolean = false) =
        Alarm(id, 1L, "", "1 comprimido", everyHours, startMinute, true, created, null, floating = floating)

    private fun log(scheduled: Long, action: String, actedAt: Long, reason: String = "") =
        DoseLog(1L, 1L, "Med", "1 comprimido", scheduled, action, actedAt, reason = reason)

    @Test
    fun dueDuringGraceThenMissedAfterThreshold() {
        val occ = local(2026, 12, 23, 8, 0)
        val idx = LogIndex.EMPTY
        assertEquals("due", Adherence.statusOf(1, occ, idx, local(2026, 12, 23, 9, 0), 180))
        assertEquals("missed", Adherence.statusOf(1, occ, idx, local(2026, 12, 23, 11, 0), 180))
        assertEquals("upcoming", Adherence.statusOf(1, occ, idx, local(2026, 12, 23, 7, 59), 180))
    }

    @Test
    fun graceDoesNotBreakStreakButMissedDoes() {
        val created = local(2026, 12, 20, 7, 0)
        val a = alarm(created = created)
        val logs = listOf(
            log(local(2026, 12, 21, 8, 0), "taken", local(2026, 12, 21, 8, 5)),
            log(local(2026, 12, 22, 8, 0), "taken", local(2026, 12, 22, 8, 5)),
        )
        val idx = Adherence.indexLogs(logs)
        // Hoy 23 a las 09:00: la toma de las 08:00 está dentro del margen de gracia → racha sigue en 2.
        assertEquals(2, Adherence.streak(listOf(a), idx, local(2026, 12, 23, 9, 0), 180))
        // Pasadas las 3 h sin registro, la racha se corta.
        assertEquals(0, Adherence.streak(listOf(a), idx, local(2026, 12, 23, 12, 0), 180))
    }

    @Test
    fun justifiedSkipKeepsStreakUnjustifiedBreaksIt() {
        val created = local(2026, 12, 21, 7, 0)
        val a = alarm(created = created)
        val d22 = local(2026, 12, 22, 8, 0)
        val d23 = local(2026, 12, 23, 8, 0)
        val logsOk = listOf(
            log(local(2026, 12, 21, 8, 0), "taken", local(2026, 12, 21, 8, 3)),
            log(d22, "skipped", d22 + 1000, SkipReasons.DOCTOR),
            log(d23, "skipped", d23 + 1000, SkipReasons.FASTING),
        )
        val idx = Adherence.indexLogs(logsOk)
        assertEquals(3, Adherence.streak(listOf(a), idx, local(2026, 12, 23, 12, 0), 180))
        val st = Adherence.periodStats(listOf(a), idx, 0L, local(2026, 12, 23, 12, 0), local(2026, 12, 23, 12, 0), 180)
        assertEquals(2, st.justifiedSkipped)

        val logsBad = listOf(
            log(local(2026, 12, 21, 8, 0), "taken", local(2026, 12, 21, 8, 3)),
            log(d22, "skipped", d22 + 1000, SkipReasons.FORGOT),
            log(d23, "taken", d23 + 1000),
        )
        val idxBad = Adherence.indexLogs(logsBad)
        assertEquals(1, Adherence.streak(listOf(a), idxBad, local(2026, 12, 23, 12, 0), 180))
    }

    @Test
    fun lateTakenCountsAsTakenButFlaggedLate() {
        val created = local(2026, 12, 22, 9, 0)
        val occ = local(2026, 12, 23, 8, 0)
        val logs = listOf(log(occ, "taken", occ + 90 * 60_000L))
        val idx = Adherence.indexLogs(logs)
        val st = Adherence.periodStats(listOf(alarm(created = created)), idx, 0L, local(2026, 12, 23, 12, 0), local(2026, 12, 23, 12, 0), 180, 60)
        assertEquals(1, st.taken)
        assertEquals(1, st.late)
        assertEquals(100, st.pct)
    }

    @Test
    fun floatingIntervalNextDependsOnActualTakenTime() {
        val created = local(2026, 12, 21, 7, 0)
        val a = alarm(created = created, everyHours = 8, floating = true)
        val scheduled1 = local(2026, 12, 21, 8, 0)
        val takenLate = local(2026, 12, 21, 9, 15)
        val logs = listOf(log(scheduled1, "taken", takenLate))
        val idx = Adherence.indexLogs(logs)
        val next = Adherence.nextOccurrence(a, idx, local(2026, 12, 21, 10, 0))
        assertEquals(takenLate + 8 * 3_600_000L, next)
        // Sin registro, el siguiente sería a las 16:00.
        assertEquals(local(2026, 12, 21, 16, 0), Adherence.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 21, 10, 0)))
    }

    @Test
    fun expectedDosesCarryDoseAndLateMetadata() {
        val created = local(2026, 12, 22, 7, 0)
        val a = alarm(created = created)
        val occ = local(2026, 12, 23, 8, 0)
        val logs = listOf(log(occ, "taken", occ + 2 * 3_600_000L))
        val pairs = listOf(com.quicksigma.medicalclock.data.ActiveAlarm(a, com.quicksigma.medicalclock.data.Treatment(
            1L, 1L, "medicamento", "Losartán", "", "", "", "", "", null, null, null, 0L, 0L)))
        val doses = Adherence.expectedDoses(pairs, logs, local(2026, 12, 23, 0, 0), local(2026, 12, 24, 0, 0), local(2026, 12, 23, 12, 0), 180)
        assertEquals(1, doses.size)
        assertEquals("taken", doses[0].status)
        assertEquals(occ + 2 * 3_600_000L, doses[0].actedAt)
        assertTrue(Adherence.isLate(Adherence.indexLogs(logs).logOf(1L, occ), 60))
        assertFalse(Adherence.isExcusedSkip(log(occ, "skipped", occ, SkipReasons.OTHER)))
        assertNull(Adherence.displayLabel("upcoming", null).takeIf { it.isEmpty() })
    }
}