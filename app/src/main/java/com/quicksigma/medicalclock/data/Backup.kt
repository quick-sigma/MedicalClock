package com.quicksigma.medicalclock.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupPayload(
    val diags: List<Triple<Diagnosis, String?, String?>>,
    val treatments: List<Treatment>,
    val alarms: List<Alarm>,
    val logs: List<DoseLog>,
    val inventories: List<Inventory>,
    val photos: Map<String, ByteArray> = emptyMap(),
)

/** Respaldo local JSON/ZIP (con fotos) y copias automáticas rotativas. Solo se generan/leen cuando corresponde. */
object Backup {
    private fun JSONObject.strOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val s = optString(key)
        return s.ifEmpty { null }
    }
    private fun JSONObject.longOrNull(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key, 0L)
    private fun JSONObject.intOrNull(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key, 0)

    fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "MedicalClock")
        root.put("format", 2)
        root.put("exportedAt", System.currentTimeMillis())
        val diags = JSONArray()
        for (d in Db.listDiagnoses()) {
            diags.put(JSONObject().apply {
                put("id", d.id); put("name", d.name); put("declaredOn", d.declaredOn ?: JSONObject.NULL)
                put("description", d.description); put("descriptionSource", d.descriptionSource ?: JSONObject.NULL)
                put("descriptionUrl", d.descriptionUrl ?: JSONObject.NULL)
                put("createdAt", d.createdAt); put("updatedAt", d.updatedAt)
            })
        }
        root.put("diagnoses", diags)
        val trs = JSONArray()
        for (t in Db.allTreatments()) {
            trs.put(JSONObject().apply {
                put("id", t.id); put("diagnosisId", t.diagnosisId); put("type", t.type); put("title", t.title)
                put("notes", t.notes); put("medActive", t.medActive); put("medPresentation", t.medPresentation)
                put("medLab", t.medLab); put("medSummary", t.medSummary); put("medSource", t.medSource ?: JSONObject.NULL)
                put("medSourceUrl", t.medSourceUrl ?: JSONObject.NULL); put("medLeafletUrl", t.medLeafletUrl ?: JSONObject.NULL)
                put("form", t.form)
                put("createdAt", t.createdAt); put("updatedAt", t.updatedAt)
            })
        }
        root.put("treatments", trs)
        val als = JSONArray()
        for (a in Db.allAlarms()) {
            als.put(JSONObject().apply {
                put("id", a.id); put("treatmentId", a.treatmentId); put("title", a.title); put("doseLabel", a.doseLabel)
                put("everyHours", a.everyHours); put("startMinute", a.startMinute); put("enabled", a.enabled)
                put("createdAt", a.createdAt); put("endedAt", a.endedAt ?: JSONObject.NULL)
                put("scheduleType", a.scheduleType); put("timesJson", a.timesJson)
                put("weekdaysMask", a.weekdaysMask); put("cycleOn", a.cycleOn); put("cycleOff", a.cycleOff)
                put("cycleStart", a.cycleStart ?: JSONObject.NULL); put("windowStart", a.windowStart ?: JSONObject.NULL)
                put("windowEnd", a.windowEnd ?: JSONObject.NULL); put("floating", a.floating)
                put("everyDays", a.everyDays); put("planJson", a.planJson)
                put("startDate", a.startDate ?: JSONObject.NULL); put("endDate", a.endDate ?: JSONObject.NULL)
                put("doseUnits", a.doseUnits); put("form", a.form)
            })
        }
        root.put("alarms", als)
        val logs = JSONArray()
        for (l in Db.allLogs()) {
            logs.put(JSONObject().apply {
                put("alarmId", l.alarmId); put("treatmentId", l.treatmentId); put("medName", l.medName)
                put("doseLabel", l.doseLabel); put("scheduledAt", l.scheduledAt); put("action", l.action); put("actedAt", l.actedAt)
                put("reason", l.reason); put("byWhom", l.byWhom); put("note", l.note); put("site", l.site)
                put("originalActedAt", l.originalActedAt ?: JSONObject.NULL)
            })
        }
        root.put("logs", logs)
        val invs = JSONArray()
        for (i in Db.allInventories()) {
            invs.put(JSONObject().apply {
                put("ownerType", i.ownerType); put("ownerId", i.ownerId); put("unit", i.unit)
                put("quantity", i.quantity); put("refillAmount", i.refillAmount); put("lowThreshold", i.lowThreshold)
                put("expiryAt", i.expiryAt ?: JSONObject.NULL); put("openedAt", i.openedAt ?: JSONObject.NULL)
                put("postOpenDays", i.postOpenDays ?: JSONObject.NULL); put("alertMode", i.alertMode)
                put("lastAlertAt", i.lastAlertAt); put("rxNumber", i.rxNumber)
                put("refillsLeft", i.refillsLeft ?: JSONObject.NULL)
                put("doctorName", i.doctorName); put("doctorPhone", i.doctorPhone)
                put("pharmacyName", i.pharmacyName); put("pharmacyPhone", i.pharmacyPhone)
                put("photoPath", i.photoPath)
            })
        }
        root.put("inventories", invs)
        return root.toString(2)
    }

    fun parseJson(text: String): BackupPayload {
        val root = JSONObject(text)
        require(root.optString("app") == "MedicalClock") { "El archivo no es un respaldo de MedicalClock." }
        val diagsArr = root.optJSONArray("diagnoses") ?: JSONArray()
        val trsArr = root.optJSONArray("treatments") ?: JSONArray()
        val alsArr = root.optJSONArray("alarms") ?: JSONArray()
        val logsArr = root.optJSONArray("logs") ?: JSONArray()
        val invsArr = root.optJSONArray("inventories") ?: JSONArray()

        val diags = ArrayList<Triple<Diagnosis, String?, String?>>()
        for (i in 0 until diagsArr.length()) {
            val o = diagsArr.getJSONObject(i)
            diags.add(
                Triple(
                    Diagnosis(
                        id = o.getLong("id"), name = o.optString("name"), declaredOn = o.strOrNull("declaredOn"),
                        description = o.optString("description"), descriptionSource = o.strOrNull("descriptionSource"),
                        descriptionUrl = o.strOrNull("descriptionUrl"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    ),
                    o.strOrNull("descriptionSource"), o.strOrNull("descriptionUrl")
                )
            )
        }
        val trs = ArrayList<Treatment>()
        for (i in 0 until trsArr.length()) {
            val o = trsArr.getJSONObject(i)
            trs.add(
                Treatment(
                    id = o.getLong("id"), diagnosisId = o.getLong("diagnosisId"), type = o.getString("type"),
                    title = o.optString("title"), notes = o.optString("notes"), medActive = o.optString("medActive"),
                    medPresentation = o.optString("medPresentation"), medLab = o.optString("medLab"),
                    medSummary = o.optString("medSummary"), medSource = o.strOrNull("medSource"), medSourceUrl = o.strOrNull("medSourceUrl"),
                    medLeafletUrl = o.strOrNull("medLeafletUrl"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                    form = o.optString("form", MedForm.COMPRIMIDO).ifBlank { MedForm.COMPRIMIDO },
                )
            )
        }
        val als = ArrayList<Alarm>()
        for (i in 0 until alsArr.length()) {
            val o = alsArr.getJSONObject(i)
            als.add(
                Alarm(
                    id = o.getLong("id"), treatmentId = o.optLong("treatmentId", 0L), title = o.optString("title"),
                    doseLabel = o.optString("doseLabel"),
                    everyHours = o.optInt("everyHours", 24), startMinute = o.optInt("startMinute", 480),
                    enabled = o.optBoolean("enabled", true),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    endedAt = o.strOrNull("endedAt")?.toLongOrNull() ?: o.longOrNull("endedAt"),
                    scheduleType = o.optString("scheduleType", ScheduleType.INTERVAL).ifBlank { ScheduleType.INTERVAL },
                    timesJson = o.optString("timesJson", ""),
                    weekdaysMask = o.optInt("weekdaysMask", 127),
                    cycleOn = o.optInt("cycleOn", 0), cycleOff = o.optInt("cycleOff", 0),
                    cycleStart = o.longOrNull("cycleStart"),
                    windowStart = o.intOrNull("windowStart"), windowEnd = o.intOrNull("windowEnd"),
                    floating = o.optBoolean("floating", false), everyDays = o.optInt("everyDays", 0),
                    planJson = o.optString("planJson", ""),
                    startDate = o.longOrNull("startDate"), endDate = o.longOrNull("endDate"),
                    doseUnits = o.optDouble("doseUnits", 1.0).let { if (it.isNaN() || it <= 0.0) 1.0 else it },
                    form = o.optString("form", MedForm.COMPRIMIDO).ifBlank { MedForm.COMPRIMIDO },
                )
            )
        }
        val logs = ArrayList<DoseLog>()
        for (i in 0 until logsArr.length()) {
            val o = logsArr.getJSONObject(i)
            logs.add(
                DoseLog(
                    alarmId = o.getLong("alarmId"), treatmentId = o.getLong("treatmentId"), medName = o.optString("medName"),
                    doseLabel = o.optString("doseLabel"), scheduledAt = o.getLong("scheduledAt"),
                    action = o.getString("action"), actedAt = o.optLong("actedAt", System.currentTimeMillis()),
                    reason = o.optString("reason", ""), byWhom = o.optString("byWhom", ""),
                    note = o.optString("note", ""), site = o.optString("site", ""),
                    originalActedAt = o.longOrNull("originalActedAt"),
                )
            )
        }
        val invs = ArrayList<Inventory>()
        for (i in 0 until invsArr.length()) {
            val o = invsArr.getJSONObject(i)
            invs.add(
                Inventory(
                    ownerType = o.optString("ownerType", "treatment"), ownerId = o.optLong("ownerId", 0L),
                    unit = o.optString("unit", ""), quantity = o.optDouble("quantity", 0.0),
                    refillAmount = o.optDouble("refillAmount", 0.0), lowThreshold = o.optDouble("lowThreshold", 0.0),
                    expiryAt = o.longOrNull("expiryAt"), openedAt = o.longOrNull("openedAt"),
                    postOpenDays = o.intOrNull("postOpenDays"), alertMode = o.optString("alertMode", "once"),
                    lastAlertAt = o.optLong("lastAlertAt", 0L), rxNumber = o.optString("rxNumber", ""),
                    refillsLeft = o.intOrNull("refillsLeft"), doctorName = o.optString("doctorName", ""),
                    doctorPhone = o.optString("doctorPhone", ""), pharmacyName = o.optString("pharmacyName", ""),
                    pharmacyPhone = o.optString("pharmacyPhone", ""), photoPath = o.optString("photoPath", ""),
                )
            )
        }
        return BackupPayload(diags, trs, als, logs, invs)
    }

    // ---------------- ZIP con fotos ----------------
    fun exportZipTo(ctx: Context, out: java.io.OutputStream) {
        val json = exportJson()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("backup.json"))
            zos.write(json.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            for (inv in Db.allInventories()) {
                if (inv.photoPath.isBlank()) continue
                val bytes = PhotoStore.bytes(ctx, inv.photoPath) ?: continue
                zos.putNextEntry(ZipEntry("photos/" + File(inv.photoPath).name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    fun parseStream(ctx: Context, input: InputStream): BackupPayload {
        val all = input.readBytes()
        if (all.size >= 2 && all[0].toInt().toChar() == 'P' && all[1].toInt().toChar() == 'K') {
            var json: String? = null
            val photos = HashMap<String, ByteArray>()
            ZipInputStream(ByteArrayInputStream(all)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    val name = e.name
                    val bytes = zis.readBytes()
                    if (name == "backup.json") json = String(bytes, Charsets.UTF_8)
                    else if (name.startsWith("photos/") && bytes.isNotEmpty()) photos[File(name).name] = bytes
                    zis.closeEntry()
                    e = zis.nextEntry
                }
            }
            val text = json ?: throw IllegalArgumentException("El ZIP no contiene backup.json")
            return parseJson(text).copy(photos = photos)
        }
        return parseJson(String(all, Charsets.UTF_8))
    }

    fun parseFromUri(ctx: Context, uri: Uri): BackupPayload? {
        return ctx.contentResolver.openInputStream(uri)?.use { parseStream(ctx, it) }
    }

    fun applyPayload(ctx: Context, payload: BackupPayload, merge: Boolean) {
        for ((name, bytes) in payload.photos) PhotoStore.saveBytes(ctx, name, bytes)
        val diagList = payload.diags.map { it.first }
        val trs = payload.treatments
        val als = payload.alarms
        val logs = payload.logs
        val invs = payload.inventories
        if (merge) {
            Db.mergeAll(diagList, trs, als, logs, invs)
        } else {
            Db.replaceAll(payload.diags, trs, als, logs, invs)
        }
    }

    // ---------------- copias automáticas locales ----------------
    private fun backupDir(ctx: Context): File = File(ctx.applicationContext.filesDir, "backups").apply { mkdirs() }

    fun autoBackup(ctx: Context, force: Boolean = false): Boolean {
        if (!Prefs.autoBackup) return false
        return try {
            val dir = backupDir(ctx)
            val latest = dir.listFiles { f -> f.name.startsWith("auto-") && f.name.endsWith(".json") }?.maxByOrNull { it.lastModified() }
            if (!force && latest != null && System.currentTimeMillis() - latest.lastModified() < 20 * 60_000L) return false
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val f = File(dir, "auto-$stamp.json")
            f.writeText(exportJson())
            val all = dir.listFiles { x -> x.name.startsWith("auto-") && x.name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
            while (all.size > 5) {
                val old = all.firstOrNull { it != f } ?: break
                old.delete()
                break
            }
            // limpieza robusta hasta dejar 5
            val again = dir.listFiles { x -> x.name.startsWith("auto-") && x.name.endsWith(".json") }?.sortedBy { it.name } ?: emptyList()
            for (x in again.dropLast(5)) x.delete()
            true
        } catch (_: Exception) { false }
    }

    fun listAutoBackups(ctx: Context): List<File> =
        backupDir(ctx).listFiles { f -> f.name.startsWith("auto-") && f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()

    fun latestAutoBackup(ctx: Context): File? = listAutoBackups(ctx).firstOrNull()

    fun restorePayloadFromFile(ctx: Context, file: File): BackupPayload = parseJson(file.readText())
}