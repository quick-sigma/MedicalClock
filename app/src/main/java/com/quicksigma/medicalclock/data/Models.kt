package com.quicksigma.medicalclock.data

object TreatType {
    const val INDICACION = "indicacion"
    const val MEDICAMENTO = "medicamento"
    const val CONSEJO = "consejo"
    val ALL = listOf(INDICACION, MEDICAMENTO, CONSEJO)
    fun label(type: String): String = when (type) {
        INDICACION -> "Indicación"
        MEDICAMENTO -> "Medicamento"
        else -> "Consejo"
    }
}

data class Diagnosis(
    val id: Long,
    val name: String,
    val declaredOn: String?,
    val description: String,
    val descriptionSource: String?,
    val descriptionUrl: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val treatmentCount: Int = 0,
    val alarmCount: Int = 0,
)

data class Treatment(
    val id: Long,
    val diagnosisId: Long,
    val type: String,
    val title: String,
    val notes: String,
    val medActive: String,
    val medPresentation: String,
    val medLab: String,
    val medSummary: String,
    val medSource: String?,
    val medSourceUrl: String?,
    val medLeafletUrl: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class Alarm(
    val id: Long,
    val treatmentId: Long, // 0 = alarma individual (sin tratamiento)
    val title: String,     // nombre de la alarma individual
    val doseLabel: String,
    val everyHours: Int,
    val startMinute: Int,
    val enabled: Boolean,
    val createdAt: Long,
    val endedAt: Long?,
)

data class DoseLog(
    val alarmId: Long,
    val treatmentId: Long,
    val medName: String,
    val doseLabel: String,
    val scheduledAt: Long,
    val action: String,
    val actedAt: Long,
)

data class ActiveAlarm(
    val alarm: Alarm,
    val treatment: Treatment,
)

data class AlarmWithMeta(
    val alarm: Alarm,
    val treatment: Treatment?, // null = alarma individual
)

fun AlarmWithMeta.medName(): String =
    treatment?.title?.takeIf { it.isNotBlank() } ?: alarm.title.takeIf { it.isNotBlank() } ?: "Alarma"

fun AlarmWithMeta.asActiveAlarm(): ActiveAlarm = ActiveAlarm(
    alarm,
    treatment ?: Treatment(
        id = 0, diagnosisId = 0, type = TreatType.MEDICAMENTO, title = medName(), notes = "",
        medActive = "", medPresentation = "", medLab = "", medSummary = "", medSource = null, medSourceUrl = null,
        medLeafletUrl = null, createdAt = 0, updatedAt = 0,
    ),
)

data class DiagnosisFull(
    val diagnosis: Diagnosis,
    val treatments: List<Treatment>,
)
