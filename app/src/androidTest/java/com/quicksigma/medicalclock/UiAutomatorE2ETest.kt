package com.quicksigma.medicalclock

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.Prefs
import com.quicksigma.medicalclock.ui.MainActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pruebas de interfaz con UI Automator (framework oficial de automatización de Android).
 * Se ejecutan contra la app DEBUG (applicationId ...debug), nunca contra la app personal.
 */
@RunWith(AndroidJUnit4::class)
class UiAutomatorE2ETest {
    private lateinit var app: Context
    private lateinit var device: UiDevice
    private val pkg get() = app.packageName

    @Before
    fun resetDebugApp() {
        app = ApplicationProvider.getApplicationContext()
        Prefs.init(app)
        Db.init(app)
        Db.replaceAll(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        Prefs.onboardingDone = false
        Prefs.alarmNoticeSeen = false
        Prefs.noticeAccepted = false
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.pressHome()
    }

    private fun launch() {
        val i = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        app.startActivity(i)
    }

    @Test
    fun onboardingFreshAndCreateStandaloneAlarm() {
        assertTrue(pkg.endsWith(".debug"))
        launch()
        assertTrue("Debe mostrarse la bienvenida paso 1", device.wait(Until.hasObject(By.textContains("PASO 1 DE 5")), 10_000))
        device.findObject(By.text("SALTAR")).click()
        assertTrue(device.wait(Until.hasObject(By.text("EMPEZAR")), 5_000))
        device.findObject(By.text("EMPEZAR")).click()
        assertTrue("Debe llegar a Inicio", device.wait(Until.hasObject(By.text("Tu central")), 8_000))

        // Crear alarma individual desde el estado vacío
        device.findObject(By.text("+ NUEVA ALARMA")).click()
        val notice = device.wait(Until.findObject(By.text("CREAR ALARMA")), 5_000)
        assertNotNull("Aviso único de alarma individual", notice)
        notice.click()
        assertTrue("Debe abrir el editor de alarma", device.wait(Until.hasObject(By.text("Nueva alarma individual")), 8_000))

        val name = device.wait(Until.findObject(By.res(pkg, "etName")), 5_000)
        assertNotNull(name)
        name.text = "Prueba UI"
        device.waitForIdle()
        assertTrue("Sigue en el editor de alarma", device.hasObject(By.text("Nueva alarma individual")))
        // desplazar hasta guardar
        for (i in 0..4) {
            if (device.findObject(By.res(pkg, "btnSave")) != null) break
            device.swipe(360, 900, 360, 300, 20)
            device.waitForIdle()
        }
        val save = device.wait(Until.findObject(By.res(pkg, "btnSave")), 4_000)
        assertNotNull("Botón guardar visible", save)
        save.click()
        assertTrue("Vuelve a la lista de alarmas con la alarma creada", device.wait(Until.hasObject(By.textContains("Prueba UI")), 8_000))
        assertTrue("La pestaña Alarmas quedó activa", device.hasObject(By.textContains("Tus")) || device.hasObject(By.textContains("alarmas.")))
        // Persistió en la base de datos
        assertTrue(Db.alarmsWithMeta().any { it.alarm.title == "Prueba UI" })
    }
}