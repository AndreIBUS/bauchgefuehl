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

    /** z. B. „Rauchen früher · E-Zigarette früher“. */
    fun smokeText(p: Profile): String? = listOfNotNull(
        p.smoke.takeIf { it.isNotEmpty() }?.let { "Rauchen ${SMOKE[it]}" }, p.vape.takeIf { it.isNotEmpty() }?.let { "E-Zigarette ${SMOKE[it]}" },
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
