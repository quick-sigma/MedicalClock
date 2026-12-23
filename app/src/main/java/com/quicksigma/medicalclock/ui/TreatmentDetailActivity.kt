package com.quicksigma.medicalclock.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.TreatType
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.databinding.ActivityTreatmentDetailBinding
import com.quicksigma.medicalclock.databinding.DialogAlarmBinding
import com.quicksigma.medicalclock.databinding.ItemAlarmBinding

class TreatmentDetailActivity : AppCompatActivity() {
    private lateinit var b: ActivityTreatmentDetailBinding
    private var treatmentId = -1L
    private var treatment: Treatment? = null
    private var alarmsActive: List<Alarm> = emptyList()

    private val cCyan by lazy { ContextCompat.getColor(this, R.color.cyan) }
    private val cIce by lazy { ContextCompat.getColor(this, R.color.ice) }
    private val cFaint by lazy { ContextCompat.getColor(this, R.color.faint) }

    private data class Loaded(val t: Treatment, val active: List<Alarm>)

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
        b.btnAddAlarm.setOnClickListener { showAlarmDialog(null) }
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
            if (t == null) null else Loaded(t, Db.listAlarms(treatmentId))
        }) { res ->
            if (isFinishing) return@run
            if (res == null) { finish(); return@run }
            treatment = res.t
            alarmsActive = res.active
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
    }

    private fun renderAlarms() {
        val now = System.currentTimeMillis()
        b.containerAlarms.removeAllViews()
        b.tvNoAlarms.visibility = if (alarmsActive.isEmpty()) View.VISIBLE else View.GONE
        for (alarm in alarmsActive) {
            val item = ItemAlarmBinding.inflate(layoutInflater, b.containerAlarms, false)
            item.tvDose.text = alarm.doseLabel.ifBlank { "Toma" }
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            if (alarm.enabled) {
                val next = Adherence.nextOccurrence(alarm, now)
                item.tvSchedule.text = "Cada ${alarm.everyHours} h · desde ${Adherence.formatMinute(alarm.startMinute)} · Próxima: ${Adherence.formatDayMs(next, now)} ${Adherence.formatTime(next)}"
            } else {
                item.tvSchedule.text = "Cada ${alarm.everyHours} h · desde ${Adherence.formatMinute(alarm.startMinute)} · Pausada"
            }
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.setOnClickListener { showAlarmDialog(alarm) }
            item.tvDel.setOnClickListener { confirmDeleteAlarm(alarm) }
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
            }, { loadData() })
        }
    }

    private fun showAlarmDialog(existing: Alarm?) {
        val d = DialogAlarmBinding.inflate(layoutInflater)
        var startMin = existing?.startMinute ?: (8 * 60)
        d.etDose.setText(existing?.doseLabel ?: "1 comprimido")
        d.etHours.setText((existing?.everyHours ?: 8).toString())
        fun renderStart() { d.tvStart.text = Adherence.formatMinute(startMin) }
        renderStart()
        d.tvStart.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                startMin = h * 60 + m
                renderStart()
            }, startMin / 60, startMin % 60, true).show()
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Nueva alarma" else "Editar alarma")
            .setView(d.root)
            .setPositiveButton("Guardar", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val dose = d.etDose.text?.toString()?.trim().orEmpty()
                if (dose.isEmpty()) {
                    Ui.toast(this, "Escribe la dosis (ej. 1 comprimido)")
                    return@setOnClickListener
                }
                val hours = d.etHours.text?.toString()?.toIntOrNull()
                if (hours == null || hours !in 1..72) {
                    Ui.toast(this, "Indica cada cuántas horas (1 a 72)")
                    return@setOnClickListener
                }
                val app = applicationContext
                DbIo.run({
                    val id = if (existing == null) {
                        Db.insertAlarm(treatmentId, "", dose, hours, startMin)
                    } else {
                        Db.updateAlarm(existing.id, dose, hours, startMin)
                        existing.id
                    }
                    val a = Db.getAlarm(id)
                    if (a != null && a.enabled) AlarmScheduler.scheduleNext(app, a)
                }, {
                    dlg.dismiss()
                    Ui.toast(this, "Alarma guardada: cada $hours h desde las ${Adherence.formatMinute(startMin)}")
                    loadData()
                })
            }
        }
        dlg.show()
    }

    private fun confirmDelete() {
        Ui.confirm(this, "Eliminar tratamiento", "Se eliminarán también sus alarmas y todo su historial de tomas. Esta acción no se puede deshacer.", "Eliminar") {
            val app = applicationContext
            DbIo.run({
                val alarms = Db.listAlarms(treatmentId, includeEnded = true)
                Db.deleteTreatment(treatmentId)
                for (a in alarms) AlarmScheduler.cancel(app, a.id)
            }, { finish() })
        }
    }
}