package com.quicksigma.medicalclock.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Diagnosis
import com.quicksigma.medicalclock.data.TreatType
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.databinding.ActivityDiagnosisDetailBinding
import com.quicksigma.medicalclock.databinding.ItemTreatmentBinding

class DiagnosisDetailActivity : AppCompatActivity() {
    private lateinit var b: ActivityDiagnosisDetailBinding
    private var diagId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDiagnosisDetailBinding.inflate(layoutInflater)
        setContentView(b.root)
        diagId = intent.getLongExtra("diagnosis_id", -1L)
        if (diagId <= 0) { finish(); return }

        b.btnBack.setOnClickListener { finish() }
        b.btnEdit.setOnClickListener { startActivity(Intent(this, DiagnosisEditActivity::class.java).putExtra("diagnosis_id", diagId)) }
        b.btnDelete.setOnClickListener { confirmDelete() }
        b.btnAddTreatment.setOnClickListener { chooseType() }
        b.tvSource.setOnClickListener { b.tvSource.tag?.toString()?.let { Ui.openUrl(this, it) } }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun chooseType() {
        val labels = arrayOf("Indicación", "Medicamento", "Consejo")
        val types = arrayOf(TreatType.INDICACION, TreatType.MEDICAMENTO, TreatType.CONSEJO)
        AlertDialog.Builder(this)
            .setTitle("¿Qué tipo de tratamiento quieres agregar?")
            .setItems(labels) { _, which ->
                startActivity(
                    Intent(this, TreatmentEditActivity::class.java)
                        .putExtra("diagnosis_id", diagId)
                        .putExtra("type", types[which])
                )
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun load() {
        DbIo.run({
            val diag = Db.getDiagnosis(diagId)
            val treats = Db.listTreatments(diagId)
            val withAlarms = treats.map { t -> t to if (t.type == TreatType.MEDICAMENTO) Db.listAlarms(t.id) else emptyList() }
            Triple(diag, treats, withAlarms)
        }) { (diag, treats, withAlarms) ->
            if (diag == null || isFinishing) return@run
            render(diag, treats, withAlarms)
        }
    }

    private fun render(diag: Diagnosis, treats: List<Treatment>, withAlarms: List<Pair<Treatment, List<Alarm>>>) {
        b.tvTitle.text = diag.name.ifBlank { "Diagnóstico sin nombre" }
        if (!diag.declaredOn.isNullOrBlank()) {
            b.tvDate.visibility = View.VISIBLE
            b.tvDate.text = "DECLARADO EL " + Adherence.formatIsoHuman(diag.declaredOn).uppercase(Ui.ES)
        } else b.tvDate.visibility = View.GONE

        if (diag.description.isNotBlank()) {
            b.tvDesc.visibility = View.VISIBLE
            b.tvDesc.text = diag.description
            b.tvNoDesc.visibility = View.GONE
        } else {
            b.tvDesc.visibility = View.GONE
            b.tvNoDesc.visibility = View.VISIBLE
        }
        val url = diag.descriptionUrl
        if (!url.isNullOrBlank()) {
            b.tvSource.visibility = View.VISIBLE
            b.tvSource.tag = url
            b.tvSource.text = "FUENTE: ${diag.descriptionSource ?: "referencia"} — VER ARTÍCULO ↗".uppercase(Ui.ES)
        } else b.tvSource.visibility = View.GONE

        b.tvTreatCount.text = treats.size.toString()
        b.tvNoTreatments.visibility = if (treats.isEmpty()) View.VISIBLE else View.GONE
        b.containerTreatments.removeAllViews()
        for ((t, alarms) in withAlarms) {
            val item = ItemTreatmentBinding.inflate(layoutInflater, b.containerTreatments, false)
            Ui.typeChip(item.tvType, t.type)
            item.tvTitle.text = t.title.ifBlank { if (t.type == TreatType.MEDICAMENTO) "Medicamento sin nombre" else TreatType.label(t.type) }
            if (t.notes.isNotBlank()) {
                item.tvNotes.visibility = View.VISIBLE
                item.tvNotes.text = t.notes
            } else item.tvNotes.visibility = View.GONE
            if (t.type == TreatType.MEDICAMENTO) {
                item.tvMed.visibility = View.VISIBLE
                item.tvMed.text = when {
                    alarms.isEmpty() -> "Sin alarmas"
                    else -> "Cada ${alarms[0].everyHours} h · ${alarms[0].doseLabel.ifBlank { "toma" }}" + if (alarms.size > 1) " · +${alarms.size - 1}" else ""
                }
                item.tvMed.setTextColor(ContextCompat.getColor(this, if (alarms.isEmpty()) R.color.faint else R.color.cyan))
            } else item.tvMed.visibility = View.GONE
            item.root.setOnClickListener {
                startActivity(Intent(this, TreatmentDetailActivity::class.java).putExtra("treatment_id", t.id))
            }
            b.containerTreatments.addView(item.root)
        }
    }

    private fun confirmDelete() {
        Ui.confirm(this, "Eliminar diagnóstico", "Se eliminarán también sus tratamientos, alarmas y registros de adherencia. Esta acción no se puede deshacer.", "Eliminar") {
            val app = applicationContext
            DbIo.run({
                val alarms = Db.listTreatments(diagId).flatMap { Db.listAlarms(it.id, includeEnded = true) }
                Db.deleteDiagnosis(diagId)
                for (a in alarms) AlarmScheduler.cancel(app, a.id)
            }, { finish() })
        }
    }
}
