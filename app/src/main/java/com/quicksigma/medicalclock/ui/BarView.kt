package com.quicksigma.medicalclock.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Barra de adherencia simple: verde >= 90 %, ámbar >= 70 %, rosa debajo. */
class BarView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var progress = 0f
    private val trackColor = Color.rgb(20, 38, 79)
    private val mint = Color.rgb(95, 227, 161)
    private val amber = Color.rgb(244, 166, 58)
    private val pink = Color.rgb(255, 107, 166)

    fun setProgress(value: Float) {
        progress = value.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h / 2f
        paint.color = trackColor
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
        if (progress <= 0.005f) return
        paint.color = when {
            progress >= 0.9f -> mint
            progress >= 0.7f -> amber
            else -> pink
        }
        canvas.drawRoundRect(0f, 0f, maxOf(h, w * progress), h, r, r, paint)
    }
}
