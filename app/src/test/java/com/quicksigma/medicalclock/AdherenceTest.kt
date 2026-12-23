package com.quicksigma.medicalclock

import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.DoseLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AdherenceTest {
    private fun local(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance()
        c.set(y, mo - 1, d, h, mi, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun alarm(
        id: Long = 1,
        startMinute: Int = 8 * 60,
        everyHours: Int = 24,
        createdAt: Long,
        endedAt: Long? = null,
    ) = Alarm(id, 1L, "", "1 comprimido", everyHours, startMinute, true, createdAt, endedAt)

    private fun log(alarmId: Long, scheduledAt: Long, action: String, actedAt: Long) =
        DoseLog(alarmId, 1L, "Med", "1 comprimido", scheduledAt, action, actedAt)

    @Test
    fun occurrencesNeverStartBeforeAlarmCreation() {
        // Alarma creada a las 18:00 con primera toma 08:00 cada 24 h:
        // la toma de hoy a las 08:00 ya pasó antes de existir la alarma y no debe contarse.
        val created = local(2026, 12, 20, 18, 0)
        val a = alarm(createdAt = created)
        val dayStart = Adherence.startOfDay(created)
        val rangeEnd = local(2026, 12, 23, 0, 0)
        val occ = Adherence.occurrences(a, dayStart - 2 * Adherence.DAY_MS, rangeEnd)
        assertEquals(listOf(local(2026, 12, 21, 8, 0), local(2026, 12, 22, 8, 0)), occ)
    }

    @Test
    fun nextOccurrenceAdvancesEveryNDays() {
        val created = local(2026, 12, 20, 7, 0)
        val a = alarm(startMinute = 8 * 60, everyHours = 24, createdAt = created)
        assertEquals(local(2026, 12, 20, 8, 0), Adherence.nextOccurrence(a, local(2026, 12, 20, 7, 30)))
        assertEquals(local(2026, 12, 21, 8, 0), Adherence.nextOccurrence(a, local(2026, 12, 20, 8, 0)))
        assertEquals(local(2026, 12, 21, 8, 0), Adherence.nextOccurrence(a, local(2026, 12, 20, 23, 59)))

        val b = alarm(startMinute = 8 * 60, everyHours = 8, createdAt = created)
        assertEquals(local(2026, 12, 20, 16, 0), Adherence.nextOccurrence(b, local(2026, 12, 20, 8, 5)))
    }

    @Test
    fun statsCountTakenSkippedAndMissed() {
        val created = local(2026, 12, 20, 7, 0) // día -3 respecto a 23-dic
        val now = local(2026, 12, 23, 12, 0)
        val a = alarm(createdAt = created)
        val d20 = local(2026, 12, 20, 8, 0)
        val d21 = local(2026, 12, 21, 8, 0)
        val d22 = local(2026, 12, 22, 8, 0)
        val logs = listOf(
            log(1, d20, "taken", d20 + 60_000),
            log(1, d21, "taken", d21 + 90_000),
            log(1, d22, "skipped", d22 + 300_000),
        )
        val idx = Adherence.indexLogs(logs)
        val st = Adherence.periodStats(listOf(a), idx, 0L, now, now)
        assertEquals(4, st.expected)
        assertEquals(2, st.taken)
        assertEquals(1, st.skipped)
        assertEquals(1, st.missed) // la de hoy 08:00 sin registro
        assertEquals(50, st.pct)

        val t = Adherence.treatmentStats(listOf(a), logs, now)
        assertEquals(50, t.total.pct)
        assertEquals(0, t.streak) // hoy sin registro
        assertEquals(d21 + 90_000, t.lastTaken)
        assertEquals("missed", Adherence.statusOf(1, local(2026, 12, 23, 8, 0), idx, now))
    }

    @Test
    fun streakAndBestStreakWithPerfectDays() {
        // Creada a las 09:00 con primera toma a las 08:00: la primera ocurrencia esperada es el día 19.
        val created = local(2026, 12, 18, 9, 0)
        val now = local(2026, 12, 23, 9, 0)
        val a = alarm(createdAt = created)
        val logs = ArrayList<DoseLog>()
        for (d in 19..23) {
            val occ = local(2026, 12, d, 8, 0)
            logs.add(log(1, occ, "taken", occ + 60_000))
        }
        val idx = Adherence.indexLogs(logs)
        assertEquals(5, Adherence.streak(listOf(a), idx, now))
        assertEquals(5, Adherence.bestStreak(listOf(a), logs, now))
        val st = Adherence.treatmentStats(listOf(a), logs, now)
        assertEquals(100, st.total.pct)
        assertEquals(5, st.streak)
        assertEquals(5, st.total.expected)
    }

    @Test
    fun snoozedPastCountsAsMissedAndUpcomingDoesNot() {
        val created = local(2026, 12, 22, 7, 0)
        val now = local(2026, 12, 22, 12, 0)
        val a = alarm(createdAt = created)
        val occ = local(2026, 12, 22, 8, 0)
        val logs = listOf(log(1, occ, "snoozed", occ + 60_000))
        val idx = Adherence.indexLogs(logs)
        assertEquals("snoozed", Adherence.statusOf(1, occ, idx, now))
        val st = Adherence.periodStats(listOf(a), idx, 0L, now, now)
        assertEquals(1, st.expected)
        assertEquals(1, st.missed)
        assertNull(st.pct?.takeIf { it == 100 })
    }

    @Test
    fun endedAlarmStopsGeneratingOccurrences() {
        val created = local(2026, 12, 20, 7, 0)
        val ended = local(2026, 12, 21, 12, 0)
        val a = alarm(createdAt = created, endedAt = ended)
        val occ = Adherence.occurrences(a, 0L, local(2026, 12, 30, 0, 0))
        assertEquals(listOf(local(2026, 12, 20, 8, 0), local(2026, 12, 21, 8, 0)), occ)
    }

    @Test
    fun dateKeyRoundTrip() {
        val key = Adherence.dayKey(local(2026, 12, 23, 15, 0))
        assertEquals(20261223, key)
        assertEquals("2026-12-23", Adherence.keyToIso(key))
        assertEquals(key, Adherence.isoToKey("2026-12-23"))
        assertTrue(Adherence.keyToStart(key) <= local(2026, 12, 23, 15, 0))
    }
}
