package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Eine bisherige Behandlung und wie sie gewirkt hat ("gut", "kaum", "schlecht" oder leer = ohne Angabe). */
data class Tried(val name: String, val res: String = "")

/** Vorgeschichte: Beginn der Beschwerden und bisherige Behandlungen (fürs Arztgespräch). */
object History {
    val START = linkedMapOf("infekt" to "Magen-Darm-Infekt", "reise" to "Reise", "antibio" to "Antibiotika", "op" to "Operation",
        "stress" to "Belastende Zeit", "geburt" to "Schwangerschaft/Geburt", "schleichend" to "Schleichend, ohne Anlass")
    /** Zur Auswahl, nach Art gruppiert. */
    val TREAT_GROUPS = linkedMapOf(
        "Mittel" to listOf("Flohsamen", "Pfefferminzöl", "Mebeverin (Duspatal)", "Buscopan", "Loperamid", "Macrogol (Movicol)", "Linaclotid",
            "Probiotikum", "Iberogast", "Simeticon (Lefax)", "Amitriptylin", "Rifaximin", "Gallensäurebinder", "Kümmel-/Fencheltee"),
        "Ernährung" to listOf("Low-FODMAP-Ernährung", "Laktosefrei", "Glutenfrei", "Fruktosearm", "Histaminarm", "Ballaststoffreich",
            "Kohlenhydratarm", "Mediterrane Ernährung", "Intervallfasten", "Kleinere Mahlzeiten"),
        "Therapie und Sonstiges" to listOf("Bauchhypnose", "Psychotherapie", "Entspannung / Yoga", "Akupunktur", "Osteopathie",
            "Mehr Bewegung", "Wärme (Wärmflasche)"),
    )
    val TREAT = TREAT_GROUPS.values.flatten()
    val RES = linkedMapOf("gut" to "geholfen", "kaum" to "kaum geholfen", "schlecht" to "nicht vertragen")
    /** Kurz für die Auswahl, damit sie in eine Zeile passt. */
    val RES_SHORT = linkedMapOf("gut" to "geholfen", "kaum" to "kaum", "schlecht" to "nicht vertragen")

    fun startText(p: Profile): String? {
        val nach = p.start.map { START[it] ?: it }
        if (p.since == null && nach.isEmpty() && p.startNote.isBlank()) return null
        return listOfNotNull(p.since?.toString(), nach.takeIf { it.isNotEmpty() }?.let { "Beginn: " + it.joinToString(", ") }, p.startNote.trim().takeIf { it.isNotEmpty() }).joinToString(" · ")
    }

    val SMOKE = linkedMapOf("" to "keine Angabe", "nie" to "nie", "frueher" to "früher", "aktuell" to "aktuell")

    /** Packungsjahre: Zigaretten pro Tag / 20 × Jahre. Null, wenn Angaben fehlen. */
    fun packYears(p: Profile, now: Int = java.time.LocalDate.now().year): Double? {
        val from = p.smokeFrom ?: return null; val per = p.smokePerDay ?: return null
        val to = if (p.smoke == "aktuell") now else p.smokeTo ?: return null
        return (to - from).coerceAtLeast(0) * per / 20.0
    }

    private fun span(kind: String, from: Int?, to: Int?, now: Int): List<String> = listOfNotNull(
        when { from != null && kind == "aktuell" -> "seit $from"; from != null && to != null -> "$from–$to"; from != null -> "ab $from"; to != null -> "bis $to"; else -> null },
        if (kind == "frueher" && to != null) (now - to).let { if (it <= 0) "dieses Jahr aufgehört" else "aufgehört vor $it ${if (it == 1) "Jahr" else "Jahren"}" } else null,
    )

    /** z. B. „Rauchen früher: 2005–2015, 15 am Tag, ≈ 7,5 Packungsjahre, aufgehört vor 11 Jahren · E-Zigarette früher: 2016–2019, mit Nikotin“. */
    fun smokeText(p: Profile, now: Int = java.time.LocalDate.now().year): String? = listOfNotNull(
        p.smoke.takeIf { it.isNotEmpty() }?.let { k ->
            val d = if (k == "nie") emptyList() else span(k, p.smokeFrom, p.smokeTo, now).take(1) + listOfNotNull(p.smokePerDay?.let { "$it am Tag" },
                packYears(p, now)?.let { "≈ ${"%.1f".format(java.util.Locale.GERMANY, it).removeSuffix(",0")} Packungsjahre" }) + span(k, p.smokeFrom, p.smokeTo, now).drop(1)
            "Rauchen ${SMOKE[k]}" + if (d.isNotEmpty()) ": " + d.joinToString(", ") else ""
        },
        p.vape.takeIf { it.isNotEmpty() }?.let { k ->
            val d = if (k == "nie") emptyList() else span(k, p.vapeFrom, p.vapeTo, now).take(1) + listOfNotNull(mapOf("ja" to "mit Nikotin", "nein" to "ohne Nikotin")[p.vapeNic]) + span(k, p.vapeFrom, p.vapeTo, now).drop(1)
            "E-Zigarette ${SMOKE[k]}" + if (d.isNotEmpty()) ": " + d.joinToString(", ") else ""
        },
    ).joinToString(" · ").ifEmpty { null }

    /** z. B. „Geholfen: Flohsamen · Kaum geholfen: Buscopan · Nicht vertragen: Amitriptylin“. */
    fun treatText(l: List<Tried>): String? {
        if (l.isEmpty()) return null
        val groups = (RES.keys + "").mapNotNull { r ->
            val names = l.filter { it.res == r }.map { it.name }
            if (names.isEmpty()) null else (RES[r]?.replaceFirstChar { it.uppercase() } ?: "Ohne Angabe") + ": " + names.joinToString(", ")
        }
        return groups.joinToString(" · ")
    }

    fun toJson(l: List<Tried>) = JSONArray().apply { l.forEach { put(JSONObject().put("name", it.name).put("res", it.res)) } }
    fun fromJson(a: JSONArray?): List<Tried> = if (a == null) emptyList() else
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> o.optString("name").takeIf { it.isNotBlank() }?.let { Tried(it, o.optString("res")) } } }
}
