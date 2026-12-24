package com.quicksigma.medicalclock.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.TreatType
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.databinding.ActivityTreatmentEditBinding
import com.quicksigma.medicalclock.net.Lookups

class TreatmentEditActivity : AppCompatActivity() {
    private lateinit var b: ActivityTreatmentEditBinding
    private var diagnosisId: Long = -1L
    private var treatmentId: Long = -1L
    private var type: String = TreatType.INDICACION
    private var medSource: String? = null
    private var medSourceUrl: String? = null
    private var medLeafletUrl: String? = null
    private var medSummary: String = ""
    private var form: String = MedForm.COMPRIMIDO
    private var lookupThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityTreatmentEditBinding.inflate(layoutInflater)
        setContentView(b.root)
        diagnosisId = intent.getLongExtra("diagnosis_id", -1L)
        treatmentId = intent.getLongExtra("treatment_id", -1L)
        type = intent.getStringExtra("type") ?: TreatType.INDICACION

        b.btnBack.setOnClickListener { finish() }
        b.btnLookup.setOnClickListener { lookupMed() }
        b.tvMedSource.setOnClickListener { medSourceUrl?.let { Ui.openUrl(this, it) } }
        b.tvLeaflet.setOnClickListener { medLeafletUrl?.let { Ui.openUrl(this, it) } }
        b.btnSave.setOnClickListener { save() }
        b.tvForm.setOnClickListener { pickForm() }

