package com.quicksigma.medicalclock.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.InventoryAlerts
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.PlanStep
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.ScheduleType
import com.quicksigma.medicalclock.data.TimeSlot
import com.quicksigma.medicalclock.databinding.ActivityAlarmEditBinding
import com.quicksigma.medicalclock.widget.WidgetAndOngoing
import java.util.Calendar

class AlarmEditActivity : AppCompatActivity() {
    private lateinit var b: ActivityAlarmEditBinding
    private var alarmId = 0L
    private var treatmentId = 0L
    private var existing: Alarm? = null

    private var scheduleType = ScheduleType.INTERVAL
    private var form = MedForm.COMPRIMIDO
    private var everyHours = 8
    private var startMin = 8 * 60
    private var everyDays = 7
    private var startMinDays = 8 * 60
    private var planHours = 8
    private var planStart = 8 * 60
    private var planByDoses = false
    private val times = ArrayList<TimeSlot>()
    private val steps = ArrayList<PlanStep>()
    private var weekdaysMask = 127
    private var windowEnabled = false
    private var windowStart = 9 * 60
    private var windowEnd = 21 * 60
    private var floating = false
    private var cycleOn = 0
    private var cycleOff = 0
    private var doseUnits = 1.0
    private var startDate: Long? = null
    private var endDate: Long? = null
    private var advancedOpen = false

    private var secInterval: LinearLayout? = null
    private var secTimes: LinearLayout? = null
    private var secDays: LinearLayout? = null
    private var secPlan: LinearLayout? = null
    private var containerTimes: LinearLayout? = null
    private var containerSteps: LinearLayout? = null
    private var containerPlanMode: LinearLayout? = null
    private var etHours: EditText? = null
    private var tvStartInt: TextView? = null
    private var etEveryDays: EditText? = null
    private var tvStartDays: TextView? = null
    private var etPlanHours: EditText? = null
    private var tvPlanStart: TextView? = null
    private var containerWeekdays: LinearLayout? = null
    private var tvWinStart: TextView? = null
    private var tvWinEnd: TextView? = null
    private var rowWindowTimes: LinearLayout? = null

    private data class TimeRowView(val tv: TextView, val etLabel: EditText, val etDose: EditText)
    private data class PlanRowView(val etDose: EditText, val etCount: EditText)
    private val timeViews = ArrayList<TimeRowView>()
    private val planViews = ArrayList<PlanRowView>()

    private val isStandalone get() = treatmentId <= 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityAlarmEditBinding.inflate(layoutInflater)
        setContentView(b.root)
        alarmId = intent.getLongExtra("alarm_id", 0L)
        treatmentId = intent.getLongExtra("treatment_id", 0L)

        b.btnBack.setOnClickListener { finish() }
        b.tvForm.setOnClickListener { pickForm() }
        b.tvAdvanced.setOnClickListener { advancedOpen = !advancedOpen; applyAdvancedVisibility() }
        b.btnSave.setOnClickListener { save() }
        b.btnInventory.setOnClickListener {
            if (alarmId > 0) {
                startActivity(android.content.Intent(this, InventoryActivity::class.java)
                    .putExtra("owner_type", "alarm").putExtra("owner_id", alarmId))
            }
        }

        b.tvStartDate.setOnClickListener { pickDate(startDate ?: Schedule.startOfDay(System.currentTimeMillis())) { startDate = it; renderDates() } }
        b.tvEndDate.setOnClickListener {
            val init = endDate ?: Schedule.startOfDay(System.currentTimeMillis())
            pickDate(init) { endDate = Schedule.nextDayStart(it) - 1L; renderDates() }
        }
        b.tvClearStartDate.setOnClickListener { startDate = null; renderDates() }
        b.tvClearEndDate.setOnClickListener { endDate = null; renderDates() }

        // Estado inicial para una alarma nueva
        everyHours = if (treatmentId > 0) 8 else 24
        times.add(TimeSlot(8 * 60, "", ""))
        steps.add(PlanStep("", 7, 0))

