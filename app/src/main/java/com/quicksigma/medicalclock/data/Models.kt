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

object MedForm {
    const val COMPRIMIDO = "comprimido"
    const val CAPSULA = "capsula"
    const val JARABE = "jarabe"
    const val GOTAS = "gotas"
    const val INYECCION = "inyeccion"
    const val INHALADOR = "inhalador"
    const val SPRAY = "spray"
    const val PARCHE = "parche"
    const val CREMA = "crema"
    const val SACHET = "sachet"
    val ALL = listOf(COMPRIMIDO, CAPSULA, JARABE, GOTAS, INYECCION, INHALADOR, SPRAY, PARCHE, CREMA, SACHET)
    fun label(key: String): String = when (key) {
        CAPSULA -> "Cápsula"
        JARABE -> "Jarabe / líquido"
        GOTAS -> "Gotas"
        INYECCION -> "Inyección / pluma"
        INHALADOR -> "Inhalador"
        SPRAY -> "Aerosol nasal"
        PARCHE -> "Parche"
        CREMA -> "Crema / ungüento"
        SACHET -> "Sobre / scoop"
        else -> "Comprimido"
    }
    fun unit(key: String): String = when (key) {
        CAPSULA -> "cápsula(s)"
        JARABE -> "mL"
        GOTAS -> "gota(s)"
        INYECCION -> "inyección(es)"
        INHALADOR -> "inhalación(es)"
        SPRAY -> "aplicación(es)"
        PARCHE -> "parche(s)"
        CREMA -> "aplicación(es)"
        SACHET -> "sobre(s)"
        else -> "comprimido(s)"
    }
    fun defaultDose(key: String): String = when (key) {
        CAPSULA -> "1 cápsula"
        JARABE -> "5 mL"
        GOTAS -> "1 gota"
        INYECCION -> "1 inyección"
        INHALADOR -> "1 inhalación"
        SPRAY -> "1 aplicación"
        PARCHE -> "1 parche"
        CREMA -> "1 aplicación"
        SACHET -> "1 sobre"
        else -> "1 comprimido"
    }
    fun isInjectable(key: String): Boolean = key == INYECCION
}

object ScheduleType {
    const val INTERVAL = "interval"
    const val TIMES = "times"
    const val DAYS = "every_days"
    const val PLAN = "plan"
    val ALL = listOf(INTERVAL, TIMES, DAYS, PLAN)
    fun label(key: String): String = when (key) {
        TIMES -> "Horas fijas"
        DAYS -> "Cada N días"
        PLAN -> "Plan por pasos"
        else -> "Cada N horas"
    }
}

data class TimeSlot(val minute: Int, val label: String = "", val dose: String = "")

/** Paso de un plan de dosis (escalada, descenso o titulación indicada por el profesional).
 *  Se usa `days` (por duración) o `doses` (por número de dosis). */
data class PlanStep(val dose: String, val days: Int = 0, val doses: Int = 0)

object InjectionSites {
    val ALL = listOf(
        "Abdomen izquierdo", "Abdomen derecho",
        "Muslo izquierdo", "Muslo derecho",
        "Brazo izquierdo", "Brazo derecho",
        "Glúteo izquierdo", "Glúteo derecho",
    )
    fun short(label: String): String = when (label) {
        "Abdomen izquierdo" -> "Abdomen izq."
        "Abdomen derecho" -> "Abdomen der."
        "Muslo izquierdo" -> "Muslo izq."
        "Muslo derecho" -> "Muslo der."
        "Brazo izquierdo" -> "Brazo izq."
        "Brazo derecho" -> "Brazo der."
        "Glúteo izquierdo" -> "Glúteo izq."
        "Glúteo derecho" -> "Glúteo der."
        else -> label
    }
}

object SkipReasons {
    const val DOCTOR = "doctor"
    const val SIDE_EFFECT = "side_effect"
    const val FASTING = "fasting"
    const val ILLNESS = "illness"
    const val FORGOT = "forgot"
    const val DID_NOT_TAKE = "did_not_take"
    const val WONT_TAKE = "wont_take"
    const val OTHER = "other"
    val ALL = listOf(DOCTOR, SIDE_EFFECT, FASTING, ILLNESS, FORGOT, DID_NOT_TAKE, WONT_TAKE, OTHER)
    val JUSTIFIED = setOf(DOCTOR, SIDE_EFFECT, FASTING, ILLNESS)
    fun label(key: String): String = when (key) {
        DOCTOR -> "Indicación médica"
        SIDE_EFFECT -> "Efectos adversos"
        FASTING -> "Ayuno"
        ILLNESS -> "Enfermedad"
        FORGOT -> "Olvido"
        DID_NOT_TAKE -> "No me lo tomé"
        WONT_TAKE -> "No lo voy a tomar"
        OTHER -> "Otro motivo"
        else -> ""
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
    val form: String = MedForm.COMPRIMIDO,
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
    // ---- v4: motor de pautas ----
    val scheduleType: String = ScheduleType.INTERVAL,
    val timesJson: String = "",
    val weekdaysMask: Int = 127,
    val cycleOn: Int = 0,
    val cycleOff: Int = 0,
    val cycleStart: Long? = null,
    val windowStart: Int? = null,
    val windowEnd: Int? = null,
    val floating: Boolean = false,
    val everyDays: Int = 0,
    val planJson: String = "",
    val startDate: Long? = null,
    val endDate: Long? = null,
    val doseUnits: Double = 1.0,
    val form: String = MedForm.COMPRIMIDO,
)

data class DoseLog(
    val alarmId: Long,
    val treatmentId: Long,
    val medName: String,
    val doseLabel: String,
    val scheduledAt: Long,
    val action: String,
    val actedAt: Long,
    val reason: String = "",
    val byWhom: String = "",
    val note: String = "",
    val site: String = "",
    val originalActedAt: Long? = null,
)

data class Inventory(
    val ownerType: String, // "treatment" | "alarm"
    val ownerId: Long,
    val unit: String = "",
    val quantity: Double = 0.0,
    val refillAmount: Double = 0.0,
    val lowThreshold: Double = 0.0,
    val expiryAt: Long? = null,
    val openedAt: Long? = null,
    val postOpenDays: Int? = null,
    val alertMode: String = "once",
    val lastAlertAt: Long = 0L,
    val rxNumber: String = "",
    val refillsLeft: Int? = null,
    val doctorName: String = "",
    val doctorPhone: String = "",
    val pharmacyName: String = "",
    val pharmacyPhone: String = "",
    val photoPath: String = "",
) {
    fun effectiveExpiry(): Long? {
        val post = if (openedAt != null && postOpenDays != null && postOpenDays > 0) openedAt + postOpenDays * 86_400_000L else null
        return when {
            expiryAt != null && post != null -> minOf(expiryAt, post)
            expiryAt != null -> expiryAt
            else -> post
        }
    }
    fun effectiveExpiryLabel(): String? = when {
        openedAt != null && postOpenDays != null && postOpenDays > 0 && expiryAt != null -> "caducidad o consumo tras apertura"
        openedAt != null && postOpenDays != null && postOpenDays > 0 -> "consumo tras apertura"
        expiryAt != null -> "caducidad"
        else -> null
    }
}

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
        medLeafletUrl = null, createdAt = 0, updatedAt = 0, form = alarm.form,
    ),
)

data class DiagnosisFull(
    val diagnosis: Diagnosis,
    val treatments: List<Treatment>,
)