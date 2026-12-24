package com.quicksigma.medicalclock.widget

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.ui.MainActivity

/** Mosaico de ajustes rápidos: muestra la próxima toma y abre la app al tocar. */
@RequiresApi(Build.VERSION_CODES.N)
class MedicalClockTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        try {
            val info = WidgetAndOngoing.compute()
            val now = System.currentTimeMillis()
            tile.label = "MedicalClock"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = info.tileText(now)
            }
            tile.state = if (info.hasDose) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.icon = Icon.createWithResource(this, R.drawable.ic_clock)
            }
            tile.updateTile()
        } catch (_: Exception) {
        }
    }

    override fun onClick() {
        super.onClick()
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        try {
            startActivityAndCollapse(open)
        } catch (_: Exception) {
            try { startActivity(open) } catch (_: Exception) {}
        }
    }
}