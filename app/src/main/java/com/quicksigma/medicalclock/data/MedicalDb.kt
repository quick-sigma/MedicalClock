package com.quicksigma.medicalclock.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class MedicalDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "medicalclock.db", null, 3) {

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
                updated_at INTEGER NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE alarms(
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
            """CREATE TABLE dose_log(
                alarm_id INTEGER NOT NULL,
                treatment_id INTEGER NOT NULL,
                med_name TEXT NOT NULL,
                dose_label TEXT NOT NULL,
                scheduled_at INTEGER NOT NULL,
                action TEXT NOT NULL,
                acted_at INTEGER NOT NULL,
                PRIMARY KEY(alarm_id, scheduled_at)
            )"""
        )
        db.execSQL("CREATE INDEX idx_treatments_diag ON treatments(diagnosis_id)")
        db.execSQL("CREATE INDEX idx_alarms_treat ON alarms(treatment_id)")
        db.execSQL("CREATE INDEX idx_logs_treat ON dose_log(treatment_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // v2: alarmas individuales (treatment_id nullable + title)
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
            // v3: resumen de referencia (fallback Wikipedia) en tratamientos
            db.execSQL("ALTER TABLE treatments ADD COLUMN med_summary TEXT NOT NULL DEFAULT ''")
        }
    }

    companion object {
        @Volatile private var instance: MedicalDb? = null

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

    // ---------------- Diagnósticos ----------------
    private fun readDiagnosis(c: Cursor): Diagnosis = Diagnosis(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        name = c.getString(c.getColumnIndexOrThrow("name")),
        declaredOn = if (c.isNull(c.getColumnIndexOrThrow("declared_on"))) null else c.getString(c.getColumnIndexOrThrow("declared_on")),
        description = c.getString(c.getColumnIndexOrThrow("description")),
        descriptionSource = if (c.isNull(c.getColumnIndexOrThrow("description_source"))) null else c.getString(c.getColumnIndexOrThrow("description_source")),
        descriptionUrl = if (c.isNull(c.getColumnIndexOrThrow("description_url"))) null else c.getString(c.getColumnIndexOrThrow("description_url")),
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
        treatmentCount = if (c.getColumnIndex("tcount") >= 0) c.getInt(c.getColumnIndexOrThrow("tcount")) else 0,
        alarmCount = if (c.getColumnIndex("acount") >= 0) c.getInt(c.getColumnIndexOrThrow("acount")) else 0,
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
            d.execSQL(
                "DELETE FROM dose_log WHERE treatment_id IN (SELECT id FROM treatments WHERE diagnosis_id = ?)",
                arrayOf(id)
            )
            d.delete("diagnoses", "id = ?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------------- Tratamientos ----------------
    private fun readTreatment(c: Cursor): Treatment {
        fun s(col: String, nullable: Boolean = false): String {
            val i = c.getColumnIndexOrThrow(col)
            return if (nullable && c.isNull(i)) "" else c.getString(i)
        }
        fun sn(col: String): String? {
            val i = c.getColumnIndexOrThrow(col)
            return if (c.isNull(i)) null else c.getString(i)
        }
        return Treatment(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            diagnosisId = c.getLong(c.getColumnIndexOrThrow("diagnosis_id")),
            type = s("type"),
            title = s("title"),
            notes = s("notes"),
            medActive = s("med_active"),
            medPresentation = s("med_presentation"),
            medLab = s("med_lab"),
            medSummary = s("med_summary"),
            medSource = sn("med_source"),
            medSourceUrl = sn("med_source_url"),
            medLeafletUrl = sn("med_leaflet_url"),
            createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
            updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at")),
        )
    }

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
            put("updated_at", System.currentTimeMillis())
        }
        db().update("treatments", cv, "id = ?", arrayOf(t.id.toString()))
    }

    fun deleteTreatment(id: Long) {
        val d = db()
        d.beginTransaction()
        try {
            d.delete("dose_log", "treatment_id = ?", arrayOf(id.toString()))
            d.delete("treatments", "id = ?", arrayOf(id.toString()))
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }

    // ---------------- Alarmas ----------------
    private fun readAlarm(c: Cursor): Alarm = Alarm(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        treatmentId = if (c.isNull(c.getColumnIndexOrThrow("treatment_id"))) 0L else c.getLong(c.getColumnIndexOrThrow("treatment_id")),
        title = c.getString(c.getColumnIndexOrThrow("title")) ?: "",
        doseLabel = c.getString(c.getColumnIndexOrThrow("dose_label")),
        everyHours = c.getInt(c.getColumnIndexOrThrow("every_hours")),
        startMinute = c.getInt(c.getColumnIndexOrThrow("start_minute")),
        enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) == 1,
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        endedAt = if (c.isNull(c.getColumnIndexOrThrow("ended_at"))) null else c.getLong(c.getColumnIndexOrThrow("ended_at")),
    )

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

    fun insertAlarm(treatmentId: Long, title: String, doseLabel: String, everyHours: Int, startMinute: Int): Long {
        val cv = ContentValues().apply {
            if (treatmentId > 0) put("treatment_id", treatmentId) else putNull("treatment_id")
            put("title", title.trim())
            put("dose_label", doseLabel.trim())
            put("every_hours", everyHours)
            put("start_minute", startMinute)
            put("enabled", 1)
            put("created_at", System.currentTimeMillis())
            putNull("ended_at")
        }
        return db().insert("alarms", null, cv)
    }

    fun updateAlarm(id: Long, doseLabel: String, everyHours: Int, startMinute: Int) {
        val cv = ContentValues().apply {
            put("dose_label", doseLabel.trim())
            put("every_hours", everyHours)
            put("start_minute", startMinute)
        }
        db().update("alarms", cv, "id = ?", arrayOf(id.toString()))
    }

    fun updateStandaloneAlarm(id: Long, title: String, doseLabel: String, everyHours: Int, startMinute: Int) {
        val cv = ContentValues().apply {
            put("title", title.trim())
            put("dose_label", doseLabel.trim())
            put("every_hours", everyHours)
            put("start_minute", startMinute)
        }
        db().update("alarms", cv, "id = ?", arrayOf(id.toString()))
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

    // ---------------- Registro de tomas ----------------
    private fun readLog(c: Cursor): DoseLog = DoseLog(
        alarmId = c.getLong(c.getColumnIndexOrThrow("alarm_id")),
        treatmentId = c.getLong(c.getColumnIndexOrThrow("treatment_id")),
        medName = c.getString(c.getColumnIndexOrThrow("med_name")),
        doseLabel = c.getString(c.getColumnIndexOrThrow("dose_label")),
        scheduledAt = c.getLong(c.getColumnIndexOrThrow("scheduled_at")),
        action = c.getString(c.getColumnIndexOrThrow("action")),
        actedAt = c.getLong(c.getColumnIndexOrThrow("acted_at")),
    )

    fun logDose(alarmId: Long, treatmentId: Long, medName: String, doseLabel: String, scheduledAt: Long, action: String, actedAt: Long = System.currentTimeMillis()) {
        val cv = ContentValues().apply {
            put("alarm_id", alarmId)
            put("treatment_id", treatmentId)
            put("med_name", medName)
            put("dose_label", doseLabel)
            put("scheduled_at", scheduledAt)
            put("action", action)
            put("acted_at", actedAt)
        }
        db().insertWithOnConflict("dose_log", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteLog(alarmId: Long, scheduledAt: Long) {
        db().delete("dose_log", "alarm_id = ? AND scheduled_at = ?", arrayOf(alarmId.toString(), scheduledAt.toString()))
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
    fun replaceAll(diags: List<Triple<Diagnosis, String?, String?>>, treatments: List<Treatment>, alarms: List<Alarm>, logs: List<DoseLog>) {
        val d = db()
        d.beginTransaction()
        try {
            d.delete("dose_log", null, null)
            d.delete("alarms", null, null)
            d.delete("treatments", null, null)
            d.delete("diagnoses", null, null)
            for ((diag, _, _) in diags) {
                val cv = ContentValues().apply {
                    put("id", diag.id)
                    put("name", diag.name)
                    if (diag.declaredOn != null) put("declared_on", diag.declaredOn) else putNull("declared_on")
                    put("description", diag.description)
                    if (diag.descriptionSource != null) put("description_source", diag.descriptionSource) else putNull("description_source")
                    if (diag.descriptionUrl != null) put("description_url", diag.descriptionUrl) else putNull("description_url")
                    put("created_at", diag.createdAt)
                    put("updated_at", diag.updatedAt)
                }
                d.insertOrThrow("diagnoses", null, cv)
            }
            for (t in treatments) {
                val cv = ContentValues().apply {
                    put("id", t.id); put("diagnosis_id", t.diagnosisId); put("type", t.type)
                    put("title", t.title); put("notes", t.notes)
                    put("med_active", t.medActive); put("med_presentation", t.medPresentation); put("med_lab", t.medLab)
                    put("med_summary", t.medSummary)
                    put("med_source", t.medSource); put("med_source_url", t.medSourceUrl); put("med_leaflet_url", t.medLeafletUrl)
                    put("created_at", t.createdAt); put("updated_at", t.updatedAt)
                }
                d.insertOrThrow("treatments", null, cv)
            }
            for (a in alarms) {
                val cv = ContentValues().apply {
                    put("id", a.id)
                    if (a.treatmentId > 0) put("treatment_id", a.treatmentId) else putNull("treatment_id")
                    put("title", a.title)
                    put("dose_label", a.doseLabel)
                    put("every_hours", a.everyHours); put("start_minute", a.startMinute)
                    put("enabled", if (a.enabled) 1 else 0); put("created_at", a.createdAt)
                    if (a.endedAt != null) put("ended_at", a.endedAt) else putNull("ended_at")
                }
                d.insertOrThrow("alarms", null, cv)
            }
            for (l in logs) {
                val cv = ContentValues().apply {
                    put("alarm_id", l.alarmId); put("treatment_id", l.treatmentId); put("med_name", l.medName)
                    put("dose_label", l.doseLabel); put("scheduled_at", l.scheduledAt); put("action", l.action); put("acted_at", l.actedAt)
                }
                d.insertWithOnConflict("dose_log", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
    }
}
