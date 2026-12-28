package com.quicksigma.medicalclock.ui

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.quicksigma.medicalclock.R
import com.quicksigma.medicalclock.alarm.InventoryAlerts
import com.quicksigma.medicalclock.data.Adherence
import com.quicksigma.medicalclock.data.Alarm
import com.quicksigma.medicalclock.data.Backup
import com.quicksigma.medicalclock.data.Db
import com.quicksigma.medicalclock.data.DbIo
import com.quicksigma.medicalclock.data.Inventory
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.PhotoStore
import com.quicksigma.medicalclock.data.Schedule
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.databinding.ActivityInventoryBinding
import java.util.Calendar
import java.util.Date

class InventoryActivity : AppCompatActivity() {
    private lateinit var b: ActivityInventoryBinding
    private var ownerType = "treatment"
    private var ownerId = -1L
    private var existing: Inventory? = null
    private var alertMode = "once"
    private var expiryAt: Long? = null
    private var openedAt: Long? = null
    private var photoName = ""
    private var oldPhotoName = ""
    private var alarmsNow: List<Alarm> = emptyList()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = PhotoStore.saveFromUri(this, uri, "${ownerType}_${ownerId}")
            if (saved != null) {
                if (photoName.isNotBlank() && photoName != oldPhotoName) PhotoStore.delete(this, photoName)
                if (oldPhotoName.isNotBlank() && oldPhotoName != saved) PhotoStore.delete(this, oldPhotoName)
                photoName = saved
                oldPhotoName = saved
                renderPhoto()
                Ui.toast(this, "Foto guardada en tu teléfono")
            } else Ui.toast(this, "No se pudo leer la imagen")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityInventoryBinding.inflate(layoutInflater)
        setContentView(b.root)
        ownerType = intent.getStringExtra("owner_type") ?: "treatment"
        ownerId = intent.getLongExtra("owner_id", -1L)
        if (ownerId <= 0) { finish(); return }

        b.btnBack.setOnClickListener { finish() }
        b.btnSave.setOnClickListener { save() }
        b.btnDelete.setOnClickListener { confirmDelete() }
        b.btnOrder.setOnClickListener { showOrderDialog() }
        b.btnLoadPillbox.setOnClickListener { showPillboxDialog() }
        b.btnPickPhoto.setOnClickListener { pickPhoto.launch("image/*") }
        b.btnRemovePhoto.setOnClickListener {
            if (photoName.isNotBlank()) {
                PhotoStore.delete(this, photoName)
                photoName = ""
                renderPhoto()
            }
        }
        b.tvExpiry.setOnClickListener {
            pickDate(expiryAt ?: System.currentTimeMillis()) { picked ->
                expiryAt = Schedule.nextDayStart(picked) - 1L
                renderDates()
            }
        }
        b.tvClearExpiry.setOnClickListener { expiryAt = null; renderDates() }
        b.tvOpened.setOnClickListener {
            pickDate(openedAt ?: System.currentTimeMillis()) { picked -> openedAt = picked; renderDates() }
        }
        b.tvClearOpened.setOnClickListener { openedAt = null; renderDates() }
        b.btnCallDoctor.setOnClickListener {
            val ph = b.etDoctorPhone.text?.toString()?.trim().orEmpty()
            if (ph.isNotBlank()) Ui.openUrl(this, "tel:$ph")
        }
        b.btnCallPharmacy.setOnClickListener {
            val ph = b.etPharmacyPhone.text?.toString()?.trim().orEmpty()
            if (ph.isNotBlank()) Ui.openUrl(this, "tel:$ph")
        }

