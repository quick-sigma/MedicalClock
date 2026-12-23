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
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.ui.RingingActivity

object Notifications {
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private val VIBRATION = longArrayOf(0, 600, 350, 600, 350, 900)

    /** Crea un canal por sonido (Android 8+). Los canales hacen el sonido y la vibración en segundo plano. */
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
    }

    fun notifId(alarmId: Long): Int = AlarmContract.NOTIF_BASE + alarmId.toInt()

    fun showAlarm(
        ctx: Context,
        alarmId: Long,
        treatmentId: Long,
        medName: String,
        doseLabel: String,
        logicalAt: Long,
        isSnooze: Boolean,
    ) {
        ensureChannels(ctx)
        val sound = AlarmSounds.byKey(Prefs.soundKey)
        val notifId = notifId(alarmId)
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
        val ringPi = PendingIntent.getActivity(ctx, AlarmContract.RING_REQ_OFFSET + alarmId.toInt(), ringIntent, FLAGS)

        fun actionIntent(action: String): Intent = Intent(ctx, DoseActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmContract.EXTRA_TREATMENT_ID, treatmentId)
            putExtra(AlarmContract.EXTRA_MED_NAME, medName)
            putExtra(AlarmContract.EXTRA_DOSE_LABEL, doseLabel)
            putExtra(AlarmContract.EXTRA_LOGICAL_AT, logicalAt)
            putExtra(AlarmContract.EXTRA_IS_SNOOZE, isSnooze)
        }
        val takePi = PendingIntent.getBroadcast(ctx, AlarmContract.TAKE_REQ_OFFSET + alarmId.toInt(), actionIntent(AlarmContract.ACTION_TAKEN), FLAGS)
        val snoozePi = PendingIntent.getBroadcast(ctx, AlarmContract.SNOOZE_ACT_REQ_OFFSET + alarmId.toInt(), actionIntent(AlarmContract.ACTION_SNOOZE), FLAGS)

        val title = if (isSnooze) "Pospuesta · hora de tu medicamento" else "Hora de tu medicamento"
        val text = if (doseLabel.isNotBlank()) "$doseLabel · $medName" else medName
        val big = "$text\nToca “Ya la tomé” para registrarlo en tu calendario de adherencia."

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
            .addAction(R.drawable.ic_check, "Ya la tomé", takePi)
            .addAction(R.drawable.ic_clock, "Posponer $snoozeMin min", snoozePi)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // El canal define sonido y vibración (configurable por sonido elegido).
        } else {
            builder.setSound(AlarmSounds.uri(ctx, sound), android.media.AudioManager.STREAM_ALARM)
            builder.setVibrate(VIBRATION)
            builder.setDefaults(0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setAllowSystemGeneratedContextualActions(true)
        }

        // Versión pública (pantalla bloqueada / reloj): sin datos clínicos, con las mismas acciones.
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
            .addAction(R.drawable.ic_check, "Ya la tomé", takePi)
            .addAction(R.drawable.ic_clock, "Posponer $snoozeMin min", snoozePi)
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
}
