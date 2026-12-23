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
}
