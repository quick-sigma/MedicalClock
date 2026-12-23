package com.quicksigma.medicalclock.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.Executors

object DbIo {
    private val exec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "mc-db").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())

    fun <T> run(work: () -> T, onMain: ((T) -> Unit)? = null) {
        exec.execute {
            try {
                val res = work()
                if (onMain != null) main.post { onMain(res) }
            } catch (e: Exception) {
                Log.e("MedicalClock", "DbIo error", e)
            }
        }
    }

    fun postMain(block: () -> Unit) = main.post(block)
}
