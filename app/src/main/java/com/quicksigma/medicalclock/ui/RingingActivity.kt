package com.quicksigma.medicalclock.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.alarm.AlarmContract
import com.quicksigma.medicalclock.alarm.AlarmScheduler
import com.quicksigma.medicalclock.alarm.AlarmSounds
import com.quicksigma.medicalclock.alarm.DoseActions
import com.quicksigma.medicalclock.alarm.GroupItem
import com.quicksigma.medicalclock.alarm.Notifications
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.databinding.ActivityRingingBinding

class RingingActivity : AppCompatActivity() {
    private lateinit var b: ActivityRingingBinding
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var anim: AnimatorSet? = null
    private var receiverRegistered = false
    private var finished = false

    private var alarmId = -1L
    private var treatmentId = -1L
    private var medName = "Medicamento"
    private var doseLabel = ""
    private var logicalAt = 0L
    private var isSnooze = false

    private var sensorManager: SensorManager? = null
    private var sensorListener: SensorEventListener? = null
    private var group: List<GroupItem> = emptyList()
    private var soundMuted = false
    private var skipDialogOpen = false
    private var toneStop: Runnable? = null
    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private val ticker = object : Runnable {
        override fun run() {
            b.tvClock.text = Adherence.formatTime(System.currentTimeMillis())
            handler.postDelayed(this, 1000)
        }
    }

