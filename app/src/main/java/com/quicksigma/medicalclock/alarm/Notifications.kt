package com.quicksigma.medicalclock.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.ui.MainActivity
import com.quicksigma.medicalclock.ui.RingingActivity

data class GroupItem(
    val alarmId: Long,
    val treatmentId: Long,
    val medName: String,
    val doseLabel: String,
    val scheduledAt: Long,
)

object Notifications {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private val VIBRATION = longArrayOf(0, 600, 350, 600, 350, 900)
    private const val CHANNEL_ONGOING = "mc_ongoing_v1"
    private const val CHANNEL_INVENTORY = "mc_inventory_v1"

    /** Crea un canal por sonido (Android 8+) y los canales silenciosos de apoyo. */
    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        for (s in AlarmSounds.ALL) {
            if (nm.getNotificationChannel(s.channelId) != null) continue
            val ch = NotificationChannel(s.channelId, "Alarmas · ${s.label}", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "${s.desc}. Recordatorios locales de tus tomas."
                setSound(AlarmSounds.uri(ctx, s), AlarmSounds.alarmAttrs())
                enableVibration(true)
                vibrationPattern = VIBRATION
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(false)
                setBypassDnd(false)
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_ONGOING) == null) {
            val ch = NotificationChannel(CHANNEL_ONGOING, "Próxima toma (silenciosa)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Notificación discreta y opcional con tu próxima toma."
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_INVENTORY) == null) {
            val ch = NotificationChannel(CHANNEL_INVENTORY, "Inventario y recetas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisos de stock bajo, caducidad o receta."
                enableVibration(true)
                setShowBadge(true)
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun notifId(alarmId: Long): Int = AlarmContract.NOTIF_BASE + alarmId.toInt()
    fun groupId(logicalAt: Long): Int = AlarmContract.GROUP_NOTIF_BASE + ((logicalAt / 60_000L) % 100_000L).toInt()
    fun inventoryId(key: String): Int = AlarmContract.INVENTORY_NOTIF_BASE + (key.hashCode() and 0x1fff)

    private fun openAppPi(ctx: Context, req: Int = AlarmContract.OPEN_REQ): PendingIntent {
        val open = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(ctx, req, open, FLAGS)
    }

    fun showAlarm(
        ctx: Context,
        alarmId: Long,
        treatmentId: Long,
        medName: String,
        doseLabel: String,
        logicalAt: Long,
        isSnooze: Boolean,
        isRepeat: Boolean = false,
        group: List<GroupItem> = emptyList(),
    ) {
        ensureChannels(ctx)
        val sound = AlarmSounds.byKey(Prefs.soundKey)
        val isGroup = group.size > 1
        val notifId = if (isGroup) groupId(logicalAt) else notifId(alarmId)
        val snoozeMin = Prefs.snoozeMin

        val ringIntent = Intent(ctx, RingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_TREATMENT_ID, treatmentId)
            putExtra(AlarmContract.EXTRA_MED_NAME, medName)
            putExtra(AlarmContract.EXTRA_DOSE_LABEL, doseLabel)
            putExtra(AlarmContract.EXTRA_LOGICAL_AT, logicalAt)
            putExtra(AlarmContract.EXTRA_IS_SNOOZE, isSnooze)
        }
        val ringPi = PendingIntent.getActivity(ctx, AlarmContract.RING_REQ_OFFSET + (alarmId % 100_000).toInt(), ringIntent, FLAGS)

        fun actionIntent(action: String): Intent = Intent(ctx, DoseActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_TREATMENT_ID, treatmentId)
            putExtra(AlarmContract.EXTRA_MED_NAME, medName)
            putExtra(AlarmContract.EXTRA_DOSE_LABEL, doseLabel)
            putExtra(AlarmContract.EXTRA_LOGICAL_AT, logicalAt)
            putExtra(AlarmContract.EXTRA_IS_SNOOZE, isSnooze)
        }
        val takeOffset = if (isGroup) AlarmContract.TAKE_ALL_REQ_OFFSET else AlarmContract.TAKE_REQ_OFFSET
        val takeAction = if (isGroup) AlarmContract.ACTION_TAKEN_ALL else AlarmContract.ACTION_TAKEN
        val takePi = PendingIntent.getBroadcast(ctx, takeOffset + (alarmId % 100_000).toInt(), actionIntent(takeAction), FLAGS)
        val snoozePi = PendingIntent.getBroadcast(ctx, AlarmContract.SNOOZE_ACT_REQ_OFFSET + (alarmId % 100_000).toInt(), actionIntent(AlarmContract.ACTION_SNOOZE), FLAGS)
        val skipPi = PendingIntent.getBroadcast(ctx, AlarmContract.SKIP_REQ_OFFSET + (alarmId % 100_000).toInt(), actionIntent(AlarmContract.ACTION_SKIPPED), FLAGS)

        val timeTxt = Adherence.formatTime(logicalAt)
        val title = when {
            isRepeat -> "Recordatorio · hora de tu medicamento"
            isGroup -> "Tomas de las $timeTxt"
            isSnooze -> "Pospuesta · hora de tu medicamento"
            else -> "Hora de tu medicamento"
        }
        val text = if (isGroup) {
            group.joinToString(" · ") { it.medName + if (it.doseLabel.isNotBlank()) " (${it.doseLabel})" else "" }
        } else if (doseLabel.isNotBlank()) "$doseLabel · $medName" else medName
        // Etiquetas cortas: MIUI trunca a ~10 caracteres cuando hay 3 acciones.
        val takeLabel = if (isGroup) "Tomadas" else "Tomada"
        val skipLabel = "No tomé"
        val big = if (isGroup) {
            group.joinToString("\n") { "• ${it.medName}" + if (it.doseLabel.isNotBlank()) " — ${it.doseLabel}" else "" } +
                "\nMarca “$takeLabel” para registrarlas en tu adherencia, o “$skipLabel” si no las vas a tomar."
        } else "$text\nMarca “$takeLabel” para registrarlo en tu calendario de adherencia, o “$skipLabel” si no lo vas a tomar."

        val builder = NotificationCompat.Builder(ctx, sound.channelId)
            .setSmallIcon(R.drawable.ic_clock)
            .setColor(ContextCompat.getColor(ctx, R.color.cyan))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(true)
            .setWhen(logicalAt)
            .setOnlyAlertOnce(false)
            .setFullScreenIntent(ringPi, true)
            .setContentIntent(ringPi)
            .addAction(R.drawable.ic_check, takeLabel, takePi)
            .addAction(R.drawable.ic_close, skipLabel, skipPi)
            .addAction(R.drawable.ic_clock, "Posponer", snoozePi)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(AlarmSounds.uri(ctx, sound), android.media.AudioManager.STREAM_ALARM)
            builder.setVibrate(VIBRATION)
            builder.setDefaults(0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setAllowSystemGeneratedContextualActions(true)
        }

        // Versión pública (pantalla bloqueada / reloj): sin datos clínicos, con las mismas acciones.
        val publicTakePi = PendingIntent.getBroadcast(ctx, takeOffset + 50_000 + (alarmId % 100_000).toInt(), actionIntent(takeAction), FLAGS)
        val publicSnoozePi = PendingIntent.getBroadcast(ctx, AlarmContract.SNOOZE_ACT_REQ_OFFSET + 50_000 + (alarmId % 100_000).toInt(), actionIntent(AlarmContract.ACTION_SNOOZE), FLAGS)
        val publicSkipPi = PendingIntent.getBroadcast(ctx, AlarmContract.SKIP_REQ_OFFSET + 50_000 + (alarmId % 100_000).toInt(), actionIntent(AlarmContract.ACTION_SKIPPED), FLAGS)
        val publicBuilder = NotificationCompat.Builder(ctx, sound.channelId)
            .setSmallIcon(R.drawable.ic_clock)
            .setColor(ContextCompat.getColor(ctx, R.color.cyan))
            .setContentTitle("Recordatorio médico")
            .setContentText("Toca para abrir MedicalClock")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(ringPi)
            .addAction(R.drawable.ic_check, takeLabel, publicTakePi)
            .addAction(R.drawable.ic_close, skipLabel, publicSkipPi)
            .addAction(R.drawable.ic_clock, "Posponer", publicSnoozePi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            publicBuilder.setSound(AlarmSounds.uri(ctx, sound), android.media.AudioManager.STREAM_ALARM)
            publicBuilder.setVibrate(VIBRATION)
        }
        builder.setPublicVersion(publicBuilder.build())

        try {
            NotificationManagerCompat.from(ctx).notify(notifId, builder.build())
        } catch (_: SecurityException) {
            // Sin permiso POST_NOTIFICATIONS (Android 13+): la app muestra el aviso en Inicio.
        }
    }

