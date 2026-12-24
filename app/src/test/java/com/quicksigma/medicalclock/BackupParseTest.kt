package com.quicksigma.medicalclock

import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.ScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupParseTest {
    @Test
    fun parsesLegacyFormatOneWithDefaults() {
        val json = """
        {
          "app": "MedicalClock", "format": 1,
          "diagnoses": [{"id":1,"name":"Hta","declaredOn":"2026-01-02","description":"d","createdAt":10,"updatedAt":11}],
          "treatments": [{"id":2,"diagnosisId":1,"type":"medicamento","title":"Losartán","notes":"n","medActive":"losartan","medPresentation":"50 mg","medLab":"lab","medSummary":"","createdAt":10,"updatedAt":11}],
          "alarms": [{"id":3,"treatmentId":2,"title":"","doseLabel":"1 comp","everyHours":24,"startMinute":480,"enabled":true,"createdAt":10,"endedAt":null}],
          "logs": [{"alarmId":3,"treatmentId":2,"medName":"Losartán","doseLabel":"1 comp","scheduledAt":1000,"action":"taken","actedAt":2000}]
        }
        """.trimIndent()
        val p = Backup.parseJson(json)
        assertEquals(1, p.diags.size)
        assertEquals("Hta", p.diags[0].first.name)
        assertEquals(MedForm.COMPRIMIDO, p.treatments[0].form)
        val a = p.alarms[0]
        assertEquals(ScheduleType.INTERVAL, a.scheduleType)
        assertEquals(127, a.weekdaysMask)
        assertEquals(1.0, a.doseUnits, 0.0001)
        assertEquals("", a.timesJson)
        assertEquals(false, a.floating)
        assertNull(a.endDate)
        val l = p.logs[0]
        assertEquals("", l.reason)
        assertEquals("", l.byWhom)
        assertNull(l.originalActedAt)
        assertTrue(p.inventories.isEmpty())
    }

    @Test
    fun parsesV2WithSchedulesMetadataAndInventory() {
        val json = """
        {
          "app": "MedicalClock", "format": 2,
          "diagnoses": [],
          "treatments": [{"id":1,"diagnosisId":1,"type":"medicamento","title":"Insulina","form":"inyeccion","createdAt":1,"updatedAt":1}],
          "alarms": [{"id":2,"treatmentId":1,"doseLabel":"1 inyección","everyHours":24,"startMinute":540,"enabled":true,"createdAt":1,"endedAt":null,
            "scheduleType":"times","timesJson":"540,Mañana,1","weekdaysMask":31,"cycleOn":5,"cycleOff":2,"cycleStart":100,
            "windowStart":540,"windowEnd":1260,"floating":true,"everyDays":0,"planJson":"","startDate":50,"endDate":999,"doseUnits":0.5,"form":"inyeccion"}],
          "logs": [{"alarmId":2,"treatmentId":1,"medName":"Insulina","doseLabel":"1 inyección","scheduledAt":1000,"action":"skipped","actedAt":2000,
            "reason":"illness","byWhom":"Otra persona","note":"fiebre","site":"Muslo izquierdo","originalActedAt":1500}],
          "inventories": [{"ownerType":"treatment","ownerId":1,"unit":"inyección(es)","quantity":4.5,"refillAmount":5,"lowThreshold":2,
            "expiryAt":5000,"openedAt":1000,"postOpenDays":28,"alertMode":"daily","lastAlertAt":3000,"rxNumber":"R-1","refillsLeft":2,
            "doctorName":"Dra. X","doctorPhone":"+56","pharmacyName":"Farmacia","pharmacyPhone":"123","photoPath":"treatment_1.jpg"}]
        }
        """.trimIndent()
        val p = Backup.parseJson(json)
        assertEquals(MedForm.INYECCION, p.treatments[0].form)
        val a = p.alarms[0]
        assertEquals(ScheduleType.TIMES, a.scheduleType)
        assertEquals("540,Mañana,1", a.timesJson)
        assertEquals(31, a.weekdaysMask)
        assertEquals(5, a.cycleOn)
        assertEquals(2, a.cycleOff)
        assertEquals(100L, a.cycleStart)
        assertEquals(540, a.windowStart)
        assertEquals(1260, a.windowEnd)
        assertTrue(a.floating)
        assertEquals(50L, a.startDate)
        assertEquals(999L, a.endDate)
        assertEquals(0.5, a.doseUnits, 0.0001)
        val l = p.logs[0]
        assertEquals("illness", l.reason)
        assertEquals("Otra persona", l.byWhom)
        assertEquals("fiebre", l.note)
        assertEquals("Muslo izquierdo", l.site)
        assertEquals(1500L, l.originalActedAt)
        val inv = p.inventories[0]
        assertEquals("treatment", inv.ownerType)
        assertEquals(4.5, inv.quantity, 0.0001)
        assertEquals(28, inv.postOpenDays)
        assertEquals("daily", inv.alertMode)
        assertEquals(2, inv.refillsLeft)
        assertEquals("treatment_1.jpg", inv.photoPath)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsForeignFile() {
        Backup.parseJson("{\"app\":\"OtraApp\"}")
    }
}