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

    private val empty = LogIndex.EMPTY

    @Test
    fun occurrencesNeverStartBeforeAlarmCreation() {
        val created = local(2026, 12, 20, 18, 0)
        val a = alarm(createdAt = created)
        val dayStart = Adherence.startOfDay(created)
        val rangeEnd = local(2026, 12, 23, 0, 0)
        val occ = Adherence.occurrences(a, empty, dayStart - 2 * Adherence.DAY_MS, rangeEnd)
        assertEquals(listOf(local(2026, 12, 21, 8, 0), local(2026, 12, 22, 8, 0)), occ)
    }

    @Test
    fun nextOccurrenceAdvancesEveryNDays() {
        val created = local(2026, 12, 20, 7, 0)
        val a = alarm(startMinute = 8 * 60, everyHours = 24, createdAt = created)
        assertEquals(local(2026, 12, 20, 8, 0), Adherence.nextOccurrence(a, empty, local(2026, 12, 20, 7, 30)))
        assertEquals(local(2026, 12, 21, 8, 0), Adherence.nextOccurrence(a, empty, local(2026, 12, 20, 8, 0)))
        assertEquals(local(2026, 12, 21, 8, 0), Adherence.nextOccurrence(a, empty, local(2026, 12, 20, 23, 59)))

        val b = alarm(startMinute = 8 * 60, everyHours = 8, createdAt = created)
        assertEquals(local(2026, 12, 20, 16, 0), Adherence.nextOccurrence(b, empty, local(2026, 12, 20, 8, 5)))
    }

    @Test
    fun statsCountTakenSkippedAndMissed() {
        val created = local(2026, 12, 20, 7, 0)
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
        assertEquals(1, st.missed) // la de hoy 08:00 sin registro (pasaron > 3 h)
        assertEquals(50, st.pct)

        val t = Adherence.treatmentStats(listOf(a), logs, now)
        assertEquals(50, t.total.pct)
        assertEquals(0, t.streak)
        assertEquals(d21 + 90_000, t.lastTaken)
        assertEquals("missed", Adherence.statusOf(1, local(2026, 12, 23, 8, 0), idx, now))
    }

    @Test
    fun streakAndBestStreakWithPerfectDays() {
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
        val occ = Adherence.occurrences(a, empty, 0L, local(2026, 12, 30, 0, 0))
        assertEquals(listOf(local(2026, 12, 20, 8, 0), local(2026, 12, 21, 8, 0)), occ)
    }

    @Test
    fun notTakenReasonsCountAsSkippedAndShowInStats() {
        val created = local(2026, 12, 20, 7, 0)
        val now = local(2026, 12, 22, 12, 0)
        val a = alarm(createdAt = created)
        val d20 = local(2026, 12, 20, 8, 0)
        val d21 = local(2026, 12, 21, 8, 0)
        val d22 = local(2026, 12, 22, 8, 0)
        val logs = listOf(
            log(1, d20, "taken", d20 + 60_000),
            DoseLog(1L, 1L, "Med", "1 comprimido", d21, "skipped", d21 + 60_000, reason = SkipReasons.DID_NOT_TAKE),
            DoseLog(1L, 1L, "Med", "1 comprimido", d22, "skipped", d22 + 60_000, reason = SkipReasons.WONT_TAKE),
        )
        val idx = Adherence.indexLogs(logs)
        val st = Adherence.periodStats(listOf(a), idx, 0L, now, now)
        assertEquals(3, st.expected)
        assertEquals(1, st.taken)
        assertEquals(2, st.skipped)
        assertEquals(0, st.missed)
        assertEquals(0, st.justifiedSkipped)
        assertEquals(33, st.pct)
        assertFalse(Adherence.isExcusedSkip(idx.logOf(1L, d21)))
        assertFalse(Adherence.isExcusedSkip(idx.logOf(1L, d22)))
        assertEquals("No me lo tomé", Adherence.displayLabel("skipped", idx.logOf(1L, d21)))
        assertEquals("No lo voy a tomar", Adherence.displayLabel("skipped", idx.logOf(1L, d22)))
    }

    @Test
    fun skipReasonCountsBreakDownByReasonAndWindow() {
        val created = local(2026, 11, 20, 7, 0)
        val now = local(2026, 12, 26, 12, 0)
        val a = alarm(createdAt = created)
        fun skipAt(day: Int, month: Int, reason: String): DoseLog {
            val t = local(2026, month, day, 8, 0)
            return DoseLog(1L, 1L, "Med", "1 comprimido", t, "skipped", t + 60_000, reason = reason)
        }
        val logs = listOf(
            skipAt(21, 11, SkipReasons.WONT_TAKE),  // > 30 días: solo total
            skipAt(10, 12, SkipReasons.DID_NOT_TAKE), // > 7 días: total y 30 días
            skipAt(22, 12, SkipReasons.DOCTOR),
            skipAt(23, 12, SkipReasons.OTHER),
            skipAt(24, 12, SkipReasons.DID_NOT_TAKE),
            skipAt(25, 12, SkipReasons.FORGOT),
        )
        val idx = Adherence.indexLogs(logs)
        val alarms = listOf(a)

        val total = Adherence.skipReasonCounts(alarms, idx, 0L, now, now)
        assertEquals(6, total.sumOf { it.count })
        assertEquals(SkipReasons.DID_NOT_TAKE, total.first().reason)
        assertEquals(2, total.first().count)
        assertFalse(total.first().justified)
        val doctor = total.first { it.reason == SkipReasons.DOCTOR }
        assertTrue(doctor.justified)
        assertEquals(1, doctor.count)
        val order = total.map { it.reason }
        assertTrue(order.indexOf(SkipReasons.DOCTOR) < order.indexOf(SkipReasons.FORGOT))
        assertTrue(order.indexOf(SkipReasons.FORGOT) < order.indexOf(SkipReasons.WONT_TAKE))

        val last30 = Adherence.skipReasonCounts(alarms, idx, now - 30 * Adherence.DAY_MS, now, now)
        assertEquals(5, last30.sumOf { it.count })
        assertTrue(last30.none { it.reason == SkipReasons.WONT_TAKE })

        val last7 = Adherence.skipReasonCounts(alarms, idx, now - 7 * Adherence.DAY_MS, now, now)
        assertEquals(4, last7.sumOf { it.count })
        assertEquals(1, last7.first { it.reason == SkipReasons.DID_NOT_TAKE }.count)
        assertTrue(last7.none { it.reason == SkipReasons.WONT_TAKE })

        assertTrue(Adherence.skipReasonCounts(alarms, idx, now + 1, now + Adherence.DAY_MS, now).isEmpty())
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