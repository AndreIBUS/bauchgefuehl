package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.max

/**
 * Medikament zur Mahlzeit: Menge richtet sich nach einem Nährstoff der Mahlzeit (z. B. Pankreatin nach Fett,
 * Laktase nach Laktose). [perPiece]: wie viel Gramm des Bezugs ein Stück abdeckt – direkt angegeben oder aus
 * Einheiten pro Stück ÷ Einheiten pro Gramm.
 */
data class MealMed(
    val id: String = newId(), val name: String, val basis: String,
    val unitsPiece: Long? = null, val unitsPerG: Double? = null, val gPerPiece: Double? = null,
    val form: String = "Kapsel",
) {
    val b get() = MealMeds.basis(basis)
    val perPiece: Double? get() = gPerPiece?.takeIf { it > 0 } ?: unitsPiece?.let { u -> unitsPerG?.takeIf { it > 0 }?.let { u / it } }
    /** Schlägt eine Menge vor (nicht bei Insulin oder ohne Bezug). */
    val recommends get() = b.recommend && (perPiece ?: 0.0) > 0
    val forms get() = MealMeds.plural(form)

    /** Empfohlene Stückzahl für [amount] g des Bezugs: aufgerundet ab einem Viertel Stück, mindestens 1. */
    fun piecesFor(amount: Double?): Int? {
        val p = perPiece ?: return null
        if (!recommends || amount == null) return null
        if (amount < b.min) return 0
        return max(1, ceil(amount / p - 0.25).toInt())
    }
    fun pieces(n: Int) = "$n ${if (n == 1) form else forms}"
    /** Eingenommene Stückzahl aus einem Eintrag (alte Einträge speichern nur Einheiten). */
    fun taken(m: Med): Int? = m.count ?: m.units?.let { u -> unitsPiece?.takeIf { it > 0 }?.let { (u / it).toInt() } }
    fun matches(m: Med) = m.mealId != null && (m.medId == id || (m.medId == null && (id == "enzym" || m.name.equals(name, true))))
}

object MealMeds {
    data class Basis(val key: String, val label: String, val noun: String, val recommend: Boolean, val min: Double,
                     val example: String, val hint: String, val estimated: Boolean = false)

    val BASES = listOf(
        Basis("fett", "Fett", "g Fett", true, 1.0, "Pangrol, Kreon (Pankreatin)",
            "Den Faktor (Lipase-Einheiten pro g Fett) legt die Ärztin oder der Arzt fest, häufig 1.000–2.000."),
        Basis("laktose", "Laktose", "g Laktose", true, 1.0, "Laktase-Tabletten (z. B. Lactrase, Laktase 6.000)",
            "Steht auf der Packung, wie viel Laktose ein Stück abdeckt (z. B. 1 Tablette für 1 Glas Milch ≈ 12 g Laktose) – sonst FCC-Einheiten pro Stück und pro g Laktose.", estimated = true),
        Basis("fruktose", "Fruktose", "g Fruktose", true, 1.0, "Xylose-Isomerase (z. B. Fructosin)",
            "Steht auf der Packung, wie viel Fruktose ein Stück abdeckt.", estimated = true),
        Basis("gos", "Hülsenfrüchte", "g Hülsenfrüchte", true, 20.0, "Alpha-Galactosidase (z. B. Sinaction, Beano)",
            "Menge bezieht sich auf das Gewicht der Hülsenfrüchte (Bohnen, Linsen, Kichererbsen …)."),
        Basis("kh", "Kohlenhydrate", "g Kohlenhydrate", false, 1.0, "Insulin",
            "Nur zum Protokollieren: Die App rechnet keine Insulin-Dosis aus. Dafür gibt es zugelassene Diabetes-Apps und deinen Behandlungsplan."),
        Basis("keine", "Jede Mahlzeit", "", false, 0.0, "Simeticon, Gallensäurebinder, Mebeverin vor dem Essen",
            "Ohne Rechnung: Du zählst nur, ob und wie viel du zur Mahlzeit genommen hast."),
    )
    fun basis(k: String) = BASES.firstOrNull { it.key == k } ?: BASES.last()
    val FORMS = listOf("Kapsel", "Tablette", "Einheit", "Beutel", "Tropfen", "Hub")
    fun plural(f: String) = when (f) { "Kapsel" -> "Kapseln"; "Tablette" -> "Tabletten"; "Einheit" -> "Einheiten"; "Beutel" -> "Beutel"; "Tropfen" -> "Tropfen"; "Hub" -> "Hübe"; else -> f }

    private fun Item.has(g: Fodmap.Group) = Fodmap.of(this).any { it.group == g }
    private fun Item.isLaktose() = has(Fodmap.Group.LAKTOSE)
    private fun Item.isFruktose() = has(Fodmap.Group.FRUKTOSE)
    private fun Item.isGos() = has(Fodmap.Group.GOS)

    /**
     * Menge des Bezugs in einer Mahlzeit (g), null wenn unbekannt.
     * Laktose: Zucker der Milchprodukte (Milchzucker ist dort fast der ganze Zucker), ohne Angabe 4,5 g/100 g, gesüßte höchstens 5 g/100 g.
     * Fruktose: etwa die Hälfte des Zuckers fruktosereicher Lebensmittel (Obst, Honig, Säfte).
     */
    fun amount(basis: String, items: List<Item>, fatManual: Double? = null): Double? = when (basis) {
        "fett" -> fatManual ?: if (items.any { it.fat100 != null }) items.sumOf { it.fat ?: 0.0 } else null
        "kh" -> if (items.any { it.carb100 != null }) items.sumOf { (it.carb100 ?: 0.0) * it.g / 100 } else null
        "laktose" -> items.filter { it.isLaktose() }.sumOf { (it.sugar100?.coerceAtMost(5.0) ?: 4.5) * it.g / 100 }
        "fruktose" -> items.filter { it.isFruktose() }.sumOf { (it.sugar100 ?: 10.0) * 0.5 * it.g / 100 }
        "gos" -> items.filter { it.isGos() }.sumOf { it.g }
        else -> null
    }
    fun amount(basis: String, m: Meal) = amount(basis, m.items, m.fatManual)

    /** Bisherige Enzym-Felder des Profils als Medikament zur Mahlzeit (Umstellung ab 0.22). */
    fun fromLegacy(name: String, units: Long?, perG: Int?): MealMed? =
        if (name.isBlank()) null else MealMed("enzym", name, "fett", units, perG?.toDouble(), null, "Kapsel")

    fun toJson(l: List<MealMed>) = JSONArray().apply {
        l.forEach { m -> put(JSONObject().put("id", m.id).put("name", m.name).put("basis", m.basis).put("form", m.form)
            .put("unitsPiece", m.unitsPiece ?: JSONObject.NULL).put("unitsPerG", m.unitsPerG ?: JSONObject.NULL).put("gPerPiece", m.gPerPiece ?: JSONObject.NULL)) }
    }
    fun fromJson(a: JSONArray?): List<MealMed> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        fun d(k: String) = if (o.isNull(k) || !o.has(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
        MealMed(o.optString("id").ifBlank { newId() }, o.optString("name"), o.optString("basis", "keine"),
            d("unitsPiece")?.toLong(), d("unitsPerG"), d("gPerPiece"), o.optString("form", "Kapsel"))
    }
}
