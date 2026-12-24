package com.quicksigma.medicalclock.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MedicalDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "medicalclock.db", null, 4) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE diagnoses(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL DEFAULT '',
                declared_on TEXT,
                description TEXT NOT NULL DEFAULT '',
                description_source TEXT,
                description_url TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE treatments(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                diagnosis_id INTEGER NOT NULL REFERENCES diagnoses(id) ON DELETE CASCADE,
                type TEXT NOT NULL,
                title TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                med_active TEXT NOT NULL DEFAULT '',
                med_presentation TEXT NOT NULL DEFAULT '',
                med_lab TEXT NOT NULL DEFAULT '',
                med_summary TEXT NOT NULL DEFAULT '',
                med_source TEXT,
                med_source_url TEXT,
                med_leaflet_url TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                form TEXT NOT NULL DEFAULT 'comprimido'
            )"""
        )
        db.execSQL(ALARMS_CREATE)
        db.execSQL(DOSE_LOG_CREATE)
        db.execSQL(INVENTORY_CREATE)
        db.execSQL("CREATE INDEX idx_treatments_diag ON treatments(diagnosis_id)")
        db.execSQL("CREATE INDEX idx_alarms_treat ON alarms(treatment_id)")
        db.execSQL("CREATE INDEX idx_logs_treat ON dose_log(treatment_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                """CREATE TABLE alarms_new(
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    treatment_id INTEGER REFERENCES treatments(id) ON DELETE CASCADE,
                    title TEXT NOT NULL DEFAULT '',
                    dose_label TEXT NOT NULL,
                    every_hours INTEGER NOT NULL,
                    start_minute INTEGER NOT NULL,
                    enabled INTEGER NOT NULL DEFAULT 1,
                    created_at INTEGER NOT NULL,
                    ended_at INTEGER
                )"""
            )
            db.execSQL(
                """INSERT INTO alarms_new(id, treatment_id, title, dose_label, every_hours, start_minute, enabled, created_at, ended_at)
                   SELECT id, treatment_id, '', dose_label, every_hours, start_minute, enabled, created_at, ended_at FROM alarms"""
            )
            db.execSQL("DROP TABLE alarms")
            db.execSQL("ALTER TABLE alarms_new RENAME TO alarms")
            db.execSQL("CREATE INDEX idx_alarms_treat ON alarms(treatment_id)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE treatments ADD COLUMN med_summary TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE treatments ADD COLUMN form TEXT NOT NULL DEFAULT 'comprimido'")
            for (col in listOf(
                "schedule_type TEXT NOT NULL DEFAULT 'interval'",
                "times_json TEXT NOT NULL DEFAULT ''",
                "weekdays INTEGER NOT NULL DEFAULT 127",
                "cycle_on INTEGER NOT NULL DEFAULT 0",
                "cycle_off INTEGER NOT NULL DEFAULT 0",
                "cycle_start INTEGER",
                "window_start INTEGER",
                "window_end INTEGER",
                "floating INTEGER NOT NULL DEFAULT 0",
                "every_days INTEGER NOT NULL DEFAULT 0",
                "plan_json TEXT NOT NULL DEFAULT ''",
                "start_date INTEGER",
                "end_date INTEGER",
                "dose_units REAL NOT NULL DEFAULT 1.0",
                "form TEXT NOT NULL DEFAULT 'comprimido'",
            )) {
                db.execSQL("ALTER TABLE alarms ADD COLUMN $col")
            }
            for (col in listOf(
                "reason TEXT NOT NULL DEFAULT ''",
                "by_whom TEXT NOT NULL DEFAULT ''",
                "note TEXT NOT NULL DEFAULT ''",
                "site TEXT NOT NULL DEFAULT ''",
                "original_acted_at INTEGER",
            )) {
                db.execSQL("ALTER TABLE dose_log ADD COLUMN $col")
            }
            db.execSQL(INVENTORY_CREATE)
        }
    }

    companion object {
        @Volatile private var instance: MedicalDb? = null

        private const val ALARMS_CREATE = """CREATE TABLE alarms(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            treatment_id INTEGER REFERENCES treatments(id) ON DELETE CASCADE,
            title TEXT NOT NULL DEFAULT '',
            dose_label TEXT NOT NULL,
            every_hours INTEGER NOT NULL,
            start_minute INTEGER NOT NULL,
            enabled INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL,
            ended_at INTEGER,
            schedule_type TEXT NOT NULL DEFAULT 'interval',
            times_json TEXT NOT NULL DEFAULT '',
            weekdays INTEGER NOT NULL DEFAULT 127,
            cycle_on INTEGER NOT NULL DEFAULT 0,
            cycle_off INTEGER NOT NULL DEFAULT 0,
            cycle_start INTEGER,
            window_start INTEGER,
            window_end INTEGER,
            floating INTEGER NOT NULL DEFAULT 0,
            every_days INTEGER NOT NULL DEFAULT 0,
            plan_json TEXT NOT NULL DEFAULT '',
            start_date INTEGER,
            end_date INTEGER,
            dose_units REAL NOT NULL DEFAULT 1.0,
            form TEXT NOT NULL DEFAULT 'comprimido'
        )"""

        private const val DOSE_LOG_CREATE = """CREATE TABLE dose_log(
            alarm_id INTEGER NOT NULL,
            treatment_id INTEGER NOT NULL,
            med_name TEXT NOT NULL,
            dose_label TEXT NOT NULL,
            scheduled_at INTEGER NOT NULL,
            action TEXT NOT NULL,
            acted_at INTEGER NOT NULL,
            reason TEXT NOT NULL DEFAULT '',
            by_whom TEXT NOT NULL DEFAULT '',
            note TEXT NOT NULL DEFAULT '',
            site TEXT NOT NULL DEFAULT '',
            original_acted_at INTEGER,
            PRIMARY KEY(alarm_id, scheduled_at)
        )"""

        private const val INVENTORY_CREATE = """CREATE TABLE IF NOT EXISTS inventory(
            owner_type TEXT NOT NULL,
            owner_id INTEGER NOT NULL,
            unit TEXT NOT NULL DEFAULT '',
            quantity REAL NOT NULL DEFAULT 0,
            refill_amount REAL NOT NULL DEFAULT 0,
            low_threshold REAL NOT NULL DEFAULT 0,
            expiry_at INTEGER,
            opened_at INTEGER,
            post_open_days INTEGER,
            alert_mode TEXT NOT NULL DEFAULT 'once',
            last_alert_at INTEGER NOT NULL DEFAULT 0,
            rx_number TEXT NOT NULL DEFAULT '',
            refills_left INTEGER,
            doctor_name TEXT NOT NULL DEFAULT '',
            doctor_phone TEXT NOT NULL DEFAULT '',
            pharmacy_name TEXT NOT NULL DEFAULT '',
            pharmacy_phone TEXT NOT NULL DEFAULT '',
            photo_path TEXT NOT NULL DEFAULT '',
            PRIMARY KEY(owner_type, owner_id)
        )"""

        fun init(ctx: Context) {
            if (instance == null) synchronized(this) {
                if (instance == null) instance = MedicalDb(ctx)
            }
        }

        fun get(ctx: Context): MedicalDb {
            init(ctx)
            return instance!!
        }
    }
}

/** Acceso a datos. Todos los métodos son síncronos: llamar desde DbIo (fuera del hilo principal). */
object Db {
    private lateinit var appCtx: Context

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        MedicalDb.init(ctx)
    }

    private fun db(): SQLiteDatabase = MedicalDb.get(appCtx).writableDatabase

    private fun Cursor.s(col: String): String {
        val i = getColumnIndex(col)
        return if (i < 0 || isNull(i)) "" else getString(i)
    }

    private fun Cursor.sn(col: String): String? {
        val i = getColumnIndex(col)
        return if (i < 0 || isNull(i)) null else getString(i)
    }

    private fun Cursor.i(col: String, def: Int = 0): Int {
        val i = getColumnIndex(col)
        return if (i < 0 || isNull(i)) def else getInt(i)
    }

    private fun Cursor.l(col: String, def: Long = 0L): Long {
        val i = getColumnIndex(col)
        return if (i < 0 || isNull(i)) def else getLong(i)
    }

    private fun Cursor.d(col: String, def: Double = 0.0): Double {
        val i = getColumnIndex(col)
        return if (i < 0 || isNull(i)) def else getDouble(i)
    }

    // ---------------- Diagnósticos ----------------
    private fun readDiagnosis(c: Cursor): Diagnosis = Diagnosis(
        id = c.l("id"),
        name = c.s("name"),
        declaredOn = c.sn("declared_on"),
        description = c.s("description"),
        descriptionSource = c.sn("description_source"),
        descriptionUrl = c.sn("description_url"),
        createdAt = c.l("created_at"),
        updatedAt = c.l("updated_at"),
        treatmentCount = if (c.getColumnIndex("tcount") >= 0) c.i("tcount") else 0,
        alarmCount = if (c.getColumnIndex("acount") >= 0) c.i("acount") else 0,
    )

    fun listDiagnoses(query: String? = null): List<Diagnosis> {
        val sql = StringBuilder(
            """SELECT d.*,
               (SELECT COUNT(*) FROM treatments t WHERE t.diagnosis_id = d.id) AS tcount,
               (SELECT COUNT(*) FROM alarms a JOIN treatments t ON t.id = a.treatment_id
                 WHERE t.diagnosis_id = d.id AND a.ended_at IS NULL AND a.enabled = 1) AS acount
               FROM diagnoses d"""
        )
        val args = ArrayList<String>()
        if (!query.isNullOrBlank()) {
            sql.append(" WHERE d.name LIKE ? OR d.description LIKE ?")
            val like = "%" + query.trim() + "%"
            args.add(like); args.add(like)
        }
        sql.append(" ORDER BY d.updated_at DESC, d.id DESC")
        val out = ArrayList<Diagnosis>()
        db().rawQuery(sql.toString(), args.toTypedArray()).use { c ->
            while (c.moveToNext()) out.add(readDiagnosis(c))
        }
        return out
    }

    fun getDiagnosis(id: Long): Diagnosis? {
        db().rawQuery("SELECT * FROM diagnoses WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) readDiagnosis(c) else null
        }
    }

    fun insertDiagnosis(name: String, declaredOn: String?, description: String, source: String?, url: String?): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("name", name.trim())
            if (declaredOn != null) put("declared_on", declaredOn) else putNull("declared_on")
            put("description", description.trim())
            if (source != null) put("description_source", source) else putNull("description_source")
            if (url != null) put("description_url", url) else putNull("description_url")
            put("created_at", now); put("updated_at", now)
        }
        return db().insert("diagnoses", null, cv)
    }

    fun updateDiagnosis(id: Long, name: String, declaredOn: String?, description: String, source: String?, url: String?) {
        val cv = ContentValues().apply {
            put("name", name.trim())
            if (declaredOn != null) put("declared_on", declaredOn) else putNull("declared_on")
            put("description", description.trim())
            if (source != null) put("description_source", source) else putNull("description_source")
            if (url != null) put("description_url", url) else putNull("description_url")
            put("updated_at", System.currentTimeMillis())
        }
        db().update("diagnoses", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteDiagnosis(id: Long) {
        val d = db()
        d.beginTransaction()
        try {
            val tids = ArrayList<String>()
            d.rawQuery("SELECT id FROM treatments WHERE diagnosis_id = ?", arrayOf(id.toString())).use { c ->
                while (c.moveToNext()) tids.add(c.getLong(0).toString())
            }
            for (tid in tids) {
                d.delete("inventory", "owner_type = 'treatment' AND owner_id = ?", arrayOf(tid))
            }
            d.execSQL(
                "DELETE FROM dose_log WHERE treatment_id IN (SELECT id FROM treatments WHERE diagnosis_id = ?)",
                arrayOf(id)
            )
            d.execSQL("DELETE FROM inventory WHERE owner_type = 'alarm' AND owner_id IN (SELECT id FROM alarms WHERE treatment_id IN (SELECT id FROM treatments WHERE diagnosis_id = ?))", arrayOf(id))
            d.delete("diagnoses", "id = ?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------------- Tratamientos ----------------
    private fun readTreatment(c: Cursor): Treatment = Treatment(
        id = c.l("id"),
        diagnosisId = c.l("diagnosis_id"),
        type = c.s("type"),
        title = c.s("title"),
        notes = c.s("notes"),
        medActive = c.s("med_active"),
        medPresentation = c.s("med_presentation"),
        medLab = c.s("med_lab"),
        medSummary = c.s("med_summary"),
        medSource = c.sn("med_source"),
        medSourceUrl = c.sn("med_source_url"),
        medLeafletUrl = c.sn("med_leaflet_url"),
        createdAt = c.l("created_at"),
        updatedAt = c.l("updated_at"),
        form = c.s("form").ifBlank { MedForm.COMPRIMIDO },
    )

    fun listTreatments(diagnosisId: Long): List<Treatment> {
        val out = ArrayList<Treatment>()
        db().rawQuery(
            "SELECT * FROM treatments WHERE diagnosis_id = ? ORDER BY CASE type WHEN 'medicamento' THEN 0 WHEN 'indicacion' THEN 1 ELSE 2 END, id ASC",
            arrayOf(diagnosisId.toString())
        ).use { c -> while (c.moveToNext()) out.add(readTreatment(c)) }
        return out
    }

    fun getTreatment(id: Long): Treatment? {
        db().rawQuery("SELECT * FROM treatments WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) readTreatment(c) else null
        }
    }

    fun insertTreatment(t: Treatment): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("diagnosis_id", t.diagnosisId)
            put("type", t.type)
            put("title", t.title.trim())
            put("notes", t.notes.trim())
            put("med_active", t.medActive.trim())
            put("med_presentation", t.medPresentation.trim())
            put("med_lab", t.medLab.trim())
            put("med_summary", t.medSummary.trim())
            put("med_source", t.medSource)
            put("med_source_url", t.medSourceUrl)
            put("med_leaflet_url", t.medLeafletUrl)
            put("form", t.form.ifBlank { MedForm.COMPRIMIDO })
            put("created_at", now); put("updated_at", now)
        }
        return db().insert("treatments", null, cv)
    }

    fun updateTreatment(t: Treatment) {
        val cv = ContentValues().apply {
            put("title", t.title.trim())
            put("notes", t.notes.trim())
            put("med_active", t.medActive.trim())
            put("med_presentation", t.medPresentation.trim())
            put("med_lab", t.medLab.trim())
            put("med_summary", t.medSummary.trim())
            put("med_source", t.medSource)
            put("med_source_url", t.medSourceUrl)
            put("med_leaflet_url", t.medLeafletUrl)
            put("form", t.form.ifBlank { MedForm.COMPRIMIDO })
            put("updated_at", System.currentTimeMillis())
        }
        db().update("treatments", cv, "id = ?", arrayOf(t.id.toString()))
    }

    fun deleteTreatment(id: Long) {
        val d = db()
        d.beginTransaction()
        try {
            d.delete("inventory", "owner_type = 'treatment' AND owner_id = ?", arrayOf(id.toString()))
            d.delete("dose_log", "treatment_id = ?", arrayOf(id.toString()))
            d.delete("treatments", "id = ?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------------- Alarmas ----------------
    private fun readAlarm(c: Cursor): Alarm = Alarm(
        id = c.l("id"),
        treatmentId = if (c.getColumnIndex("treatment_id") < 0 || c.isNull(c.getColumnIndex("treatment_id"))) 0L else c.l("treatment_id"),
        title = c.s("title"),
        doseLabel = c.s("dose_label"),
        everyHours = c.i("every_hours", 24),
        startMinute = c.i("start_minute", 480),
        enabled = c.i("enabled", 1) == 1,
        createdAt = c.l("created_at"),
        endedAt = if (c.getColumnIndex("ended_at") >= 0 && !c.isNull(c.getColumnIndex("ended_at"))) c.l("ended_at") else null,
        scheduleType = c.s("schedule_type").ifBlank { ScheduleType.INTERVAL },
        timesJson = c.s("times_json"),
        weekdaysMask = c.i("weekdays", 127),
        cycleOn = c.i("cycle_on"),
        cycleOff = c.i("cycle_off"),
        cycleStart = if (c.getColumnIndex("cycle_start") >= 0 && !c.isNull(c.getColumnIndex("cycle_start"))) c.l("cycle_start") else null,
        windowStart = if (c.getColumnIndex("window_start") >= 0 && !c.isNull(c.getColumnIndex("window_start"))) c.i("window_start") else null,
        windowEnd = if (c.getColumnIndex("window_end") >= 0 && !c.isNull(c.getColumnIndex("window_end"))) c.i("window_end") else null,
        floating = c.i("floating") == 1,
        everyDays = c.i("every_days"),
        planJson = c.s("plan_json"),
        startDate = if (c.getColumnIndex("start_date") >= 0 && !c.isNull(c.getColumnIndex("start_date"))) c.l("start_date") else null,
        endDate = if (c.getColumnIndex("end_date") >= 0 && !c.isNull(c.getColumnIndex("end_date"))) c.l("end_date") else null,
        doseUnits = c.d("dose_units", 1.0).let { if (it <= 0.0) 1.0 else it },
        form = c.s("form").ifBlank { MedForm.COMPRIMIDO },
    )

    private fun alarmCv(a: Alarm, includeId: Boolean = false, idOverride: Long? = null): ContentValues = ContentValues().apply {
        if (includeId) put("id", idOverride ?: a.id)
        if (a.treatmentId > 0) put("treatment_id", a.treatmentId) else putNull("treatment_id")
        put("title", a.title.trim())
        put("dose_label", a.doseLabel.trim())
        put("every_hours", a.everyHours.coerceIn(1, 72))
        put("start_minute", a.startMinute.coerceIn(0, 1439))
        put("enabled", if (a.enabled) 1 else 0)
        put("created_at", a.createdAt)
        if (a.endedAt != null) put("ended_at", a.endedAt) else putNull("ended_at")
        put("schedule_type", a.scheduleType)
        put("times_json", a.timesJson)
        put("weekdays", a.weekdaysMask)
        put("cycle_on", a.cycleOn)
        put("cycle_off", a.cycleOff)
        if (a.cycleStart != null) put("cycle_start", a.cycleStart) else putNull("cycle_start")
        if (a.windowStart != null) put("window_start", a.windowStart) else putNull("window_start")
        if (a.windowEnd != null) put("window_end", a.windowEnd) else putNull("window_end")
        put("floating", if (a.floating) 1 else 0)
        put("every_days", a.everyDays)
        put("plan_json", a.planJson)
        if (a.startDate != null) put("start_date", a.startDate) else putNull("start_date")
        if (a.endDate != null) put("end_date", a.endDate) else putNull("end_date")
        put("dose_units", a.doseUnits)
        put("form", a.form.ifBlank { MedForm.COMPRIMIDO })
    }

    fun listAlarms(treatmentId: Long, includeEnded: Boolean = false): List<Alarm> {
        val out = ArrayList<Alarm>()
        val where = if (includeEnded) "treatment_id = ?" else "treatment_id = ? AND ended_at IS NULL"
        db().rawQuery("SELECT * FROM alarms WHERE $where ORDER BY id ASC", arrayOf(treatmentId.toString())).use { c ->
            while (c.moveToNext()) out.add(readAlarm(c))
        }
        return out
    }

    fun allAlarms(): List<Alarm> {
        val out = ArrayList<Alarm>()
        db().rawQuery("SELECT * FROM alarms ORDER BY id ASC", null).use { c -> while (c.moveToNext()) out.add(readAlarm(c)) }
        return out
    }

    fun activeAlarms(): List<Alarm> {
        val out = ArrayList<Alarm>()
        db().rawQuery("SELECT * FROM alarms WHERE ended_at IS NULL AND enabled = 1 ORDER BY id ASC", null).use { c ->
            while (c.moveToNext()) out.add(readAlarm(c))
        }
        return out
    }

    fun getAlarm(id: Long): Alarm? {
        db().rawQuery("SELECT * FROM alarms WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) readAlarm(c) else null
        }
    }

    fun insertAlarm(a: Alarm): Long {
        val now = System.currentTimeMillis()
        val copy = a.copy(enabled = true, endedAt = null, createdAt = if (a.createdAt == 0L) now else a.createdAt)
        return db().insert("alarms", null, alarmCv(copy))
    }

    fun updateAlarm(a: Alarm) {
        db().update("alarms", alarmCv(a), "id = ?", arrayOf(a.id.toString()))
    }

    fun updateStandaloneAlarm(id: Long, title: String, doseLabel: String, everyHours: Int, startMinute: Int) {
        val cur = getAlarm(id) ?: return
        updateAlarm(cur.copy(title = title.trim(), doseLabel = doseLabel.trim(), everyHours = everyHours, startMinute = startMinute))
    }

    /** Alarmas vigentes (no terminadas): incluye activas y pausadas, con o sin tratamiento. */
    fun alarmsWithMeta(): List<AlarmWithMeta> =
        allAlarms().filter { it.endedAt == null }.map { a ->
            AlarmWithMeta(a, if (a.treatmentId > 0) getTreatment(a.treatmentId) else null)
        }

    fun activeAlarmsWithMeta(): List<AlarmWithMeta> =
        alarmsWithMeta().filter { it.alarm.enabled }

    fun setAlarmEnabled(id: Long, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        db().update("alarms", cv, "id = ?", arrayOf(id.toString()))
    }

    fun endAlarm(id: Long, endedAt: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("enabled", 0)
            put("ended_at", endedAt)
        }
        db().update("alarms", cv, "id = ?", arrayOf(id.toString()))
    }

    // ---------------- Inventario ----------------
    private fun readInventory(c: Cursor): Inventory = Inventory(
        ownerType = c.s("owner_type"),
        ownerId = c.l("owner_id"),
        unit = c.s("unit"),
        quantity = c.d("quantity"),
        refillAmount = c.d("refill_amount"),
        lowThreshold = c.d("low_threshold"),
        expiryAt = if (!c.isNull(c.getColumnIndex("expiry_at"))) c.l("expiry_at") else null,
        openedAt = if (!c.isNull(c.getColumnIndex("opened_at"))) c.l("opened_at") else null,
        postOpenDays = if (!c.isNull(c.getColumnIndex("post_open_days"))) c.i("post_open_days") else null,
        alertMode = c.s("alert_mode").ifBlank { "once" },
        lastAlertAt = c.l("last_alert_at"),
        rxNumber = c.s("rx_number"),
        refillsLeft = if (!c.isNull(c.getColumnIndex("refills_left"))) c.i("refills_left") else null,
        doctorName = c.s("doctor_name"),
        doctorPhone = c.s("doctor_phone"),
        pharmacyName = c.s("pharmacy_name"),
        pharmacyPhone = c.s("pharmacy_phone"),
        photoPath = c.s("photo_path"),
    )

    private fun inventoryCv(inv: Inventory): ContentValues = ContentValues().apply {
        put("owner_type", inv.ownerType)
        put("owner_id", inv.ownerId)
        put("unit", inv.unit)
        put("quantity", inv.quantity)
        put("refill_amount", inv.refillAmount)
        put("low_threshold", inv.lowThreshold)
        if (inv.expiryAt != null) put("expiry_at", inv.expiryAt) else putNull("expiry_at")
        if (inv.openedAt != null) put("opened_at", inv.openedAt) else putNull("opened_at")
        if (inv.postOpenDays != null) put("post_open_days", inv.postOpenDays) else putNull("post_open_days")
        put("alert_mode", inv.alertMode)
        put("last_alert_at", inv.lastAlertAt)
        put("rx_number", inv.rxNumber)
        if (inv.refillsLeft != null) put("refills_left", inv.refillsLeft) else putNull("refills_left")
        put("doctor_name", inv.doctorName)
        put("doctor_phone", inv.doctorPhone)
        put("pharmacy_name", inv.pharmacyName)
        put("pharmacy_phone", inv.pharmacyPhone)
        put("photo_path", inv.photoPath)
    }

    fun getInventory(ownerType: String, ownerId: Long): Inventory? {
        db().rawQuery("SELECT * FROM inventory WHERE owner_type = ? AND owner_id = ?", arrayOf(ownerType, ownerId.toString())).use { c ->
            return if (c.moveToFirst()) readInventory(c) else null
        }
    }

    fun allInventories(): List<Inventory> {
        val out = ArrayList<Inventory>()
        db().rawQuery("SELECT * FROM inventory ORDER BY owner_type, owner_id", null).use { c ->
            while (c.moveToNext()) out.add(readInventory(c))
        }
        return out
    }

    fun upsertInventory(inv: Inventory) {
        val old = getInventory(inv.ownerType, inv.ownerId)
        var copy = inv
        // Si se repone por encima del umbral, se rearma el aviso de stock bajo.
        if (old != null && inv.quantity > old.quantity && inv.quantity > inv.lowThreshold) {
            copy = inv.copy(lastAlertAt = 0L)
        } else if (old == null && inv.quantity > inv.lowThreshold) {
            copy = inv.copy(lastAlertAt = 0L)
        }
        db().insertWithOnConflict("inventory", null, inventoryCv(copy), SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteInventory(ownerType: String, ownerId: Long) {
        db().delete("inventory", "owner_type = ? AND owner_id = ?", arrayOf(ownerType, ownerId.toString()))
    }

    private fun adjustStockForAlarm(d: SQLiteDatabase, alarm: Alarm, delta: Double) {
        if (delta == 0.0) return
        val ownerType = if (alarm.treatmentId > 0) "treatment" else "alarm"
        val ownerId = if (alarm.treatmentId > 0) alarm.treatmentId else alarm.id
        var qty = 0.0
        var threshold = 0.0
        var exists = false
        d.rawQuery("SELECT quantity, low_threshold FROM inventory WHERE owner_type = ? AND owner_id = ?", arrayOf(ownerType, ownerId.toString())).use { c ->
            if (c.moveToFirst()) { exists = true; qty = c.getDouble(0); threshold = c.getDouble(1) }
        }
        if (!exists) return
        val newQty = maxOf(0.0, qty + delta)
        val cv = ContentValues().apply {
            put("quantity", newQty)
            if (newQty > threshold && qty <= threshold) put("last_alert_at", 0L)
        }
        d.update("inventory", cv, "owner_type = ? AND owner_id = ?", arrayOf(ownerType, ownerId.toString()))
    }

    // ---------------- Registro de tomas ----------------
    private fun readLog(c: Cursor): DoseLog = DoseLog(
        alarmId = c.l("alarm_id"),
        treatmentId = c.l("treatment_id"),
        medName = c.s("med_name"),
        doseLabel = c.s("dose_label"),
        scheduledAt = c.l("scheduled_at"),
        action = c.s("action"),
        actedAt = c.l("acted_at"),
        reason = c.s("reason"),
        byWhom = c.s("by_whom"),
        note = c.s("note"),
        site = c.s("site"),
        originalActedAt = if (c.getColumnIndex("original_acted_at") >= 0 && !c.isNull(c.getColumnIndex("original_acted_at"))) c.l("original_acted_at") else null,
    )

    private fun logCv(l: DoseLog): ContentValues = ContentValues().apply {
        put("alarm_id", l.alarmId)
        put("treatment_id", l.treatmentId)
        put("med_name", l.medName)
        put("dose_label", l.doseLabel)
        put("scheduled_at", l.scheduledAt)
        put("action", l.action)
        put("acted_at", l.actedAt)
        put("reason", l.reason)
        put("by_whom", l.byWhom)
        put("note", l.note)
        put("site", l.site)
        if (l.originalActedAt != null) put("original_acted_at", l.originalActedAt) else putNull("original_acted_at")
    }

    fun getLog(alarmId: Long, scheduledAt: Long): DoseLog? {
        db().rawQuery("SELECT * FROM dose_log WHERE alarm_id = ? AND scheduled_at = ?", arrayOf(alarmId.toString(), scheduledAt.toString())).use { c ->
            return if (c.moveToFirst()) readLog(c) else null
        }
    }

    fun logDose(
        alarmId: Long, treatmentId: Long, medName: String, doseLabel: String,
        scheduledAt: Long, action: String, actedAt: Long = System.currentTimeMillis(),
        reason: String = "", byWhom: String = "", note: String = "", site: String = "",
    ) {
        val d = db()
        d.beginTransaction()
        try {
            val prev = getLog(alarmId, scheduledAt)
            val alarm = getAlarm(alarmId)
            val wasTaken = prev?.action == "taken"
            val isTaken = action == "taken"
            if (alarm != null && wasTaken != isTaken) {
                adjustStockForAlarm(d, alarm, if (isTaken) -alarm.doseUnits else alarm.doseUnits)
            }
            val original = when {
                prev == null -> null
                prev.originalActedAt != null -> prev.originalActedAt
                prev.actedAt != actedAt -> prev.actedAt
                else -> null
            }
            val log = DoseLog(alarmId, treatmentId, medName, doseLabel, scheduledAt, action, actedAt, reason, byWhom, note, site, original)
            d.insertWithOnConflict("dose_log", null, logCv(log), SQLiteDatabase.CONFLICT_REPLACE)
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    fun deleteLog(alarmId: Long, scheduledAt: Long) {
        val d = db()
        d.beginTransaction()
        try {
            val prev = getLog(alarmId, scheduledAt)
            val alarm = getAlarm(alarmId)
            if (prev != null && prev.action == "taken" && alarm != null) {
                adjustStockForAlarm(d, alarm, alarm.doseUnits)
            }
            d.delete("dose_log", "alarm_id = ? AND scheduled_at = ?", arrayOf(alarmId.toString(), scheduledAt.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    fun logsForTreatment(treatmentId: Long): List<DoseLog> {
        val out = ArrayList<DoseLog>()
        db().rawQuery("SELECT * FROM dose_log WHERE treatment_id = ? ORDER BY scheduled_at ASC", arrayOf(treatmentId.toString())).use { c ->
            while (c.moveToNext()) out.add(readLog(c))
        }
        return out
    }

    fun allLogs(): List<DoseLog> {
        val out = ArrayList<DoseLog>()
        db().rawQuery("SELECT * FROM dose_log ORDER BY scheduled_at ASC", null).use { c -> while (c.moveToNext()) out.add(readLog(c)) }
        return out
    }

    fun recentLogs(limit: Int = 8): List<DoseLog> {
        val out = ArrayList<DoseLog>()
        db().rawQuery("SELECT * FROM dose_log ORDER BY acted_at DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(readLog(c))
        }
        return out
    }

    fun allTreatments(): List<Treatment> {
        val out = ArrayList<Treatment>()
        db().rawQuery("SELECT * FROM treatments ORDER BY diagnosis_id ASC, CASE type WHEN 'medicamento' THEN 0 WHEN 'indicacion' THEN 1 ELSE 2 END, id ASC", null).use { c ->
            while (c.moveToNext()) out.add(readTreatment(c))
        }
        return out
    }

    // ---------------- Respaldo / importación ----------------
    private fun diagCv(diag: Diagnosis, idOverride: Long? = null): ContentValues = ContentValues().apply {
        put("id", idOverride ?: diag.id)
        put("name", diag.name)
        if (diag.declaredOn != null) put("declared_on", diag.declaredOn) else putNull("declared_on")
        put("description", diag.description)
        if (diag.descriptionSource != null) put("description_source", diag.descriptionSource) else putNull("description_source")
        if (diag.descriptionUrl != null) put("description_url", diag.descriptionUrl) else putNull("description_url")
        put("created_at", diag.createdAt)
        put("updated_at", diag.updatedAt)
    }

    private fun treatmentCv(t: Treatment, idOverride: Long? = null, diagOverride: Long? = null): ContentValues = ContentValues().apply {
        put("id", idOverride ?: t.id); put("diagnosis_id", diagOverride ?: t.diagnosisId); put("type", t.type)
        put("title", t.title); put("notes", t.notes)
        put("med_active", t.medActive); put("med_presentation", t.medPresentation); put("med_lab", t.medLab)
        put("med_summary", t.medSummary)
        put("med_source", t.medSource); put("med_source_url", t.medSourceUrl); put("med_leaflet_url", t.medLeafletUrl)
        put("form", t.form.ifBlank { MedForm.COMPRIMIDO })
        put("created_at", t.createdAt); put("updated_at", t.updatedAt)
    }

    fun replaceAll(
        diags: List<Triple<Diagnosis, String?, String?>>, treatments: List<Treatment>, alarms: List<Alarm>,
        logs: List<DoseLog>, inventories: List<Inventory> = emptyList(),
    ) {
        val d = db()
        d.beginTransaction()
        try {
            d.delete("inventory", null, null)
            d.delete("dose_log", null, null)
            d.delete("alarms", null, null)
            d.delete("treatments", null, null)
            d.delete("diagnoses", null, null)
            for ((diag, _, _) in diags) d.insertOrThrow("diagnoses", null, diagCv(diag))
            for (t in treatments) d.insertOrThrow("treatments", null, treatmentCv(t))
            for (a in alarms) d.insertOrThrow("alarms", null, alarmCv(a, includeId = true))
            for (l in logs) d.insertWithOnConflict("dose_log", null, logCv(l), SQLiteDatabase.CONFLICT_REPLACE)
            for (inv in inventories) d.insertWithOnConflict("inventory", null, inventoryCv(inv), SQLiteDatabase.CONFLICT_REPLACE)
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    /** Fusiona un respaldo con los datos actuales creando IDs nuevos (conserva todo lo existente). */
    fun mergeAll(
        diags: List<Diagnosis>, treatments: List<Treatment>, alarms: List<Alarm>,
        logs: List<DoseLog>, inventories: List<Inventory>,
    ): Long {
        val d = db()
        var maxId = 0L
        for (table in listOf("diagnoses", "treatments", "alarms")) {
            d.rawQuery("SELECT COALESCE(MAX(id), 0) FROM $table", null).use { c -> if (c.moveToFirst()) maxId = maxOf(maxId, c.getLong(0)) }
        }
        val off = maxId + 1
        d.beginTransaction()
        try {
            for (diag in diags) {
                d.insertOrThrow("diagnoses", null, diagCv(diag, idOverride = (if (diag.id > 0) diag.id else 1L) + off))
            }
            for (t in treatments) {
                val newDiag = (t.diagnosisId + off)
                val newId = (t.id + off)
                d.insertOrThrow("treatments", null, treatmentCv(t.copy(medSource = t.medSource, medSourceUrl = t.medSourceUrl, medLeafletUrl = t.medLeafletUrl), idOverride = newId, diagOverride = newDiag))
            }
            for (a in alarms) {
                val newTreat = if (a.treatmentId > 0) a.treatmentId + off else 0L
                d.insertOrThrow("alarms", null, alarmCv(a.copy(treatmentId = newTreat), includeId = true, idOverride = a.id + off))
            }
            for (l in logs) {
                val newLog = l.copy(alarmId = l.alarmId + off, treatmentId = if (l.treatmentId > 0) l.treatmentId + off else 0L)
                d.insertWithOnConflict("dose_log", null, logCv(newLog), SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (inv in inventories) {
                val newInv = inv.copy(ownerId = inv.ownerId + off)
                d.insertWithOnConflict("inventory", null, inventoryCv(newInv), SQLiteDatabase.CONFLICT_REPLACE)
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        return off
    }
}