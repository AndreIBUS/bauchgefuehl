package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Eigene Erfahrung, z. B. „Pflaumen machen mir ein mulmiges Gefühl“ oder „Wenig Schlaf bekommt mir nicht“.
 * [kind] sagt, womit die App sie im Tagebuch prüft: food (Wort in Lebensmitteln, [key]), tag (Auslöser, [key]),
 * sleep (wenig Schlaf), stress (viel Stress) oder note (nur notiert).
 */
data class Belief(val text: String, val kind: String = "note", val key: String = "")

object Beliefs {
    val KINDS = linkedMapOf("food" to "Lebensmittel", "tag" to "Auslöser", "sleep" to "Wenig Schlaf", "stress" to "Viel Stress", "note" to "Nur notieren")

    /** Vorschlag, womit geprüft wird, aus dem Text der Erfahrung. */
    fun guess(text: String): Belief {
        val t = text.lowercase()
        if (Regex("schlaf|müde|nacht").containsMatchIn(t)) return Belief(text, "sleep")
        if (Regex("stress|hektik|druck|aufregung|nervös vor").containsMatchIn(t)) return Belief(text, "stress")
        if (Regex("schnaps|bier|wein|alkohol|sekt|likör|cocktail").containsMatchIn(t)) return Belief(text, "tag", "alkohol")
        // ein Lebensmittel aus der Grundliste im Text?
        val words = text.split(Regex("[^\\p{L}]+")).filter { it.length >= 4 }
        val hit = words.firstOrNull { w -> val f = FoodSearch.fold(w); FoodSearch.LOCAL.any { food -> FoodSearch.inText(f, food.name) >= 2 } }
        if (hit != null) return Belief(text, "food", hit)
        K.tagsFromText(text).firstOrNull()?.let { return Belief(text, "tag", it) }
        return Belief(text, "note")
    }

    fun label(b: Belief) = when (b.kind) {
        "food" -> "Lebensmittel „${b.key}“"; "tag" -> "Auslöser ${K.TAGS[b.key] ?: b.key}"
        "sleep" -> "Schlaf unter 6 Std. oder schlecht geschlafen"; "stress" -> "Stress hoch (7–10)"; else -> "nur notiert"
    }

    fun toJson(l: List<Belief>) = JSONArray().apply { l.forEach { put(JSONObject().put("text", it.text).put("kind", it.kind).put("key", it.key)) } }
    fun fromJson(a: JSONArray?): List<Belief> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { o -> o.optString("text").takeIf { it.isNotBlank() }?.let { Belief(it, o.optString("kind", "note"), o.optString("key")) } }
    }
}
