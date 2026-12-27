package com.quicksigma.medicalclock.ui

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.Fragment
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Achievement
import com.quicksigma.medicalclock.data.ActiveAlarm
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.DayInfo
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.ExpectedDose
import com.quicksigma.medicalclock.data.Gamification
import com.quicksigma.medicalclock.data.PeriodStats
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.SkipReasonCount
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.data.Treatment
import com.quicksigma.medicalclock.data.TreatmentStats
import com.quicksigma.medicalclock.databinding.FragmentAnalyticsBinding
import java.util.Calendar

class AnalyticsFragment : Fragment() {
    private var _b: FragmentAnalyticsBinding? = null
    private val b: FragmentAnalyticsBinding get() = _b!!

    private data class MedStats(val t: Treatment, val alarms: List<Alarm>, val logs: List<DoseLog>, val stats: TreatmentStats, val active: Boolean)
    private data class AnalyticsData(
        val meds: List<MedStats>,
        val total: PeriodStats,
        val last7: PeriodStats,
        val last30: PeriodStats,
        val streak: Int,
        val lastTaken: Long?,
        val seals: List<Achievement>,
        val skipReasons: Map<Int, List<SkipReasonCount>>,
    )

    private var data: AnalyticsData? = null
    private var selectedId = -1L
    private var calYear = 0
    private var calMonth = 0
    private var selectedDayKey: Int? = null
    private var skipScope = 0 // 0 = Total, 1 = 30 días, 2 = 7 días

    private val cCyan by lazy { ContextCompat.getColor(requireContext(), R.color.cyan) }
    private val cIce by lazy { ContextCompat.getColor(requireContext(), R.color.ice) }
    private val cMint by lazy { ContextCompat.getColor(requireContext(), R.color.mint) }
    private val cPink by lazy { ContextCompat.getColor(requireContext(), R.color.pink) }
    private val cAmber by lazy { ContextCompat.getColor(requireContext(), R.color.amber) }
    private val cFaint by lazy { ContextCompat.getColor(requireContext(), R.color.faint) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _b = FragmentAnalyticsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val c = Calendar.getInstance()
        calYear = c.get(Calendar.YEAR)
        calMonth = c.get(Calendar.MONTH)
        b.btnPrevMonth.setOnClickListener { shiftMonth(-1) }
        b.btnNextMonth.setOnClickListener { shiftMonth(1) }
        b.btnDoctorSummary.setOnClickListener { startActivity(Intent(requireContext(), DoctorSummaryActivity::class.java)) }
        buildLegend()
    }