        DbIo.run({
            val inv = Db.getInventory(ownerType, ownerId)
            val title = InventoryLogic.ownerTitle(ownerType, ownerId)
            val alarms = InventoryLogic.ownerAlarms(ownerType, ownerId)
            Triple(inv, title, alarms)
        }, { (inv, title, alarms) ->
            if (isFinishing) return@run
            existing = inv
            alarmsNow = alarms
            b.tvTitle.text = title
            val form = InventoryLogic.ownerForm(ownerType, ownerId)
            b.etUnit.hint = MedForm.unit(form)
            if (inv != null) {
                alertMode = inv.alertMode
                expiryAt = inv.expiryAt
                openedAt = inv.openedAt
                photoName = inv.photoPath
                oldPhotoName = inv.photoPath
                b.etUnit.setText(inv.unit)
                b.etQuantity.setText(qtyText(inv.quantity))
                b.etRefill.setText(if (inv.refillAmount > 0.0) qtyText(inv.refillAmount) else "")
                b.etLowThreshold.setText(if (inv.lowThreshold > 0.0) qtyText(inv.lowThreshold) else "")
                b.etPostOpenDays.setText(inv.postOpenDays?.toString() ?: "")
                b.etRx.setText(inv.rxNumber)
                b.etRefills.setText(inv.refillsLeft?.toString() ?: "")
                b.etDoctorName.setText(inv.doctorName)
                b.etDoctorPhone.setText(inv.doctorPhone)
                b.etPharmacyName.setText(inv.pharmacyName)
                b.etPharmacyPhone.setText(inv.pharmacyPhone)
                b.btnDelete.visibility = View.VISIBLE
            }
            renderAlertMode()
            renderDates()
            renderPhoto()
            renderSummary(inv, alarms)
            updateCallButtons()
        })
    }

    private fun qtyText(v: Double): String {
        val r = Math.round(v * 100.0) / 100.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString().replace('.', ',')
    }

    private fun parseNum(s: String?): Double? = s?.trim()?.replace(',', '.')?.toDoubleOrNull()

    private fun renderAlertMode() {
        b.containerAlertMode.removeAllViews()
        val opts = listOf("once" to "Una vez", "every" to "Cada toma", "daily" to "Diario")
        b.containerAlertMode.addView(Kit.chipsRow(this, opts, alertMode) { v -> alertMode = v; renderAlertMode() })
    }

    private fun renderDates() {
        val df = java.text.SimpleDateFormat("d MMM yyyy", Ui.ES)
        b.tvExpiry.text = expiryAt?.let { "Caduca: " + df.format(Date(it)) } ?: "Sin fecha"
        b.tvClearExpiry.visibility = if (expiryAt != null) View.VISIBLE else View.GONE
        b.tvOpened.text = openedAt?.let { "Abierta: " + df.format(Date(it)) } ?: "Sin fecha"
        b.tvClearOpened.visibility = if (openedAt != null) View.VISIBLE else View.GONE
    }

    private fun renderPhoto() {
        val bmp = if (photoName.isNotBlank()) PhotoStore.bitmap(this, photoName, 700) else null
        if (bmp != null) {
            b.ivPhoto.setImageBitmap(bmp)
            b.ivPhoto.visibility = View.VISIBLE
            b.btnRemovePhoto.visibility = View.VISIBLE
        } else {
            b.ivPhoto.setImageDrawable(null)
            b.ivPhoto.visibility = View.GONE
            b.btnRemovePhoto.visibility = View.GONE
        }
    }

    private fun updateCallButtons() {
        b.btnCallDoctor.visibility = if (b.etDoctorPhone.text?.toString()?.trim().orEmpty().isNotBlank()) View.VISIBLE else View.GONE
        b.btnCallPharmacy.visibility = if (b.etPharmacyPhone.text?.toString()?.trim().orEmpty().isNotBlank()) View.VISIBLE else View.GONE
    }

    private fun renderSummary(inv: Inventory?, alarms: List<com.quicksigma.medicalclock.data.Alarm>) {
        val now = System.currentTimeMillis()
        b.btnOrder.visibility = if (inv != null) View.VISIBLE else View.GONE
        if (inv == null) {
            b.tvSummary.text = "Sin inventario todavía. Guarda cantidades para ver una estimación de agotamiento y recibir avisos locales."
            return
        }
        val sb = StringBuilder()
        sb.append(InventoryLogic.statusLine(inv, alarms, now))
        val runOut = InventoryLogic.runOutAt(inv, alarms, now)
        if (runOut != null) {
            val days = InventoryLogic.daysLeft(inv, alarms)?.toInt() ?: 0
            sb.append(" · ≈ se agota el ${Adherence.formatDate(runOut)} ($days d)")
        }
        if (!alarms.any { it.enabled }) sb.append(" · sin alarmas activas")
        b.tvSummary.text = sb.toString()
    }

    private fun showPillboxDialog() {
        val alarms = alarmsNow
        if (InventoryLogic.dailyUsage(alarms) <= 0.0) {
            Ui.toast(this, "No hay tomas activas para calcular el pastillero")
            return
        }
        val days = intArrayOf(7, 14, 28, 30)
        val form = InventoryLogic.ownerForm(ownerType, ownerId)
        val unit = InventoryLogic.effectiveUnit(existing ?: Inventory(ownerType, ownerId), form)
        val labels = days.map { d ->
            val u = InventoryLogic.pillboxUnits(alarms, d)
            "$d días · +${InventoryLogic.fmtQty(u)} $unit"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Cargar pastillero")
            .setItems(labels) { _, which ->
                val d = days[which]
                val added = InventoryLogic.pillboxUnits(alarms, d)
                if (added <= 0.0) { Ui.toast(this, "Sin tomas para cargar"); return@setItems }
                val current = parseNum(b.etQuantity.text?.toString()) ?: 0.0
                val newQty = InventoryLogic.pillboxNewQuantity(current, alarms, d)
                b.etQuantity.setText(qtyText(newQty))
                renderSummary(existing?.copy(quantity = newQty), alarms)
                Ui.toast(this, "Pastillero: +${InventoryLogic.fmtQty(added)} $unit ($d días). Guarda para aplicar.")
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun pickDate(initial: Long, onPicked: (Long) -> Unit) {
        val c = Calendar.getInstance(); c.timeInMillis = initial
        DatePickerDialog(this, { _, y, m, d ->
            val cal = Calendar.getInstance()
            cal.set(y, m, d, 0, 0, 0); cal.set(Calendar.MILLISECOND, 0)
            onPicked(cal.timeInMillis)
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun save() {
        val qty = parseNum(b.etQuantity.text?.toString()) ?: 0.0
        val refill = parseNum(b.etRefill.text?.toString()) ?: 0.0
        val low = parseNum(b.etLowThreshold.text?.toString()) ?: 0.0
        val postDays = b.etPostOpenDays.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
        if (qty < 0.0 || refill < 0.0 || low < 0.0) { Ui.toast(this, "Las cantidades no pueden ser negativas"); return }
        if (b.etPostOpenDays.text?.toString()?.trim()?.isNotEmpty() == true && (postDays == null || postDays !in 1..3650)) {
            Ui.toast(this, "Días tras abrir: escribe un número entre 1 y 3650"); return
        }
        val refills = b.etRefills.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.toIntOrNull()
        if (b.etRefills.text?.toString()?.trim()?.isNotEmpty() == true && (refills == null || refills < 0)) {
            Ui.toast(this, "Repeticiones: escribe un número (0 o más)"); return
        }
        if (openedAt != null && postDays == null) {
            // sin días tras apertura no hay fecha derivada; se permite igual
        }
        val old = existing
        val inv = Inventory(
            ownerType = ownerType, ownerId = ownerId,
            unit = b.etUnit.text?.toString()?.trim().orEmpty(),
            quantity = qty, refillAmount = refill, lowThreshold = low,
            expiryAt = expiryAt, openedAt = openedAt, postOpenDays = postDays,
            alertMode = alertMode, lastAlertAt = old?.lastAlertAt ?: 0L,
            rxNumber = b.etRx.text?.toString()?.trim().orEmpty(), refillsLeft = refills,
            doctorName = b.etDoctorName.text?.toString()?.trim().orEmpty(),
            doctorPhone = b.etDoctorPhone.text?.toString()?.trim().orEmpty(),
            pharmacyName = b.etPharmacyName.text?.toString()?.trim().orEmpty(),
            pharmacyPhone = b.etPharmacyPhone.text?.toString()?.trim().orEmpty(),
            photoPath = photoName,
        )
        b.btnSave.isEnabled = false
        DbIo.run({
            Db.upsertInventory(inv)
            InventoryAlerts.checkAndNotify(this)
            Backup.autoBackup(this, force = true)
        }, {
            Ui.toast(this, "Inventario guardado")
            finish()
        })
    }

    private fun confirmDelete() {
        Ui.confirm(this, "Eliminar inventario", "Se borrarán stock, receta y foto de este medicamento. El historial de tomas se conserva.", "Eliminar") {
            DbIo.run({
                Db.deleteInventory(ownerType, ownerId)
                if (photoName.isNotBlank()) PhotoStore.delete(this, photoName)
            }, { finish() })
        }
    }

    private fun showOrderDialog() {
        val labels = arrayOf("15 días", "30 días", "60 días", "90 días")
        val days = intArrayOf(15, 30, 60, 90)
        AlertDialog.Builder(this)
            .setTitle("Pedido de receta")
            .setItems(labels) { _, which ->
                DbIo.run({ InventoryLogic.refillOrderText(days[which]) }) { text ->
                    Ui.shareText(this, "Pedido de receta MedicalClock", text)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}