package com.quicksigma.medicalclock.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Fotos locales de cajas/medicamentos (almacenamiento privado de la app, sin nube). */
object PhotoStore {
    private fun dir(ctx: Context): File = File(ctx.applicationContext.filesDir, "med_photos").apply { mkdirs() }

    fun file(ctx: Context, name: String): File = File(dir(ctx), name)

    fun saveFromUri(ctx: Context, uri: Uri, prefix: String): String? {
        return try {
            val cr = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / (sample * 2) >= 1200) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
            val name = "${prefix}_${System.currentTimeMillis()}.jpg"
            val out = file(ctx, name)
            FileOutputStream(out).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 84, fos) }
            bmp.recycle()
            name
        } catch (_: Exception) {
            null
        }
    }

    fun saveBytes(ctx: Context, name: String, bytes: ByteArray): Boolean {
        return try {
            val clean = File(name).name
            if (clean.isBlank()) return false
            FileOutputStream(file(ctx, clean)).use { it.write(bytes) }
            true
        } catch (_: Exception) { false }
    }

    fun bytes(ctx: Context, name: String): ByteArray? {
        return try {
            val f = file(ctx, File(name).name)
            if (f.exists()) f.readBytes() else null
        } catch (_: Exception) { null }
    }

    fun bitmap(ctx: Context, name: String, maxPx: Int = 600): Bitmap? {
        if (name.isBlank()) return null
        return try {
            val f = file(ctx, File(name).name)
            if (!f.exists()) return null
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, b)
            var sample = 1
            while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= maxPx) sample *= 2
            BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (_: Exception) { null }
    }

    fun delete(ctx: Context, name: String) {
        if (name.isBlank()) return
        try { file(ctx, name).delete() } catch (_: Exception) {}
    }
}