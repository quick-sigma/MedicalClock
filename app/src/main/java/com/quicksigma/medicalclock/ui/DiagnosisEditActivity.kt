package com.quicksigma.medicalclock.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.databinding.ActivityDiagnosisEditBinding
import com.quicksigma.medicalclock.net.Lookups
import java.util.Calendar

class DiagnosisEditActivity : AppCompatActivity() {
    private lateinit var b: ActivityDiagnosisEditBinding
    private var diagId: Long = -1L
    private var declaredKey: Int? = null
    private var descSource: String? = null
    private var descUrl: String? = null
    private var lookupThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDiagnosisEditBinding.inflate(layoutInflater)
        setContentView(b.root)
        diagId = intent.getLongExtra("diagnosis_id", -1L)

        b.btnBack.setOnClickListener { finish() }
        b.btnPickDate.setOnClickListener { pickDate() }
        b.tvDate.setOnClickListener { pickDate() }
        b.btnClearDate.setOnClickListener {
            declaredKey = null
            renderDate()
        }
        b.btnLookup.setOnClickListener { lookup() }
        b.tvSource.setOnClickListener { descUrl?.let { Ui.openUrl(this, it) } }
        b.btnSave.setOnClickListener { save() }
        b.btnDelete.setOnClickListener { confirmDelete() }

        if (diagId > 0) {
            b.tvMode.text = "EDITAR DIAGNÓSTICO"
            b.tvTitle.text = "Editar diagnóstico"
            b.btnDelete.visibility = View.VISIBLE
            DbIo.run({ Db.getDiagnosis(diagId) }) { d ->
                if (d == null || isFinishing) return@run
                b.etName.setText(d.name)
                b.etDesc.setText(d.description)
                declaredKey = Adherence.isoToKey(d.declaredOn)
                descSource = d.descriptionSource
                descUrl = d.descriptionUrl
                renderDate()
                renderSource()
            }
        } else {
            renderDate()
        }
    }

    private fun pickDate() {
        val c = Calendar.getInstance()
        declaredKey?.let { c.timeInMillis = Adherence.keyToStart(it) }
        DatePickerDialog(
            this,
            { _, y, m, d ->
                declaredKey = y * 10000 + (m + 1) * 100 + d
                renderDate()
            },
            c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun renderDate() {
        val k = declaredKey
        if (k == null) {
            b.tvDate.text = "Sin fecha"
            b.tvDate.setTextColor(androidx.core.content.ContextCompat.getColor(this, com.quicksigma.medicalclock.R.color.faint))
            b.btnClearDate.visibility = View.GONE
        } else {
            b.tvDate.text = Adherence.formatIsoHuman(Adherence.keyToIso(k))
            b.tvDate.setTextColor(androidx.core.content.ContextCompat.getColor(this, com.quicksigma.medicalclock.R.color.ice))
            b.btnClearDate.visibility = View.VISIBLE
        }
    }

    private fun renderSource() {
        val s = descSource
        val u = descUrl
        if (s.isNullOrBlank() && u.isNullOrBlank()) {
            b.tvSource.visibility = View.GONE
        } else {
            b.tvSource.visibility = View.VISIBLE
            b.tvSource.text = "FUENTE: ${s ?: "referencia"} — VER ARTÍCULO ↗".uppercase(Ui.ES)
        }
    }

    private fun lookup() {
        val q = b.etName.text?.toString()?.trim().orEmpty()
        if (q.isEmpty()) {
            b.tvLookupStatus.text = "Escribe primero un nombre para buscar."
            return
        }
        b.btnLookup.isEnabled = false
        b.tvLookupStatus.text = "Buscando en Wikipedia…"
        lookupThread = Thread {
            val res = Lookups.wikipediaSummary(q)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                b.btnLookup.isEnabled = true
                res.onSuccess { w ->
                    b.etDesc.setText(w.extract)
                    descSource = w.source
                    descUrl = w.url
                    renderSource()
                    b.tvLookupStatus.text = "Descripción encontrada."
                }.onFailure { e ->
                    b.tvLookupStatus.text = e.message ?: "No se encontró. Puedes escribirla a mano."
                }
            }
        }.also { it.start() }
    }

    private fun save() {
        val name = b.etName.text?.toString()?.trim().orEmpty()
        val desc = b.etDesc.text?.toString()?.trim().orEmpty()
        if (name.isEmpty() && desc.isEmpty() && declaredKey == null) {
            Ui.toast(this, "Agrega un nombre, una fecha o una descripción")
            return
        }
        val iso = declaredKey?.let { Adherence.keyToIso(it) }
        b.btnSave.isEnabled = false
        DbIo.run({
            if (diagId > 0) {
                Db.updateDiagnosis(diagId, name, iso, desc, if (desc.isEmpty()) null else descSource, if (desc.isEmpty()) null else descUrl)
            } else {
                Db.insertDiagnosis(name, iso, desc, if (desc.isEmpty()) null else descSource, if (desc.isEmpty()) null else descUrl)
            }
        }, {
            Ui.toast(this, "Diagnóstico guardado")
            finish()
        })
    }

    private fun confirmDelete() {
        if (diagId <= 0) return
        Ui.confirm(this, "Eliminar diagnóstico", "Se eliminarán también sus tratamientos, alarmas y registros de adherencia. Esta acción no se puede deshacer.", "Eliminar") {
            val app = applicationContext
            DbIo.run({
                val alarms = Db.listTreatments(diagId).flatMap { Db.listAlarms(it.id, includeEnded = true) }
                Db.deleteDiagnosis(diagId)
                for (a in alarms) AlarmScheduler.cancel(app, a.id)
            }, { finish() })
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        lookupThread?.interrupt()
    }
}
