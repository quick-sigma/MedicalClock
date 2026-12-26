package com.quicksigma.medicalclock.ui

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.InventoryAlerts
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.DoseLog
import com.quicksigma.medicalclock.data.ExpectedDose
import com.quicksigma.medicalclock.data.InjectionSites
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.SkipReasons
import com.quicksigma.medicalclock.widget.WidgetAndOngoing
import java.util.Calendar

/**
 * Hoja de registro de una toma: tomada / saltada con motivo, corrección de hora con auditoría,
 * quién administró, nota, sitio de inyección y quitar registro. Se usa desde Inicio y el calendario.
 */
object DoseDialogs {
    /**
     * Diálogo de la pantalla de alarma: "No me lo tomé" → elige motivo, nota opcional y
     * guarda la toma (o el grupo) como saltada en las estadísticas. Devuelve (motivo, nota) en [onSave].
     */
    fun showNotTaken(
        ctx: Context,
        medName: String,
        doseLabel: String,
        groupNames: List<String>,
        onCancel: () -> Unit = {},
        onSave: (reason: String, note: String) -> Unit,
    ) {
        var selected = SkipReasons.DID_NOT_TAKE
        val note: EditText
        val sc = ScrollView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(ctx, 18)
            setPadding(p, Ui.dp(ctx, 6), p, Ui.dp(ctx, 6))
        }
        sc.addView(root)
        root.addView(TextView(ctx).apply {
            text = if (doseLabel.isBlank()) medName else "$medName · $doseLabel"
            textSize = 14f
            setTextColor(ctx.getColor(R.color.ice))
        })
        root.addView(TextView(ctx).apply {
            text = if (groupNames.size > 1) {
                "Se guardarán ${groupNames.size} tomas como saltadas en tus estadísticas: ${groupNames.joinToString(", ")}."
            } else {
                "Se guardará como saltada en tus estadísticas."
            }
            textSize = 12.5f
            setTextColor(ctx.getColor(R.color.mist))
            setPadding(0, Ui.dp(ctx, 4), 0, 0)
        })
        root.addView(Kit.label(ctx, "MOTIVO"))
        val reasonContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(reasonContainer)
        fun renderReasons() {
            reasonContainer.removeAllViews()
            val order = listOf(SkipReasons.DID_NOT_TAKE, SkipReasons.WONT_TAKE) +
                SkipReasons.ALL.filter { it != SkipReasons.DID_NOT_TAKE && it != SkipReasons.WONT_TAKE }
            val opts = order.map { it to SkipReasons.label(it) }
            for (chunk in opts.chunked(2)) {
                reasonContainer.addView(Kit.chipsRow(ctx, chunk, selected) { v ->
                    selected = v
                    renderReasons()
                })
            }
            reasonContainer.addView(TextView(ctx).apply {
                text = "Los motivos justificados no cortan tu racha."
                textSize = 11f
                setTextColor(ctx.getColor(R.color.faint))
                setPadding(0, Ui.dp(ctx, 4), 0, 0)
            })
        }
        renderReasons()
        root.addView(Kit.label(ctx, "NOTA (OPCIONAL)"))
        note = Kit.input(ctx, "Ej. no hay en casa / me siento mal…")
        note.isSingleLine = false
        note.minHeight = Ui.dp(ctx, 48)
        root.addView(note)

