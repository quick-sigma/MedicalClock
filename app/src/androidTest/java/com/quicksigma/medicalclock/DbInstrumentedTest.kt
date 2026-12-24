package com.quicksigma.medicalclock

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Diagnosis
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.Inventory
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.PhotoStore
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.ScheduleType
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.data.TreatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class DbInstrumentedTest {
    private lateinit var app: Context

    @Before
    fun clean() {
        app = ApplicationProvider.getApplicationContext()
        Prefs.init(app)
        Db.init(app)
        Db.replaceAll(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        File(app.filesDir, "backups").listFiles()?.forEach { it.delete() }
    }

    private fun newDiagnosis(name: String = "Hipertensión"): Long =
        Db.insertDiagnosis(name, "2026-01-02", "desc", null, null)

    private fun newTreatment(diagId: Long, title: String = "Losartán 50 mg", form: String = MedForm.COMPRIMIDO): Long =
        Db.insertTreatment(
            Treatment(
                id = 0, diagnosisId = diagId, type = TreatType.MEDICAMENTO, title = title, notes = "nota",
                medActive = "losartán", medPresentation = "50 mg", medLab = "lab", medSummary = "",
                medSource = null, medSourceUrl = null, medLeafletUrl = null, createdAt = 0, updatedAt = 0, form = form,
            )
        )

    private fun newAlarm(
        treatmentId: Long, dose: String = "1 comprimido", hours: Int = 24, startMinute: Int = 480,
        type: String = ScheduleType.INTERVAL,
        timesJson: String = "", planJson: String = "", form: String = MedForm.COMPRIMIDO,
        doseUnits: Double = 1.0, floating: Boolean = false, weekdaysMask: Int = 127,
        cycleOn: Int = 0, cycleOff: Int = 0, endDate: Long? = null,
    ): Long = Db.insertAlarm(
        Alarm(
            id = 0, treatmentId = treatmentId, title = if (treatmentId > 0) "" else "Vitamina D",
            doseLabel = dose, everyHours = hours, startMinute = startMinute, enabled = true,
            createdAt = 0, endedAt = null, scheduleType = type, timesJson = timesJson,
            weekdaysMask = weekdaysMask, cycleOn = cycleOn, cycleOff = cycleOff,
            floating = floating, planJson = planJson, endDate = endDate, doseUnits = doseUnits, form = form,
        )
    )

    @Test
    fun alarmV4FieldsRoundTripAndCascadeDelete() {
        val diag = newDiagnosis()
        val tid = newTreatment(diag, form = MedForm.INYECCION)
        val aid = newAlarm(
            tid, dose = "1 inyección", hours = 12, startMinute = 540, type = ScheduleType.PLAN,
            planJson = "1 inyección,0,4;2 inyección,0,4", form = MedForm.INYECCION,
            doseUnits = 0.5, weekdaysMask = 31, cycleOn = 5, cycleOff = 2,
            endDate = 1_900_000_000_000L,
        )
        val a = Db.getAlarm(aid)!!
        assertEquals(ScheduleType.PLAN, a.scheduleType)
        assertEquals("1 inyección,0,4;2 inyección,0,4", a.planJson)
        assertEquals(0.5, a.doseUnits, 0.0001)
        assertEquals(31, a.weekdaysMask)
        assertEquals(5, a.cycleOn)
        assertEquals(2, a.cycleOff)
        assertEquals(MedForm.INYECCION, a.form)
        assertEquals(1_900_000_000_000L, a.endDate)
        assertEquals(MedForm.INYECCION, Db.getTreatment(tid)!!.form)

        Db.updateAlarm(a.copy(scheduleType = ScheduleType.TIMES, timesJson = "540,,1 inyección", floating = true))
        val b = Db.getAlarm(aid)!!
        assertEquals(ScheduleType.TIMES, b.scheduleType)
        assertEquals("540,,1 inyección", b.timesJson)
        assertTrue(b.floating)

        Db.deleteTreatment(tid)
        assertNull(Db.getAlarm(aid))
        assertNull(Db.getTreatment(tid))
    }

    @Test
    fun stockDeductRestoreThresholdAndRefillReset() {
        val diag = newDiagnosis()
        val tid = newTreatment(diag)
        val aid = newAlarm(tid, doseUnits = 0.5)
        Db.upsertInventory(Inventory("treatment", tid, unit = "comprimido(s)", quantity = 10.0, lowThreshold = 3.0, alertMode = "once"))
        val sched = 1_800_000_000_000L

        Db.logDose(aid, tid, "Losartán 50 mg", "1 comprimido", sched, "taken", sched + 5000)
        assertEquals(9.5, Db.getInventory("treatment", tid)!!.quantity, 0.0001)
        // Reconfirmar la misma toma no vuelve a descontar.
        Db.logDose(aid, tid, "Losartán 50 mg", "1 comprimido", sched, "taken", sched + 6000)
        assertEquals(9.5, Db.getInventory("treatment", tid)!!.quantity, 0.0001)
        // Cambiar a saltada devuelve el stock.
        Db.logDose(aid, tid, "Losartán 50 mg", "1 comprimido", sched, "skipped", sched + 7000, reason = SkipReasons.DOCTOR)
        assertEquals(10.0, Db.getInventory("treatment", tid)!!.quantity, 0.0001)
        // Volver a tomada descuenta de nuevo; quitar el registro devuelve.
        Db.logDose(aid, tid, "Losartán 50 mg", "1 comprimido", sched, "taken", sched + 8000)
        assertEquals(9.5, Db.getInventory("treatment", tid)!!.quantity, 0.0001)
        Db.deleteLog(aid, sched)
        assertEquals(10.0, Db.getInventory("treatment", tid)!!.quantity, 0.0001)

        // No baja de cero.
        Db.upsertInventory(Inventory("treatment", tid, unit = "comprimido(s)", quantity = 0.25, lowThreshold = 1.0, alertMode = "once", lastAlertAt = 111L))
        Db.logDose(aid, tid, "Losartán 50 mg", "1 comprimido", sched + 86_400_000L, "taken", sched + 86_405_000L)
        assertEquals(0.0, Db.getInventory("treatment", tid)!!.quantity, 0.0001)

        // Reponer por encima del umbral rearma el aviso (lastAlertAt vuelve a 0).
        assertEquals(111L, Db.getInventory("treatment", tid)!!.lastAlertAt)
        Db.upsertInventory(Db.getInventory("treatment", tid)!!.copy(quantity = 8.0, lastAlertAt = 111L))
        assertEquals(0L, Db.getInventory("treatment", tid)!!.lastAlertAt)
        // Guardar sin reponer mantiene el último aviso.
        Db.upsertInventory(Db.getInventory("treatment", tid)!!.copy(quantity = 8.0, lastAlertAt = 222L))
        assertEquals(222L, Db.getInventory("treatment", tid)!!.lastAlertAt)
    }

    @Test
    fun logAuditPreservesOriginalTimeAndMetadata() {
        val diag = newDiagnosis()
        val tid = newTreatment(diag)
        val aid = newAlarm(tid)
        val sched = 1_800_000_000_000L
        Db.logDose(aid, tid, "Losartán", "1 comp", sched, "taken", sched + 60_000, byWhom = "Yo", note = "primera", site = "Muslo izquierdo")
        var l = Db.getLog(aid, sched)!!
        assertNull(l.originalActedAt)
        assertEquals("primera", l.note)

        // Corregir la hora conserva la original.
        val corrected = sched + 120_000
        Db.logDose(aid, tid, "Losartán", "1 comp", sched, "taken", corrected, byWhom = "Otra persona", note = "corregida")
        l = Db.getLog(aid, sched)!!
        assertEquals(corrected, l.actedAt)
        assertEquals(sched + 60_000, l.originalActedAt)
        assertEquals("Otra persona", l.byWhom)

        // Editar solo la nota no pisa la hora original.
        Db.logDose(aid, tid, "Losartán", "1 comp", sched, "taken", corrected, byWhom = "Otra persona", note = "nota 2")
        assertEquals(sched + 60_000, Db.getLog(aid, sched)!!.originalActedAt)

        // Saltar con motivo.
        Db.logDose(aid, tid, "Losartán", "1 comp", sched, "skipped", corrected, reason = SkipReasons.ILLNESS, note = "fiebre")
        val s = Db.getLog(aid, sched)!!
        assertEquals("skipped", s.action)
        assertEquals(SkipReasons.ILLNESS, s.reason)
        assertEquals("fiebre", s.note)
    }

    @Test
    fun backupJsonZipAndAutoBackupRoundTrip() {
        val diag = newDiagnosis("Diabetes")
        val tid = newTreatment(diag, title = "Metformina", form = MedForm.GOTAS)
        val aid = newAlarm(tid, dose = "1 gota", hours = 8, startMinute = 420, form = MedForm.GOTAS, doseUnits = 2.0)
        val sched = 1_800_000_000_000L
        Db.logDose(aid, tid, "Metformina", "1 gota", sched, "skipped", sched + 3000, reason = SkipReasons.FASTING, byWhom = "Yo", note = "ayuno", site = "")
        val photoName = "treatment_${tid}.jpg"
        PhotoStore.saveBytes(app, photoName, byteArrayOf(1, 2, 3, 4, 5))
        Db.upsertInventory(
            Inventory(
                "treatment", tid, unit = "gota(s)", quantity = 12.5, refillAmount = 10.0, lowThreshold = 4.0,
                expiryAt = 1_900_000_000_000L, openedAt = sched, postOpenDays = 28, alertMode = "daily",
                lastAlertAt = 0L, rxNumber = "RX-77", refillsLeft = 2, doctorName = "Dra. Pérez",
                doctorPhone = "+56911111111", pharmacyName = "Farmacia Central", pharmacyPhone = "222",
                photoPath = photoName,
            )
        )

        val json = Backup.exportJson()
        val parsed = Backup.parseJson(json)
        assertEquals(1, parsed.diags.size)
        assertEquals("Diabetes", parsed.diags[0].first.name)
        assertEquals(MedForm.GOTAS, parsed.treatments[0].form)
        assertEquals(2.0, parsed.alarms[0].doseUnits, 0.0001)
        assertEquals(SkipReasons.FASTING, parsed.logs[0].reason)
        assertEquals("ayuno", parsed.logs[0].note)
        val inv = parsed.inventories[0]
        assertEquals(12.5, inv.quantity, 0.0001)
        assertEquals("RX-77", inv.rxNumber)
        assertEquals(photoName, inv.photoPath)

        val zos = ByteArrayOutputStream()
        Backup.exportZipTo(app, zos)
        val fromZip = Backup.parseStream(app, ByteArrayInputStream(zos.toByteArray()))
        assertTrue(fromZip.photos.containsKey(photoName))
        assertEquals(5, fromZip.photos[photoName]!!.size)

        // Limpiar y restaurar desde ZIP.
        Db.replaceAll(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        PhotoStore.delete(app, photoName)
        Backup.applyPayload(app, fromZip, merge = false)
        assertEquals(1, Db.allTreatments().size)
        assertEquals(MedForm.GOTAS, Db.getTreatment(tid)!!.form)
        assertEquals(2.0, Db.getAlarm(aid)!!.doseUnits, 0.0001)
        assertEquals("ayuno", Db.getLog(aid, sched)!!.note)
        assertEquals("RX-77", Db.getInventory("treatment", tid)!!.rxNumber)
        assertNotNull(PhotoStore.bytes(app, photoName))

        // Copia automática local.
        Prefs.autoBackup = true
        Backup.autoBackup(app)
        val latest = Backup.latestAutoBackup(app)
        assertNotNull(latest)
        val autoPayload = Backup.restorePayloadFromFile(app, latest!!)
        assertEquals(1, autoPayload.alarms.size)
    }

    @Test
    fun mergeAllCreatesNewIdsAndKeepsRelations() {
        val diag = newDiagnosis("Base")
        val tid = newTreatment(diag, "Med A")
        val aid = newAlarm(tid, "1 comp")
        val sched = 1_800_000_000_000L
        Db.logDose(aid, tid, "Med A", "1 comp", sched, "taken", sched + 1000)
        Db.upsertInventory(Inventory("treatment", tid, quantity = 5.0))

        val d = Db.getDiagnosis(diag)!!
        val t = Db.getTreatment(tid)!!
        val a = Db.getAlarm(aid)!!
        val l = Db.getLog(aid, sched)!!
        val inv = Db.getInventory("treatment", tid)!!

        Db.mergeAll(listOf(d), listOf(t), listOf(a), listOf(l), listOf(inv))

        assertEquals(2, Db.listDiagnoses().size)
        assertEquals(2, Db.allTreatments().size)
        assertEquals(2, Db.allAlarms().size)
        assertEquals(2, Db.allLogs().size)
        assertEquals(2, Db.allInventories().size)

        val trs = Db.allTreatments().sortedBy { it.id }
        val newT = trs.last()
        assertTrue(newT.id > tid)
        assertTrue(newT.diagnosisId > diag)
        assertNotNull(Db.getDiagnosis(newT.diagnosisId))
        assertEquals("Base", Db.getDiagnosis(newT.diagnosisId)!!.name)

        val alarms = Db.allAlarms().sortedBy { it.id }
        val newA = alarms.last()
        assertTrue(newA.treatmentId == newT.id)
        val logs = Db.allLogs()
        assertEquals(2, logs.size) // el log importado se remapea al nuevo id de alarma
        assertTrue(logs.any { it.alarmId == newA.id })
        val invs = Db.allInventories().sortedBy { it.ownerId }
        assertEquals(newT.id, invs.last().ownerId)
        val newA2 = Db.allAlarms().sortedBy { it.id }.last()
        assertEquals(newT.id, newA2.treatmentId)
    }

    @Test
    fun inventoryLogicSuggestsRotationAndBuildsRefillOrder() {
        val diag = newDiagnosis()
        val tid = newTreatment(diag, "Ozempic", form = MedForm.INYECCION)
        val aid = newAlarm(tid, dose = "1 inyección", hours = 24, form = MedForm.INYECCION)
        val base = 1_800_000_000_000L
        assertEquals("Abdomen izquierdo", InventoryLogic.suggestedSite(aid, tid))
        Db.logDose(aid, tid, "Ozempic", "1 inyección", base, "taken", base + 1000, site = "Abdomen izquierdo")
        assertEquals("Abdomen derecho", InventoryLogic.suggestedSite(aid, tid))
        Db.logDose(aid, tid, "Ozempic", "1 inyección", base + 86_400_000L, "taken", base + 86_401_000L, site = "Abdomen derecho")
        assertEquals("Muslo izquierdo", InventoryLogic.suggestedSite(aid, tid))

        // Pedido de receta: cada 12 h = 2 inyecciones/día; 30 días = 60; quedan 5 → pedir 55.
        val aid2 = newAlarm(tid, dose = "1 dosis", hours = 12, form = MedForm.INYECCION)
        Db.endAlarm(aid)
        Db.upsertInventory(Inventory("treatment", tid, unit = "inyección(es)", quantity = 5.0, lowThreshold = 6.0, rxNumber = "RX-9", pharmacyName = "Farmacia"))
        val order = InventoryLogic.refillOrderText(30)
        assertTrue(order.contains("Ozempic"))
        assertTrue(order.contains("55"))
        assertTrue(order.contains("RX-9"))
        assertTrue(InventoryLogic.alertFor(Db.getInventory("treatment", tid)!!, Db.listAlarms(tid), System.currentTimeMillis())!!.first == "Queda poco")
        assertNotNull(aid2)
    }
}