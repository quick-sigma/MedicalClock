package com.quicksigma.medicalclock.data

import org.json.JSONArray
import org.json.JSONObject

/** Respaldo local en JSON. Solo se genera/lee cuando la persona lo pide (archivo elegido con SAF). */
object Backup {
    fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "MedicalClock")
        root.put("format", 1)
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
            })
        }
        root.put("alarms", als)
        val logs = JSONArray()
        for (l in Db.allLogs()) {
            logs.put(JSONObject().apply {
                put("alarmId", l.alarmId); put("treatmentId", l.treatmentId); put("medName", l.medName)
                put("doseLabel", l.doseLabel); put("scheduledAt", l.scheduledAt); put("action", l.action); put("actedAt", l.actedAt)
            })
        }
        root.put("logs", logs)
        return root.toString(2)
    }

    private fun JSONObject.strOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        val s = optString(key)
        return s.ifEmpty { null }
    }

    fun importJson(text: String) {
        val root = JSONObject(text)
        require(root.optString("app") == "MedicalClock") { "El archivo no es un respaldo de MedicalClock." }
        val diagsArr = root.optJSONArray("diagnoses") ?: JSONArray()
        val trsArr = root.optJSONArray("treatments") ?: JSONArray()
        val alsArr = root.optJSONArray("alarms") ?: JSONArray()
        val logsArr = root.optJSONArray("logs") ?: JSONArray()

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
                    endedAt = o.strOrNull("endedAt")?.toLongOrNull() ?: if (o.has("endedAt") && !o.isNull("endedAt")) o.optLong("endedAt") else null,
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
                )
            )
        }
        Db.replaceAll(diags, trs, als, logs)
    }
}