    fun cancel(ctx: Context, alarmId: Long) {
        NotificationManagerCompat.from(ctx).cancel(notifId(alarmId))
    }

    fun cancelGroup(ctx: Context, logicalAt: Long) {
        NotificationManagerCompat.from(ctx).cancel(groupId(logicalAt))
    }

    fun showInventoryAlert(ctx: Context, key: String, title: String, text: String) {
        ensureChannels(ctx)
        val builder = NotificationCompat.Builder(ctx, CHANNEL_INVENTORY)
            .setSmallIcon(R.drawable.ic_pill)
            .setColor(ContextCompat.getColor(ctx, R.color.amber))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(openAppPi(ctx))
        try { NotificationManagerCompat.from(ctx).notify(inventoryId(key), builder.build()) } catch (_: SecurityException) {}
    }

    fun updateOngoing(ctx: Context, text: String?) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!Prefs.persistentNotif || text.isNullOrBlank()) {
            nm.cancel(AlarmContract.ONGOING_NOTIF_ID)
            return
        }
        ensureChannels(ctx)
        val builder = NotificationCompat.Builder(ctx, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_clock)
            .setColor(ContextCompat.getColor(ctx, R.color.cyan))
            .setContentTitle("MedicalClock · Próxima toma")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openAppPi(ctx, AlarmContract.OPEN_REQ + 1))
        try { nm.notify(AlarmContract.ONGOING_NOTIF_ID, builder.build()) } catch (_: SecurityException) {}
    }

    fun showTest(ctx: Context) {
        ensureChannels(ctx)
        val sound = AlarmSounds.byKey(Prefs.soundKey)
        val stop = Intent(ctx, TestAlarmReceiver::class.java).apply {
            action = AlarmContract.ACTION_TEST_STOP
        }
        val stopPi = PendingIntent.getBroadcast(ctx, AlarmContract.TEST_STOP_REQ, stop, FLAGS)
        val openPi = openAppPi(ctx, AlarmContract.OPEN_REQ + 2)
        val builder = NotificationCompat.Builder(ctx, sound.channelId)
            .setSmallIcon(R.drawable.ic_clock)
            .setColor(ContextCompat.getColor(ctx, R.color.cyan))
            .setContentTitle("Prueba de alarma")
            .setContentText("Si suena y vibra, tus recordatorios están listos.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_close, "Detener prueba", stopPi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setSound(AlarmSounds.uri(ctx, sound), android.media.AudioManager.STREAM_ALARM)
            builder.setVibrate(VIBRATION)
        }
        try { NotificationManagerCompat.from(ctx).notify(AlarmContract.TEST_NOTIF_ID, builder.build()) } catch (_: SecurityException) {}
    }

    fun cancelTest(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(AlarmContract.TEST_NOTIF_ID)
    }
}