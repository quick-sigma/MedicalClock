package com.quicksigma.medicalclock.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.PeriodStats
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.data.TreatType
import com.quicksigma.medicalclock.data.medName
import com.quicksigma.medicalclock.databinding.ActivityDoctorSummaryBinding
import java.text.SimpleDateFormat
import java.util.Date

class DoctorSummaryActivity : AppCompatActivity() {
    private lateinit var b: ActivityDoctorSummaryBinding
    private var report: String = ""
    private var rangeDays = 0 // 0 = todo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityDoctorSummaryBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        b.btnShare.setOnClickListener { if (report.isNotBlank()) Ui.shareText(this, "Resumen MedicalClock", report) }
        b.btnCopy.setOnClickListener { if (report.isNotBlank()) Ui.copy(this, "Resumen MedicalClock", report) }
        b.btnPdf.setOnClickListener {
            if (report.isNotBlank()) {
                Ui.toast(this, "Generando PDF…")
                PdfReport.share(this, "Informe MedicalClock", report) { Ui.toast(this, "No se pudo generar el PDF") }
            }
        }
        buildRangeChips()
    }

    private fun buildRangeChips() {
        b.containerRange.removeAllViews()
        val opts = listOf("0" to "Todo", "7" to "7 días", "30" to "30 días", "90" to "90 días")
        b.containerRange.addView(Kit.chipsRow(this, opts, rangeDays.toString()) { v ->
            rangeDays = v.toIntOrNull() ?: 0
            buildRangeChips()
            reload()
        })
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload() {
        val days = rangeDays
        DbIo.run({ buildReport(days) }) { text ->
            if (isFinishing) return@run
            report = text
            b.tvReport.text = text
        }
    }

    private fun plural(n: Int, one: String, many: String): String = "$n ${if (n == 1) one else many}"

    private fun pct(p: PeriodStats): String {
        val v = p.pct?.let { "$it %" } ?: "—"
        return "$v (${p.taken}/${p.expected} esperadas)"
    }

    private fun rangeLabel(days: Int): String = if (days <= 0) "todo el historial" else "últimos $days días"

    private fun buildReport(days: Int): String {
        val now = System.currentTimeMillis()
        val df = SimpleDateFormat("d 'de' MMMM 'de' yyyy, HH:mm", Ui.ES)
        val sb = StringBuilder()
        sb.append("RESUMEN DE ADHERENCIA · MEDICALCLOCK\n")
        sb.append("Generado: ${df.format(Date(now))}\n")
        sb.append("Periodo del resumen: ${rangeLabel(days)}.\n")
        sb.append("Registro autoreportado por la persona desde su teléfono. Documento de apoyo para la consulta; no es un registro clínico oficial.\n\n")

        val missed = Prefs.missedAfterMin
        val lateMin = Prefs.lateAfterMin
        val allAlarms = Db.allAlarms().filter { it.treatmentId > 0 }
        val allLogs = Db.allLogs().filter { it.treatmentId > 0 }
        val idx = Adherence.indexLogs(Db.allLogs())
        val cutoff = if (days > 0) now - days * Adherence.DAY_MS else 0L
        val total = Adherence.periodStats(allAlarms, idx, cutoff, now, now, missed, lateMin)
        val last7 = Adherence.periodStats(allAlarms, idx, now - 7 * Adherence.DAY_MS, now, now, missed, lateMin)
        val last30 = Adherence.periodStats(allAlarms, idx, now - 30 * Adherence.DAY_MS, now, now, missed, lateMin)

        sb.append("RESUMEN GENERAL\n")
        sb.append("• Adherencia (${rangeLabel(days)}): ${pct(total)}\n")
        if (days > 7) sb.append("• Últimos 7 días: ${pct(last7)}\n")
        if (days > 30 || days == 0) sb.append("• Últimos 30 días: ${pct(last30)}\n")
        sb.append("• Tomas: ${total.taken} registradas (${total.late} tarde) · ${total.skipped} ${if (total.skipped == 1) "saltada" else "saltadas"} (${total.justifiedSkipped} justificadas) · ${total.missed} sin registro\n")
        val skipReasons = Adherence.skipReasonCounts(allAlarms, idx, cutoff, now, now)
        if (skipReasons.isNotEmpty()) {
            sb.append("• Motivos de salto: " + skipReasons.joinToString(" · ") {
                "${SkipReasons.label(it.reason).ifBlank { "Sin motivo" }} (${it.count})"
            } + "\n")
        }
        sb.append("\n")

        val diagnoses = Db.listDiagnoses()
        if (diagnoses.isEmpty()) {
            sb.append("Sin diagnósticos ni tratamientos registrados todavía.\n")
        } else {
            sb.append("DIAGNÓSTICOS Y TRATAMIENTOS\n")
            var n = 1
            for (d in diagnoses) {
                sb.append("${n}. ${d.name.ifBlank { "Diagnóstico sin nombre" }}")
                if (!d.declaredOn.isNullOrBlank()) sb.append(" (declarado el ${Adherence.formatIsoHuman(d.declaredOn)})")
                sb.append("\n")
                val treats = Db.listTreatments(d.id)
                if (treats.isEmpty()) sb.append("   Sin tratamientos registrados.\n")
                for (t in treats) {
                    when (t.type) {
                        TreatType.MEDICAMENTO -> {
                            sb.append("   [Medicamento] ${t.title.ifBlank { "Sin nombre" }}\n")
                            if (t.medActive.isNotBlank()) sb.append("      Principio activo: ${t.medActive}\n")
                            if (t.medPresentation.isNotBlank()) sb.append("      Presentación: ${t.medPresentation}\n")
                            if (t.medLab.isNotBlank()) sb.append("      Laboratorio: ${t.medLab}\n")
                            if (t.notes.isNotBlank()) sb.append("      Notas: ${t.notes}\n")
                            val alarms = Db.listAlarms(t.id, includeEnded = true)
                            val active = alarms.filter { it.endedAt == null && it.enabled }
                            if (active.isEmpty()) sb.append("      Alarmas: sin alarmas activas\n")
                            else {
                                sb.append("      Pautas: " + active.joinToString("; ") {
                                    "${it.doseLabel.ifBlank { "toma" }} — ${Schedule.describe(it)}"
                                } + "\n")
                            }
                            val logs = Db.logsForTreatment(t.id)
                            if (alarms.isEmpty()) {
                                sb.append("      Adherencia: sin dosis programadas\n")
                            } else {
                                val st = Adherence.treatmentStats(alarms, logs, now, missed, lateMin)
                                sb.append("      Adherencia total: ${pct(st.total)}\n")
                                if (days > 0) {
                                    val pr = Adherence.periodStats(alarms, idx, cutoff, now, now, missed, lateMin)
                                    sb.append("      Adherencia (${rangeLabel(days)}): ${pct(pr)}\n")
                                }
                                sb.append("      Últimos 7 días: ${pct(st.last7)} · Últimos 30 días: ${pct(st.last30)}\n")
                                val last = st.lastTaken?.let { Adherence.formatDayMs(it, now) + " " + Adherence.formatTime(it) } ?: "—"
                                sb.append("      Racha actual: ${st.streak} días · Última toma: $last\n")
                            }
                            val inv = Db.getInventory("treatment", t.id)
                            if (inv != null) {
                                val invAlarms = Db.listAlarms(t.id).filter { it.enabled }
                                sb.append("      Inventario: ${InventoryLogic.statusLine(inv, invAlarms, now)}")
                                inv.rxNumber.takeIf { it.isNotBlank() }?.let { sb.append(" · receta Nº $it") }
                                sb.append("\n")
                            }
                        }
                        TreatType.INDICACION -> {
                            sb.append("   [Indicación] ${t.title.ifBlank { "Sin título" }}\n")
                            if (t.notes.isNotBlank()) sb.append("      ${t.notes}\n")
                        }
                        else -> {
                            sb.append("   [Consejo] ${t.title.ifBlank { "Sin título" }}\n")
                            if (t.notes.isNotBlank()) sb.append("      ${t.notes}\n")
                        }
                    }
                }
                sb.append("\n")
                n++
            }
        }
        val standalone = Db.alarmsWithMeta().filter { it.treatment == null }
        if (standalone.isNotEmpty()) {
            sb.append("ALARMAS INDIVIDUALES (SIN TRATAMIENTO)\n")
            for (r in standalone) {
                val a = r.alarm
                val next = if (a.enabled) Schedule.nextOccurrence(a, idx, now)?.let { Adherence.formatDayMs(it, now) + " " + Adherence.formatTime(it) } ?: "finalizada" else "pausada"
                sb.append("• ${r.medName()}: ${a.doseLabel.ifBlank { "toma" }} — ${Schedule.describe(a)} (${if (a.enabled) "activa" else "pausada"}; próxima: $next)\n")
            }
            sb.append("\n")
        }
        sb.append("—\nGenerado localmente por MedicalClock. Sin cuentas ni nube.\n")
        return sb.toString()
    }
}