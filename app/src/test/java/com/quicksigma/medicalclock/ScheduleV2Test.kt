package com.quicksigma.medicalclock

import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.LogIndex
import com.quicksigma.medicalclock.data.PlanStep
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.ScheduleType
import com.quicksigma.medicalclock.data.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleV2Test {
    private fun local(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long {
        val c = Calendar.getInstance()
        c.set(y, mo - 1, d, h, mi, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun base(
        created: Long, startMinute: Int = 480, everyHours: Int = 24,
        type: String = ScheduleType.INTERVAL,
    ) = Alarm(1L, 1L, "", "1 comprimido", everyHours, startMinute, true, created, null, scheduleType = type)

    @Test
    fun fixedTimesRespectWeekdaysAndPerSlotDose() {
        val created = local(2026, 12, 21, 7, 0) // lunes
        val times = Schedule.encodeTimes(listOf(TimeSlot(8 * 60, "Mañana", "1 comp"), TimeSlot(20 * 60, "Noche", "2 comp")))
        val a = base(created, type = ScheduleType.TIMES).copy(timesJson = times, weekdaysMask = (1 shl 0) or (1 shl 2) or (1 shl 4))
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 21, 0, 0), local(2026, 12, 28, 0, 0))
        assertEquals(6, occ.size)
        assertEquals(local(2026, 12, 21, 8, 0), occ[0])
        assertEquals(local(2026, 12, 21, 20, 0), occ[1])
        assertEquals(local(2026, 12, 23, 8, 0), occ[2])
        assertEquals(local(2026, 12, 25, 20, 0), occ[5])
        assertEquals("1 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[0]))
        assertEquals("2 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[1]))
    }

    @Test
    fun everyDaysAndEndDate() {
        val created = local(2026, 12, 20, 7, 0)
        val a = base(created, startMinute = 9 * 60, type = ScheduleType.DAYS).copy(
            everyDays = 3, startDate = local(2026, 12, 20, 0, 0), endDate = local(2026, 12, 31, 23, 59),
        )
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 18, 0, 0), local(2027, 1, 2, 0, 0))
        assertEquals(
            listOf(20, 23, 26, 29).map { local(2026, 12, it, 9, 0) }, occ,
        )
        assertNull(Schedule.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 29, 9, 0)))
        assertEquals(local(2026, 12, 29, 9, 0), Schedule.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 28, 12, 0)))
    }

    @Test
    fun windowIntervalSnapsIntoWindowWithoutDuplicates() {
        val created = local(2026, 12, 21, 7, 0)
        val a = base(created, startMinute = 8 * 60, everyHours = 4).copy(windowStart = 9 * 60, windowEnd = 21 * 60)
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 21, 0, 0), local(2026, 12, 22, 0, 0))
        assertEquals(
            listOf(local(2026, 12, 21, 9, 0), local(2026, 12, 21, 12, 0), local(2026, 12, 21, 16, 0), local(2026, 12, 21, 20, 0)),
            occ,
        )
        assertEquals(occ.size, occ.distinct().size)
    }

    @Test
    fun floatingIntervalShiftsFromActualTakenTime() {
        val created = local(2026, 12, 21, 7, 0)
        val a = base(created, startMinute = 8 * 60, everyHours = 8).copy(floating = true)
        val idx = LogIndex.EMPTY
        assertEquals(local(2026, 12, 21, 8, 0), Schedule.nextOccurrence(a, idx, local(2026, 12, 21, 7, 30)))

        val occ1 = local(2026, 12, 21, 8, 0)
        val log = com.quicksigma.medicalclock.data.DoseLog(1L, 1L, "Med", "1", occ1, "taken", local(2026, 12, 21, 8, 30))
        val withLog = LogIndex(
            mapOf(1L to mapOf(occ1 to "taken")),
            mapOf(1L to mapOf(occ1 to local(2026, 12, 21, 8, 30))),
            mapOf(1L to mapOf(occ1 to log)),
        )
        assertEquals(local(2026, 12, 21, 16, 30), Schedule.nextOccurrence(a, withLog, local(2026, 12, 21, 9, 0)))
        val occ = Schedule.occurrences(a, withLog, local(2026, 12, 21, 0, 0), local(2026, 12, 22, 0, 0))
        assertEquals(listOf(local(2026, 12, 21, 8, 0), local(2026, 12, 21, 16, 30)), occ)
    }

    @Test
    fun planByDaysChangesDoseAndFinishes() {
        val created = local(2026, 12, 21, 7, 0)
        val steps = listOf(PlanStep("40 mg", days = 2), PlanStep("20 mg", days = 3))
        val a = base(created, startMinute = 8 * 60, everyHours = 24, type = ScheduleType.PLAN).copy(
            planJson = Schedule.encodePlan(steps), startDate = local(2026, 12, 21, 0, 0),
        )
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 21, 0, 0), local(2026, 12, 30, 0, 0))
        assertEquals(
            listOf(21, 22, 23, 24, 25).map { local(2026, 12, it, 8, 0) }, occ,
        )
        assertEquals("40 mg", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[0]))
        assertEquals("40 mg", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[1]))
        assertEquals("20 mg", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[2]))
        assertEquals("20 mg", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[4]))
        assertNull(Schedule.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 25, 9, 0)))
    }

    @Test
    fun planByDosesChangesDoseAndFinishes() {
        val created = local(2026, 12, 21, 7, 0)
        val steps = listOf(PlanStep("1 comp", doses = 2), PlanStep("2 comp", doses = 2))
        val a = base(created, startMinute = 8 * 60, everyHours = 12, type = ScheduleType.PLAN).copy(
            planJson = Schedule.encodePlan(steps), startDate = local(2026, 12, 21, 0, 0),
        )
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 21, 0, 0), local(2026, 12, 25, 0, 0))
        assertEquals(4, occ.size)
        assertEquals(local(2026, 12, 21, 8, 0), occ[0])
        assertEquals(local(2026, 12, 22, 20, 0), occ[3])
        assertEquals("1 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[0]))
        assertEquals("1 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[1]))
        assertEquals("2 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[2]))
        assertEquals("2 comp", Schedule.doseLabelAt(a, LogIndex.EMPTY, occ[3]))
        assertNull(Schedule.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 22, 20, 0)))
    }

    @Test
    fun cycleActivePauseFiltersDays() {
        val created = local(2026, 12, 21, 7, 0)
        val a = base(created, startMinute = 9 * 60, type = ScheduleType.DAYS).copy(
            everyDays = 1, startDate = local(2026, 12, 21, 0, 0),
            cycleOn = 3, cycleOff = 2, cycleStart = local(2026, 12, 21, 0, 0),
        )
        val occ = Schedule.occurrences(a, LogIndex.EMPTY, local(2026, 12, 21, 0, 0), local(2026, 12, 27, 0, 0))
        assertEquals(
            listOf(21, 22, 23, 26).map { local(2026, 12, it, 9, 0) }, occ,
        )
    }

    @Test
    fun futureStartDateAndDescribe() {
        val created = local(2026, 12, 21, 7, 0)
        val a = base(created, startMinute = 8 * 60, everyHours = 8).copy(
            startDate = local(2026, 12, 25, 0, 0), windowStart = 9 * 60, windowEnd = 21 * 60,
            floating = true, endDate = local(2026, 12, 31, 23, 59),
        )
        assertEquals(local(2026, 12, 25, 9, 0), Schedule.nextOccurrence(a, LogIndex.EMPTY, local(2026, 12, 23, 12, 0)))
        val desc = Schedule.describe(a)
        assertTrue(desc.contains("Cada 8 h"))
        assertTrue(desc.contains("ventana"))
        assertTrue(desc.contains("última toma"))
        assertTrue(desc.contains("hasta"))
    }

    @Test
    fun occurrencesPerDayForStockEstimates() {
        val created = local(2026, 12, 21, 7, 0)
        assertEquals(3.0, Schedule.occurrencesPerDay(base(created, everyHours = 8)), 0.001)
        val times = base(created, type = ScheduleType.TIMES).copy(
            timesJson = Schedule.encodeTimes(listOf(TimeSlot(480), TimeSlot(1200))),
        )
        assertEquals(2.0, Schedule.occurrencesPerDay(times), 0.001)
        val weekly = base(created, type = ScheduleType.DAYS).copy(everyDays = 7)
        assertEquals(1.0 / 7.0, Schedule.occurrencesPerDay(weekly), 0.001)
        val cyclic = base(created, everyHours = 24).copy(cycleOn = 3, cycleOff = 2)
        assertEquals(0.6, Schedule.occurrencesPerDay(cyclic), 0.001)
    }

    @Test
    fun codecsRoundTripSpecialCharacters() {
        val slots = listOf(TimeSlot(480, "Mañana; con, desayuno", "1 comp"), TimeSlot(1200, "", "2 comp"))
        assertEquals(slots, Schedule.parseTimes(Schedule.encodeTimes(slots)))
        val steps = listOf(PlanStep("40 mg (2 comp)", days = 5), PlanStep("20 mg", days = 5))
        assertEquals(steps, Schedule.parsePlan(Schedule.encodePlan(steps)))
    }
}