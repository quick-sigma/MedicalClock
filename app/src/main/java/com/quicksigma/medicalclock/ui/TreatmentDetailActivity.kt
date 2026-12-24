package com.quicksigma.medicalclock.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Inventory
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.LogIndex
import com.quicksigma.medicalclock.data.PhotoStore
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.TreatType
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.databinding.ActivityTreatmentDetailBinding
import com.quicksigma.medicalclock.databinding.ItemAlarmBinding
import com.quicksigma.medicalclock.widget.WidgetAndOngoing

class TreatmentDetailActivity : AppCompatActivity() {
    private lateinit var b: ActivityTreatmentDetailBinding
    private var treatmentId = -1L
    private var treatment: Treatment? = null
    private var alarmsActive: List<Alarm> = emptyList()
    private var idx: LogIndex = LogIndex.EMPTY
    private var inventory: Inventory? = null

    private val cCyan by lazy { ContextCompat.getColor(this, R.color.cyan) }
    private val cIce by lazy { ContextCompat.getColor(this, R.color.ice) }
    private val cFaint by lazy { ContextCompat.getColor(this, R.color.faint) }

    private data class Loaded(val t: Treatment, val active: List<Alarm>, val idx: LogIndex, val inventory: Inventory?)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityTreatmentDetailBinding.inflate(layoutInflater)
        setContentView(b.root)
        treatmentId = intent.getLongExtra("treatment_id", -1L)
        if (treatmentId <= 0) { finish(); return }

        b.btnBack.setOnClickListener { finish() }
        b.btnEdit.setOnClickListener {
            startActivity(
                Intent(this, TreatmentEditActivity::class.java)
                    .putExtra("treatment_id", treatmentId)
                    .putExtra("type", treatment?.type ?: TreatType.MEDICAMENTO)
            )
        }
        b.btnDelete.setOnClickListener { confirmDelete() }
        b.btnAddAlarm.setOnClickListener {
            startActivity(Intent(this, AlarmEditActivity::class.java).putExtra("treatment_id", treatmentId))
        }
        b.btnInventoryEdit.setOnClickListener {
            startActivity(Intent(this, InventoryActivity::class.java)
                .putExtra("owner_type", "treatment").putExtra("owner_id", treatmentId))
        }
        b.tvMedSource.setOnClickListener { b.tvMedSource.tag?.toString()?.let { Ui.openUrl(this, it) } }
        b.tvLeaflet.setOnClickListener { b.tvLeaflet.tag?.toString()?.let { Ui.openUrl(this, it) } }
        b.btnOpenStats.setOnClickListener {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra("tab", "stats")
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        loadData()
    }

    private fun loadData() {
        DbIo.run({
            val t = Db.getTreatment(treatmentId)
            if (t == null) null else Loaded(
                t,
                Db.listAlarms(treatmentId),
                Adherence.indexLogs(Db.allLogs()),
                Db.getInventory("treatment", treatmentId),
            )
        }) { res ->
            if (isFinishing) return@run
            if (res == null) { finish(); return@run }
            treatment = res.t
            alarmsActive = res.active
            idx = res.idx
            inventory = res.inventory
            renderHeader()
            renderAlarms()
        }
    }