        buildSections()
        buildAdvanced()
        b.tvMode.text = if (alarmId > 0) "EDITAR ALARMA" else "NUEVA ALARMA"
        b.tvTitle.text = if (alarmId > 0) "Editar alarma" else if (treatmentId > 0) "Nueva alarma del tratamiento" else "Nueva alarma individual"
        b.blockName.visibility = if (isStandalone) View.VISIBLE else View.GONE
        b.btnInventory.visibility = if (isStandalone && alarmId > 0) View.VISIBLE else View.GONE

        if (alarmId > 0) {
            DbIo.run({ Db.getAlarm(alarmId) }) { a ->
                if (a != null && !isFinishing) {
                    existing = a
                    treatmentId = a.treatmentId
                    applyAlarmToState(a)
                    b.blockName.visibility = View.GONE
                    b.btnInventory.visibility = if (a.treatmentId <= 0) View.VISIBLE else View.GONE
                    bindStateToViews()
                } else if (!isFinishing) finish()
            }
        } else {
            if (treatmentId > 0) {
                DbIo.run({ Db.getTreatment(treatmentId)?.form ?: MedForm.COMPRIMIDO }) { f ->
                    if (!isFinishing) { form = f; b.tvForm.text = MedForm.label(form); if (b.etDose.text.isNullOrBlank()) b.etDose.setText(MedForm.defaultDose(form)) }
                }
            }
            bindStateToViews()
        }
    }

    private fun applyAlarmToState(a: Alarm) {
        scheduleType = a.scheduleType.ifBlank { ScheduleType.INTERVAL }
        form = a.form.ifBlank { MedForm.COMPRIMIDO }
        everyHours = a.everyHours
        startMin = a.startMinute
        everyDays = if (a.everyDays > 0) a.everyDays else 7
        startMinDays = a.startMinute
        planHours = a.everyHours
        planStart = a.startMinute
        weekdaysMask = a.weekdaysMask
        windowEnabled = a.windowStart != null && a.windowEnd != null
        windowStart = a.windowStart ?: (9 * 60)
        windowEnd = a.windowEnd ?: (21 * 60)
        floating = a.floating
        cycleOn = a.cycleOn
        cycleOff = a.cycleOff
        doseUnits = a.doseUnits
        startDate = a.startDate
        endDate = a.endDate
        times.clear()
        val parsedTimes = Schedule.parseTimes(a.timesJson)
        if (parsedTimes.isNotEmpty()) times.addAll(parsedTimes) else times.add(TimeSlot(a.startMinute, "", ""))
        steps.clear()
        val parsedPlan = Schedule.parsePlan(a.planJson)
        if (parsedPlan.isNotEmpty()) {
            steps.addAll(parsedPlan)
            planByDoses = parsedPlan.any { it.doses > 0 }
        } else {
            steps.add(PlanStep(a.doseLabel, 7, 0))
        }
    }

    private fun bindStateToViews() {
        val a = existing
        b.etName.setText(a?.title ?: "")
        b.etDose.setText(a?.doseLabel ?: MedForm.defaultDose(form))
        b.tvForm.text = MedForm.label(form)
        etHours?.setText(everyHours.toString())
        tvStartInt?.text = Adherence.formatMinute(startMin)
        etEveryDays?.setText(everyDays.toString())
        tvStartDays?.text = Adherence.formatMinute(startMinDays)
        etPlanHours?.setText(planHours.toString())
        tvPlanStart?.text = Adherence.formatMinute(planStart)
        b.etCycleOn.setText(cycleOn.toString())
        b.etCycleOff.setText(cycleOff.toString())
        b.etDoseUnits.setText(if (doseUnits == Math.floor(doseUnits)) doseUnits.toLong().toString() else doseUnits.toString().replace('.', ','))
        renderDates()
        renderFreqChips()
        applyFreq()
        renderTimes()
        renderSteps()
        renderPlanMode()
        renderWeekdays()
        applyAdvancedVisibility()
        applyWindowVisibility()
    }

    // ---------------- frecuencia ----------------
    private fun renderFreqChips() {
        b.containerFreq.removeAllViews()
        val opts = listOf(
            ScheduleType.INTERVAL to "Cada N h",
            ScheduleType.TIMES to "Horas fijas",
            ScheduleType.DAYS to "Cada N días",
            ScheduleType.PLAN to "Por pasos",
        )
        for ((value, label) in opts) {
            val tv = TextView(this).apply {
                text = label
                textSize = 9.5f
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                setPadding(Ui.dp(this@AlarmEditActivity, 2), Ui.dp(this@AlarmEditActivity, 10), Ui.dp(this@AlarmEditActivity, 2), Ui.dp(this@AlarmEditActivity, 10))
                setBackgroundResource(if (value == scheduleType) R.drawable.bg_chip_cyan else R.drawable.bg_card_soft)
                setTextColor(ContextCompat.getColor(this@AlarmEditActivity, if (value == scheduleType) R.color.cyan else R.color.mist))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(this@AlarmEditActivity, 4) }
                isClickable = true; isFocusable = true
                setOnClickListener {
                    syncAll()
                    scheduleType = value
                    renderFreqChips(); applyFreq()
                }
            }
            b.containerFreq.addView(tv)
        }
    }

    private fun applyFreq() {
        secInterval?.visibility = if (scheduleType == ScheduleType.INTERVAL) View.VISIBLE else View.GONE
        secTimes?.visibility = if (scheduleType == ScheduleType.TIMES) View.VISIBLE else View.GONE
        secDays?.visibility = if (scheduleType == ScheduleType.DAYS) View.VISIBLE else View.GONE
        secPlan?.visibility = if (scheduleType == ScheduleType.PLAN) View.VISIBLE else View.GONE
        b.rowFloating.visibility = if (scheduleType == ScheduleType.INTERVAL) View.VISIBLE else View.GONE
        b.rowWindowSwitch.visibility = if (scheduleType == ScheduleType.INTERVAL) View.VISIBLE else View.GONE
        b.tvHint.text = when (scheduleType) {
            ScheduleType.TIMES -> "Puedes agregar varios horarios al día; cada uno con etiqueta y dosis opcional."
            ScheduleType.DAYS -> "Cada cuántos días a una hora fija. 7 = semanal, 14 = cada 2 semanas."
            ScheduleType.PLAN -> "Pasos de dosis según lo indicado por tu profesional (escalada, descenso o titulación). La app no sugiere dosis."
            else -> "Se repite cada N horas desde la primera toma (1 a 72 h)."
        }
    }

    // ---------------- secciones dinámicas ----------------
    private fun buildSections() {
        val ctx = this
        // Intervalo
        secInterval = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT) }
        etHours = Kit.input(ctx, "8", InputType.TYPE_CLASS_NUMBER, everyHours.toString()).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 6) } }
        val tvInt = Kit.timeButton(ctx, Adherence.formatMinute(startMin)).also { tvStartInt = it }
        tvInt.setOnClickListener { pickTime(startMin) { startMin = it; tvInt.text = Adherence.formatMinute(it) } }
        secInterval!!.addView(Kit.rowInputs(ctx, "CADA CUÁNTAS HORAS", etHours!!, "PRIMERA TOMA", tvInt))
        b.containerSchedule.addView(secInterval)

        // Horas fijas
        secTimes = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secTimes!!.addView(Kit.label(ctx, "HORARIOS DEL DÍA").apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 12) } })
        containerTimes = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secTimes!!.addView(containerTimes)
        val addTime = Kit.link(ctx, "＋ AGREGAR HORARIO", R.color.cyan) {
            syncTimes()
            times.add(TimeSlot(if (times.isEmpty()) 8 * 60 else (times.last().minute + 8 * 60) % 1440, "", ""))
            renderTimes()
        }
        addTime.setPadding(0, Ui.dp(ctx, 10), 0, Ui.dp(ctx, 4))
        secTimes!!.addView(addTime)
        b.containerSchedule.addView(secTimes)

        // Cada N días
        secDays = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        etEveryDays = Kit.input(ctx, "7", InputType.TYPE_CLASS_NUMBER, everyDays.toString())
        val tvDays = Kit.timeButton(ctx, Adherence.formatMinute(startMinDays)).also { tvStartDays = it }
        tvDays.setOnClickListener { pickTime(startMinDays) { startMinDays = it; tvDays.text = Adherence.formatMinute(it) } }
        secDays!!.addView(Kit.rowInputs(ctx, "CADA CUÁNTOS DÍAS", etEveryDays!!, "HORA DE LA TOMA", tvDays))
        b.containerSchedule.addView(secDays)

        // Plan por pasos
        secPlan = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secPlan!!.addView(Kit.label(ctx, "TIPO DE PASO").apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 12) } })
        containerPlanMode = LinearLayout(ctx)
        secPlan!!.addView(containerPlanMode)
        secPlan!!.addView(Kit.small(ctx, "Ejemplo: 40 mg durante 5 días → 20 mg durante 5 días. Ingresa solo la pauta indicada por tu profesional."))
        containerSteps = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        secPlan!!.addView(containerSteps)
        val addStep = Kit.link(ctx, "＋ AGREGAR PASO", R.color.cyan) {
            syncSteps()
            steps.add(PlanStep("", if (planByDoses) 0 else 5, if (planByDoses) 5 else 0))
            renderSteps()
        }
        addStep.setPadding(0, Ui.dp(ctx, 10), 0, Ui.dp(ctx, 4))
        secPlan!!.addView(addStep)
        etPlanHours = Kit.input(ctx, "8", InputType.TYPE_CLASS_NUMBER, planHours.toString())
        val tvPlan = Kit.timeButton(ctx, Adherence.formatMinute(planStart)).also { tvPlanStart = it }
        tvPlan.setOnClickListener { pickTime(planStart) { planStart = it; tvPlan.text = Adherence.formatMinute(it) } }
        secPlan!!.addView(Kit.rowInputs(ctx, "CADA CUÁNTAS HORAS", etPlanHours!!, "PRIMERA TOMA", tvPlan))
        b.containerSchedule.addView(secPlan)
    }

    private fun renderPlanMode() {
        containerPlanMode?.removeAllViews()
        val ctx = this
        containerPlanMode?.addView(Kit.chipsRow(ctx, listOf("days" to "Por días", "doses" to "Por dosis"), if (planByDoses) "doses" else "days") { v ->
            syncSteps()
            planByDoses = v == "doses"
            steps.replaceAll { s ->
                if (planByDoses) s.copy(days = 0, doses = if (s.doses > 0) s.doses else 5)
                else s.copy(doses = 0, days = if (s.days > 0) s.days else 5)
            }
            renderPlanMode(); renderSteps()
        } ?: return)
    }

    private fun renderTimes() {
        val ctx = this
        val container = containerTimes ?: return
        container.removeAllViews()
        timeViews.clear()
        for ((i, slot) in times.withIndex()) {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_soft)
                val p = Ui.dp(ctx, 10)
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = Ui.dp(ctx, 8) }
            }
            val row1 = Kit.hRow(ctx)
            val tv = Kit.timeButton(ctx, Adherence.formatMinute(slot.minute))
            tv.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            tv.setOnClickListener {
                pickTime(slot.minute) { m ->
                    syncTimes()
                    if (i < times.size) times[i] = times[i].copy(minute = m)
                    renderTimes()
                }
            }
            val del = Kit.link(ctx, "✕", R.color.pink) {
                syncTimes()
                if (i < times.size && times.size > 1) { times.removeAt(i); renderTimes() }
                else Ui.toast(ctx, "Debe quedar al menos un horario")
            }
            row1.addView(tv); row1.addView(del)
            card.addView(row1)
            val row2 = Kit.hRow(ctx, 6)
            val etLabel = Kit.input(ctx, "Etiqueta (Mañana)", text = slot.label).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { topMargin = 0 }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) { if (i < times.size) times[i] = times[i].copy(label = s?.toString()?.trim().orEmpty()) }
                })
            }
            val etDose = Kit.input(ctx, "Dosis (opcional)", text = slot.dose).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(ctx, 8); topMargin = 0 }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) { if (i < times.size) times[i] = times[i].copy(dose = s?.toString()?.trim().orEmpty()) }
                })
            }
            row2.addView(etLabel); row2.addView(etDose)
            card.addView(row2)
            container.addView(card)
            timeViews.add(TimeRowView(tv, etLabel, etDose))
        }
    }

    private fun syncTimes() {
        for (i in 0 until minOf(times.size, timeViews.size)) {
            val v = timeViews[i]
            times[i] = times[i].copy(label = v.etLabel.text?.toString()?.trim().orEmpty(), dose = v.etDose.text?.toString()?.trim().orEmpty())
        }
    }

    private fun renderSteps() {
        val ctx = this
        val container = containerSteps ?: return
        container.removeAllViews()
        planViews.clear()
        for ((i, step) in steps.withIndex()) {
            val row = Kit.hRow(ctx, 8)
            val etDose = Kit.input(ctx, "Dosis (ej. 40 mg)", text = step.dose).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.6f).apply { topMargin = 0 }
            }
            val count = if (planByDoses) step.doses else step.days
            val etCount = Kit.input(ctx, if (planByDoses) "Nº dosis" else "Días", InputType.TYPE_CLASS_NUMBER, count.toString()).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(ctx, 8); topMargin = 0 }
            }
            val del = Kit.link(ctx, "✕", R.color.pink) {
                syncSteps()
                if (i < steps.size && steps.size > 1) { steps.removeAt(i); renderSteps() }
                else Ui.toast(ctx, "Debe quedar al menos un paso")
            }
            row.addView(etDose); row.addView(etCount); row.addView(del)
            container.addView(row)
            planViews.add(PlanRowView(etDose, etCount))
        }
    }

    private fun syncSteps() {
        for (i in 0 until minOf(steps.size, planViews.size)) {
            val v = planViews[i]
            val dose = v.etDose.text?.toString()?.trim().orEmpty()
            val n = v.etCount.text?.toString()?.toIntOrNull() ?: 0
            steps[i] = if (planByDoses) PlanStep(dose, 0, n) else PlanStep(dose, n, 0)
        }
    }

    // ---------------- avanzadas ----------------
    private fun buildAdvanced() {
        val ctx = this
        // Días de la semana
        containerWeekdays?.let { } // reference from binding? no id container in xml uses containerWeekdays id
        val daysRow = b.containerWeekdays
        containerWeekdays = daysRow
        renderWeekdaysInto()

        // Ventana diaria
        b.rowWindowSwitch.removeAllViews()
        b.rowWindowSwitch.addView(Kit.switchRow(ctx, "Ventana diaria", "Solo dentro de un horario (p. ej. 09:00–21:00).", windowEnabled) {
            windowEnabled = it
            applyWindowVisibility()
        })
        val rowTimes = Kit.hRow(ctx, 6).apply { visibility = View.GONE }
        rowWindowTimes = rowTimes
        tvWinStart = Kit.timeButton(ctx, Adherence.formatMinute(windowStart)).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { pickTime(windowStart) { windowStart = it; tvWinStart?.text = Adherence.formatMinute(it) } }
        }
        tvWinEnd = Kit.timeButton(ctx, Adherence.formatMinute(windowEnd)).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(ctx, 8) }
            setOnClickListener { pickTime(windowEnd) { windowEnd = it; tvWinEnd?.text = Adherence.formatMinute(it) } }
        }
        rowTimes.addView(tvWinStart); rowTimes.addView(tvWinEnd)
        b.rowWindowSwitch.addView(rowTimes)

        // Flotante
        b.rowFloating.removeAllViews()
        b.rowFloating.addView(Kit.switchRow(ctx, "Intervalo desde la última toma", "La siguiente dosis se cuenta desde la toma confirmada (si no, desde la hora fija).", floating) { floating = it })
    }

    private fun renderWeekdays() {
        renderWeekdaysInto()
    }

    private fun renderWeekdaysInto() {
        val row = containerWeekdays ?: return
        row.removeAllViews()
        val names = listOf("L", "M", "X", "J", "V", "S", "D")
        for (i in 0..6) {
            val sel = (weekdaysMask and (1 shl i)) != 0
            val tv = TextView(this).apply {
                text = names[i]
                textSize = 12f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, Ui.dp(this@AlarmEditActivity, 9), 0, Ui.dp(this@AlarmEditActivity, 9))
                setBackgroundResource(if (sel) R.drawable.bg_chip_cyan else R.drawable.bg_card_soft)
                setTextColor(ContextCompat.getColor(this@AlarmEditActivity, if (sel) R.color.cyan else R.color.mist))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(this@AlarmEditActivity, 4) }
                isClickable = true; isFocusable = true
                setOnClickListener {
                    weekdaysMask = weekdaysMask xor (1 shl i)
                    renderWeekdaysInto()
                }
            }
            row.addView(tv)
        }
        b.tvWeekdayHint.text = Schedule.weekdayLabels(weekdaysMask)
    }

    private fun applyWindowVisibility() {
        rowWindowTimes?.visibility = if (windowEnabled) View.VISIBLE else View.GONE
    }

    private fun applyAdvancedVisibility() {
        b.containerAdvanced.visibility = if (advancedOpen) View.VISIBLE else View.GONE
        b.tvAdvanced.text = if (advancedOpen) "OPCIONES AVANZADAS ▴" else "OPCIONES AVANZADAS ▾"
    }

    private fun renderDates() {
        val df = java.text.SimpleDateFormat("d MMM yyyy", Ui.ES)
        b.tvStartDate.text = startDate?.let { "Inicio: " + df.format(java.util.Date(it)) } ?: "Hoy"
        b.tvClearStartDate.visibility = if (startDate != null) View.VISIBLE else View.GONE
        b.tvEndDate.text = endDate?.let { "Hasta: " + df.format(java.util.Date(it)) } ?: "Sin fecha"
        b.tvClearEndDate.visibility = if (endDate != null) View.VISIBLE else View.GONE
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

    private fun pickTime(initialMin: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(this, { _, h, m -> onPicked(h * 60 + m) }, initialMin / 60, initialMin % 60, true).show()
    }

    private fun pickDate(initial: Long, onPicked: (Long) -> Unit) {
        val c = Calendar.getInstance(); c.timeInMillis = initial
        DatePickerDialog(this, { _, y, m, d ->
            val cal = Calendar.getInstance()
            cal.set(y, m, d, 0, 0, 0); cal.set(Calendar.MILLISECOND, 0)
            onPicked(cal.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun parseDouble(s: String?): Double? = s?.trim()?.replace(',', '.')?.toDoubleOrNull()

    private fun syncAll() {
        etHours?.text?.toString()?.toIntOrNull()?.let { if (it in 1..72) everyHours = it }
        etEveryDays?.text?.toString()?.toIntOrNull()?.let { if (it in 1..365) everyDays = it }
        etPlanHours?.text?.toString()?.toIntOrNull()?.let { if (it in 1..72) planHours = it }
        b.etCycleOn.text?.toString()?.toIntOrNull()?.let { if (it in 0..180) cycleOn = it }
        b.etCycleOff.text?.toString()?.toIntOrNull()?.let { if (it in 0..180) cycleOff = it }
        parseDouble(b.etDoseUnits.text?.toString())?.let { if (it > 0.0 && it <= 500.0) doseUnits = it }
        if (scheduleType == ScheduleType.TIMES) syncTimes()
        if (scheduleType == ScheduleType.PLAN) syncSteps()
    }

    private fun save() {
        syncAll()
        val name = b.etName.text?.toString()?.trim().orEmpty()
        val dose = b.etDose.text?.toString()?.trim().orEmpty()
        if (isStandalone && name.isEmpty()) { Ui.toast(this, "Escribe un nombre (ej. Vitamina D)"); return }
        if (dose.isEmpty()) { Ui.toast(this, "Escribe la dosis (ej. 1 comprimido)"); return }
        if (weekdaysMask and 127 == 0) { Ui.toast(this, "Elige al menos un día de la semana"); return }
        if ((cycleOn > 0) != (cycleOff > 0)) { Ui.toast(this, "Completa el ciclo (activos y pausa) o déjalo en 0/0"); return }
        if (startDate != null && endDate != null && endDate!! <= startDate!!) { Ui.toast(this, "La fecha de término debe ser posterior al inicio"); return }
        if (doseUnits <= 0.0 || doseUnits > 500.0) { Ui.toast(this, "Unidades por dosis inválido"); return }

        var hours = everyHours
        var startMinute = startMin
        var days = 0
        var timesJson = ""
        var planJson = ""
        when (scheduleType) {
            ScheduleType.TIMES -> {
                syncTimes()
                if (times.isEmpty()) { Ui.toast(this, "Agrega al menos un horario"); return }
                times.sortBy { it.minute }
                timesJson = Schedule.encodeTimes(times)
                startMinute = times.first().minute
                hours = 24
            }
            ScheduleType.DAYS -> {
                val d = etEveryDays?.text?.toString()?.toIntOrNull()
                if (d == null || d !in 1..365) { Ui.toast(this, "Indica cada cuántos días (1 a 365)"); return }
                days = d
                startMinute = startMinDays
                hours = 24
            }
            ScheduleType.PLAN -> {
                syncSteps()
                val clean = steps.filter { it.dose.isNotBlank() }
                if (clean.isEmpty()) { Ui.toast(this, "Agrega al menos un paso con dosis"); return }
                if (clean.any { if (planByDoses) it.doses !in 1..200 else it.days !in 1..365 }) {
                    Ui.toast(this, if (planByDoses) "Cada paso necesita un número de dosis (1 a 200)" else "Cada paso necesita días (1 a 365)")
                    return
                }
                val ph = etPlanHours?.text?.toString()?.toIntOrNull()
                if (ph == null || ph !in 1..72) { Ui.toast(this, "Indica cada cuántas horas (1 a 72)"); return }
                steps.clear()
                steps.addAll(clean.map { if (planByDoses) PlanStep(it.dose, 0, it.doses) else PlanStep(it.dose, it.days, 0) })
                planJson = Schedule.encodePlan(steps)
                days = 0
                hours = ph
                startMinute = planStart
            }
            else -> {
                val h = etHours?.text?.toString()?.toIntOrNull()
                if (h == null || h !in 1..72) { Ui.toast(this, "Indica cada cuántas horas (1 a 72)"); return }
                hours = h
                startMinute = startMin
            }
        }

        val base = existing ?: Alarm(
            id = 0L, treatmentId = if (isStandalone) 0L else treatmentId, title = "", doseLabel = "",
            everyHours = hours, startMinute = startMinute, enabled = true,
            createdAt = System.currentTimeMillis(), endedAt = null,
        )
        val saved = base.copy(
            title = if (isStandalone) name else "",
            doseLabel = dose,
            everyHours = hours,
            startMinute = startMinute,
            scheduleType = scheduleType,
            timesJson = timesJson,
            weekdaysMask = weekdaysMask and 127,
            cycleOn = cycleOn,
            cycleOff = cycleOff,
            cycleStart = if (cycleOn > 0 && cycleOff > 0) (startDate ?: Schedule.startOfDay(System.currentTimeMillis())) else null,
            windowStart = if (scheduleType == ScheduleType.INTERVAL && windowEnabled) windowStart else null,
            windowEnd = if (scheduleType == ScheduleType.INTERVAL && windowEnabled) windowEnd else null,
            floating = scheduleType == ScheduleType.INTERVAL && floating,
            everyDays = if (scheduleType == ScheduleType.DAYS) days else 0,
            planJson = planJson,
            startDate = startDate,
            endDate = endDate,
            doseUnits = doseUnits,
            form = form,
        )
        val app = applicationContext
        b.btnSave.isEnabled = false
        DbIo.run({
            val id = if (existing == null) {
                Db.insertAlarm(saved)
            } else {
                Db.updateAlarm(saved)
                saved.id
            }
            AlarmScheduler.cancel(app, id)
            val current = Db.getAlarm(id)
            if (current != null && current.enabled && current.endedAt == null) AlarmScheduler.scheduleNext(app, current)
            InventoryAlerts.checkAndNotify(app)
            WidgetAndOngoing.update(app)
            Backup.autoBackup(app, force = true)
            id
        }, {
            Ui.toast(this, "Alarma guardada")
            finish()
        })
    }
}