        if (treatmentId > 0) {
            DbIo.run({ Db.getTreatment(treatmentId) }) { t ->
                if (t == null || isFinishing) return@run
                type = t.type
                applyTypeUi()
                b.tvMode.text = "EDITAR TRATAMIENTO"
                when (type) {
                    TreatType.MEDICAMENTO -> b.tvTitle.text = "Editar medicamento"
                    TreatType.INDICACION -> b.tvTitle.text = "Editar indicación"
                    else -> b.tvTitle.text = "Editar consejo"
                }
                b.etTitle.setText(t.title)
                b.etNotes.setText(t.notes)
                b.etActive.setText(t.medActive)
                b.etPresentation.setText(t.medPresentation)
                b.etLab.setText(t.medLab)
                form = t.form.ifBlank { MedForm.COMPRIMIDO }
                b.tvForm.text = MedForm.label(form)
                medSource = t.medSource
                medSourceUrl = t.medSourceUrl
                medLeafletUrl = t.medLeafletUrl
                medSummary = t.medSummary
                renderMedLinks()
                b.tvSaveHint.visibility = View.GONE
            }
        } else {
            applyTypeUi()
        }
    }

    private fun pickForm() {
        val labels = MedForm.ALL.map { MedForm.label(it) }.toTypedArray()
        val idx = MedForm.ALL.indexOf(form).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Forma farmacéutica")
            .setSingleChoiceItems(labels, idx) { d, which ->
                form = MedForm.ALL[which]
                b.tvForm.text = MedForm.label(form)
                d.dismiss()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun applyTypeUi() {
        Ui.typeChip(b.tvTypeChip, type)
        b.tvForm.text = MedForm.label(form)
        b.containerMed.visibility = if (type == TreatType.MEDICAMENTO) View.VISIBLE else View.GONE
        when (type) {
            TreatType.MEDICAMENTO -> {
                b.tvTitle.text = "Nuevo medicamento"
                b.tvNameLabel.text = "NOMBRE DEL MEDICAMENTO"
                b.etTitle.hint = "Ej. Losartán 50 mg"
                b.tvNotesLabel.text = "NOTAS / INDICACIÓN DE TU MÉDICO"
                b.etNotes.hint = "Dosis indicada, observaciones, horario especial…"
                b.tvSaveHint.text = "Después de guardar podrás agregar alarmas y ver el calendario de adherencia."
            }
            TreatType.INDICACION -> {
                b.tvTitle.text = "Nueva indicación"
                b.tvNameLabel.text = "INDICACIÓN"
                b.etTitle.hint = "Ej. Caminar 20 minutos al día"
                b.tvNotesLabel.text = "DETALLES (OPCIONAL)"
                b.etNotes.hint = "Indicaciones de tu médico, duración, observaciones…"
            }
            else -> {
                b.tvTitle.text = "Nuevo consejo"
                b.tvNameLabel.text = "CONSEJO"
                b.etTitle.hint = "Ej. Evitar café después de las 18:00"
                b.tvNotesLabel.text = "DETALLES (OPCIONAL)"
                b.etNotes.hint = "Por qué te sirve, cómo lo aplicas…"
            }
        }
    }

    private fun renderMedLinks() {
        val src = medSource
        val url = medSourceUrl
        if (!src.isNullOrBlank() && !url.isNullOrBlank()) {
            b.tvMedSource.visibility = View.VISIBLE
            b.tvMedSource.text = "FUENTE: $src — VER FICHA ↗".uppercase(Ui.ES)
        } else b.tvMedSource.visibility = View.GONE
        b.tvLeaflet.visibility = if (!medLeafletUrl.isNullOrBlank()) View.VISIBLE else View.GONE
    }

    private fun lookupMed() {
        val q = b.etTitle.text?.toString()?.trim().orEmpty()
        if (q.isEmpty()) {
            b.tvLookupStatus.text = "Escribe primero el nombre del medicamento."
            return
        }
        b.btnLookup.isEnabled = false
        b.tvLookupStatus.text = "Buscando en CIMA (AEMPS)…"
        lookupThread = Thread {
            val res = Lookups.medicationInfo(q)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                b.btnLookup.isEnabled = true
                res.onSuccess { info ->
                    if (b.etTitle.text.isNullOrBlank()) b.etTitle.setText(info.searchName)
                    if (info.active.isNotBlank()) b.etActive.setText(info.active)
                    if (info.presentation.isNotBlank()) b.etPresentation.setText(info.presentation)
                    if (info.lab.isNotBlank()) b.etLab.setText(info.lab)
                    medSummary = info.summary
                    medSource = info.source
                    medSourceUrl = info.sourceUrl
                    medLeafletUrl = info.leafletUrl
                    renderMedLinks()
                    b.tvLookupStatus.text = when {
                        info.registry.isNotBlank() -> "Datos de referencia cargados (registro ${info.registry})."
                        info.summary.isNotBlank() -> "Resumen de referencia cargado (puedes editarlo abajo)."
                        else -> "Datos de referencia cargados."
                    }
                }.onFailure { e ->
                    b.tvLookupStatus.text = e.message ?: "No se encontró en CIMA. Puedes escribir los datos a mano."
                }
            }
        }.also { it.start() }
    }

    private fun save() {
        val title = b.etTitle.text?.toString()?.trim().orEmpty()
        if (title.isEmpty()) {
            Ui.toast(this, "Escribe un nombre para el tratamiento")
            return
        }
        val notes = b.etNotes.text?.toString()?.trim().orEmpty()
        val isMed = type == TreatType.MEDICAMENTO
        val active = if (isMed) b.etActive.text?.toString()?.trim().orEmpty() else ""
        val presentation = if (isMed) b.etPresentation.text?.toString()?.trim().orEmpty() else ""
        val lab = if (isMed) b.etLab.text?.toString()?.trim().orEmpty() else ""
        b.btnSave.isEnabled = false
        DbIo.run({
            if (treatmentId > 0) {
                val cur = Db.getTreatment(treatmentId) ?: return@run 0L
                val updated = cur.copy(
                    title = title, notes = notes, medActive = active, medPresentation = presentation, medLab = lab,
                    medSummary = if (isMed) medSummary else "",
                    medSource = if (isMed) medSource else null,
                    medSourceUrl = if (isMed) medSourceUrl else null,
                    medLeafletUrl = if (isMed) medLeafletUrl else null,
                    form = if (isMed) form else MedForm.COMPRIMIDO,
                )
                Db.updateTreatment(updated)
                treatmentId
            } else {
                Db.insertTreatment(
                    Treatment(
                        id = 0, diagnosisId = diagnosisId, type = type, title = title, notes = notes,
                        medActive = active, medPresentation = presentation, medLab = lab,
                        medSummary = if (isMed) medSummary else "",
                        medSource = if (isMed) medSource else null,
                        medSourceUrl = if (isMed) medSourceUrl else null,
                        medLeafletUrl = if (isMed) medLeafletUrl else null,
                        createdAt = 0, updatedAt = 0,
                        form = if (isMed) form else MedForm.COMPRIMIDO,
                    )
                )
            }
        }, { savedId ->
            DbIo.run({ Backup.autoBackup(applicationContext, force = true) })
            Ui.toast(this, "Tratamiento guardado")
            if (intent.getLongExtra("treatment_id", -1L) <= 0 && savedId > 0) {
                startActivity(Intent(this, TreatmentDetailActivity::class.java).putExtra("treatment_id", savedId))
            }
            finish()
        })
    }

    override fun onDestroy() {
        super.onDestroy()
        lookupThread?.interrupt()
    }
}