    private fun renderHeader() {
        val t = treatment ?: return
        b.tvMode.text = "TRATAMIENTO"
        Ui.typeChip(b.tvTypeChip, t.type)
        b.tvTitle.text = t.title.ifBlank { if (t.type == TreatType.MEDICAMENTO) "Medicamento sin nombre" else TreatType.label(t.type) }

        if (t.notes.isNotBlank()) {
            b.cardNotes.visibility = View.VISIBLE
            b.tvNotes.text = t.notes
        } else b.cardNotes.visibility = View.GONE

        val isMed = t.type == TreatType.MEDICAMENTO
        b.containerMed.visibility = if (isMed) View.VISIBLE else View.GONE
        if (!isMed) return

        val hasInfo = t.medActive.isNotBlank() || t.medPresentation.isNotBlank() || t.medLab.isNotBlank() || t.medSummary.isNotBlank()
        if (hasInfo) {
            if (t.medActive.isNotBlank()) {
                b.tvActiveRow.visibility = View.VISIBLE
                b.tvActiveRow.setTextColor(cIce)
                b.tvActiveRow.text = "Principio activo: ${t.medActive}"
            } else b.tvActiveRow.visibility = View.GONE
            if (t.medPresentation.isNotBlank()) {
                b.tvPresentationRow.visibility = View.VISIBLE
                b.tvPresentationRow.text = "Presentación: ${t.medPresentation}"
            } else b.tvPresentationRow.visibility = View.GONE
            if (t.medLab.isNotBlank()) {
                b.tvLabRow.visibility = View.VISIBLE
                b.tvLabRow.text = "Laboratorio: ${t.medLab}"
            } else b.tvLabRow.visibility = View.GONE
        } else {
            b.tvActiveRow.visibility = View.VISIBLE
            b.tvActiveRow.setTextColor(cFaint)
            b.tvActiveRow.text = "Sin datos de referencia todavía. Edita el tratamiento y usa «Buscar medicamento» para completarlos."
            b.tvPresentationRow.visibility = View.GONE
            b.tvLabRow.visibility = View.GONE
        }
        if (t.medSummary.isNotBlank()) {
            b.tvMedSummary.visibility = View.VISIBLE
            b.tvMedSummary.text = t.medSummary
        } else b.tvMedSummary.visibility = View.GONE

        val sUrl = t.medSourceUrl
        if (!sUrl.isNullOrBlank()) {
            b.tvMedSource.visibility = View.VISIBLE
            b.tvMedSource.tag = sUrl
            b.tvMedSource.text = "FUENTE: ${t.medSource ?: "referencia"} — VER FICHA ↗".uppercase(Ui.ES)
        } else b.tvMedSource.visibility = View.GONE
        val leaf = t.medLeafletUrl
        if (!leaf.isNullOrBlank()) {
            b.tvLeaflet.visibility = View.VISIBLE
            b.tvLeaflet.tag = leaf
        } else b.tvLeaflet.visibility = View.GONE

        renderInventory()
    }

    private fun renderInventory() {
        val inv = inventory
        val now = System.currentTimeMillis()
        val bmp = if (inv != null && inv.photoPath.isNotBlank()) PhotoStore.bitmap(this, inv.photoPath, 700) else null
        if (bmp != null) {
            b.ivMedPhoto.setImageBitmap(bmp)
            b.ivMedPhoto.visibility = View.VISIBLE
        } else {
            b.ivMedPhoto.setImageDrawable(null)
            b.ivMedPhoto.visibility = View.GONE
        }
        if (inv == null) {
            b.tvInventory.text = "Sin inventario. Registra existencias, receta, farmacia y foto de la caja para avisos locales de stock y caducidad."
            return
        }
        val alarms = ArrayList(alarmsActive)
        val sb = StringBuilder(InventoryLogic.statusLine(inv, alarms, now))
        val runOut = InventoryLogic.runOutAt(inv, alarms, now)
        val days = InventoryLogic.daysLeft(inv, alarms)
        if (runOut != null && days != null) {
            sb.append(" · ≈ se agota el ${Adherence.formatDate(runOut)} (${days.toInt()} d)")
        }
        if (inv.rxNumber.isNotBlank()) sb.append("\nReceta Nº ${inv.rxNumber}")
        if (inv.refillsLeft != null) sb.append(" · repeticiones: ${inv.refillsLeft}")
        if (inv.pharmacyName.isNotBlank()) {
            sb.append("\nFarmacia: ' + '${inv.pharmacyName}' + '")
            if (inv.pharmacyPhone.isNotBlank()) sb.append(" · ' + '${inv.pharmacyPhone}' + '")
        }
        b.tvInventory.text = sb.toString()
    }