        val dlg = AlertDialog.Builder(ctx)
            .setTitle("No me lo tomé")
            .setView(sc)
            .setPositiveButton("Guardar", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val reason = selected
                val text = note.text?.toString()?.trim().orEmpty()
                dlg.dismiss()
                onSave(reason, text)
            }
            dlg.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                dlg.dismiss()
                onCancel()
            }
        }
        dlg.setOnCancelListener { onCancel() }
        dlg.show()
    }

    fun show(ctx: Context, dose: ExpectedDose, onChanged: () -> Unit) {
        DbIo.run({
            val alarm = Db.getAlarm(dose.alarmId)
            val log = Db.getLog(dose.alarmId, dose.scheduledAt)
            Triple(alarm, log, if (alarm?.form == MedForm.INYECCION) InventoryLogic.suggestedSite(dose.alarmId, alarm.treatmentId) else "")
        }, { (alarm, log, suggested) ->
            if (alarm == null) return@run
            build(ctx, dose, alarm.form, log, suggested, onChanged)
        })
    }

    private fun build(
        ctx: Context, dose: ExpectedDose, form: String, log: DoseLog?, suggested: String, onChanged: () -> Unit,
    ) {
        val now = System.currentTimeMillis()
        var action: String? = log?.action
        var reason: String = log?.reason ?: ""
        var actedAt: Long = log?.actedAt ?: now
        var byWhom: String = log?.byWhom ?: ""
        val injectable = MedForm.isInjectable(form)
        var site: String = log?.site ?: if (injectable) suggested else ""
        val note: EditText

        val sc = ScrollView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(ctx, 18)
            setPadding(p, Ui.dp(ctx, 6), p, Ui.dp(ctx, 6))
        }
        sc.addView(root)

        root.addView(TextView(ctx).apply {
            text = "${Adherence.formatTime(dose.scheduledAt)} · ${dose.doseLabel.ifBlank { "Toma" }}"
            textSize = 13f
            setTextColor(ctx.getColor(R.color.mist))
        })
        root.addView(TextView(ctx).apply {
            text = "${Adherence.formatIsoHuman(Adherence.keyToIso(Adherence.dayKey(dose.scheduledAt)))} · ${Adherence.displayLabel(dose.status, log, Prefs.lateAfterMin)}"
            textSize = 11.5f
            setTextColor(ctx.getColor(R.color.faint))
            setPadding(0, Ui.dp(ctx, 2), 0, 0)
        })
        if (log?.originalActedAt != null) {
            root.addView(TextView(ctx).apply {
                text = "Hora original conservada: ${Adherence.formatTime(log.originalActedAt)}"
                textSize = 11f
                setTextColor(ctx.getColor(R.color.amber))
                setPadding(0, Ui.dp(ctx, 4), 0, 0)
            })
        }

        root.addView(Kit.label(ctx, "ESTADO"))
        val containerAction = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(containerAction)
        val containerReason = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(containerReason)

        root.addView(Kit.label(ctx, "HORA DE REGISTRO"))
        val tvTime = Kit.timeButton(ctx, Adherence.formatTime(actedAt))
        tvTime.setOnClickListener {
            val c = Calendar.getInstance(); c.timeInMillis = actedAt
            TimePickerDialog(ctx, { _, h, m ->
                val cal = Calendar.getInstance()
                cal.timeInMillis = actedAt
                cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                actedAt = cal.timeInMillis
                tvTime.text = Adherence.formatTime(actedAt)
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
        }
        root.addView(tvTime)

        root.addView(Kit.label(ctx, "¿QUIÉN LA ADMINISTRÓ?"))
        val containerWho = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        root.addView(containerWho)

        val containerSite = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        if (injectable) {
            root.addView(Kit.label(ctx, "SITIO DE INYECCIÓN"))
            root.addView(TextView(ctx).apply {
                text = "Sugerido para rotar: $suggested"
                textSize = 11.5f
                setTextColor(ctx.getColor(R.color.cyan))
            })
            root.addView(containerSite)
        }

        root.addView(Kit.label(ctx, "NOTA (OPCIONAL)"))
        note = Kit.input(ctx, "Ej. tomé tarde porque…", text = log?.note ?: "")
        note.isSingleLine = false
        note.minHeight = Ui.dp(ctx, 56)
        root.addView(note)

        fun renderReason() {
            containerReason.removeAllViews()
            if (action == "skipped") {
                containerReason.addView(Kit.label(ctx, "MOTIVO DEL SALTO"))
                val opts = SkipReasons.ALL.map { it to SkipReasons.label(it) }
                for (chunk in opts.chunked(3)) {
                    containerReason.addView(Kit.chipsRow(ctx, chunk, reason.ifBlank { null }) { v ->
                        reason = v
                        renderReason()
                    })
                }
                containerReason.addView(TextView(ctx).apply {
                    text = "Los motivos justificados no cortan tu racha."
                    textSize = 11f
                    setTextColor(ctx.getColor(R.color.faint))
                    setPadding(0, Ui.dp(ctx, 4), 0, 0)
                })
            }
        }
        fun renderAction() {
            containerAction.removeAllViews()
            val opts = listOf("taken" to "Tomada", "skipped" to "Saltada", "none" to "Sin registro")
            val sel = action ?: "none"
            containerAction.addView(Kit.chipsRow(ctx, opts, sel) { v ->
                action = if (v == "none") null else v
                renderAction()
                renderReason()
            })
        }
        fun renderWho() {
            containerWho.removeAllViews()
            containerWho.addView(Kit.chipsRow(ctx, listOf("" to "Yo", "Otra persona" to "Otra persona"), byWhom) { v ->
                byWhom = v
                renderWho()
            })
        }
        fun renderSite() {
            containerSite.removeAllViews()
            val opts = InjectionSites.ALL.map { it to InjectionSites.short(it) }
            for (chunk in opts.chunked(2)) {
                containerSite.addView(Kit.chipsRow(ctx, chunk, site) { v ->
                    site = v
                    renderSite()
                })
            }
        }
        renderReason(); renderAction(); renderWho(); if (injectable) renderSite()

        val dlg = AlertDialog.Builder(ctx)
            .setTitle(dose.medName)
            .setView(sc)
            .setPositiveButton("Guardar", null)
            .setNegativeButton("Cerrar", null)
            .create()
        if (log != null) {
            dlg.setButton(AlertDialog.BUTTON_NEUTRAL, "Quitar registro") { _, _ -> }
        }
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val act = action
                if (act == "skipped" && reason.isBlank()) {
                    Ui.toast(ctx, "Elige un motivo del salto")
                    return@setOnClickListener
                }
                val app = ctx.applicationContext
                DbIo.run({
                    if (act == null) {
                        Db.deleteLog(dose.alarmId, dose.scheduledAt)
                    } else {
                        Db.logDose(
                            dose.alarmId, dose.treatmentId, dose.medName, dose.doseLabel, dose.scheduledAt, act, actedAt,
                            reason = if (act == "skipped") reason else "",
                            byWhom = byWhom,
                            note = note.text?.toString()?.trim().orEmpty(),
                            site = if (act == "taken" && injectable) site else "",
                        )
                    }
                    Notifications.cancel(app, dose.alarmId)
                    if (act != "snoozed") Notifications.cancelGroup(app, dose.scheduledAt)
                    if (act != null) {
                        AlarmScheduler.cancelFollowups(app, dose.alarmId)
                        val updated = Db.getAlarm(dose.alarmId)
                        if (updated != null && updated.enabled) AlarmScheduler.scheduleNext(app, updated)
                    }
                    if (act == "taken") InventoryAlerts.checkAndNotify(app)
                    WidgetAndOngoing.update(app)
                    Backup.autoBackup(app, force = true)
                }, {
                    dlg.dismiss()
                    Ui.toast(ctx, when (act) {
                        "taken" -> "Tomada registrada"
                        "skipped" -> "Saltada registrada"
                        else -> "Registro quitado"
                    })
                    onChanged()
                })
            }
            if (log != null) {
                dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    val app = ctx.applicationContext
                    DbIo.run({
                        Db.deleteLog(dose.alarmId, dose.scheduledAt)
                        Notifications.cancel(app, dose.alarmId)
                        Notifications.cancelGroup(app, dose.scheduledAt)
                        WidgetAndOngoing.update(app)
                    }, {
                        dlg.dismiss()
                        Ui.toast(ctx, "Registro quitado")
                        onChanged()
                    })
                }
            }
        }
        dlg.show()
    }
}