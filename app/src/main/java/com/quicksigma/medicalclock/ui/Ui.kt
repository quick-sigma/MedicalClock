package com.quicksigma.medicalclock.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.data.TreatType
import java.util.Locale

object Ui {
    val ES: Locale = Locale("es", "CL")

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun chip(tv: TextView, text: String, bgRes: Int, colorRes: Int) {
        tv.text = text
        tv.setBackgroundResource(bgRes)
        tv.setTextColor(ContextCompat.getColor(tv.context, colorRes))
    }

    fun statusChip(tv: TextView, status: String) {
        when (status) {
            "taken" -> chip(tv, "TOMADA", R.drawable.bg_chip_green, R.color.mint)
            "skipped" -> chip(tv, "SALTADA", R.drawable.bg_chip_pink, R.color.pink)
            "missed" -> chip(tv, "SIN REGISTRO", R.drawable.bg_chip_amber, R.color.amber)
            "snoozed" -> chip(tv, "POSPUESTA", R.drawable.bg_chip_amber, R.color.amber)
            "upcoming" -> chip(tv, "PROGRAMADA", R.drawable.bg_chip_cyan, R.color.cyan)
            "active" -> chip(tv, "ACTIVA", R.drawable.bg_chip_green, R.color.mint)
            "paused" -> chip(tv, "PAUSADA", R.drawable.bg_chip_amber, R.color.amber)
            else -> chip(tv, status.uppercase(ES), R.drawable.bg_chip_neutral, R.color.faint)
        }
    }

    fun typeChip(tv: TextView, type: String) {
        when (type) {
            TreatType.INDICACION -> chip(tv, "INDICACIÓN", R.drawable.bg_chip_cyan, R.color.cyan)
            TreatType.MEDICAMENTO -> chip(tv, "MEDICAMENTO", R.drawable.bg_chip_green, R.color.mint)
            else -> chip(tv, "CONSEJO", R.drawable.bg_chip_amber, R.color.amber)
        }
    }

    fun toast(ctx: Context, msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    fun openUrl(ctx: Context, url: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            toast(ctx, "No hay navegador disponible.")
        } catch (_: Exception) {
            toast(ctx, "No se pudo abrir el enlace.")
        }
    }

    fun confirm(ctx: Context, title: String, message: String, positive: String = "Continuar", onYes: () -> Unit) {
        AlertDialog.Builder(ctx)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onYes() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    fun roundRect(ctx: Context, fill: Int, stroke: Int? = null, radiusDp: Float = 3f, strokeDp: Float = 1f): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = dp(ctx, radiusDp.toInt()).toFloat()
        d.setColor(fill)
        if (stroke != null) d.setStroke(dp(ctx, strokeDp.toInt().coerceAtLeast(1)), stroke)
        return d
    }

    fun oval(ctx: Context, fill: Int, stroke: Int? = null, strokeDp: Int = 1): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(fill)
        if (stroke != null) d.setStroke(dp(ctx, strokeDp), stroke)
        return d
    }

    fun shareText(ctx: Context, title: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            ctx.startActivity(Intent.createChooser(send, "Compartir resumen"))
        } catch (_: Exception) {
            toast(ctx, "No se pudo abrir el menú para compartir.")
        }
    }

    fun copy(ctx: Context, label: String, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        toast(ctx, "Copiado al portapapeles")
    }
}