package com.quicksigma.medicalclock.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

object InventoryLogic {
    private val LOCALE = Locale("es", "CL")

    fun ownerAlarms(ownerType: String, ownerId: Long): List<Alarm> = when (ownerType) {
        "treatment" -> Db.listAlarms(ownerId).filter { it.enabled && it.endedAt == null }
        else -> {
            val a = Db.getAlarm(ownerId)
            if (a != null && a.enabled && a.endedAt == null) listOf(a) else emptyList()
        }
    }

    fun ownerTitle(ownerType: String, ownerId: Long): String = when (ownerType) {
        "treatment" -> Db.getTreatment(ownerId)?.title?.ifBlank { null } ?: "Medicamento"
        else -> Db.getAlarm(ownerId)?.let { a ->
            if (a.treatmentId > 0) Db.getTreatment(a.treatmentId)?.title else a.title.ifBlank { "Alarma" }
        } ?: "Alarma"
    }

    fun ownerForm(ownerType: String, ownerId: Long): String = when (ownerType) {
        "treatment" -> {
            val al = Db.listAlarms(ownerId).firstOrNull()
            al?.form ?: Db.getTreatment(ownerId)?.form ?: MedForm.COMPRIMIDO
        }
        else -> Db.getAlarm(ownerId)?.form ?: MedForm.COMPRIMIDO
    }

    fun fmtQty(v: Double): String {
        val r = Math.round(v * 100.0) / 100.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString().replace('.', ',')
    }

    fun dailyUsage(alarms: List<Alarm>): Double = alarms.sumOf { Schedule.occurrencesPerDay(it) * it.doseUnits.coerceAtLeast(0.25) }

    /** Unidades enteras necesarias para llenar el pastillero durante [days] días. */
    fun pillboxUnits(alarms: List<Alarm>, days: Int): Double {
        if (days <= 0) return 0.0
        val daily = dailyUsage(alarms)
        if (daily <= 0.0) return 0.0
        return ceil(daily * days)
    }

    /** Stock resultante tras cargar el pastillero [days] días sobre [current]. */
    fun pillboxNewQuantity(current: Double, alarms: List<Alarm>, days: Int): Double =
        maxOf(0.0, current) + pillboxUnits(alarms, days)

    /** Días estimados hasta agotar el stock; null si no hay stock o no hay pauta activa. */
    fun daysLeft(inv: Inventory, alarms: List<Alarm>): Double? {
        val daily = dailyUsage(alarms)
        if (daily <= 0.0 || inv.quantity <= 0.0) return null
        return inv.quantity / daily
    }

    fun runOutAt(inv: Inventory, alarms: List<Alarm>, now: Long): Long? {
        val days = daysLeft(inv, alarms) ?: return null
        return now + (days * Schedule.DAY_MS).toLong()
    }

    fun effectiveUnit(inv: Inventory, form: String): String = inv.unit.ifBlank { MedForm.unit(form) }

    fun isLow(inv: Inventory): Boolean = inv.quantity <= 0.0 || (inv.lowThreshold > 0.0 && inv.quantity <= inv.lowThreshold)

    fun statusLine(inv: Inventory, alarms: List<Alarm>, now: Long): String {
        val form = MedForm.COMPRIMIDO
        val unit = effectiveUnit(inv, form)
        val exp = inv.effectiveExpiry()
        return when {
            inv.quantity <= 0.0 -> "Sin stock"
            inv.lowThreshold > 0.0 && inv.quantity <= inv.lowThreshold -> "Queda poco: ${fmtQty(inv.quantity)} $unit"
            exp != null && exp < now -> "Vencido (${inv.effectiveExpiryLabel() ?: "caducidad"})"
            exp != null && exp <= now + 7 * Schedule.DAY_MS -> "Por vencer: ${SimpleDateFormat("d MMM", LOCALE).format(Date(exp))}"
            else -> "Stock: ${fmtQty(inv.quantity)} $unit"
        }
    }

    /** Etiqueta principal para la alerta o null si no hay nada que avisar. */
    fun alertFor(inv: Inventory, alarms: List<Alarm>, now: Long): Pair<String, String>? {
        val unit = effectiveUnit(inv, "")
        val name = ownerTitle(inv.ownerType, inv.ownerId)
        val exp = inv.effectiveExpiry()
        return when {
            inv.quantity <= 0.0 -> "Sin stock" to "$name: no quedan $unit. Repón cuando puedas."
            inv.lowThreshold > 0.0 && inv.quantity <= inv.lowThreshold -> "Queda poco" to "$name: quedan ${fmtQty(inv.quantity)} $unit (umbral ${fmtQty(inv.lowThreshold)})."
            exp != null && exp < now -> "Medicamento vencido" to "$name: revisa la fecha de ${inv.effectiveExpiryLabel() ?: "caducidad"}."
            exp != null && exp <= now + 7 * Schedule.DAY_MS -> "Por vencer" to "$name: vence en menos de 7 días (${SimpleDateFormat("d MMM", LOCALE).format(Date(exp))})."
            else -> null
        }
    }

    fun refillOrderText(days: Int): String {
        val now = System.currentTimeMillis()
        val df = SimpleDateFormat("d MMM yyyy, HH:mm", LOCALE)
        val sb = StringBuilder()
        sb.append("PEDIDO DE RECETA · MEDICALCLOCK\n")
        sb.append("Generado: ${df.format(Date(now))}\n")
        sb.append("Suministro estimado para $days días. Ajusta con tu médico o farmacia; no es una receta.\n\n")
        var count = 0
        for (inv in Db.allInventories()) {
            val alarms = ownerAlarms(inv.ownerType, inv.ownerId)
            if (alarms.isEmpty()) continue
            val daily = dailyUsage(alarms)
            if (daily <= 0.0) continue
            val needed = ceil(daily * days - inv.quantity).toInt()
            if (needed <= 0) continue
            val title = ownerTitle(inv.ownerType, inv.ownerId)
            val unit = effectiveUnit(inv, alarms.first().form)
            sb.append("• $title: pedir ${fmtQty(needed.toDouble())} $unit")
            sb.append(" (tienes ${fmtQty(inv.quantity)}; uso ≈ ${fmtQty(Math.round(daily * 10) / 10.0)} al día)")
            if (inv.rxNumber.isNotBlank()) sb.append(" · receta Nº ${inv.rxNumber}")
            if (inv.refillsLeft != null) sb.append(" · repeticiones: ${inv.refillsLeft}")
            if (inv.pharmacyName.isNotBlank()) sb.append(" · ${inv.pharmacyName}")
            sb.append("\n")
            count++
        }
        if (count == 0) sb.append("No hay medicamentos con inventario registrado que necesiten reposición para $days días.\n")
        sb.append("\nGenerado localmente por MedicalClock. Sin cuentas ni nube.\n")
        return sb.toString()
    }

    fun suggestedSite(alarmId: Long, treatmentId: Long): String {
        val logs = Db.allLogs().filter { it.site.isNotBlank() && (it.alarmId == alarmId || (treatmentId > 0 && it.treatmentId == treatmentId)) }
        val last = HashMap<String, Long>()
        for (l in logs) last[l.site] = maxOf(last[l.site] ?: 0L, l.actedAt)
        return InjectionSites.ALL.minByOrNull { last[it] ?: 0L } ?: InjectionSites.ALL.first()
    }
}