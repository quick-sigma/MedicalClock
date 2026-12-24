package com.quicksigma.medicalclock.data

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("mc_prefs", Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences = sp ?: error("Prefs no inicializado")

    var onboardingDone: Boolean
        get() = p().getBoolean("onboarding_done", false)
        set(v) { p().edit().putBoolean("onboarding_done", v).apply() }

    var alarmNoticeSeen: Boolean
        get() = p().getBoolean("alarm_notice_seen", false)
        set(v) { p().edit().putBoolean("alarm_notice_seen", v).apply() }

    var noticeAccepted: Boolean
        get() = p().getBoolean("notice", false)
        set(v) { p().edit().putBoolean("notice", v).apply() }

    var soundKey: String
        get() = p().getString("sound", "amanecer") ?: "amanecer"
        set(v) { p().edit().putString("sound", v).apply() }

    var snoozeMin: Int
        get() = p().getInt("snooze", 10).coerceIn(1, 60)
        set(v) { p().edit().putInt("snooze", v.coerceIn(1, 60)).apply() }

    var pulseAnim: Boolean
        get() = p().getBoolean("pulse", true)
        set(v) { p().edit().putBoolean("pulse", v).apply() }

    // ---- v1.1: recordatorios, estilo de vida y datos ----

    /** off | 5 | 10 | 5_10 : repetición automática si la dosis no se confirma. */
    var repeatMode: String
        get() = p().getString("repeat_mode", "5_10") ?: "5_10"
        set(v) { p().edit().putString("repeat_mode", v).apply() }

    /** 0 = bucle hasta confirmar; si no, segundos que suena el tono en bucle en la pantalla de alarma. */
    var toneDurationSec: Int
        get() = p().getInt("tone_duration", 0).coerceIn(0, 300)
        set(v) { p().edit().putInt("tone_duration", v.coerceIn(0, 300)).apply() }

    /** Minutos tras la hora programada a partir de los cuales una toma se considera "tarde". */
    var lateAfterMin: Int
        get() = p().getInt("late_after", 60).coerceIn(5, 720)
        set(v) { p().edit().putInt("late_after", v.coerceIn(5, 720)).apply() }

    /** Minutos de gracia tras la hora programada antes de contar como "omitida / sin registro". */
    var missedAfterMin: Int
        get() = p().getInt("missed_after", 180).coerceIn(30, 1440)
        set(v) { p().edit().putInt("missed_after", v.coerceIn(30, 1440)).apply() }

    /** local = los recordatorios siguen la hora local al viajar; original = conservan el momento original. */
    var tzMode: String
        get() = p().getString("tz_mode", "local") ?: "local"
        set(v) { p().edit().putString("tz_mode", v).apply() }

    var persistentNotif: Boolean
        get() = p().getBoolean("persistent_notif", false)
        set(v) { p().edit().putBoolean("persistent_notif", v).apply() }

    var autoBackup: Boolean
        get() = p().getBoolean("auto_backup", true)
        set(v) { p().edit().putBoolean("auto_backup", v).apply() }

    var hideGamification: Boolean
        get() = p().getBoolean("hide_gamification", false)
        set(v) { p().edit().putBoolean("hide_gamification", v).apply() }
}