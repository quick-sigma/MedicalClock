package com.quicksigma.medicalclock.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Esfera armilar / astrolabio grabado (puntillismo), dibujada en Canvas 2D con proyección 3D propia.
 * - Giroscopio físico (addGyro): sigue el giro real del teléfono.
 * - Sin giroscopio (addGyro nunca se llama): se inclina con el acelerómetro (setTilt),
 *   gira sola despacio y se puede girar arrastrando el dedo.
 * Optimizada para teléfonos modestos: sin OpenGL, sin asignaciones por frame, shader y estrellas en caché.
 */
class ArmillarySphereView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null,
) : View(ctx, attrs) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val ice = Color.rgb(237, 243, 255)
    private val cyan = Color.rgb(126, 227, 255)
    private val mint = Color.rgb(95, 227, 161)
    private val amber = Color.rgb(244, 166, 58)

    private var yaw = 0.6f
    private var pitch = -0.28f
    private var roll = 0f
    private var velYaw = 0f
    private var velPitch = 0f
    private var idle = 0f
    private var targetYaw: Float? = null
    private var targetPitch: Float? = null
    private var targetRoll: Float? = null
    private var tiltMode = false
    private var tiltPitch = -0.25f
    private var tiltRoll = 0f
    private var dragging = false
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastT = 0L
    private var running = false
    private var animating = true

    // cachés de dibujo
    private var glowShader: RadialGradient? = null
    private var glowR = -1f
    private var starOuter: Path? = null
    private var starInner: Path? = null
    private var starsR = -1f

    private val tmp = FloatArray(3)
    private val nx = FloatArray(64)
    private val ny = FloatArray(64)
    private val nz = FloatArray(64)

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val dt = if (lastT == 0L) 0.016f else ((frameTimeNanos - lastT) / 1_000_000_000f).coerceIn(0f, 0.06f)
            lastT = frameTimeNanos
            step(dt)
            invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun setAnimated(value: Boolean) {
        animating = value
        if (!value) {
            stopAnim()
            invalidate()
        }
    }

    fun startAnim() {
        if (running || !animating) return
        running = true
        lastT = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun stopAnim() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
    }

    /** Giroscopio en rad/s: se integra como velocidad con inercia. */
    fun addGyro(gx: Float, gy: Float, gz: Float) {
        velYaw = (velYaw - gy * 0.85f).coerceIn(-7f, 7f)
        velPitch = (velPitch - gx * 0.65f).coerceIn(-5f, 5f)
        roll += gz * 0.02f
        targetYaw = null
        targetPitch = null
    }

    /** Orientación del dispositivo (rotation vector), para teléfonos con giroscopio/magnetómetro. */
    fun setOrientation(azimuth: Float, pitchRad: Float, rollRad: Float) {
        targetYaw = -azimuth
        targetPitch = (-0.15f - pitchRad * 0.9f).coerceIn(-1.25f, 0.45f)
        targetRoll = rollRad * 0.35f
        tiltMode = false
    }

    /** Acelerómetro (sin giroscopio): inclina el artefacto al mover el teléfono. */
    fun setTilt(targetPitchRad: Float, targetRollRad: Float) {
        tiltMode = true
        tiltPitch = targetPitchRad.coerceIn(-1.42f, 1.18f)
        tiltRoll = targetRollRad.coerceIn(-1.25f, 1.25f)
        targetYaw = null
        targetPitch = null
        targetRoll = null
    }

    private fun step(dt: Float) {
        idle += dt
        if (!dragging) {
            if (targetYaw != null && targetPitch != null) {
                val k = (dt * 4.5f).coerceAtMost(1f)
                yaw += shortestAngle(targetYaw!! - yaw) * k
                pitch += (targetPitch!! - pitch) * k
                roll += ((targetRoll ?: 0f) - roll) * k
            } else if (tiltMode) {
                val k = (dt * 5.0f).coerceAtMost(1f)
                pitch += (tiltPitch - pitch) * k
                roll += (tiltRoll - roll) * k
            }
        }
        val decay = if (dragging) 0.90f else 0.98f
        velYaw *= decay
        velPitch *= decay
        yaw += velYaw * dt
        pitch = (pitch + velPitch * dt).coerceIn(-1.42f, 1.18f)
    }

    private fun shortestAngle(a: Float): Float {
        var d = a
        while (d > Math.PI) d -= (2 * Math.PI).toFloat()
        while (d < -Math.PI) d += (2 * Math.PI).toFloat()
        return d
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                lastTouchX = event.x
                lastTouchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    yaw += dx * 0.018f
                    pitch = (pitch + dy * 0.012f).coerceIn(-1.42f, 1.18f)
                    velYaw = (dx * 0.45f).coerceIn(-6f, 6f)
                    velPitch = (dy * 0.30f).coerceIn(-4f, 4f)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    performClick()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopAnim()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) stopAnim() else if (animating) startAnim()
    }

    private fun pathStar(r: Float, waistRatio: Float): Path {
        val w = r * waistRatio
        val p = Path()
        p.moveTo(0f, -r)
        p.quadTo(w, -w, r, 0f)
        p.quadTo(w, w, 0f, r)
        p.quadTo(-w, w, -r, 0f)
        p.quadTo(-w, -w, 0f, -r)
        p.close()
        return p
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val R = min(w, h) * 0.375f
        if (R <= 1f) return

        // --- parámetros de animación ---
        val breath = sin(idle * 1.25f) * 0.055f
        val rollBreath = cos(idle * 0.85f) * 0.045f
        val yy = yaw + idle * 0.38f   // giro visible: vuelta completa ~16,5 s
        val p = (pitch + breath).coerceIn(-1.45f, 1.2f)
        val ro = roll + rollBreath
        val cyaw = cos(yy); val syaw = sin(yy)
        val cp = cos(p); val sp = sin(p)
        val cr = cos(ro); val sr = sin(ro)

        // --- halo central (shader en caché) ---
        if (glowShader == null || glowR != R) {
            glowR = R
            glowShader = RadialGradient(
                cx, cy, R * 1.5f,
                intArrayOf(
                    Color.argb(64, 126, 227, 255),
                    Color.argb(24, 70, 130, 220),
                    Color.argb(0, 4, 11, 29),
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            starOuter = pathStar(R * 0.135f, 0.27f)
            starInner = pathStar(R * 0.06f, 0.42f)
            starsR = R
        }
        glowPaint.shader = glowShader
        canvas.drawCircle(cx, cy, R * 1.5f, glowPaint)

        // --- anillo exterior graduado (horizonte del astrolabio) ---
        val ringR = R * 1.16f
        val squish = 0.34f + 0.18f * cp
        linePaint.strokeWidth = 1.2f
        linePaint.color = Color.argb(72, 237, 243, 255)
        canvas.drawOval(cx - ringR, cy - ringR * squish, cx + ringR, cy + ringR * squish, linePaint)
        linePaint.color = Color.argb(38, 126, 227, 255)
        canvas.drawOval(cx - ringR * 1.045f, cy - ringR * 1.045f * squish, cx + ringR * 1.045f, cy + ringR * 1.045f * squish, linePaint)
        val ticks = 48
        for (i in 0 until ticks) {
            val a = (i / ticks.toFloat()) * (2 * Math.PI).toFloat() - yy * 0.25f
            val long = i % 4 == 0
            val x0 = cx + cos(a) * ringR
            val y0 = cy + sin(a) * ringR * squish
            val r1 = ringR - (if (long) R * 0.10f else R * 0.045f)
            val x1 = cx + cos(a) * r1
            val y1 = cy + sin(a) * r1 * squish
            linePaint.strokeWidth = if (long) 1.5f else 0.9f
            linePaint.color = Color.argb(if (long) 130 else 58, 237, 243, 255)
            canvas.drawLine(x0, y0, x1, y1, linePaint)
            if (long) {
                dotPaint.color = Color.argb(215, 126, 227, 255)
                canvas.drawCircle(x0, y0, 2.4f, dotPaint)
            }
        }

        // --- proyección 3D ---
        val perspCam = 3.2f
        val tilt = 0.41f
        val ct = cos(tilt); val st = sin(tilt)
        val m = 1.05f
        val cm = cos(m); val sm = sin(m)
        val lat = 0.36f
        val clat = cos(lat); val slat = sin(lat)
        val samples = 56
        val rings = 6
        for (ring in 0 until rings) {
            val ringColor: Int = when (ring) {
                0 -> ice
                1, 3 -> cyan
                4 -> mint
                else -> ice
            }
            for (i in 0 until samples) {
                val t = (i / samples.toFloat()) * (2 * Math.PI).toFloat()
                val x: Float
                val y: Float
                val z: Float
                when (ring) {
                    0 -> { x = cos(t); y = 0f; z = sin(t) }
                    1 -> { x = sin(t); y = cos(t); z = 0f }
                    2 -> { x = sin(t) * cm; y = cos(t); z = sin(t) * sm }
                    3 -> { x = sin(t) * cm; y = cos(t); z = -sin(t) * sm }
                    4 -> { x = cos(t); y = sin(t) * st; z = sin(t) * ct }
                    else -> { x = clat * cos(t); y = slat; z = clat * sin(t) }
                }
                val x1 = x * cyaw + z * syaw
                val z1 = -x * syaw + z * cyaw
                val y2 = y * cp - z1 * sp
                val z2 = y * sp + z1 * cp
                val x3 = x1 * cr - y2 * sr
                val y3 = x1 * sr + y2 * cr
                val pz = perspCam / (perspCam - z2)
                nx[i] = cx + x3 * R * pz
                ny[i] = cy + y3 * R * pz
                nz[i] = z2
            }
            for (i in 0 until samples) {
                val z = nz[i]
                val front = (z + 1f) * 0.5f
                val alpha = (0.14f + 0.76f * front).coerceIn(0f, 1f)
                val radius = 0.9f + 1.05f * front
                dotPaint.color = withAlpha(ringColor, (alpha * 0.94f * 255).toInt())
                canvas.drawCircle(nx[i], ny[i], radius, dotPaint)
                if (i % 8 == ring % 2) {
                    val beadColor = when ((i / 8) % 3) {
                        0 -> cyan
                        1 -> mint
                        else -> amber
                    }
                    if (front > 0.45f) {
                        dotPaint.color = withAlpha(beadColor, (88 * front).toInt())
                        canvas.drawCircle(nx[i], ny[i], 5.0f * front + 1.2f, dotPaint)
                        dotPaint.color = withAlpha(beadColor, 235)
                        canvas.drawCircle(nx[i], ny[i], 2.2f * front + 0.7f, dotPaint)
                    } else {
                        dotPaint.color = withAlpha(beadColor, (95 * front).toInt())
                        canvas.drawCircle(nx[i], ny[i], 1.6f, dotPaint)
                    }
                }
            }
        }

        // --- eje polar punteado ---
        for (side in listOf(-1f, 1f)) {
            for (i in 1..5) {
                val yv = side * (1.0f + i * 0.07f)
                val x1 = 0f
                val z1 = 0f
                val y2 = yv * cp
                val z2 = yv * sp
                val pz = perspCam / (perspCam - z2)
                tmp[0] = cx + x1 * R * pz
                tmp[1] = cy + y2 * R * pz
                dotPaint.color = withAlpha(cyan, 150 - i * 18)
                canvas.drawCircle(tmp[0], tmp[1], if (i == 5) 3.0f else 1.4f, dotPaint)
            }
        }

        // --- núcleo: estrellas y triángulo orbital ---
        canvas.save()
        canvas.translate(cx, cy)
        dotPaint.color = withAlpha(ice, 242)
        starOuter?.let { canvas.drawPath(it, dotPaint) }
        dotPaint.color = withAlpha(cyan, 195)
        starInner?.let { canvas.drawPath(it, dotPaint) }
        canvas.restore()

        val triR = R * 0.26f
        for (i in 0 until 3) {
            val a0 = yy * -0.6f + i * 2.094f - 0.52f
            val a1 = yy * -0.6f + (i + 1) * 2.094f - 0.52f
            val x0 = cx + cos(a0) * triR
            val y0 = cy + sin(a0) * triR * 0.62f
            val x1 = cx + cos(a1) * triR
            val y1 = cy + sin(a1) * triR * 0.62f
            linePaint.strokeWidth = 1.4f
            linePaint.color = Color.argb(165, 126, 227, 255)
            canvas.drawLine(x0, y0, x1, y1, linePaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}