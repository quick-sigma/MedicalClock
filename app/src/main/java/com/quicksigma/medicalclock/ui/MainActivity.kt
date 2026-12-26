package com.quicksigma.medicalclock.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.DoseActions
import com.quicksigma.medicalclock.alarm.InventoryAlerts
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.AlarmWithMeta
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Diagnosis
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.ExpectedDose
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.LogIndex
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.data.asActiveAlarm
import com.quicksigma.medicalclock.data.medName
import com.quicksigma.medicalclock.databinding.ActivityMainBinding
import com.quicksigma.medicalclock.databinding.ItemDiagnosisBinding
import com.quicksigma.medicalclock.databinding.ItemLogBinding
import com.quicksigma.medicalclock.databinding.ItemTodayDoseBinding
import com.quicksigma.medicalclock.widget.WidgetAndOngoing
import java.text.SimpleDateFormat
import java.util.Date

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private var currentTab = 0
    private var analytics: AnalyticsFragment? = null
    private val handler = Handler(Looper.getMainLooper())

    private data class NextUi(val time: Long, val medName: String, val doseLabel: String, val scheduleDesc: String)

    private data class HomeData(
        val diagnoses: List<Diagnosis>,
        val next: NextUi?,
        val today: List<ExpectedDose>,
        val recent: List<DoseLog>,
        val currentRows: List<AlarmWithMeta>,
        val hasAutoBackup: Boolean,
    )

    private data class UndoEntry(
        val alarmId: Long, val treatmentId: Long, val medName: String, val doseLabel: String,
        val scheduledAt: Long, val prev: DoseLog?,
    )

    private var undoEntries: List<UndoEntry> = emptyList()
    private val hideUndo = Runnable { if (::b.isInitialized) b.undoBar.visibility = View.GONE }

    private val createZipDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) exportZipTo(uri)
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
        Notifications.ensureChannels(this)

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
        b.undoBar.setOnClickListener { undoLast() }

        b.tabTreatments.setOnClickListener { showTab(0) }
        b.tabAlarms.setOnClickListener { showTab(1) }
        b.tabStats.setOnClickListener { showTab(2) }
        b.tabData.setOnClickListener { showTab(3) }

        b.btnAddStandalone.setOnClickListener { requestStandaloneAlarm() }
        b.btnAddStandaloneTop.setOnClickListener { requestStandaloneAlarm() }

        // ---- pestaña Datos ----
        b.btnExportJson.setOnClickListener {
            createZipDoc.launch("medicalclock-respaldo-" + SimpleDateFormat("yyyyMMdd", Ui.ES).format(Date()) + ".zip")
        }
        b.btnExportCsv.setOnClickListener {
            createCsvDoc.launch("medicalclock-tomas-" + SimpleDateFormat("yyyyMMdd", Ui.ES).format(Date()) + ".csv")
        }
        b.btnShareBackup.setOnClickListener { shareBackup() }
        b.btnImportJson.setOnClickListener { openDoc.launch(arrayOf("*/*")) }
        b.btnRestoreAuto.setOnClickListener { restoreAutoBackup() }
        b.btnRefillOrder.setOnClickListener { showRefillOrderDialog() }
        b.tvDataLegal.setOnClickListener { showLegal() }

        showTab(tabIndexFromIntent(intent))

        val app = applicationContext
        DbIo.run({
            Backup.autoBackup(app)
            InventoryAlerts.checkAndNotify(app)
            if (Prefs.tzMode == "local") {
                for (a in Db.activeAlarms()) AlarmScheduler.scheduleNext(app, a)
            }
            WidgetAndOngoing.update(app)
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

    override fun onDestroy() {
        handler.removeCallbacks(hideUndo)
        super.onDestroy()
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
        pm.menu.add(0, 2, 2, "Exportar respaldo (ZIP)")
        pm.menu.add(0, 3, 3, "Exportar tomas (CSV)")
        pm.menu.add(0, 4, 4, "Importar respaldo")
        pm.menu.add(0, 5, 5, "Aviso legal y privacidad")
        pm.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> startActivity(Intent(this, SettingsActivity::class.java))
                2, 3, 4 -> showTab(3)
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
    private fun exportZipTo(uri: Uri) {
        DbIo.run({
            try {
                contentResolver.openOutputStream(uri)?.use { out -> Backup.exportZipTo(applicationContext, out) }
                true
            } catch (_: Exception) { false }
        }, { ok -> Ui.toast(this, if (ok) "Respaldo ZIP exportado" else "No se pudo exportar") })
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
        sb.append("fecha_hora_programada;accion;fecha_hora_registro;medicamento;dosis;motivo;quien;nota;sitio\n")
        for (l in Db.allLogs().sortedBy { it.scheduledAt }) {
            val action = when (l.action) {
                "taken" -> "tomada"
                "skipped" -> if (l.reason in com.quicksigma.medicalclock.data.SkipReasons.JUSTIFIED) "saltada_justificada" else "saltada"
                else -> "pospuesta"
            }
            sb.append(df.format(Date(l.scheduledAt))).append(';')
                .append(action).append(';')
                .append(df.format(Date(l.actedAt))).append(';')
                .append(csvCell(l.medName)).append(';')
                .append(csvCell(l.doseLabel)).append(';')
                .append(csvCell(l.reason)).append(';')
                .append(csvCell(l.byWhom)).append(';')
                .append(csvCell(l.note)).append(';')
                .append(csvCell(l.site)).append('\n')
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
            try { Backup.parseFromUri(applicationContext, uri) } catch (_: Exception) { null }
        }, { payload ->
            if (payload == null) {
                Ui.toast(this, "No se pudo leer el respaldo")
                return@run
            }
            AlertDialog.Builder(this)
                .setTitle("Importar respaldo")
                .setMessage("¿Reemplazar todos tus datos actuales por los del archivo, o agregar el contenido como registros nuevos?")
                .setPositiveButton("Reemplazar todo") { _, _ -> doImport(payload, false) }
                .setNeutralButton("Agregar a lo actual") { _, _ -> doImport(payload, true) }
                .setNegativeButton("Cancelar", null)
                .show()
        })
    }

    private fun doImport(payload: com.quicksigma.medicalclock.data.BackupPayload, merge: Boolean) {
        val app = applicationContext
        DbIo.run({
            try {
                val old = Db.allAlarms()
                Backup.applyPayload(app, payload, merge)
                if (!merge) for (a in old) AlarmScheduler.cancel(app, a.id)
                for (a in Db.activeAlarms()) AlarmScheduler.scheduleNext(app, a)
                WidgetAndOngoing.update(app)
                InventoryAlerts.checkAndNotify(app)
                Backup.autoBackup(app, force = true)
                true
            } catch (_: Exception) { false }
        }, { ok ->
            Ui.toast(this, if (ok) if (merge) "Respaldo agregado" else "Respaldo importado" else "Archivo de respaldo inválido")
            refresh()
            analytics?.refresh()
        })
    }

    private fun restoreAutoBackup() {
        DbIo.run({
            val f = Backup.latestAutoBackup(applicationContext)
            if (f == null) null else Pair(f, Backup.restorePayloadFromFile(applicationContext, f))
        }, { res ->
            if (res == null) {
                Ui.toast(this, "No hay copias automáticas")
                return@run
            }
            val (file, payload) = res
            Ui.confirm(
                this, "Restaurar copia automática",
                "Copia: ${file.name} (${SimpleDateFormat("d MMM yyyy, HH:mm", Ui.ES).format(Date(file.lastModified()))}).\nSe reemplazarán tus datos actuales por los de esta copia. ¿Continuar?",
                "Restaurar"
            ) { doImport(payload, false) }
        })
    }

    private fun showRefillOrderDialog() {
        val labels = arrayOf("15 días", "30 días", "60 días", "90 días")
        val days = intArrayOf(15, 30, 60, 90)
        AlertDialog.Builder(this)
            .setTitle("Pedido de receta")
            .setItems(labels) { _, which ->
                DbIo.run({ InventoryLogic.refillOrderText(days[which]) }) { text ->
                    Ui.shareText(this, "Pedido de receta MedicalClock", text)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- datos de Inicio / Alarmas ----------------
    private fun refresh() {
        val app = applicationContext
        DbIo.run({
            val now = System.currentTimeMillis()
            val diagnoses = Db.listDiagnoses()
            val currentRows = Db.alarmsWithMeta()
            val activeRows = currentRows.filter { it.alarm.enabled }
            val logs = Db.allLogs()
            val idx = Adherence.indexLogs(logs)
            var next: NextUi? = null
            var bestAt = Long.MAX_VALUE
            for (r in activeRows) {
                val t = Schedule.nextOccurrence(r.alarm, idx, now) ?: continue
                if (t < bestAt) {
                    bestAt = t
                    next = NextUi(
                        t, r.medName(), Schedule.doseLabelAt(r.alarm, idx, t), Schedule.describe(r.alarm),
                    )
                }
            }
            val pairs = activeRows.map { it.asActiveAlarm() }
            val today = Adherence.expectedDoses(pairs, logs, Adherence.startOfDay(now), Adherence.nextDayStart(now), now, Prefs.missedAfterMin)
            val recent = Db.recentLogs(6)
            val hasAuto = Backup.listAutoBackups(app).isNotEmpty()
            WidgetAndOngoing.update(app)
            HomeData(diagnoses, next, today, recent, currentRows, hasAuto) to idx
        }, { (data, idx) ->
            if (!isFinishing && ::b.isInitialized) render(data, idx)
        })
    }

    private fun scheduleText(alarm: Alarm, idx: LogIndex, now: Long): String {
        val desc = Schedule.describe(alarm)
        if (!alarm.enabled) return "$desc · Pausada"
        val next = Schedule.nextOccurrence(alarm, idx, now) ?: return "$desc · Finalizada"
        return "$desc · Próxima: ${Adherence.formatDayMs(next, now)} ${Adherence.formatTime(next)}"
    }

    private fun bindDoseChip(tv: TextView, dose: ExpectedDose) {
        val lateMs = Prefs.lateAfterMin * 60_000L
        when (dose.status) {
            "taken" -> {
                val late = dose.actedAt != null && dose.actedAt - dose.scheduledAt >= lateMs
                if (late) Ui.chip(tv, "TOMADA TARDE", R.drawable.bg_chip_amber, R.color.amber)
                else Ui.chip(tv, "TOMADA", R.drawable.bg_chip_green, R.color.mint)
            }
            "skipped" -> when {
                dose.excused -> Ui.chip(tv, "SALTADA JUSTIF.", R.drawable.bg_chip_neutral, R.color.faint)
                dose.reason == SkipReasons.DID_NOT_TAKE -> Ui.chip(tv, "NO ME LO TOMÉ", R.drawable.bg_chip_pink, R.color.pink)
                dose.reason == SkipReasons.WONT_TAKE -> Ui.chip(tv, "NO LO VOY A TOMAR", R.drawable.bg_chip_pink, R.color.pink)
                else -> Ui.chip(tv, "SALTADA", R.drawable.bg_chip_pink, R.color.pink)
            }
            "missed" -> Ui.chip(tv, "SIN REGISTRO", R.drawable.bg_chip_amber, R.color.amber)
            "snoozed" -> Ui.chip(tv, "POSPUESTA", R.drawable.bg_chip_amber, R.color.amber)
            "due" -> Ui.chip(tv, "PENDIENTE", R.drawable.bg_chip_cyan, R.color.cyan)
            else -> Ui.chip(tv, "PROGRAMADA", R.drawable.bg_chip_cyan, R.color.cyan)
        }
    }

    private fun render(d: HomeData, idx: LogIndex) {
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
                next.scheduleDesc,
                Adherence.formatDayMs(next.time, now)
            ).filterNotNull().joinToString(" · ")
            b.tvNextCountdown.text = Adherence.countdown(next.time, now)
        }

        // Hoy (agrupado por minuto; "Tomar todas" cuando hay varias a la misma hora)
        b.containerToday.removeAllViews()
        b.tvTodayCount.text = d.today.size.toString()
        b.tvTodayEmpty.visibility = if (d.today.isEmpty()) View.VISIBLE else View.GONE
        val cyan = ContextCompat.getColor(this, R.color.cyan)
        val faintC = ContextCompat.getColor(this, R.color.faint)
        val groups = d.today.groupBy { it.scheduledAt / 60_000L }.toSortedMap()
        for ((_, list) in groups) {
            if (list.size > 1) {
                val header = Kit.hRow(this, 8)
                val tvTime = TextView(this).apply {
                    text = Adherence.formatTime(list.first().scheduledAt)
                    textSize = 15f
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(this@MainActivity, R.font.mono_bold)
                    setTextColor(cyan)
                }
                val tvCount = TextView(this).apply {
                    text = "  ${list.size} tomas juntas"
                    textSize = 11.5f
                    setTextColor(faintC)
                }
                header.addView(tvTime); header.addView(tvCount)
                val spacer = View(this)
                header.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))
                val pending = list.filter { it.status != "taken" && it.status != "skipped" }
                if (pending.isNotEmpty()) {
                    header.addView(Kit.link(this, "TOMAR TODAS", R.color.cyan) { quickMark(pending, true) })
                }
                b.containerToday.addView(header)
            }
            for (dose in list) {
                val item = ItemTodayDoseBinding.inflate(layoutInflater, b.containerToday, false)
                item.tvTime.text = Adherence.formatTime(dose.scheduledAt)
                item.tvMed.text = dose.medName
                item.tvDose.text = if (dose.doseLabel.isBlank()) "Toma programada" else dose.doseLabel
                bindDoseChip(item.tvStatus, dose)
                item.tvAction.visibility = View.VISIBLE
                item.root.isClickable = true
                item.root.setOnClickListener {
                    DoseDialogs.show(this, dose) {
                        refresh()
                        if (currentTab == 2) analytics?.refresh()
                    }
                }
                when (dose.status) {
                    "taken" -> {
                        item.tvAction.text = "DESHACER REGISTRO"
                        item.tvAction.setTextColor(faintC)
                        item.tvAction.setOnClickListener { undoDose(dose) }
                    }
                    "skipped" -> {
                        item.tvAction.text = "EDITAR REGISTRO"
                        item.tvAction.setTextColor(cyan)
                        item.tvAction.setOnClickListener {
                            DoseDialogs.show(this, dose) {
                                refresh()
                                if (currentTab == 2) analytics?.refresh()
                            }
                        }
                    }
                    else -> {
                        item.tvAction.text = if (dose.scheduledAt <= now) "MARCAR TOMADA (TARDE)" else "MARCAR TOMADA"
                        item.tvAction.setTextColor(cyan)
                        item.tvAction.setOnClickListener { quickMark(listOf(dose), false) }
                    }
                }
                b.containerToday.addView(item.root)
            }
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
                    "skipped" -> pinkC to when (l.reason) {
                        SkipReasons.DID_NOT_TAKE -> "NO ME LO TOMÉ"
                        SkipReasons.WONT_TAKE -> "NO LO VOY A TOMAR"
                        in SkipReasons.JUSTIFIED -> "SALTADA JUSTIF."
                        else -> "SALTADA"
                    }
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
        val standalone = d.currentRows.filter { it.treatment == null }
        b.tvStandaloneCount.text = standalone.size.toString()
        b.tvNoStandalone.visibility = if (standalone.isEmpty()) View.VISIBLE else View.GONE
        b.containerStandalone.removeAllViews()
        for (row in standalone) {
            val alarm = row.alarm
            val item = com.quicksigma.medicalclock.databinding.ItemAlarmBinding.inflate(layoutInflater, b.containerStandalone, false)
            item.tvDose.text = row.medName() + if (alarm.doseLabel.isNotBlank()) " · ${alarm.doseLabel}" else ""
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            item.tvSchedule.text = scheduleText(alarm, idx, now)
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.setOnClickListener { openStandaloneAlarm(alarm) }
            item.tvDel.setOnClickListener { confirmRemoveAlarm(alarm) }
            item.root.setOnClickListener { openStandaloneAlarm(alarm) }
            b.containerStandalone.addView(item.root)
        }

        val linked = d.currentRows.filter { it.treatment != null }
        b.tvLinkedCount.text = linked.size.toString()
        b.tvNoLinked.visibility = if (linked.isEmpty()) View.VISIBLE else View.GONE
        b.containerLinkedAlarms.removeAllViews()
        for (row in linked) {
            val alarm = row.alarm
            val item = com.quicksigma.medicalclock.databinding.ItemAlarmBinding.inflate(layoutInflater, b.containerLinkedAlarms, false)
            item.tvDose.text = row.medName()
            Ui.statusChip(item.tvState, if (alarm.enabled) "active" else "paused")
            item.tvSchedule.text = scheduleText(alarm, idx, now)
            item.swEnabled.setOnCheckedChangeListener(null)
            item.swEnabled.isChecked = alarm.enabled
            item.swEnabled.setOnCheckedChangeListener { _, checked -> toggleAlarm(alarm, checked) }
            item.tvEdit.text = "VER"
            item.tvEdit.setTextColor(cyan)
            item.tvDel.visibility = View.GONE
            val goDetail = {
                startActivity(Intent(this, TreatmentDetailActivity::class.java).putExtra("treatment_id", alarm.treatmentId))
            }
            item.tvEdit.setOnClickListener { goDetail() }
            item.root.setOnClickListener { goDetail() }
            b.containerLinkedAlarms.addView(item.root)
        }
        b.tvNoStandalone.setTextColor(faintC)
        b.tvNoLinked.setTextColor(faintC)

        // Copias automáticas
        b.btnRestoreAuto.visibility = if (d.hasAutoBackup) View.VISIBLE else View.GONE
    }

    private fun requestStandaloneAlarm() {
        if (!Prefs.alarmNoticeSeen) {
            Prefs.alarmNoticeSeen = true
            AlertDialog.Builder(this)
                .setTitle("También puedes llevar tu tratamiento completo")
                .setMessage("Puedes administrar tu tratamiento con todos los medicamentos en un solo lugar, en la pestaña Tratamientos: dosis, calendario de adherencia y reporte para tu médico.\n\nEsta alarma será individual y también quedará en tu historial de tomas.")
                .setPositiveButton("Crear alarma") { _, _ -> openStandaloneAlarm(null) }
                .setNeutralButton("Ir a Tratamientos") { _, _ -> showTab(0) }
                .setNegativeButton("Ahora no", null)
                .show()
        } else openStandaloneAlarm(null)
    }

    private fun openStandaloneAlarm(existing: Alarm?) {
        val i = Intent(this, AlarmEditActivity::class.java)
        if (existing != null) i.putExtra("alarm_id", existing.id) else i.putExtra("treatment_id", 0L)
        startActivity(i)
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
            refresh()
        })
    }

    private fun confirmRemoveAlarm(alarm: Alarm) {
        Ui.confirm(this, "Quitar alarma", "Dejará de sonar. Las tomas ya registradas se conservan en tu historial.", "Quitar") {
            val app = applicationContext
            DbIo.run({
                Db.endAlarm(alarm.id)
                AlarmScheduler.cancel(app, alarm.id)
                WidgetAndOngoing.update(app)
            }, { refresh() })
        }
    }

    /** Registra una o varias tomas como tomadas ahora, con opción de deshacer durante 5 segundos. */
    private fun quickMark(doses: List<ExpectedDose>, isGroup: Boolean) {
        if (doses.isEmpty()) return
        val app = applicationContext
        DbIo.run({
            val now = System.currentTimeMillis()
            val entries = ArrayList<UndoEntry>()
            for (d in doses) {
                val prev = Db.getLog(d.alarmId, d.scheduledAt)
                Db.logDose(d.alarmId, d.treatmentId, d.medName, d.doseLabel, d.scheduledAt, "taken", now)
                AlarmScheduler.cancelFollowups(app, d.alarmId)
                Notifications.cancel(app, d.alarmId)
                entries.add(UndoEntry(d.alarmId, d.treatmentId, d.medName, d.doseLabel, d.scheduledAt, prev))
            }
            for (alarmId in doses.map { it.alarmId }.distinct()) {
                val updated = Db.getAlarm(alarmId)
                if (updated != null && updated.enabled) AlarmScheduler.scheduleNext(app, updated)
            }
            Notifications.cancelGroup(app, doses.first().scheduledAt)
            InventoryAlerts.checkAndNotify(app)
            WidgetAndOngoing.update(app)
            Backup.autoBackup(app, force = true)
            entries
        }, { entries ->
            showUndo(if (isGroup || entries.size > 1) "${entries.size} tomas registradas" else "Tomada registrada", entries)
            refresh()
            if (currentTab == 2) analytics?.refresh()
        })
    }

    private fun showUndo(message: String, entries: List<UndoEntry>) {
        undoEntries = entries
        b.undoBar.text = "$message · DESHACER"
        b.undoBar.visibility = View.VISIBLE
        handler.removeCallbacks(hideUndo)
        handler.postDelayed(hideUndo, 5000)
    }

    private fun undoLast() {
        val entries = undoEntries
        if (entries.isEmpty()) { b.undoBar.visibility = View.GONE; return }
        undoEntries = emptyList()
        handler.removeCallbacks(hideUndo)
        b.undoBar.visibility = View.GONE
        val app = applicationContext
        DbIo.run({
            for (e in entries) {
                val prev = e.prev
                if (prev == null) Db.deleteLog(e.alarmId, e.scheduledAt)
                else Db.logDose(prev.alarmId, prev.treatmentId, prev.medName, prev.doseLabel, prev.scheduledAt, prev.action, prev.actedAt, prev.reason, prev.byWhom, prev.note, prev.site)
                val a = Db.getAlarm(e.alarmId)
                if (a != null && a.enabled) AlarmScheduler.scheduleNext(app, a)
            }
            WidgetAndOngoing.update(app)
        }, {
            Ui.toast(this, "Registro deshecho")
            refresh()
            if (currentTab == 2) analytics?.refresh()
        })
    }

    private fun undoDose(dose: ExpectedDose) {
        val app = applicationContext
        DbIo.run({
            Db.deleteLog(dose.alarmId, dose.scheduledAt)
            val a = Db.getAlarm(dose.alarmId)
            if (a != null && a.enabled) AlarmScheduler.scheduleNext(app, a)
            WidgetAndOngoing.update(app)
        }, {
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