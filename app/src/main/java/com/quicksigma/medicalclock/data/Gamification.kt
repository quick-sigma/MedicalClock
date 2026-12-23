package com.quicksigma.medicalclock.data

data class Achievement(
    val id: String,
    val numeral: String,
    val title: String,
    val desc: String,
    val unlocked: Boolean,
    val progress: String,
)

object Gamification {
    fun achievements(now: Long = System.currentTimeMillis()): List<Achievement> {
        val alarms = Db.allAlarms()
        val logs = Db.allLogs()
        val idx = Adherence.indexLogs(logs)
        val totalTaken = logs.count { it.action == "taken" }
        val best = Adherence.bestStreak(alarms, logs, now)
        val last7 = Adherence.periodStats(alarms, idx, now - 7 * Adherence.DAY_MS, now, now)
        val pct7 = last7.pct
        return listOf(
            Achievement("primer_paso", "I", "Primer sello", "Registra tu primera toma.", totalTaken >= 1, "$totalTaken / 1"),
            Achievement("racha_3", "II", "Tres noches", "Tres días seguidos con todas tus tomas.", best >= 3, "$best / 3"),
            Achievement("semana", "III", "Semana entera", "Siete días seguidos completos.", best >= 7, "$best / 7"),
            Achievement("quincena", "IV", "Quincena", "Catorce días seguidos completos.", best >= 14, "$best / 14"),
            Achievement("pulso", "V", "Pulso firme", "90 % o más de adherencia en 7 días (con al menos 3 dosis).", pct7 != null && pct7 >= 90 && last7.expected >= 3, if (pct7 != null) "$pct7 %" else "—"),
            Achievement("mes", "VI", "Un mes de piedra", "Treinta días seguidos completos.", best >= 30, "$best / 30"),
            Achievement("cien", "VII", "Cien tomas", "Cien tomas registradas.", totalTaken >= 100, "$totalTaken / 100"),
        )
    }
}