    override fun onResume() {
        super.onResume()
        if (_b != null) refresh()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    fun refresh() {
        val ctx = context?.applicationContext ?: return
        DbIo.run({
            val now = System.currentTimeMillis()
            val algos = Db.allAlarms()
            val logs = Db.allLogs()
            val idx = Adherence.indexLogs(logs)
            val meds = ArrayList<MedStats>()
            for (t in Db.allTreatments()) {
                if (t.type != com.quicksigma.medicalclock.data.TreatType.MEDICAMENTO) continue
                val alarms = Db.listAlarms(t.id, includeEnded = true)
                if (alarms.isEmpty()) continue
                val tlogs = Db.logsForTreatment(t.id)
                val st = Adherence.treatmentStats(alarms, tlogs, now, Prefs.missedAfterMin, Prefs.lateAfterMin)
                val active = alarms.any { it.endedAt == null && it.enabled }
                meds.add(MedStats(t, alarms, tlogs, st, active))
            }
            val treatmentAlarms = algos.filter { it.treatmentId > 0 }
            val total = Adherence.periodStats(treatmentAlarms, idx, 0L, now, now, Prefs.missedAfterMin, Prefs.lateAfterMin)
            val l7 = Adherence.periodStats(treatmentAlarms, idx, now - 7 * Adherence.DAY_MS, now, now, Prefs.missedAfterMin, Prefs.lateAfterMin)
            val l30 = Adherence.periodStats(treatmentAlarms, idx, now - 30 * Adherence.DAY_MS, now, now, Prefs.missedAfterMin, Prefs.lateAfterMin)
            val activeTreatmentAlarms = Db.activeAlarms().filter { it.treatmentId > 0 }
            val streak = Adherence.streak(activeTreatmentAlarms, idx, now, Prefs.missedAfterMin)
            val lastTaken = logs.filter { it.action == "taken" && it.treatmentId > 0 }.maxOfOrNull { it.actedAt }
            val skipReasons = mapOf(
                0 to Adherence.skipReasonCounts(treatmentAlarms, idx, 0L, now, now),
                1 to Adherence.skipReasonCounts(treatmentAlarms, idx, now - 30 * Adherence.DAY_MS, now, now),
                2 to Adherence.skipReasonCounts(treatmentAlarms, idx, now - 7 * Adherence.DAY_MS, now, now),
            )
            AnalyticsData(meds, total, l7, l30, streak, lastTaken, Gamification.achievements(now), skipReasons)
        }) { d ->
            if (_b == null || !isAdded) return@run
            data = d
            if (meds(d).none { it.t.id == selectedId }) {
                selectedId = meds(d).firstOrNull()?.t?.id ?: -1L
                selectedDayKey = null
            }
            render(d)
        }
    }

    private fun meds(d: AnalyticsData) = d.meds

    private fun pctText(p: PeriodStats): String = (p.pct?.let { "$it %" } ?: "—") + " (${p.taken}/${p.expected})"

    private fun render(d: AnalyticsData) {
        val now = System.currentTimeMillis()
        // ---------- global ----------
        b.tvGlobalPct.text = d.total.pct?.let { "$it%" } ?: "—"
        b.barGlobal.setProgress((d.total.pct ?: 0) / 100f)
        b.tvGlobal7.text = "7 días: ${pctText(d.last7)}"
        b.tvGlobal30.text = "30 días: ${pctText(d.last30)}"
        b.tvGlobalCounts.text = "${d.total.taken} tomadas · ${d.total.skipped} ${if (d.total.skipped == 1) "saltada" else "saltadas"} · ${d.total.missed} sin registro"
        val hideGam = Prefs.hideGamification
        b.tvGlobalStreak.visibility = if (hideGam) View.GONE else View.VISIBLE
        b.tvGlobalStreak.text = "Racha actual: ${d.streak} ${if (d.streak == 1) "día" else "días"}"
        b.tvGlobalLast.text = "Última toma: " + (d.lastTaken?.let { Adherence.formatDayMs(it, now) + " " + Adherence.formatTime(it) } ?: "—")

        // ---------- motivos de salto ----------
        renderSkipReasons(d)

        // ---------- por tratamiento ----------
        b.tvMedsCount.text = d.meds.size.toString()
        b.tvNoStats.visibility = if (d.meds.isEmpty()) View.VISIBLE else View.GONE
        b.containerMedStats.removeAllViews()
        val medium = ResourcesCompat.getFont(requireContext(), R.font.cormorant_medium)
        for (m in d.meds) {
            val card = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_soft)
                val p = Ui.dp(requireContext(), 14)
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = Ui.dp(requireContext(), 10)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    startActivity(Intent(requireContext(), TreatmentDetailActivity::class.java).putExtra("treatment_id", m.t.id))
                }
            }
            val header = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val title = TextView(requireContext()).apply {
                text = m.t.title.ifBlank { "Medicamento" }
                typeface = medium
                textSize = 20f
                setTextColor(cIce)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val chip = TextView(requireContext()).apply {
                textSize = 11f
                includeFontPadding = false
                setPadding(Ui.dp(requireContext(), 10), Ui.dp(requireContext(), 5), Ui.dp(requireContext(), 10), Ui.dp(requireContext(), 5))
            }
            val pct = m.stats.total.pct
            when {
                pct == null -> Ui.chip(chip, "SIN TOMAS", R.drawable.bg_chip_neutral, R.color.faint)
                pct >= 90 -> Ui.chip(chip, "$pct %", R.drawable.bg_chip_green, R.color.mint)
                pct >= 70 -> Ui.chip(chip, "$pct %", R.drawable.bg_chip_amber, R.color.amber)
                else -> Ui.chip(chip, "$pct %", R.drawable.bg_chip_pink, R.color.pink)
            }
            header.addView(title); header.addView(chip)
            card.addView(header)
            val bar = BarView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 8)).apply {
                    topMargin = Ui.dp(requireContext(), 10)
                }
            }
            bar.setProgress((pct ?: 0) / 100f)
            card.addView(bar)
            val t = m.stats.total
            card.addView(smallMono("${t.taken} tomadas · ${t.skipped} ${if (t.skipped == 1) "saltada" else "saltadas"} · ${t.missed} sin registro", 6))
            card.addView(smallMono("7 días: ${pctText(m.stats.last7)} · 30 días: ${pctText(m.stats.last30)}", 4))
            val last = m.stats.lastTaken?.let { Adherence.formatDayMs(it, now) + " " + Adherence.formatTime(it) } ?: "—"
            card.addView(smallMono(if (Prefs.hideGamification) "Última toma: $last" else "Racha: ${m.stats.streak} ${if (m.stats.streak == 1) "día" else "días"} · Última toma: $last", 4))
            b.containerMedStats.addView(card)
        }

        // ---------- calendario ----------
        renderChips(d)
        val sel = d.meds.firstOrNull { it.t.id == selectedId }
        if (sel == null) {
            b.tvNoCalendar.visibility = View.VISIBLE
            b.calBody.visibility = View.GONE
            b.chipRow.visibility = View.GONE
        } else {
            b.tvNoCalendar.visibility = View.GONE
            b.calBody.visibility = View.VISIBLE
            b.chipRow.visibility = View.VISIBLE
            renderCalendar(sel)
        }

        // ---------- sellos ----------
        b.sealsHeader.visibility = if (hideGam) View.GONE else View.VISIBLE
        b.sealsScroll.visibility = if (hideGam) View.GONE else View.VISIBLE
        b.tvSealsCount.text = "${d.seals.count { it.unlocked }} / ${d.seals.size}"
        if (!hideGam) renderSeals(d.seals)
    }

    private fun renderSkipReasons(d: AnalyticsData) {
        val ctx = requireContext()
        val scopes = listOf("Total", "30 días", "7 días")
        b.chipSkipScope.removeAllViews()
        val monoMedium = ResourcesCompat.getFont(ctx, R.font.mono_medium)
        for ((i, label) in scopes.withIndex()) {
            val sel = skipScope == i
            val chip = TextView(ctx).apply {
                text = label
                textSize = 11f
                typeface = monoMedium
                includeFontPadding = false
                setPadding(Ui.dp(ctx, 10), Ui.dp(ctx, 5), Ui.dp(ctx, 10), Ui.dp(ctx, 5))
                setBackgroundResource(if (sel) R.drawable.bg_chip_cyan else R.drawable.bg_card_soft)
                setTextColor(if (sel) cCyan else cFaint)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { marginEnd = Ui.dp(ctx, 6) }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    skipScope = i
                    renderSkipReasons(d)
                }
            }
            b.chipSkipScope.addView(chip)
        }

        val list = d.skipReasons[skipScope].orEmpty()
        val total = list.sumOf { it.count }
        b.containerSkipReasons.removeAllViews()
        b.tvSkipReasonsEmpty.visibility = if (total == 0) View.VISIBLE else View.GONE
        b.tvSkipReasonsSummary.visibility = if (total == 0) View.GONE else View.VISIBLE
        if (total == 0) return

        val justified = list.filter { it.justified }.sumOf { it.count }
        b.tvSkipReasonsSummary.text = "Justificados: $justified · No justificados: ${total - justified}"
        val trackColor = ContextCompat.getColor(ctx, R.color.surface)
        for (item in list) {
            val pct = (item.count * 100) / total
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = Ui.dp(ctx, 9) }
            }
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val name = TextView(ctx).apply {
                text = SkipReasons.label(item.reason).ifBlank { "Sin motivo" }
                textSize = 13.5f
                setTextColor(cIce)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val value = TextView(ctx).apply {
                text = "${item.count} · $pct %"
                textSize = 11f
                typeface = monoMedium
                setTextColor(if (item.justified) cMint else cPink)
            }
            head.addView(name)
            head.addView(value)

            val barColor = if (item.justified) cMint else cPink
            val track = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    Ui.dp(ctx, 6),
                ).apply { topMargin = Ui.dp(ctx, 4) }
            }
            track.addView(View(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, item.count.toFloat())
                background = Ui.roundRect(ctx, barColor, null, 3f, 0f)
            })
            val rest = total - item.count
            if (rest > 0) {
                track.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, rest.toFloat())
                    background = Ui.roundRect(ctx, trackColor, null, 3f, 0f)
                })
            }
            row.addView(head)
            row.addView(track)
            b.containerSkipReasons.addView(row)
        }
    }

    private fun smallMono(text: String, topMarginDp: Int): TextView = TextView(requireContext()).apply {
        this.text = text
        textSize = 11.5f
        setTextColor(cFaint)
        setPadding(0, Ui.dp(requireContext(), topMarginDp), 0, 0)
    }

    private fun renderChips(d: AnalyticsData) {
        b.chipRow.removeAllViews()
        val medium = ResourcesCompat.getFont(requireContext(), R.font.mono_medium)
        for (m in d.meds) {
            val sel = m.t.id == selectedId
            val chip = TextView(requireContext()).apply {
                text = m.t.title.ifBlank { "Medicamento" }
                textSize = 11.5f
                typeface = medium
                includeFontPadding = false
                setPadding(Ui.dp(requireContext(), 12), Ui.dp(requireContext(), 8), Ui.dp(requireContext(), 12), Ui.dp(requireContext(), 8))
                setBackgroundResource(if (sel) R.drawable.bg_chip_cyan else R.drawable.bg_card_soft)
                setTextColor(if (sel) cCyan else ColorMist)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = Ui.dp(requireContext(), 6)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedId = m.t.id
                    selectedDayKey = null
                    renderChips(d)
                    renderCalendar(m)
                }
            }
            b.chipRow.addView(chip)
        }
    }

    private val ColorMist get() = ContextCompat.getColor(requireContext(), R.color.mist)

    private fun buildLegend() {
        b.legendRow.removeAllViews()
        val rows = listOf(
            listOf(cMint to "Tomada", cAmber to "Parcial", cPink to "Saltada / sin reg."),
            listOf(cCyan to "Programada", cFaint to "Sin dosis"),
        )
        for (rowItems in rows) {
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = if (b.legendRow.childCount > 0) Ui.dp(requireContext(), 6) else 0
                }
            }
            for ((color, label) in rowItems) {
                val cell = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val dot = View(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 7), Ui.dp(requireContext(), 7))
                    background = Ui.oval(requireContext(), color)
                }
                val tv = TextView(requireContext()).apply {
                    text = label
                    textSize = 10f
                    setTextColor(cFaint)
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = Ui.dp(requireContext(), 4)
                    }
                }
                cell.addView(dot); cell.addView(tv)
                row.addView(cell)
            }
            b.legendRow.addView(row)
        }
    }

    private fun shiftMonth(delta: Int) {
        calMonth += delta
        if (calMonth < 0) { calMonth = 11; calYear -= 1 }
        if (calMonth > 11) { calMonth = 0; calYear += 1 }
        selectedDayKey = null
        data?.let { d -> d.meds.firstOrNull { it.t.id == selectedId }?.let { renderCalendar(it) } }
    }

    private fun renderCalendar(med: MedStats) {
        val now = System.currentTimeMillis()
        b.tvMonth.text = Adherence.monthLabel(calYear, calMonth)
        val cells = Adherence.monthCells(calYear, calMonth, med.alarms, med.logs, now, Prefs.missedAfterMin)
        val grid = b.calendarGrid
        grid.removeAllViews()
        val todayKey = Adherence.dayKey(now)
        val cTaken = ContextCompat.getColor(requireContext(), R.color.cell_taken)
        val cPartial = ContextCompat.getColor(requireContext(), R.color.cell_partial)
        val cMissed = ContextCompat.getColor(requireContext(), R.color.cell_missed)
        val cUpcoming = ContextCompat.getColor(requireContext(), R.color.cell_upcoming)
        val cNone = ContextCompat.getColor(requireContext(), R.color.cell_none)
        val cStrokeNone = ContextCompat.getColor(requireContext(), R.color.cell_stroke_none)
        val cStrokeStrong = ContextCompat.getColor(requireContext(), R.color.stroke_strong)
        val cIce = ContextCompat.getColor(requireContext(), R.color.ice)

        for (cell in cells) {
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED, 1f), GridLayout.spec(GridLayout.UNDEFINED, 1f))
            lp.width = 0
            lp.height = Ui.dp(requireContext(), 42)
            val mg = Ui.dp(requireContext(), 2)
            lp.setMargins(mg, mg, mg, mg)
            val tv = TextView(requireContext()).apply { layoutParams = lp }
            tv.gravity = Gravity.CENTER
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            tv.includeFontPadding = false
            if (!cell.inMonth) {
                tv.text = ""
                grid.addView(tv)
                continue
            }
            tv.text = cell.day.toString()
            tv.typeface = ResourcesCompat.getFont(requireContext(), R.font.mono_medium)
            var fill = cNone
            var stroke = cStrokeNone
            var color = cFaint
            when (cell.state) {
                "taken" -> { fill = cTaken; stroke = cMint; color = cIce }
                "partial" -> { fill = cPartial; stroke = cAmber; color = cIce }
                "missed" -> { fill = cMissed; stroke = cPink; color = cIce }
                "upcoming" -> { fill = cUpcoming; stroke = cStrokeStrong; color = cCyan }
            }
            var strokeDp = 1
            if (cell.dayKey == todayKey) { stroke = cCyan; strokeDp = 2 }
            if (cell.dayKey == selectedDayKey) { stroke = cIce; strokeDp = 2; color = cIce }
            tv.background = Ui.roundRect(requireContext(), fill, stroke, 3f, strokeDp.toFloat())
            tv.setTextColor(color)
            tv.isClickable = true
            tv.setOnClickListener {
                selectedDayKey = cell.dayKey
                renderCalendar(med)
            }
            grid.addView(tv)
        }
        val month = cells.filter { it.inMonth }
        val tk = month.sumOf { it.taken }
        val sk = month.sumOf { it.skipped }
        val ms = month.sumOf { it.missed }
        val due = tk + sk + ms
        val pct = if (due > 0) Math.round(tk * 100.0 / due) else null
        b.tvMonthSummary.text = "Este mes: ${pct?.let { "$it %" } ?: "—"} · $tk tomadas · ${sk + ms} sin tomar"
        renderDayDetail(med)
    }

    private fun renderDayDetail(med: MedStats) {
        b.containerDay.removeAllViews()
        val now = System.currentTimeMillis()
        val key = selectedDayKey
        if (key == null) {
            b.tvDayTitle.text = "TOCA UN DÍA PARA VER O MARCAR SUS TOMAS"
            b.containerDay.addView(TextView(requireContext()).apply {
                text = "Aquí verás cada toma del día y podrás confirmarla, saltarla o corregir su registro."
                textSize = 13f
                setTextColor(cFaint)
            })
            return
        }
        val ds = Adherence.keyToStart(key)
        val c = Calendar.getInstance().apply { timeInMillis = ds; add(Calendar.DAY_OF_MONTH, 1) }
        val de = c.timeInMillis
        val pairs = med.alarms.map { ActiveAlarm(it, med.t) }
        val doses = Adherence.expectedDoses(pairs, med.logs, ds, de, now, Prefs.missedAfterMin)
        b.tvDayTitle.text = ("${Adherence.formatIsoHuman(Adherence.keyToIso(key))} · ${doses.size} " + (if (doses.size == 1) "toma" else "tomas")).uppercase(Ui.ES)
        if (doses.isEmpty()) {
            b.containerDay.addView(TextView(requireContext()).apply {
                text = "Sin tomas programadas para este día."
                textSize = 13f
                setTextColor(cFaint)
            })
            return
        }
        val mono = ResourcesCompat.getFont(requireContext(), R.font.mono_medium)
        val medium = ResourcesCompat.getFont(requireContext(), R.font.instrument_medium)
        val logIdx = Adherence.indexLogs(med.logs)
        for (d in doses) {
            val log = logIdx.logOf(d.alarmId, d.scheduledAt)
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, Ui.dp(requireContext(), 8), 0, Ui.dp(requireContext(), 8))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    DoseDialogs.show(requireContext(), d) {
                        if (_b != null) refresh()
                    }
                }
            }
            val time = TextView(requireContext()).apply {
                text = Adherence.formatTime(d.scheduledAt)
                typeface = mono
                setTextColor(cCyan)
                textSize = 13f
                width = Ui.dp(requireContext(), 48)
            }
            val col = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val dose = TextView(requireContext()).apply {
                text = d.doseLabel.ifBlank { "Toma" }
                typeface = medium
                setTextColor(cIce)
                textSize = 14f
            }
            val statusColor = when (d.status) {
                "taken" -> cMint
                "skipped" -> cPink
                "missed", "snoozed" -> cAmber
                else -> cCyan
            }
            val label = Adherence.displayLabel(d.status, log, Prefs.lateAfterMin)
            val status = TextView(requireContext()).apply {
                text = label + (if (d.status == "upcoming") " · ${Adherence.countdown(d.scheduledAt, now)}" else "") +
                    (if (log?.originalActedAt != null) " · hora corregida" else "")
                textSize = 11.5f
                setTextColor(statusColor)
            }
            col.addView(dose); col.addView(status)
            row.addView(time); row.addView(col)
            row.addView(linkButton("EDITAR", cCyan) {
                DoseDialogs.show(requireContext(), d) {
                    if (_b != null) refresh()
                }
            })
            b.containerDay.addView(row)
        }
    }

    private fun linkButton(label: String, color: Int, onClick: () -> Unit): TextView = TextView(requireContext()).apply {
        text = label
        textSize = 10.5f
        typeface = ResourcesCompat.getFont(requireContext(), R.font.mono_medium)
        letterSpacing = 0.06f
        setTextColor(color)
        setPadding(Ui.dp(requireContext(), 7), Ui.dp(requireContext(), 8), Ui.dp(requireContext(), 7), Ui.dp(requireContext(), 8))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun logDay(d: ExpectedDose, action: String) {
        val app = requireContext().applicationContext
        DbIo.run({
            Db.logDose(d.alarmId, d.treatmentId, d.medName, d.doseLabel, d.scheduledAt, action)
            if (action == "taken") Notifications.cancel(app, d.alarmId)
        }, {
            if (_b != null) {
                Ui.toast(requireContext(), if (action == "taken") "Tomada registrada" else "Saltada registrada")
                refresh()
            }
        })
    }

    private fun undoDay(d: ExpectedDose) {
        DbIo.run({ Db.deleteLog(d.alarmId, d.scheduledAt) }, {
            if (_b != null) {
                Ui.toast(requireContext(), "Registro quitado")
                refresh()
            }
        })
    }

    private fun renderSeals(seals: List<Achievement>) {
        b.containerSeals.removeAllViews()
        val ice = cIce
        val sealFillOn = ContextCompat.getColor(requireContext(), R.color.cell_taken)
        val sealFillOff = ContextCompat.getColor(requireContext(), R.color.surface)
        val strokeOn = cMint
        val strokeOff = ContextCompat.getColor(requireContext(), R.color.stroke)
        val size = Ui.dp(requireContext(), 38)
        val margin = Ui.dp(requireContext(), 6)
        for (a in seals) {
            val col = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(Ui.dp(requireContext(), 78), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = Ui.dp(requireContext(), 8)
                }
                isClickable = true
                setOnClickListener { showSeal(a) }
            }
            val stamp = TextView(requireContext()).apply {
                text = a.numeral
                textSize = 13f
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextColor(if (a.unlocked) ice else cFaint)
                background = Ui.oval(requireContext(), if (a.unlocked) sealFillOn else sealFillOff, if (a.unlocked) strokeOn else strokeOff, 1)
                layoutParams = LinearLayout.LayoutParams(size, size)
            }
            val title = TextView(requireContext()).apply {
                text = a.title
                textSize = 9f
                gravity = Gravity.CENTER
                maxLines = 2
                letterSpacing = 0.04f
                setTextColor(if (a.unlocked) ice else cFaint)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = margin
                }
            }
            col.addView(stamp); col.addView(title)
            b.containerSeals.addView(col)
        }
    }

    private fun showSeal(a: Achievement) {
        val state = if (a.unlocked) "Sello conseguido." else "Aún sin conseguir."
        AlertDialog.Builder(requireContext())
            .setTitle("${a.numeral} · ${a.title}")
            .setMessage("${a.desc}\n\nProgreso: ${a.progress}\n$state")
            .setPositiveButton("Cerrar", null)
            .show()
    }
}
