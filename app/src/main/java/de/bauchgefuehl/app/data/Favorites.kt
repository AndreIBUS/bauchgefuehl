package de.bauchgefuehl.app.data

import org.json.JSONArray
import org.json.JSONObject

/** Favorit: Lebensmittel oder Getränk mit Nährwerten und Standardmenge ([item].g). */
data class Fav(val item: Item, val tags: List<String> = emptyList(), val ean: String = "", val brand: String = "") {
    val key get() = Favorites.key(item.name)
    /** Für die Suche: Marke, z. B. „Harry“ für „Toast“. */
    val searchExtra get() = brand
}

object Favorites {
    fun key(name: String) = name.trim().lowercase()
    fun has(l: List<Fav>, name: String) = l.any { it.key == key(name) }
    /** Fügt hinzu oder entfernt (Herz antippen). */
    fun toggle(l: List<Fav>, item: Item, tags: List<String>, ean: String = "", brand: String = ""): List<Fav> =
        if (has(l, item.name)) l.filter { it.key != key(item.name) } else l + Fav(item, tags, ean, brand.trim())

    fun toJson(l: List<Fav>) = JSONArray().apply {
        l.forEach { put(JSONObject().put("item", Codec.itemJson(it.item)).put("tags", JSONArray(it.tags)).put("ean", it.ean).apply { if (it.brand.isNotBlank()) put("brand", it.brand) }) }
    }
    fun fromJson(a: JSONArray?): List<Fav> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        a.optJSONObject(i)?.let { o ->
            o.optJSONObject("item")?.let { Codec.item(it) }?.takeIf { it.name.isNotBlank() }?.let { item ->
                Fav(item, o.optJSONArray("tags")?.let { t -> (0 until t.length()).map { t.optString(it) } } ?: emptyList(), o.optString("ean"), o.optString("brand"))
            }
        }
    }
}

/** Wie oft ein Favorit zu welcher Mahlzeit gegessen wurde, für die Reihenfolge der Vorschläge. */
object FavUse {
    fun counts(meals: List<Meal>): Map<String, Map<String, Int>> {
        val out = mutableMapOf<String, MutableMap<String, Int>>()
        meals.forEach { m -> m.items.map { Favorites.key(it.name) }.distinct().forEach { k -> out.getOrPut(k) { mutableMapOf() }.merge(m.meal, 1, Int::plus) } }
        return out
    }
    /** Favoriten passend zur Mahlzeit zuerst (am häufigsten dazu gegessen), dann nach Gesamthäufigkeit. */
    fun sorted(favs: List<Fav>, counts: Map<String, Map<String, Int>>, meal: String): List<Fav> =
        favs.sortedWith(compareByDescending<Fav> { counts[it.key]?.get(meal) ?: 0 }.thenByDescending { counts[it.key]?.values?.sum() ?: 0 }.thenBy { it.key })
    /** Kurzer Hinweis, z. B. „oft zum Frühstück (5×)“. */
    fun hint(counts: Map<String, Map<String, Int>>, f: Fav): String? =
        counts[f.key]?.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.let { (m, n) -> "oft ${if (m == "Getränk") "als Getränk" else "zum $m"} (${n}×)" }
}
