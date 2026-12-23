package com.quicksigma.medicalclock.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.databinding.ActivityOnboardingBinding

class OnboardingActivity : AppCompatActivity() {
    private lateinit var b: ActivityOnboardingBinding
    private var step = 0

    private data class Step(val image: Int, val eyebrow: String, val title: String, val text: String)

    private val steps = listOf(
        Step(
            R.drawable.hero_clock,
            "PASO 1 DE 5 · TU CENTRAL DE TRATAMIENTO",
            "Todo tu tratamiento en un solo lugar.",
            "Diagnósticos, indicaciones, consejos y medicamentos con su información de referencia, calendario de adherencia y estadísticas.",
        ),
        Step(
            R.drawable.onboard_alarms,
            "PASO 2 DE 5 · ALARMAS",
            "Crea alarmas individuales si no quieres administrar medicamentos.",
            "Una alarma simple para una vitamina o una toma puntual. Suena en tu teléfono y se refleja en tu reloj, con «Ya la tomé» y «Posponer».",
        ),
        Step(
            R.drawable.onboard_stats,
            "PASO 3 DE 5 · ADHERENCIA",
            "Confirma tus tomas y sigue tu calendario.",
            "Verde si cumpliste, ámbar si quedó a medias, rosa si la saltaste. Tus estadísticas se vuelven un resumen listo para tu médico.",
        ),
        Step(
            R.drawable.onboard_report,
            "PASO 4 DE 5 · TUS DATOS",
            "Exporta e importa tus datos cuando quieras.",
            "Lleva tu historial contigo: exporta un respaldo JSON o un CSV de tus tomas, y vuelve a importarlo cuando cambies de teléfono. Nada se sube a la nube.",
        ),
        Step(
            R.drawable.onboard_brand,
            "PASO 5 DE 5 · REPORTE Y PRIVACIDAD",
            "Reporta a tu médico cómo has seguido el tratamiento.",
            "Comparte un resumen de adherencia en la consulta.\n\nMedicalClock es un registro personal y un recordatorio, no un dispositivo médico: no diagnostica ni prescribe. La información de referencia puede estar incompleta; revisa el prospecto oficial y consulta a tu profesional.\n\nTus datos quedan solo en este teléfono, sin cuentas ni nube. Al continuar aceptas este aviso.",
        ),
    )

    private val backCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (step > 0) goTo(step - 1) else finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(b.root)
        onBackPressedDispatcher.addCallback(this, backCallback)
        b.btnNext.setOnClickListener {
            if (step < steps.lastIndex) goTo(step + 1) else finishOnboarding()
        }
        b.btnPrev.setOnClickListener { if (step > 0) goTo(step - 1) }
        b.btnSkip.setOnClickListener { if (step < steps.lastIndex) goTo(steps.lastIndex) }
        assembleProgress()
        render()
    }

    private fun assembleProgress() {
        b.progressRow.removeAllViews()
        val m = Ui.dp(this, 3)
        for (i in steps.indices) {
            val v = View(this)
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            if (i > 0) lp.marginStart = m
            v.layoutParams = lp
            b.progressRow.addView(v)
        }
    }

    private fun render() {
        val s = steps[step]
        val cyan = ContextCompat.getColor(this, R.color.cyan)
        val dim = ContextCompat.getColor(this, R.color.stroke)
        b.ivOnboard.setImageResource(s.image)
        b.tvStep.text = "${step + 1} / ${steps.size}"
        b.tvOnboardEyebrow.text = s.eyebrow
        b.tvOnboardTitle.text = s.title
        b.tvOnboardText.text = s.text
        b.btnPrev.visibility = if (step > 0) View.VISIBLE else View.GONE
        b.btnNext.text = if (step == steps.lastIndex) "EMPEZAR" else "SIGUIENTE →"
        b.btnSkip.visibility = if (step < steps.lastIndex) View.VISIBLE else View.INVISIBLE
        for (i in 0 until b.progressRow.childCount) {
            b.progressRow.getChildAt(i).background = Ui.roundRect(this, if (i <= step) cyan else dim, null, 2f)
            b.progressRow.getChildAt(i).alpha = if (i <= step) 1f else 0.7f
        }
    }

    private fun goTo(newStep: Int, animate: Boolean = true) {
        if (newStep == step) return
        step = newStep
        if (!animate) { render(); return }
        val dy = Ui.dp(this, 10).toFloat()
        b.contentGroup.animate().alpha(0f).translationY(dy * 0.5f).setDuration(110).withEndAction {
            render()
            b.contentGroup.alpha = 0f
            b.contentGroup.translationY = dy
            b.contentGroup.animate().alpha(1f).translationY(0f).setDuration(230).start()
        }.start()
    }

    private fun finishOnboarding() {
        Prefs.onboardingDone = true
        Prefs.noticeAccepted = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
