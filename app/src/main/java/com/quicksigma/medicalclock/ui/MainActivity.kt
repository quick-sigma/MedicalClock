package com.quicksigma.medicalclock.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.ActiveAlarm
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.AlarmWithMeta
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Diagnosis
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.ExpectedDose
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.asActiveAlarm
import com.quicksigma.medicalclock.data.medName
import com.quicksigma.medicalclock.databinding.ActivityMainBinding
import com.quicksigma.medicalclock.databinding.DialogStandaloneAlarmBinding
import com.quicksigma.medicalclock.databinding.ItemAlarmBinding
import com.quicksigma.medicalclock.databinding.ItemDiagnosisBinding
import com.quicksigma.medicalclock.databinding.ItemLogBinding
import com.quicksigma.medicalclock.databinding.ItemTodayDoseBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private var currentTab = 0
    private var analytics: AnalyticsFragment? = null

    private data class NextUi(val time: Long, val medName: String, val doseLabel: String, val everyHours: Int)

    private data class HomeData(
        val diagnoses: List<Diagnosis>,
        val next: NextUi?,
        val today: List<ExpectedDose>,
        val recent: List<DoseLog>,
        val currentRows: List<AlarmWithMeta>,
    )

    private val createJsonDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) exportJsonTo(uri)
    }
    private val createCsvDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) exportCsvTo(uri)
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFrom(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        if (!Prefs.onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
            finish()
            return
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        analytics = supportFragmentManager.findFragmentById(R.id.analyticsContainer) as? AnalyticsFragment
            ?: AnalyticsFragment().also {
                supportFragmentManager.beginTransaction().add(R.id.analyticsContainer, it, "analytics").commit()
            }

        b.btnMenu.setOnClickListener { showMenu() }
        b.btnNewDiagnosis.setOnClickListener { startActivity(Intent(this, DiagnosisEditActivity::class.java)) }
        b.btnEmptyNew.setOnClickListener { startActivity(Intent(this, DiagnosisEditActivity::class.java)) }
        b.btnGoStats.setOnClickListener { showTab(2) }
        b.btnSeeAll.setOnClickListener { startActivity(Intent(this, DiagnosesActivity::class.java)) }
        b.btnPerm.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.tvNextEmpty.setOnClickListener { startActivity(Intent(this, DiagnosisEditActivity::class.java)) }
        b.btnNextEmptyAlarm.setOnClickListener { showTab(1); requestStandaloneAlarm() }

        b.tabTreatments.setOnClickListener { showTab(0) }
        b.tabAlarms.setOnClickListener { showTab(1) }
        b.tabStats.setOnClickListener { showTab(2) }
        b.tabData.setOnClickListener { showTab(3) }

        b.btnAddStandalone.setOnClickListener { requestStandaloneAlarm() }
        b.btnAddStandaloneTop.setOnClickListener { requestStandaloneAlarm() }

        // ---- pestaña Datos ----
        b.btnExportJson.setOnClickListener {
            createJsonDoc.launch("medicalclock-respaldo-" + SimpleDateFormat("yyyyMMdd", Ui.ES).format(Date()) + ".json")
        }
        b.btnExportCsv.setOnClickListener {
            createCsvDoc.launch("medicalclock-tomas-" + SimpleDateFormat("yyyyMMdd", Ui.ES).format(Date()) + ".csv")
        }
        b.btnShareBackup.setOnClickListener { shareBackup() }
        b.btnImportJson.setOnClickListener { openDoc.launch(arrayOf("*/*")) }
        b.tvDataLegal.setOnClickListener { showLegal() }

        showTab(tabIndexFromIntent(intent))

        // Salvaguarda: al abrir la app se re-programan las alarmas activas (tras reinicios, MIUI o restauraciones).
        DbIo.run({
            for (a in Db.activeAlarms()) AlarmScheduler.scheduleNext(applicationContext, a)
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val tab = tabIndexFromIntent(intent)
        if (::b.isInitialized) showTab(tab)
        if (tab == 2) analytics?.refresh()
    }

    private fun tabIndexFromIntent(intent: Intent?): Int = when (intent?.getStringExtra("tab")) {
        "alarms" -> 1
        "stats" -> 2
        "data" -> 3
        else -> 0
    }

    override fun onResume() {
        super.onResume()
        if (!::b.isInitialized) return
        refresh()
        if (currentTab == 2) analytics?.refresh()
    }

    private fun showTab(index: Int) {
        currentTab = index.coerceIn(0, 3)
        b.scrollTreatments.visibility = if (currentTab == 0) View.VISIBLE else View.GONE
        b.scrollAlarms.visibility = if (currentTab == 1) View.VISIBLE else View.GONE
        b.analyticsContainer.visibility = if (currentTab == 2) View.VISIBLE else View.GONE
        b.scrollData.visibility = if (currentTab == 3) View.VISIBLE else View.GONE
        val cyan = ContextCompat.getColor(this, R.color.cyan)
        val ice = ContextCompat.getColor(this, R.color.ice)
        val faint = ContextCompat.getColor(this, R.color.faint)
        val tabs = listOf(
            Triple(b.tabTreatments, b.iconTreatments, b.labelTreatments),
            Triple(b.tabAlarms, b.iconAlarms, b.labelAlarms),
            Triple(b.tabStats, b.iconStats, b.labelStats),
            Triple(b.tabData, b.iconData, b.labelData),
        )
        tabs.forEachIndexed { i, (tab, icon, label) ->
            val sel = i == currentTab
            tab.isSelected = sel
            icon.setColorFilter(if (sel) cyan else faint)
            label.setTextColor(if (sel) ice else faint)
        }
        if (currentTab == 2) analytics?.refresh()
    }

    private fun showMenu() {
        val pm = PopupMenu(this, b.btnMenu)
        pm.menu.add(0, 1, 1, "Ajustes")
        pm.menu.add(0, 2, 2, "Exportar respaldo (JSON)")
        pm.menu.add(0, 3, 3, "Exportar tomas (CSV)")
        pm.menu.add(0, 4, 4, "Importar respaldo")
        pm.menu.add(0, 5, 5, "Aviso legal y privacidad")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startActivity(Intent(this, SettingsActivity::class.java))
                2 -> showTab(3)
                3 -> showTab(3)
                4 -> showTab(3)
                5 -> showLegal()
            }
            true
        }
        pm.show()
    }

    private fun showLegal() {
        AlertDialog.Builder(this)
            .setTitle(R.string.legal_title)
            .setMessage(R.string.legal_notice)
            .setPositiveButton("Cerrar", null)
            .show()
    }

    // ---------------- exportar / importar ----------------
    private fun exportJsonTo(uri: Uri) {
        DbIo.run({
            val json = Backup.exportJson()
            contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            true
        }, { ok -> Ui.toast(this, if (ok) "Respaldo exportado" else "No se pudo exportar") })
    }

    private fun exportCsvTo(uri: Uri) {
        DbIo.run({
            val csv = buildCsv()
            contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            true
        }, { ok -> Ui.toast(this, if (ok) "CSV exportado" else "No se pudo exportar") })
    }

    private fun buildCsv(): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Ui.ES)
        val sb = StringBuilder()
        sb.append("fecha_hora_programada;accion;fecha_hora_registro;medicamento;dosis\n")
        for (l in Db.allLogs().sortedBy { it.scheduledAt }) {
            val action = when (l.action) {
                "taken" -> "tomada"
                "skipped" -> "saltada"
                else -> "pospuesta"
            }
            sb.append(df.format(Date(l.scheduledAt))).append(';')
                .append(action).append(';')
                .append(df.format(Date(l.actedAt))).append(';')
                .append(csvCell(l.medName)).append(';')
                .append(csvCell(l.doseLabel)).append('\n')
        }
        return sb.toString()
    }

    private fun csvCell(s: String): String = "\"" + s.replace("\"", "\"\"") + "\""

    private fun shareBackup() {
        DbIo.run({ Backup.exportJson() }) { json ->
            Ui.shareText(this, "Respaldo MedicalClock", json)
        }
    }

    private fun importFrom(uri: Uri) {
        DbIo.run({
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        }, { text ->
            if (text.isBlank()) {
                Ui.toast(this, "No se pudo leer el archivo")
                return@run
            }
            Ui.confirm(
                this,
                "Importar respaldo",
                "Se reemplazarán todos tus diagnósticos, tratamientos, alarmas y registros actuales por los del archivo. ¿Continuar?",
                "Importar"
            ) {
                DbIo.run({
                    try {
                        Backup.importJson(text)
                        for (a in Db.activeAlarms()) AlarmScheduler.scheduleNext(this, a)
                        true
                    } catch (e: Exception) {
                        false
                    }
                }, { ok ->
                    Ui.toast(this, if (ok) "Respaldo importado" else "Archivo de respaldo inválido")
                    refresh()
                    analytics?.refresh()
                })
            }
        })
    }

    // ---------------- datos de Inicio / Alarmas ----------------
    private fun refresh() {
        DbIo.run({
            val now = System.currentTimeMillis()
            val diagnoses = Db.listDiagnoses()
            val currentRows = Db.alarmsWithMeta()
            val activeRows = currentRows.filter { it.alarm.enabled }
            val pairs = activeRows.map { it.asActiveAlarm() }
            var next: NextUi? = null
            var bestAt = Long.MAX_VALUE
            for (r in activeRows) {
                val t = Adherence.nextOccurrence(r.alarm, now)
                if (t < bestAt) {
                    bestAt = t
                    next = NextUi(t, r.medName(), r.alarm.doseLabel, r.alarm.everyHours)
                }
            }
            val logs = Db.allLogs()
            val today = Adherence.expectedDoses(pairs, logs, Adherence.startOfDay(now), Adherence.nextDayStart(now), now)
            val recent = Db.recentLogs(6)
            HomeData(diagnoses, next, today, recent, currentRows)
        }, { data ->
            if (!isFinishing && ::b.isInitialized) render(data)
        })
    }

    private fun scheduleText(alarm: Alarm, now: Long): String {
        val base = "Cada ${alarm.everyHours} h · desde ${Adherence.formatMinute(alarm.startMinute)}"
        return if (alarm.enabled) {
            val next = Adherence.nextOccurrence(alarm, now)
            "$base · Próxima: ${Adherence.formatDayMs(next, now)} ${Adherence.formatTime(next)}"
        } else "$base · Pausada"
    }

    private fun render(d: HomeData) {
        val now = System.currentTimeMillis()

        // Próxima toma
        val next = d.next
        if (next == null) {
            b.nextContent.visibility = View.GONE
            b.tvNextEmpty.visibility = View.VISIBLE
            b.btnNextEmptyAlarm.visibility = View.VISIBLE
            b.tvNextCountdown.text = ""
        } else {
            b.nextContent.visibility = View.VISIBLE
            b.tvNextEmpty.visibility = View.GONE
            b.btnNextEmptyAlarm.visibility = View.GONE
            b.tvNextTime.text = Adherence.formatTime(next.time)
            b.tvNextMed.text = next.medName
            b.tvNextDose.text = listOf(
                next.doseLabel.takeIf { it.isNotBlank() },
                "cada ${next.everyHours} h",
                Adherence.formatDayMs(next.time, now)
            ).filterNotNull().joinToString(" · ")
            b.tvNextCountdown.text = Adherence.countdown(next.time, now)
        }

        // Hoy
        b.containerToday.removeAllViews()
        b.tvTodayCount.text = d.today.size.toString()
        b.tvTodayEmpty.visibility = if (d.today.isEmpty()) View.VISIBLE else View.GONE
        for (dose in d.today) {
            val item = ItemTodayDoseBinding.inflate(layoutInflater, b.containerToday, false)
            item.tvTime.text = Adherence.formatTime(dose.scheduledAt)
            item.tvMed.text = dose.medName
            item.tvDose.text = if (dose.doseLabel.isBlank()) "Toma programada" else dose.doseLabel
            Ui.statusChip(item.tvStatus, dose.status)
            item.tvAction.visibility = View.VISIBLE
            if (dose.status == "taken") {
                item.tvAction.text = "DESHACER REGISTRO"
                item.tvAction.setTextColor(ContextCompat.getColor(this, R.color.faint))
                item.tvAction.setOnClickListener { undoDose(dose) }
            } else {
                val due = dose.scheduledAt <= now
                item.tvAction.text = if (due && dose.status == "missed") "MARCAR TOMADA (TARDE)" else "MARCAR TOMADA"
                item.tvAction.setTextColor(ContextCompat.getColor(this, R.color.cyan))
                item.tvAction.setOnClickListener { markTaken(dose) }
            }
            b.containerToday.addView(item.root)
        }

        // Diagnósticos
        b.containerDiagnoses.removeAllViews()
        if (d.diagnoses.isEmpty()) {
            b.emptyState.visibility = View.VISIBLE
            b.btnSeeAll.visibility = View.GONE
        } else {
            b.emptyState.visibility = View.GONE
            b.btnSeeAll.visibility = View.VISIBLE
            for (diag in d.diagnoses.take(3)) {
                val item = ItemDiagnosisBinding.inflate(layoutInflater, b.containerDiagnoses, false)
                bindDiagnosisItem(item, diag)
                item.root.setOnClickListener {
                    startActivity(Intent(this, DiagnosisDetailActivity::class.java).putExtra("diagnosis_id", diag.id))
                }
                b.containerDiagnoses.addView(item.root)
            }
        }

        // Últimas tomas
        b.containerLogs.removeAllViews()
        if (d.recent.isEmpty()) {
            b.sectionLogs.visibility = View.GONE
        } else {
            b.sectionLogs.visibility = View.VISIBLE
            val mintC = ContextCompat.getColor(this, R.color.mint)
            val pinkC = ContextCompat.getColor(this, R.color.pink)
            val amberC = ContextCompat.getColor(this, R.color.amber)
            for (l in d.recent.take(5)) {
                val item = ItemLogBinding.inflate(layoutInflater, b.containerLogs, false)
                val (color, label) = when (l.action) {
                    "taken" -> mintC to "TOMADA"
                    "skipped" -> pinkC to "SALTADA"
                    else -> amberC to "POSPUESTA"
                }
                item.dot.background = Ui.oval(this, color)
                val day = if (Adherence.isSameDay(l.actedAt, now)) "" else Adherence.formatDayMs(l.actedAt, now) + " · "
                val dose = if (l.doseLabel.isBlank()) "" else l.doseLabel + " · "
                item.tvText.text = "$day${Adherence.formatTime(l.actedAt)} · $dose${l.medName}"
                item.tvStatus.text = label
                b.containerLogs.addView(item.root)
            }
        }

        // Banner de permisos
        val missingExact = !AlarmScheduler.canScheduleExact(this)
        val missingNotif = !AlarmScheduler.hasNotificationPermission(this)
        val hasAnyAlarm = d.currentRows.any { it.alarm.enabled }
        if (hasAnyAlarm && (missingExact || missingNotif)) {
            b.bannerPerm.visibility = View.VISIBLE
            b.tvPermTitle.text = if (missingNotif) "Activa las notificaciones" else "Permite las alarmas exactas"
            b.tvPermText.text = buildString {
                if (missingNotif) append("Sin permiso de notificaciones el teléfono no puede avisarte de tus tomas. ")
                if (missingExact) append("Sin alarmas exactas, el sistema podría retrasar tus recordatorios (especialmente con la pantalla apagada). ")
                append("Puedes activarlos en Ajustes.")
            }
        } else {
            b.bannerPerm.visibility = View.GONE
        }

        // ----- pestaña Alarmas -----
        val cCyan = ContextCompat.getColor(this, R.color.cyan)
        val cFaint = ContextCompat.getColor(this, R.color.faint)

        val standalone = d.currentRows.filter { it.treatment == null }
        b.tvStandaloneCount.text = standalone.size.toString()
        b.tvNoStandalone.visibility = if (standalone.isEmpty()) View.VISIBLE else View.GONE
        b.containerStandalone.removeAllViews()
        for (row in standalone) {
            val alarm = row.alarm
            val item = ItemAlarmBinding.inflate(layoutInflater, b.containerStandalone, false)
            item.tvDose.text = row.medName()
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            item.tvSchedule.text = scheduleText(alarm, now)
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.setOnClickListener { openStandaloneDialog(alarm) }
            item.tvDel.setOnClickListener { confirmRemoveAlarm(alarm) }
            item.root.setOnClickListener { openStandaloneDialog(alarm) }
            b.containerStandalone.addView(item.root)
        }

        val linked = d.currentRows.filter { it.treatment != null }
        b.tvLinkedCount.text = linked.size.toString()
        b.tvNoLinked.visibility = if (linked.isEmpty()) View.VISIBLE else View.GONE
        b.containerLinkedAlarms.removeAllViews()
        for (row in linked) {
            val alarm = row.alarm
            val item = ItemAlarmBinding.inflate(layoutInflater, b.containerLinkedAlarms, false)
            item.tvDose.text = row.medName()
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            val dosePart = if (alarm.doseLabel.isBlank()) "" else alarm.doseLabel + " · "
            item.tvSchedule.text = dosePart + scheduleText(alarm, now)
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.text = "VER"
            item.tvEdit.setTextColor(cCyan)
            item.tvDel.visibility = View.GONE
            val goDetail = {
                startActivity(Intent(this, TreatmentDetailActivity::class.java).putExtra("treatment_id", alarm.treatmentId))
            }
            item.tvEdit.setOnClickListener { goDetail() }
            item.root.setOnClickListener { goDetail() }
            b.containerLinkedAlarms.addView(item.root)
        }
        b.tvNoStandalone.setTextColor(cFaint)
        b.tvNoLinked.setTextColor(cFaint)
    }

    private fun requestStandaloneAlarm() {
        if (!Prefs.alarmNoticeSeen) {
            Prefs.alarmNoticeSeen = true
            AlertDialog.Builder(this)
                .setTitle("También puedes llevar tu tratamiento completo")
                .setMessage("Puedes administrar tu tratamiento con todos los medicamentos en un solo lugar, en la pestaña Tratamientos: dosis, calendario de adherencia y reporte para tu médico.\n\nEsta alarma será individual y también quedará en tu historial de tomas.")
                .setPositiveButton("Crear alarma") { _, _ -> openStandaloneDialog(null) }
                .setNeutralButton("Ir a Tratamientos") { _, _ -> showTab(0) }
                .setNegativeButton("Ahora no", null)
                .show()
        } else {
            openStandaloneDialog(null)
        }
    }

    private fun openStandaloneDialog(existing: Alarm?) {
        val d = DialogStandaloneAlarmBinding.inflate(layoutInflater)
        var startMin = existing?.startMinute ?: (8 * 60)
        d.etName.setText(existing?.title ?: "")
        d.etDose.setText(existing?.doseLabel ?: "")
        d.etHours.setText((existing?.everyHours ?: 24).toString())
        fun renderStart() { d.tvStart.text = Adherence.formatMinute(startMin) }
        renderStart()
        d.tvStart.setOnClickListener {
            TimePickerDialog(this, { _, h, m ->
                startMin = h * 60 + m
                renderStart()
            }, startMin / 60, startMin % 60, true).show()
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Nueva alarma individual" else "Editar alarma individual")
            .setView(d.root)
            .setPositiveButton("Guardar", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = d.etName.text?.toString()?.trim().orEmpty()
                if (title.isEmpty()) {
                    Ui.toast(this, "Escribe un nombre (ej. Vitamina D)")
                    return@setOnClickListener
                }
                val dose = d.etDose.text?.toString()?.trim().orEmpty()
                if (dose.isEmpty()) {
                    Ui.toast(this, "Escribe la dosis (ej. 1 gota)")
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
                        Db.insertAlarm(0L, title, dose, hours, startMin)
                    } else {
                        Db.updateStandaloneAlarm(existing.id, title, dose, hours, startMin)
                        existing.id
                    }
                    val a = Db.getAlarm(id)
                    if (a != null && a.enabled) AlarmScheduler.scheduleNext(app, a)
                }, {
                    dlg.dismiss()
                    Ui.toast(this, "Alarma guardada: cada $hours h desde las ${Adherence.formatMinute(startMin)}")
                    refresh()
                })
            }
        }
        dlg.show()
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
            refresh()
        })
    }

    private fun confirmRemoveAlarm(alarm: Alarm) {
        Ui.confirm(this, "Quitar alarma", "Dejará de sonar. Las tomas ya registradas se conservan en tu historial.", "Quitar") {
            val app = applicationContext
            DbIo.run({
                Db.endAlarm(alarm.id)
                AlarmScheduler.cancel(app, alarm.id)
            }, { refresh() })
        }
    }

    private fun markTaken(dose: ExpectedDose) {
        DbIo.run({
            Db.logDose(dose.alarmId, dose.treatmentId, dose.medName, dose.doseLabel, dose.scheduledAt, "taken")
            Notifications.cancel(this, dose.alarmId)
        }, {
            Ui.toast(this, "Tomada registrada")
            refresh()
            if (currentTab == 2) analytics?.refresh()
        })
    }

    private fun undoDose(dose: ExpectedDose) {
        DbIo.run({ Db.deleteLog(dose.alarmId, dose.scheduledAt) }, {
            Ui.toast(this, "Registro deshecho")
            refresh()
            if (currentTab == 2) analytics?.refresh()
        })
    }

    companion object {
        fun bindDiagnosisItem(item: ItemDiagnosisBinding, diag: Diagnosis) {
            item.tvName.text = diag.name.ifBlank { "Diagnóstico sin nombre" }
            if (!diag.declaredOn.isNullOrBlank()) {
                item.tvDate.visibility = View.VISIBLE
                item.tvDate.text = "DECLARADO EL " + Adherence.formatIsoHuman(diag.declaredOn).uppercase(Ui.ES)
            } else item.tvDate.visibility = View.GONE
            if (diag.description.isNotBlank()) {
                item.tvDesc.visibility = View.VISIBLE
                item.tvDesc.text = diag.description
            } else item.tvDesc.visibility = View.GONE
            val tr = diag.treatmentCount
            val al = diag.alarmCount
            item.tvCounts.text = (if (tr == 1) "1 tratamiento" else "$tr tratamientos") + " · " +
                (if (al == 1) "1 alarma activa" else "$al alarmas activas")
        }
    }
}