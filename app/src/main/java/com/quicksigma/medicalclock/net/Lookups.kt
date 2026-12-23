package com.quicksigma.medicalclock.net

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class WikiResult(val title: String, val extract: String, val url: String, val source: String)
data class MedInfo(
    val searchName: String,
    val active: String,
    val presentation: String,
    val lab: String,
    val summary: String,
    val registry: String,
    val source: String,
    val sourceUrl: String,
    val leafletUrl: String?,
)

/**
 * Búsquedas de referencia solicitadas explícitamente por la persona.
 * Solo se envía el término escrito (sin identificadores ni otros datos del teléfono).
 *
 * Medicamentos: CIMA (AEMPS, España) → openFDA (EE. UU.) → Wikipedia en español (resumen filtrado).
 */
object Lookups {
    private const val UA = "MedicalClock/1.0 (Android; local-first personal health notebook)"
    private const val WIKI_SOURCE = "Wikipedia en español (CC BY-SA 4.0)"
    private const val CIMA_SOURCE = "CIMA · AEMPS (datos abiertos)"
    private const val FDA_SOURCE = "openFDA · FDA EE. UU. (dominio público)"

    private fun fetchJson(url: String, connectMs: Int = 8000, readMs: Int = 11000): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectMs
            readTimeout = readMs
            requestMethod = "GET"
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader().use(BufferedReader::readText)
        } finally {
            conn.disconnect()
        }
    }

    /** Descripción general de un diagnóstico desde Wikipedia en español. */
    fun wikipediaSummary(query: String): Result<WikiResult> = runCatching {
        val q = query.trim()
        require(q.isNotEmpty()) { "Escribe un nombre para buscar." }
        val searchUrl = "https://es.wikipedia.org/w/api.php?action=query&list=search&srlimit=1&format=json&utf8=1&srsearch=" + Uri.encode(q)
        val search = JSONObject(fetchJson(searchUrl))
        val hits = search.optJSONObject("query")?.optJSONArray("search")
        val title = if (hits != null && hits.length() > 0) hits.getJSONObject(0).optString("title") else q
        val summaryUrl = "https://es.wikipedia.org/api/rest_v1/page/summary/" + Uri.encode(title.replace(' ', '_'))
        val summary = JSONObject(fetchJson(summaryUrl))
        val extract = summary.optString("extract").trim()
        if (extract.isEmpty()) throw IllegalStateException("No se encontró una descripción.")
        val pageUrl = summary.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page")
            ?.takeIf { it.isNotBlank() } ?: ("https://es.wikipedia.org/wiki/" + Uri.encode(title.replace(' ', '_')))
        WikiResult(summary.optString("title", title), extract, pageUrl, WIKI_SOURCE)
    }

    /** Ficha de medicamento con cadena de respaldo: CIMA → openFDA → Wikipedia (resumen sin efectos secundarios). */
    fun medicationInfo(query: String): Result<MedInfo> {
        val q = query.trim()
        if (q.isEmpty()) return Result.failure(IllegalStateException("Escribe el nombre del medicamento para buscar."))
        cimaMedication(q).onSuccess { return Result.success(it) }
        openFdaMedication(q).onSuccess { return Result.success(it) }
        wikipediaMedication(q).onSuccess { return Result.success(it) }
        return Result.failure(
            IllegalStateException("No se encontró en CIMA, openFDA ni Wikipedia. Puedes completar los datos a mano.")
        )
    }

    // ---------------- CIMA (AEMPS) ----------------
    private fun cimaMedication(query: String): Result<MedInfo> = runCatching {
        val q = query.trim()
        val lower = q.lowercase()
        val rawTokens = lower.split(Regex("[\\s,/]+")).filter { it.isNotBlank() }
        val doseWords = setOf(
            "mg", "g", "ml", "mcg", "ui", "comprimido", "comprimidos", "capsula", "capsulas",
            "jarabe", "gotas", "suspension", "tableta", "tabletas", "recubierto", "efg", "de", "la", "el",
        )
        val nameTokens = rawTokens.filter { it !in doseWords && it.any { c -> c.isLetter() } }

        val candidates = LinkedHashSet<String>()
        candidates.add(q)
        if (nameTokens.isNotEmpty()) {
            candidates.add(nameTokens.joinToString(" "))
            if (nameTokens.size > 1) candidates.add(nameTokens.take(2).joinToString(" "))
            candidates.add(nameTokens.first())
        }

        var results: JSONArray? = null
        var usedQuery = q
        for (cand in candidates) {
            if (cand.length < 2) continue
            val search = JSONObject(fetchJson("https://cima.aemps.es/cima/rest/medicamentos?nombre=" + Uri.encode(cand), 6000, 8000))
            val r = search.optJSONArray("resultados")
            if (r != null && r.length() > 0) {
                results = r
                usedQuery = cand
                break
            }
        }
        val arr = results ?: throw IllegalStateException("Sin coincidencias en CIMA.")

        val tokens = usedQuery.lowercase().split(Regex("[\\s,]+")).filter { it.length >= 2 }
        val doseRx = Regex("(\\d+(?:[.,]\\d+)?)\\s*(mg|mcg|g|ml|ui)")
        val doseNorm = doseRx.find(lower)?.value?.replace(" ", "")?.replace(",", ".")
        val wantComprimido = rawTokens.any { it.startsWith("comprim") || it.startsWith("tablet") }
        var bestIdx = 0
        var bestScore = Int.MIN_VALUE
        val limit = minOf(arr.length(), 30)
        for (i in 0 until limit) {
            val o = arr.getJSONObject(i)
            val nombre = o.optString("nombre").lowercase()
            val nombreNorm = nombre.replace(" ", "").replace(",", ".")
            var score = 0
            for (t in tokens) if (nombre.contains(t)) score += 4
            if (nombre.startsWith(usedQuery.lowercase())) score += 4
            if (o.optBoolean("comerc", false)) score += 1
            if (!usedQuery.contains("/") && nombre.contains("/")) score -= 4
            if (wantComprimido && nombre.contains("comprim")) score += 2
            if (doseNorm != null && nombreNorm.contains(doseNorm)) score += 3
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        val reg = arr.getJSONObject(bestIdx).optString("nregistro")
        if (reg.isBlank()) throw IllegalStateException("Registro vacío.")
        val d = JSONObject(fetchJson("https://cima.aemps.es/cima/rest/medicamento?nregistro=" + Uri.encode(reg), 6000, 8000))

        val active = buildList {
            add(d.optString("pactivos").trim())
            val pa = d.optJSONArray("principiosActivos")
            if (pa != null) for (i in 0 until pa.length()) {
                val n = pa.getJSONObject(i).optString("nombre").trim()
                if (n.isNotEmpty() && none { it.equals(n, ignoreCase = true) }) add(n)
            }
        }.filter { it.isNotEmpty() }.distinct().joinToString(" · ")

        val dose = d.optString("dosis").trim()
        val form = d.optJSONObject("formaFarmaceutica")?.optString("nombre")?.lowercase()?.trim().orEmpty()
        val via = d.optJSONArray("viasAdministracion")?.optJSONObject(0)?.optString("nombre")?.lowercase()?.trim().orEmpty()
        val presentation = listOf(dose, form, via).filter { it.isNotEmpty() }.joinToString(" · ")

        var leaflet: String? = null
        val docs = d.optJSONArray("docs")
        if (docs != null) {
            for (i in 0 until docs.length()) {
                val doc = docs.getJSONObject(i)
                val html = doc.optString("urlHtml").takeIf { it.startsWith("https://") }
                if (html != null && doc.optInt("tipo", 0) == 2) { leaflet = html; break }
                if (leaflet == null && html != null) leaflet = html
            }
        }
        val nombre = d.optString("nombre").trim()
        MedInfo(
            searchName = nombre.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() },
            active = active,
            presentation = presentation,
            lab = d.optString("labtitular").trim(),
            summary = "",
            registry = reg,
            source = CIMA_SOURCE,
            sourceUrl = "https://cima.aemps.es/cima/publico/detalle.html?nregistro=" + Uri.encode(reg),
            leafletUrl = leaflet,
        )
    }

    // ---------------- openFDA ----------------
    private fun openFdaMedication(query: String): Result<MedInfo> = runCatching {
        val lower = query.trim().lowercase()
        val tokens = lower.split(Regex("[\\s,/]+")).filter { it.isNotBlank() }
        val doseWords = setOf(
            "mg", "g", "ml", "mcg", "ui", "comprimido", "comprimidos", "capsula", "capsulas",
            "jarabe", "gotas", "suspension", "tableta", "tabletas", "recubierto", "efg", "de", "la", "el", "para",
        )
        val name = tokens.filter { it !in doseWords && it.any { c -> c.isLetter() } }.joinToString(" ").ifBlank { query.trim() }
        val nameEnc = Uri.encode(name)

        var root: JSONObject? = null
        for (field in listOf("openfda.generic_name", "openfda.brand_name")) {
            val url = "https://api.fda.gov/drug/label.json?search=" + Uri.encode("$field:\"$name\"") + "&limit=1"
            val res = runCatching { JSONObject(fetchJson(url, 7000, 10000)) }.getOrNull()
            if (res != null && (res.optJSONArray("results")?.length() ?: 0) > 0) {
                root = res
                break
            }
        }
        val results = root?.optJSONArray("results") ?: throw IllegalStateException("Sin coincidencias en openFDA.")
        val r = results.getJSONObject(0)
        val of = r.optJSONObject("openfda") ?: JSONObject()
        fun arr(name: String): List<String> {
            val a = of.optJSONArray(name) ?: return emptyList()
            return (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }
        }
        val generic = arr("generic_name").ifEmpty { arr("substance_name") }
        val brand = arr("brand_name")
        val lab = arr("manufacturer_name").firstOrNull().orEmpty()
        val active = generic.joinToString(" · ").ifBlank { brand.joinToString(" · ") }
        if (active.isBlank()) throw IllegalStateException("openFDA sin principio activo.")

        val dosageText = (r.optJSONArray("dosage_forms_and_strengths") ?: JSONArray()).let { a ->
            (0 until a.length()).joinToString(" ") { a.optString(it) }
        }
        val strengths = Regex("(\\d+(?:[.,]\\d+)?\\s?(?:mg|mcg|g|ml|%))", RegexOption.IGNORE_CASE)
            .findAll(dosageText).map { it.value.lowercase().replace(" ", "") }.distinct().take(4).toList()
        val presentation = if (strengths.isNotEmpty()) strengths.joinToString(" · ") else ""
        val dailymed = "https://dailymed.nlm.nih.gov/dailymed/search.cfm?labeltype=all&query=" + nameEnc
        val display = (brand.firstOrNull() ?: generic.firstOrNull() ?: name).let { s ->
            s.lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() } }
        }
        MedInfo(
            searchName = display,
            active = active,
            presentation = presentation,
            lab = lab,
            summary = "",
            registry = "",
            source = FDA_SOURCE,
            sourceUrl = dailymed,
            leafletUrl = dailymed,
        )
    }

    // ---------------- Wikipedia (respaldo, sin efectos secundarios) ----------------
    private fun wikipediaMedication(query: String): Result<MedInfo> = runCatching {
        val wiki = wikipediaSummary(query).getOrElse { wikipediaSummary("$query medicamento").getOrThrow() }
        val bad = listOf(
            "efecto secundario", "efectos secundarios", "efecto adverso", "efectos adversos",
            "reacción adversa", "reacciones adversas", "contraindicaci", "interacci", "sobredosis",
            "toxicidad", "precauciones", "efectos indeseables",
        )
        val sentences = wiki.extract.split(Regex("(?<=[.!?])\\s+"))
            .filter { s -> bad.none { b -> s.lowercase(Locale.ROOT).contains(b) } }
        val summary = sentences.joinToString(" ").trim().take(650)
        if (summary.length < 40) throw IllegalStateException("Sin resumen utilizable.")
        MedInfo(
            searchName = wiki.title,
            active = "",
            presentation = "",
            lab = "",
            summary = summary,
            registry = "",
            source = wiki.source,
            sourceUrl = wiki.url,
            leafletUrl = null,
        )
    }
}