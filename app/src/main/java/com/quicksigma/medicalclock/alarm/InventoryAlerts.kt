package com.quicksigma.medicalclock.alarm

import android.content.Context
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.InventoryLogic

/** Avisos locales de stock bajo y caducidad (sin nube; se revisan al abrir la app y al registrar tomas). */
object InventoryAlerts {
    const val DAY_MS = 86_400_000L

    fun checkAndNotify(ctx: Context) {
        try {
            val now = System.currentTimeMillis()
            for (inv in Db.allInventories()) {
                val alarms = InventoryLogic.ownerAlarms(inv.ownerType, inv.ownerId)
                if (alarms.isEmpty()) continue
                val alert = InventoryLogic.alertFor(inv, alarms, now) ?: continue
                val last = inv.lastAlertAt
                val due = when (inv.alertMode) {
                    "every" -> true
                    "daily" -> now - last >= DAY_MS
                    else -> last == 0L
                }
                if (!due) continue
                Notifications.showInventoryAlert(ctx, inv.ownerType + "_" + inv.ownerId, alert.first, alert.second)
                Db.upsertInventory(inv.copy(lastAlertAt = now))
            }
        } catch (_: Exception) {
        }
    }
}