    private val doneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AlarmContract.ACTION_DOSE_DONE) {
                val id = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
                if (id == alarmId) closeNow()
            }
        }
    }

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            finishSnoozeFlow()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityRingingBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupWindow()
        onBackPressedDispatcher.addCallback(this, backCallback)
        b.btnTake.setOnClickListener {
            if (finished) return@setOnClickListener
            finished = true
            stopSound()
            val app = applicationContext
            val id = alarmId; val at = logicalAt
            Thread { DoseActions.take(app, id, at) }.start()
            finish()
        }
        b.btnSnooze.setOnClickListener { finishSnoozeFlow() }
        b.btnNotTaken.setOnClickListener { if (!finished) showNotTakenDialog() }
        handleIntent(intent)
        startPulse()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        startPulse()
    }

    private fun setupWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) { finish(); return }
        alarmId = intent.getLongExtra(AlarmContract.EXTRA_ALARM_ID, -1L)
        treatmentId = intent.getLongExtra(AlarmContract.EXTRA_TREATMENT_ID, -1L)
        medName = intent.getStringExtra(AlarmContract.EXTRA_MED_NAME) ?: "Medicamento"
        doseLabel = intent.getStringExtra(AlarmContract.EXTRA_DOSE_LABEL) ?: ""
        logicalAt = intent.getLongExtra(AlarmContract.EXTRA_LOGICAL_AT, System.currentTimeMillis())
        isSnooze = intent.getBooleanExtra(AlarmContract.EXTRA_IS_SNOOZE, false)
        if (alarmId <= 0) { finish(); return }
        finished = false
        b.tvMed.text = medName
        if (doseLabel.isNotBlank()) {
            b.tvDose.visibility = View.VISIBLE
            b.tvDose.text = doseLabel
        } else b.tvDose.visibility = View.GONE
        val meta = buildString {
            if (isSnooze) append("POSPUESTA · ")
            append("TOMA DE LAS ${Adherence.formatTime(logicalAt)}")
        }
        b.tvRingingMeta.text = meta
        b.btnSnooze.text = "POSPONER ${Prefs.snoozeMin} MIN"
        b.btnTake.text = "YA LA TOMÉ"
        b.btnNotTaken.text = "NO ME LO TOMÉ"
        group = emptyList()
        soundMuted = false
        b.tvClock.text = Adherence.formatTime(System.currentTimeMillis())
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        scheduleLoopingSound()
        val id = alarmId; val at = logicalAt; val baseDose = doseLabel
        DbIo.run({
            val alarm = Db.getAlarm(id)
            if (alarm == null) emptyList() else DoseActions.groupAt(alarm, at, Adherence.indexLogs(Db.allLogs()))
        }, { g ->
            if (isFinishing || g.size <= 1) return@run
            group = g
            b.btnTake.text = "YA LAS TOMÉ (${g.size})"
            b.btnNotTaken.text = "NO ME LAS TOMÉ (${g.size})"
            val extras = g.filter { it.alarmId != id }
            if (extras.isNotEmpty()) {
                b.tvMed.text = medName
                val also = extras.joinToString(", ") { it.medName }
                b.tvDose.visibility = View.VISIBLE
                b.tvDose.text = listOf(baseDose, "También: $also").filter { it.isNotBlank() }.joinToString(" · ")
            }
        })
    }

    private fun startPulse() {
        anim?.cancel()
        anim = null
        // La esfera y sus sensores siempre están activos (es el artefacto de la alarma);
        // el ajuste "Pulso" solo controla los anillos animados de alrededor.
        b.sphere.setAnimated(true)
        b.sphere.startAnim()
        startSensors()
        val animated = Prefs.pulseAnim
        val outer = b.ringOuter
        val mid = b.ringMid
        if (!animated) {
            outer.alpha = 0.5f; outer.scaleX = 1f; outer.scaleY = 1f
            mid.alpha = 0.3f; mid.scaleX = 1f; mid.scaleY = 1f
            return
        }
        val interp = AccelerateDecelerateInterpolator()
        val a1 = ObjectAnimator.ofPropertyValuesHolder(
            outer,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.86f, 1.22f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.86f, 1.22f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.8f, 0f)
        ).apply { duration = 2100; repeatCount = ObjectAnimator.INFINITE; this.interpolator = interp }
        val a2 = ObjectAnimator.ofPropertyValuesHolder(
            mid,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, 1.14f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, 1.14f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 0.08f)
        ).apply { duration = 2100; startDelay = 380; repeatCount = ObjectAnimator.INFINITE; this.interpolator = interp }
        anim = AnimatorSet().apply { playTogether(a1, a2); start() }
    }

    // ---------------- giroscopio / orientación ----------------
    private fun startSensors() {
        stopSensors()
        val sm = getSystemService(SensorManager::class.java) ?: return
        sensorManager = sm
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyro != null) {
            // Teléfonos con giroscopio físico: la esfera sigue el giro real.
            val l = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    b.sphere.addGyro(event.values[0], event.values[1], event.values[2])
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            sensorListener = l
            sm.registerListener(l, gyro, SensorManager.SENSOR_DELAY_GAME)
            return
        }
        // Sin giroscopio (p. ej. Redmi A1+): el acelerómetro inclina el artefacto al mover el teléfono,
        // y la esfera además se puede girar arrastrándola con el dedo.
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accel != null) {
            val l = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    // suavizado ligero de la gravedad
                    val g = 9.81f
                    val nx = event.values[0] / g
                    val ny = event.values[1] / g
                    val pitchTarget = (-0.25f - ny * 1.20f).coerceIn(-1.38f, 1.12f)
                    val rollTarget = (nx * 1.20f).coerceIn(-1.15f, 1.15f)
                    b.sphere.setTilt(pitchTarget, rollTarget)
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
            sensorListener = l
            sm.registerListener(l, accel, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun stopSensors() {
        sensorListener?.let { sensorManager?.unregisterListener(it) }
        sensorListener = null
    }

    /** El canal de notificación ya reproduce el tono una vez; a los 5,5 s la pantalla lo repite en bucle. */
    private fun scheduleLoopingSound() {
        val loop = Runnable {
            if (finished || player != null || soundMuted || skipDialogOpen) return@Runnable
            try {
                val s = AlarmSounds.byKey(Prefs.soundKey)
                val mp = MediaPlayer()
                mp.setAudioAttributes(AlarmSounds.alarmAttrs())
                mp.setDataSource(this, AlarmSounds.uri(this, s))
                mp.isLooping = true
                mp.prepare()
                mp.start()
                player = mp
                val durSec = Prefs.toneDurationSec
                if (durSec > 0) {
                    val stopR = Runnable { stopSound() }
                    toneStop = stopR
                    handler.postDelayed(stopR, durSec * 1000L)
                }
            } catch (_: Exception) {
            }
        }
        handler.postDelayed(loop, 5500L)
    }

    private fun stopSound() {
        toneStop?.let { handler.removeCallbacks(it) }
        toneStop = null
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in listOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)) {
            soundMuted = !soundMuted
            if (soundMuted) stopSound() else scheduleLoopingSound()
            Ui.toast(this, if (soundMuted) "Sonido silenciado (la alarma sigue activa)" else "Sonido activado")
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun finishSnoozeFlow() {
        if (finished) return
        finished = true
        stopSound()
        handler.removeCallbacks(ticker)
        val app = applicationContext
        val id = alarmId; val at = logicalAt
        Thread { DoseActions.snooze(app, id, at) }.start()
        finish()
    }

    private fun showNotTakenDialog() {
        skipDialogOpen = true
        stopSound()
        val names = if (group.size > 1) group.map { it.medName } else emptyList()
        DoseDialogs.showNotTaken(
            this, medName, doseLabel, names,
            onCancel = {
                skipDialogOpen = false
                if (!finished) scheduleLoopingSound()
            },
        ) { reason, note ->
            skipDialogOpen = false
            if (finished) return@showNotTaken
            finished = true
            handler.removeCallbacks(ticker)
            val app = applicationContext
            val id = alarmId; val at = logicalAt
            Thread { DoseActions.skip(app, id, at, reason, note) }.start()
            Ui.toast(app, "Guardada como saltada")
            finish()
        }
    }

    private fun finishWithAction(action: String) {
        if (finished) return
        finished = true
        stopSound()
        handler.removeCallbacks(ticker)
        Notifications.cancel(this, alarmId)
        val app = applicationContext
        val localAlarm = alarmId
        val localTreat = treatmentId
        val localName = medName
        val localDose = doseLabel
        val localAt = logicalAt
        DbIo.run({
            Db.logDose(localAlarm, localTreat, localName, localDose, localAt, action)
            if (action == "snoozed") AlarmScheduler.scheduleSnooze(app, localAlarm, localAt)
        })
        sendDoneBroadcast()
        finish()
    }

    private fun dismissWithoutLogging() {
        if (finished) return
        finished = true
        stopSound()
        handler.removeCallbacks(ticker)
        Notifications.cancel(this, alarmId)
        sendDoneBroadcast()
        finish()
    }

    private fun closeNow() {
        if (finished) return
        finished = true
        stopSound()
        handler.removeCallbacks(ticker)
        finish()
    }

    private fun sendDoneBroadcast() {
        val done = Intent(AlarmContract.ACTION_DOSE_DONE).setPackage(packageName).apply {
            putExtra(AlarmContract.EXTRA_ALARM_ID, alarmId)
        }
        sendBroadcast(done)
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this, doneReceiver, IntentFilter(AlarmContract.ACTION_DOSE_DONE), ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        if (alarmId > 0) {
            handler.removeCallbacks(ticker)
            handler.post(ticker)
            b.sphere.setAnimated(true)
            b.sphere.startAnim()
            startSensors()
        }
    }

    override fun onStop() {
        super.onStop()
        stopSound()
        handler.removeCallbacks(ticker)
        stopSensors()
        b.sphere.stopAnim()
        if (receiverRegistered) {
            try { unregisterReceiver(doneReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        anim?.cancel()
        handler.removeCallbacksAndMessages(null)
        stopSound()
        stopSensors()
    }
}