    private fun renderAlarms() {
        val now = System.currentTimeMillis()
        b.containerAlarms.removeAllViews()
        b.tvNoAlarms.visibility = if (alarmsActive.isEmpty()) View.VISIBLE else View.GONE
        for (alarm in alarmsActive) {
            val item = ItemAlarmBinding.inflate(layoutInflater, b.containerAlarms, false)
            item.tvDose.text = alarm.doseLabel.ifBlank { "Toma" } + " · " + Schedule.describe(alarm)
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            if (alarm.enabled) {
                val next = Schedule.nextOccurrence(alarm, idx, now)
                item.tvSchedule.text = if (next != null) "Próxima: ${Adherence.formatDayMs(next, now)} ${Adherence.formatTime(next)} · ${alarm.form.let { com.quicksigma.medicalclock.data.MedForm.label(it) }}"
                else "Pauta finalizada"
            } else {
                item.tvSchedule.text = "Pausada · ${Schedule.describe(alarm)}"
            }
            item.tvDose.text = alarm.doseLabel.ifBlank { "Toma" }
            item.tvSchedule.text = (if (alarm.enabled) "Próxima: " + Schedule.nextOccurrence(alarm, idx, now)?.let { Adherence.formatDayMs(it, now) + " " + Adherence.formatTime(it) } .orEmpty() + " · " else "Pausada · ") + Schedule.describe(alarm)
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.setOnClickListener {
                startActivity(Intent(this, AlarmEditActivity::class.java)
                    .putExtra("alarm_id", alarm.id).putExtra("treatment_id", treatmentId))
            }
            item.tvDel.setOnClickListener { confirmDeleteAlarm(alarm) }
            item.root.setOnClickListener {
                startActivity(Intent(this, AlarmEditActivity::class.java)
                    .putExtra("alarm_id", alarm.id).putExtra("treatment_id", treatmentId))
            }
            b.containerAlarms.addView(item.root)
        }
    }

    private fun toggleAlarm(alarm: Alarm, enabled: Boolean) {
        val app = applicationContext
        DbIo.run({
            Db.setAlarmEnabled(alarm.id, enabled)
            val a = Db.getAlarm(alarm.id)
            if (enabled) {
                if (a != null) AlarmScheduler.scheduleNext(app, a)
            } else {
                AlarmScheduler.cancel(app, alarm.id)
                Notifications.cancel(app, alarm.id)
            }
            WidgetAndOngoing.update(app)
        }, {
            if (enabled && !AlarmScheduler.canScheduleExact(this)) {
                Ui.toast(this, "Alarma activada. Permite las alarmas exactas en Ajustes para mayor precisión.")
            } else Ui.toast(this, if (enabled) "Alarma activada" else "Alarma pausada")
            loadData()
        })
    }

    private fun confirmDeleteAlarm(alarm: Alarm) {
        Ui.confirm(this, "Quitar alarma", "Dejará de sonar. Las tomas ya registradas se conservan en tu historial.", "Quitar") {
            val app = applicationContext
            DbIo.run({
                Db.endAlarm(alarm.id)
                AlarmScheduler.cancel(app, alarm.id)
                WidgetAndOngoing.update(app)
            }, { loadData() })
        }
    }

    private fun confirmDelete() {
        Ui.confirm(this, "Eliminar tratamiento", "Se eliminarán también sus alarmas, inventario y todo su historial de tomas. Esta acción no se puede deshacer.", "Eliminar") {
            val app = applicationContext
            DbIo.run({
                val alarms = Db.listAlarms(treatmentId, includeEnded = true)
                val inv = Db.getInventory("treatment", treatmentId)
                Db.deleteTreatment(treatmentId)
                if (inv != null && inv.photoPath.isNotBlank()) PhotoStore.delete(app, inv.photoPath)
                for (a in alarms) AlarmScheduler.cancel(app, a.id)
                WidgetAndOngoing.update(app)
            }, { finish() })
        }
    }
}