package com.quicksigma.medicalclock.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.quicksigma.medicalclock.R

data class AlarmSound(
    val key: String,
    val label: String,
    val desc: String,
    val resId: Int,
    val channelId: String,
)

object AlarmSounds {
    val ALL = listOf(
        AlarmSound("amanecer", "Amanecer", "Arpegio cálido de kalimba", R.raw.alarm_amanecer, "mc_alarm_amanecer_v1"),
        AlarmSound("pulso", "Pulso", "Campana suave a dos tonos", R.raw.alarm_pulso, "mc_alarm_pulso_v1"),
        AlarmSound("cristal", "Cristal", "Campanillas de cristal", R.raw.alarm_cristal, "mc_alarm_cristal_v1"),
    )

    fun byKey(key: String?): AlarmSound = ALL.firstOrNull { it.key == key } ?: ALL[0]

    fun uri(ctx: Context, sound: AlarmSound): Uri =
        Uri.parse("android.resource://${ctx.packageName}/${sound.resId}")

    fun alarmAttrs(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var previewPlayer: MediaPlayer? = null

    /** Reproduce una vista previa del sonido (solo desde Ajustes). */
    fun preview(ctx: Context, sound: AlarmSound) {
        stopPreview()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(alarmAttrs())
            mp.setDataSource(ctx, uri(ctx, sound))
            mp.setOnCompletionListener { p ->
                if (previewPlayer === p) previewPlayer = null
                p.release()
            }
            mp.prepare()
            mp.start()
            previewPlayer = mp
        } catch (_: Exception) {
        }
    }

    fun stopPreview() {
        try {
            previewPlayer?.stop()
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
    }
}
