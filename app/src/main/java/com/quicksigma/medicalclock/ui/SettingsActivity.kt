package com.quicksigma.medicalclock.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.AlarmSound
import com.quicksigma.medicalclock.alarm.AlarmSounds
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.widget.WidgetAndOngoing
import com.quicksigma.medicalclock.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var b: ActivitySettingsBinding

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Ui.toast(this, "Sin notificaciones no podremos avisarte de tus tomas.")
        updatePermissionsUi()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        b.tvMode.text = "CONFIGURACIÓN"
        b.swPulse.isChecked = Prefs.pulseAnim
        b.swPulse.setOnCheckedChangeListener { _, checked -> Prefs.pulseAnim = checked }
        b.tvLegal.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.legal_title)
                .setMessage(R.string.legal_notice)
                .setPositiveButton("Cerrar", null)
                .show()
        }
        b.btnExact.setOnClickListener { openExactAlarmSettings() }
        b.btnNotif.setOnClickListener { askNotifications() }
        b.btnBattery.setOnClickListener { openBatterySettings() }
        b.btnAppSettings.setOnClickListener { openAppDetails() }
        b.btnAutostart.setOnClickListener { openAutostart() }
        addAdvancedSettings()
    }

    override fun onResume() {
        super.onResume()
        buildSounds()
        buildSnooze()
        updatePermissionsUi()
        updateAutostartVisibility()
    }

    override fun onPause() {
        super.onPause()
        AlarmSounds.stopPreview()
    }

    // ---------- sonidos ----------
    private fun buildSounds() {
        b.containerSounds.removeAllViews()
        val cyan = ContextCompat.getColor(this, R.color.cyan)
        val faint = ContextCompat.getColor(this, R.color.faint)
        val ice = ContextCompat.getColor(this, R.color.ice)
        val selected = Prefs.soundKey
        for (s in AlarmSounds.ALL) {
            val isSel = s.key == selected
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.bg_card_soft)
                setPadding(Ui.dp(this@SettingsActivity, 14), Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 12), Ui.dp(this@SettingsActivity, 12))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = Ui.dp(this@SettingsActivity, 8)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { selectSound(s) }
            }
            val mark = TextView(this).apply {
                text = if (isSel) "●" else "○"
                textSize = 18f
                setTextColor(if (isSel) cyan else faint)
                width = Ui.dp(this@SettingsActivity, 28)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val title = TextView(this).apply {
                text = s.label
                textSize = 16f
                typeface = ResourcesCompat.getFont(this@SettingsActivity, R.font.instrument_semibold)
                setTextColor(if (isSel) ice else ice)
            }
            val desc = TextView(this).apply {
                text = s.desc
                textSize = 12.5f
                setTextColor(faint)
                setPadding(0, Ui.dp(this@SettingsActivity, 2), 0, 0)
            }
            col.addView(title); col.addView(desc)
            val tryBtn = TextView(this).apply {
                text = "PROBAR"
                textSize = 11f
                typeface = ResourcesCompat.getFont(this@SettingsActivity, R.font.mono_medium)
                letterSpacing = 0.08f
                setTextColor(cyan)
                setPadding(Ui.dp(this@SettingsActivity, 10), Ui.dp(this@SettingsActivity, 10), Ui.dp(this@SettingsActivity, 10), Ui.dp(this@SettingsActivity, 10))
                isClickable = true
                setOnClickListener { AlarmSounds.preview(this@SettingsActivity, s) }
            }
            row.addView(mark); row.addView(col); row.addView(tryBtn)
            b.containerSounds.addView(row)
        }
    }

    private fun selectSound(s: AlarmSound) {
        Prefs.soundKey = s.key
        buildSounds()
        AlarmSounds.preview(this, s)
        Ui.toast(this, "Sonido de alarma: ${s.label}")
    }

    // ---------- posponer ----------
    private fun buildSnooze() {
        b.containerSnooze.removeAllViews()
        val options = listOf(5, 10, 15)
        val cur = Prefs.snoozeMin
        for (m in options) {
            val sel = m == cur
            val tv = TextView(this).apply {
                text = "$m min"
                gravity = Gravity.CENTER
                textSize = 13f
                typeface = ResourcesCompat.getFont(this@SettingsActivity, R.font.mono_medium)
                setPadding(0, Ui.dp(this@SettingsActivity, 12), 0, Ui.dp(this@SettingsActivity, 12))
                if (sel) {
                    setBackgroundResource(R.drawable.bg_chip_cyan)
                    setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.cyan))
                } else {
                    setBackgroundResource(R.drawable.bg_card_soft)
                    setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.mist))
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (m == 15) 0 else Ui.dp(this@SettingsActivity, 8)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    Prefs.snoozeMin = m
                    buildSnooze()
                }
            }
            b.containerSnooze.addView(tv)
        }
    }

    // ---------- permisos ----------
    private fun updatePermissionsUi() {
        val exact = AlarmScheduler.canScheduleExact(this)
        val notif = AlarmScheduler.hasNotificationPermission(this)
        val pm = getSystemService(PowerManager::class.java)
        val batteryOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || (pm != null && pm.isIgnoringBatteryOptimizations(packageName))
        b.tvPermStatus.text = buildString {
            append("Alarmas exactas: ${if (exact) "permitidas" else "pendientes"}\n")
            append("Notificaciones: ${if (notif) "permitidas" else "pendientes"}\n")
            append("Batería: ${if (batteryOk) "sin optimización restrictiva" else "optimizada (puede retrasar alarmas)"}")
        }
        b.btnExact.visibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) View.VISIBLE else View.GONE
        b.btnExact.isEnabled = !exact
        b.btnExact.alpha = if (exact) 0.5f else 1f
        b.btnNotif.isEnabled = !notif
        b.btnNotif.alpha = if (notif) 0.5f else 1f
        b.btnBattery.isEnabled = !batteryOk
        b.btnBattery.alpha = if (batteryOk) 0.5f else 1f
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            Ui.toast(this, "Tu versión de Android no requiere este permiso.")
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            openAppDetails()
        }
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            try {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (_: Exception) {
                openAppDetails()
            }
        }
    }

    private fun openBatterySettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                return
            } catch (_: Exception) {
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            openAppDetails()
        }
    }

    private fun openAutostart() {
        val intents = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
        )
        for (i in intents) {
            if (packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                try {
                    startActivity(i)
                    return
                } catch (_: Exception) {
                }
            }
        }
        openAppDetails()
    }

    private fun updateAutostartVisibility() {
        val i = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        val vendor = Build.MANUFACTURER.lowercase()
        val likely = vendor.contains("xiaomi") || vendor.contains("redmi") || vendor.contains("oppo") || vendor.contains("huawei") || vendor.contains("vivo") || vendor.contains("realme")
        b.btnAutostart.visibility = if (likely || packageManager.resolveActivity(i, 0) != null) View.VISIBLE else View.GONE
    }

    private fun openAppDetails() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            Ui.toast(this, "No se pudo abrir los ajustes del sistema.")
        }
    }

    // ---------- recordatorios, bienestar y confiabilidad ----------
    private fun addAdvancedSettings() {
        val content = b.root.getChildAt(0) as LinearLayout
        fun sectionTitle(text: String) {
            content.addView(TextView(this).apply {
                this.text = text
                textSize = 11.5f
                letterSpacing = 0.14f
                includeFontPadding = false
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.cyan))
                typeface = ResourcesCompat.getFont(this@SettingsActivity, R.font.mono_medium)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Ui.dp(this@SettingsActivity, 28)
                }
            })
        }
        fun itemLabel(text: String) {
            content.addView(TextView(this).apply {
                this.text = text
                textSize = 10.5f
                letterSpacing = 0.08f
                includeFontPadding = false
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.faint))
                typeface = ResourcesCompat.getFont(this@SettingsActivity, R.font.mono_medium)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Ui.dp(this@SettingsActivity, 16)
                }
            })
        }
        fun itemSmall(text: String) {
            content.addView(TextView(this).apply {
                this.text = text
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.faint))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = Ui.dp(this@SettingsActivity, 4)
                }
            })
        }
        fun addContainer(): LinearLayout {
            val c = LinearLayout(this)
            content.addView(c)
            return c
        }
        fun choice(container: LinearLayout, options: List<Pair<String, String>>, get: () -> String, set: (String) -> Unit) {
            fun render() {
                container.removeAllViews()
                container.addView(Kit.chipsRow(this, options, get()) { v -> set(v); render() })
            }
            render()
        }

        sectionTitle("RECORDATORIOS")
        itemLabel("REPETIR AVISO SI NO CONFIRMO")
        val cRepeat = addContainer()
        choice(cRepeat, listOf("off" to "No", "5" to "5 min", "10" to "10 min", "5_10" to "5 y 10 min"), { Prefs.repeatMode }, { Prefs.repeatMode = it })
        itemSmall("Si ignoras la notificación, vuelve a sonar a los 5 y/o 10 minutos.")
        itemLabel("DURACIÓN DEL TONO EN PANTALLA")
        val cTone = addContainer()
        choice(cTone, listOf("0" to "Bucle", "30" to "30 s", "60" to "60 s"), { Prefs.toneDurationSec.toString() }, { Prefs.toneDurationSec = it.toIntOrNull() ?: 0 })
        itemLabel("UMBRAL DE TOMA TARDE")
        val cLate = addContainer()
        choice(cLate, listOf("30" to "30 min", "60" to "1 h", "120" to "2 h", "180" to "3 h"), { Prefs.lateAfterMin.toString() }, { Prefs.lateAfterMin = it.toIntOrNull() ?: 60 })
        itemLabel("UMBRAL DE OMITIDA (SIN REGISTRO)")
        val cMissed = addContainer()
        choice(cMissed, listOf("120" to "2 h", "180" to "3 h", "240" to "4 h", "360" to "6 h", "540" to "9 h"), { Prefs.missedAfterMin.toString() }, { Prefs.missedAfterMin = it.toIntOrNull() ?: 180 })
        itemSmall("Dentro de este margen la toma aparece como pendiente y no corta tu racha.")
        itemLabel("AL VIAJAR DE ZONA HORARIA")
        itemSmall("Hora local: los recordatorios siguen el reloj del lugar. Momento original: conservan el intervalo desde la primera toma.")
        val cTz = addContainer()
        choice(cTz, listOf("local" to "Hora local", "original" to "Original"), { Prefs.tzMode }, { Prefs.tzMode = it })

        sectionTitle("BIENESTAR")
        content.addView(Kit.switchRow(this, "Notificación persistente", "Muestra la próxima toma en forma discreta y silenciosa (sin datos clínicos).", Prefs.persistentNotif) { checked ->
            Prefs.persistentNotif = checked
            DbIo.run({ WidgetAndOngoing.update(applicationContext) })
        })
        content.addView(Kit.switchRow(this, "Ocultar rachas y sellos", "Diseño sin culpa: oculta rachas y constancia si te presionan.", Prefs.hideGamification) { checked ->
            Prefs.hideGamification = checked
        })

        sectionTitle("DATOS Y CONFIABILIDAD")
        content.addView(Kit.switchRow(this, "Respaldo automático local", "Guarda hasta 5 copias rotativas en el almacenamiento privado de la app. Nunca salen del teléfono.", Prefs.autoBackup) { checked ->
            Prefs.autoBackup = checked
        })
        val bRel = Kit.textButton(this, "CHEQUEO DE CONFIABILIDAD", false) {
            startActivity(Intent(this@SettingsActivity, ReliabilityActivity::class.java))
        }
        bRel.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@SettingsActivity, 12)
        }
        content.addView(bRel)
    }
}
