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
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.databinding.ActivityReliabilityBinding

class ReliabilityActivity : AppCompatActivity() {
    private lateinit var b: ActivityReliabilityBinding

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) Ui.toast(this, "Sin notificaciones no podremos avisarte de tus tomas.")
        buildChecks()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityReliabilityBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBack.setOnClickListener { finish() }
        b.btnTest.setOnClickListener {
            AlarmScheduler.scheduleTest(this)
            Ui.toast(this, "Prueba programada: sonará en 1 minuto. Puedes bloquear la pantalla.")
        }
        b.btnCancelTest.setOnClickListener {
            AlarmScheduler.cancelTest(this)
            Ui.toast(this, "Prueba cancelada")
        }
    }

    override fun onResume() {
        super.onResume()
        buildChecks()
    }

    private fun checkRow(title: String, status: String, ok: Boolean, actionLabel: String?, action: (() -> Unit)?): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_card_soft)
            val p = Ui.dp(this@ReliabilityActivity, 14)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = Ui.dp(this@ReliabilityActivity, 8)
            }
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(android.widget.TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(ContextCompat.getColor(this@ReliabilityActivity, R.color.ice))
            typeface = androidx.core.content.res.ResourcesCompat.getFont(this@ReliabilityActivity, R.font.instrument_semibold)
        })
        col.addView(android.widget.TextView(this).apply {
            text = status
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@ReliabilityActivity, if (ok) R.color.mint else R.color.amber))
            setPadding(0, Ui.dp(this@ReliabilityActivity, 2), 0, 0)
        })
        card.addView(col)
        if (actionLabel != null && action != null) {
            card.addView(Kit.link(this, actionLabel, R.color.cyan) { action() })
        }
        return card
    }

    private fun buildChecks() {
        b.containerChecks.removeAllViews()
        val notif = AlarmScheduler.hasNotificationPermission(this)
        b.containerChecks.addView(checkRow(
            "Notificaciones", if (notif) "Permitidas" else "Pendientes: sin ellas no hay avisos",
            notif, if (notif) null else "ACTIVAR"
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            else try {
                startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            } catch (_: Exception) { openAppDetails() }
        })
        val exactOk = AlarmScheduler.canScheduleExact(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.containerChecks.addView(checkRow(
                "Alarmas exactas", if (exactOk) "Permitidas" else "Pendientes: el sistema podría retrasarlas",
                exactOk, if (exactOk) null else "PERMITIR"
            ) {
                try { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
                catch (_: Exception) { openAppDetails() }
            })
        }
        val pm = getSystemService(PowerManager::class.java)
        val batteryOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || (pm != null && pm.isIgnoringBatteryOptimizations(packageName))
        b.containerChecks.addView(checkRow(
            "Optimización de batería", if (batteryOk) "Sin restricciones" else "Optimizada: puede retrasar alarmas",
            batteryOk, if (batteryOk) null else "QUITAR"
        ) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            } catch (_: Exception) { openAppDetails() }
        })
        val vendor = Build.MANUFACTURER.lowercase()
        val likely = listOf("xiaomi", "redmi", "oppo", "huawei", "vivo", "realme", "oneplus").any { vendor.contains(it) }
        if (likely) {
            b.containerChecks.addView(checkRow(
                "Autostart y ventanas emergentes", "Actívalas en los ajustes del fabricante para la pantalla de alarma",
                false, "ABRIR"
            ) { openAutostart() })
        }
        b.containerChecks.addView(checkRow(
            "Ajustes de la app", "Notificaciones, batería y permisos del sistema",
            true, "ABRIR"
        ) { openAppDetails() })
        b.containerChecks.addView(checkRow(
            "Canal de alarma", "Sonido «${com.quicksigma.medicalclock.alarm.AlarmSounds.byKey(com.quicksigma.medicalclock.data.Prefs.soundKey).label}» · posponer ${com.quicksigma.medicalclock.data.Prefs.snoozeMin} min",
            true, null, null
        ))
    }

    private fun openAutostart() {
        val intents = listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
        )
        for (i in intents) {
            if (packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                try { startActivity(i); return } catch (_: Exception) {}
            }
        }
        openAppDetails()
    }

    private fun openAppDetails() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (_: Exception) {
            Ui.toast(this, "No se pudo abrir los ajustes del sistema.")
        }
    }
}