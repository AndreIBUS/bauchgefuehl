package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element

/** Ein Medikament aus dem eigenen Medikationsplan. */
data class PlanMed(
    val name: String, val strength: String = "", val schema: String = "", val pzn: String = "",
    val kind: String = "regelmäßig", val note: String = "",
) {
    /** Kurzangabe für Liste und Dosisfeld, z. B. „50 µg · 1-0-0-0“. */
    val dose get() = listOf(strength, schema).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * Bundeseinheitlicher Medikationsplan (BMP): Der Data-Matrix-Code rechts oben enthält die Einträge als XML
 * (<MP><S><M p="PZN" a="Name" m="1" d="0" v="1" h="0" …><W w="Wirkstoff" s="Stärke"/></M></S></MP>).
 * Mit PZN fehlt im Code meist der Handelsname; dann wird er aus früheren Einträgen ergänzt oder einmal abgeschrieben.
 */
object MedPlan {
    data class Page(val meds: List<PlanMed>, val page: Int, val pages: Int, val id: String)

    fun isPlan(raw: String) = raw.contains("<MP")

    /** Liest eine Seite des Plans; null, wenn der Code kein Medikationsplan ist. */
    fun parse(raw: String): Page? {
        val start = raw.indexOf("<MP").takeIf { it >= 0 } ?: return null
        val end = raw.lastIndexOf("</MP>").takeIf { it > start }?.let { it + 5 } ?: raw.length
        val xml = raw.substring(start, end)
        fun dom(x: String) = runCatching {
            val f = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            f.isExpandEntityReferences = false
            f.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(x)))
        }.getOrNull()
        // Zweiter Versuch mit bereinigtem Text: Steuerzeichen und unmaskierte „&“ (z. B. „Hoch- & Niederdruck“) stören den Parser
        val doc = dom(xml) ?: dom(xml.replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "").replace(Regex("&(?!amp;|lt;|gt;|quot;|apos;|#)"), "&amp;")) ?: return null
        val root = doc.documentElement
        val meds = mutableListOf<PlanMed>()
        val sections = root.getElementsByTagName("S")
        for (si in 0 until sections.length) {
            val sec = sections.item(si) as Element
            val bedarf = sec.getAttribute("c") == "411" || sec.getAttribute("t").contains("bedarf", true)
            val ms = sec.getElementsByTagName("M")
            for (mi in 0 until ms.length) meds += med(ms.item(mi) as Element, bedarf)
        }
        return Page(meds, root.getAttribute("a").toIntOrNull() ?: 1, root.getAttribute("z").toIntOrNull() ?: 1, root.getAttribute("U"))
    }

    private val FORMS = mapOf("TAB" to "Tablette", "FTA" to "Filmtablette", "KAP" to "Kapsel", "HKP" to "Hartkapsel", "WKP" to "Weichkapsel",
        "BTA" to "Brausetablette", "TRO" to "Tropfen", "SAF" to "Saft", "PLV" to "Pulver", "GRA" to "Granulat", "SUP" to "Zäpfchen",
        "CRE" to "Creme", "SAL" to "Salbe", "SPR" to "Spray", "INJ" to "Injektion", "PFL" to "Pflaster", "BEU" to "Beutel", "KTA" to "Kautablette",
        "RET" to "Retardtablette", "MTA" to "magensaftresistente Tablette", "MKA" to "magensaftresistente Kapsel")

    private fun med(m: Element, bedarf: Boolean): PlanMed {
        val a = { k: String -> m.getAttribute(k).trim() }
        val ws = m.getElementsByTagName("W").let { l -> (0 until l.length).map { l.item(it) as Element } }
        val active = ws.joinToString(" + ") { it.getAttribute("w").trim() }.trim(' ', '+')
        val strength = ws.map { it.getAttribute("s").trim() }.filter { it.isNotEmpty() }.joinToString(" / ")
        val times = listOf("m", "d", "v", "h").map(a)
        val schema = when {
            times.any { it.isNotEmpty() } -> times.joinToString("-") { it.ifEmpty { "0" } }
            else -> a("t")
        }
        val unit = a("dud").ifEmpty { FORMS[a("f")] ?: a("fd") }
        val pzn = Pzn.normalize(a("p"))?.takeIf(Pzn::valid) ?: ""
        val name = a("a").ifEmpty { active }
        val note = listOf(a("r").takeIf { it.isNotEmpty() }?.let { "Grund: $it" }, a("i").takeIf { it.isNotEmpty() },
            unit.takeIf { it.isNotEmpty() }?.let { "Einheit: $it" }, active.takeIf { it.isNotEmpty() && it != name }?.let { "Wirkstoff: $it" })
            .filterNotNull().joinToString(" · ")
        return PlanMed(name, strength, schema, pzn, if (bedarf || schema.isBlank()) "bei Bedarf" else "regelmäßig", note)
    }

    /** Fehlende Namen aus früheren Einträgen mit derselben PZN ergänzen. */
    fun fillNames(meds: List<PlanMed>, known: List<Med>, old: List<PlanMed>): List<PlanMed> = meds.map { p ->
        if (p.name.isNotBlank() || p.pzn.isBlank()) p
        else (old.firstOrNull { it.pzn == p.pzn }?.name ?: known.firstOrNull { it.pzn == p.pzn }?.name)?.let { p.copy(name = it) } ?: p
    }

    fun toJson(l: List<PlanMed>) = JSONArray().apply {
        l.forEach { p -> put(JSONObject().put("name", p.name).put("strength", p.strength).put("schema", p.schema).put("pzn", p.pzn).put("kind", p.kind).put("note", p.note)) }
    }.toString()

    fun fromJson(s: String): List<PlanMed> = runCatching {
        val a = JSONArray(s)
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            PlanMed(it.optString("name"), it.optString("strength"), it.optString("schema"), it.optString("pzn"), it.optString("kind", "regelmäßig"), it.optString("note"))
        }
    }.getOrDefault(emptyList())
}
