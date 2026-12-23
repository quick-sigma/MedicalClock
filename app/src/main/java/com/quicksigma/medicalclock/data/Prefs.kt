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
}
