package com.quicksigma.medicalclock.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Informe PDF nativo (PdfDocument, sin librerías externas) con el texto del resumen. */
object PdfReport {
    fun create(ctx: Context, reportText: String): File {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val file = File(dir, "Informe-MedicalClock-$stamp.pdf")
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val margin = 42f
        val contentW = pageW - margin * 2
        val navy = Color.rgb(11, 27, 58)
        val cyan = Color.rgb(18, 132, 168)
        val faint = Color.rgb(90, 105, 130)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cyan; textSize = 8.5f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navy; textSize = 10f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = navy; textSize = 10f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = faint; textSize = 8f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(205, 214, 228); strokeWidth = 0.8f }

        var pageNum = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = 0f

        fun startPage() {
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = page!!.canvas
            canvas!!.drawColor(Color.WHITE)
            canvas!!.drawText("MEDICALCLOCK · INFORME AUTOREPORTADO", margin, 34f, headerPaint)
            canvas!!.drawLine(margin, 42f, pageW - margin, 42f, linePaint)
            canvas!!.drawText("Documento de apoyo generado en el teléfono. No es un registro clínico oficial ni un dispositivo médico.", margin, pageH - 30f, footPaint)
            canvas!!.drawText("Página $pageNum", pageW - margin - 48f, pageH - 30f, footPaint)
            y = 60f
        }
        fun finishPage() {
            page?.let { doc.finishPage(it) }
            page = null; canvas = null
        }
        fun drawWrapped(text: String, paint: Paint, indent: Float = 0f) {
            if (text.isBlank()) { y += 6f; return }
            val maxW = contentW - indent
            var remaining = text
            while (remaining.isNotEmpty()) {
                if (y > pageH - 54f) { finishPage(); startPage() }
                val count = paint.breakText(remaining, true, maxW, null).coerceAtLeast(1)
                var cut = count
                if (count < remaining.length) {
                    val sp = remaining.lastIndexOf(' ', count)
                    if (sp > 0) cut = sp + 1
                }
                val line = remaining.substring(0, cut).trimEnd()
                canvas!!.drawText(line, margin + indent, y, paint)
                y += paint.textSize + 4.2f
                remaining = remaining.substring(cut).trimStart()
            }
        }

        startPage()
        val lines = reportText.split("\n")
        for (raw in lines) {
            val line = raw.trimEnd()
            if (line.isBlank()) { drawWrapped("", bodyPaint); continue }
            val isHeader = line == line.uppercase(Locale("es", "CL")) && line.any { it.isLetter() } && line.length < 70 && !line.startsWith("•")
            if (isHeader) {
                if (y > 70f) y += 4f
                drawWrapped(line, boldPaint)
                y += 1.5f
            } else {
                drawWrapped(line, bodyPaint)
            }
        }
        finishPage()
        doc.writeTo(file.outputStream())
        doc.close()
        return file
    }

    fun share(ctx: Context, title: String, reportText: String, onError: (() -> Unit)? = null) {
        Thread {
            try {
                val file = create(ctx.applicationContext, reportText)
                val uri = FileProvider.getUriForFile(ctx.applicationContext, ctx.packageName + ".fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                Handler(Looper.getMainLooper()).post {
                    try {
                        ctx.startActivity(Intent.createChooser(send, "Compartir o guardar PDF"))
                    } catch (_: Exception) { onError?.invoke() }
                }
            } catch (_: Exception) {
                Handler(Looper.getMainLooper()).post { onError?.invoke() }
            }
        }.start()
    }
}