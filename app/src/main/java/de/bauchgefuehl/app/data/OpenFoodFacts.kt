package de.bauchgefuehl.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Open Food Facts: freie Lebensmitteldatenbank (ODbL). */
object OpenFoodFacts {
    data class Product(val code: String, val name: String, val brand: String, val kcal100: Double, val portion: Double, val fat100: Double?,
                       val ingredients: String, val tags: List<String>, val carb100: Double? = null, val sugar100: Double? = null,
                       val protein100: Double? = null, val store: String = "", val altName: String = "",
                       /** Läden aus [Shops], zu denen das Produkt passt. */
                       val shops: Set<String> = emptySet(), val polyol100: Double? = null) {
        fun item(g: Double = portion) = Item(name, kcal100, g, fat100, carb100, sugar100, protein100, K.sweetenersIn(ingredients), polyol100)
        /**
         * Warnung, wenn der Eintrag widersprüchlich wirkt: anderer Name in anderer Sprache (Ladencodes werden
         * mehrfach vergeben, z. B. „Cocktailtomaten“ mit den Werten eines Rindersteaks) oder Werte, die nicht zum Namen passen.
         */
        val warning: String? get() {
            val iss = Nutrition.check(item(100.0))?.text?.takeIf { it.startsWith("Ungewöhnlich") || "nicht möglich" in it }
            // Ein anderer Name allein ist oft nur eine Übersetzung – erst zusammen mit unpassenden Werten ein Warnsignal
            return iss?.let { it + (altName.takeIf { a -> a.isNotBlank() }?.let { a -> " In der Datenbank auch als „$a“ geführt." } ?: "") }
        }
    }

    private val UA = "Bauchgefuehl-Android/${de.bauchgefuehl.app.BuildConfig.VERSION_NAME} (open source IBS diary)"
    private const val FIELDS = "code,product_name,product_name_de,product_name_en,brands,nutriments,ingredients_text_de,ingredients_text,serving_quantity,allergens_tags,stores,stores_tags"

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA); c.connectTimeout = 10000; c.readTimeout = 15000
        try {
            // 404 = Produkt unbekannt; die Antwort ist trotzdem gültiges JSON (status 0)
            val stream = if (c.responseCode >= 400) c.errorStream ?: error("HTTP ${c.responseCode}") else c.inputStream
            return JSONObject(stream.bufferedReader().readText())
        } finally { c.disconnect() }
    }

    private fun parse(p: JSONObject, code: String? = null): Product? {
        val de = p.optString("product_name_de").trim(); val main = p.optString("product_name").trim(); val en = p.optString("product_name_en").trim()
        val name = de.ifBlank { main }.ifBlank { return null }
        fun differs(o: String) = o.isNotBlank() && Nutrition.words(o).intersect(Nutrition.words(name)).isEmpty() && !o.equals(name, true)
        val alt = listOf(main, en).firstOrNull(::differs).orEmpty()
        val n = p.optJSONObject("nutriments")
        val kcal = n?.optDouble("energy-kcal_100g")?.takeIf { !it.isNaN() } ?: n?.optDouble("energy_100g")?.takeIf { !it.isNaN() }?.div(4.184) ?: 0.0
        fun nv(k: String) = n?.optDouble(k)?.takeIf { !it.isNaN() && it >= 0 }
        val fat = nv("fat_100g")
        val ing = p.optString("ingredients_text_de").ifBlank { p.optString("ingredients_text") }
        val allergens = p.optJSONArray("allergens_tags")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        val tags = (K.tagsFromText(ing) + if ("en:gluten" in allergens) listOf("weizen") else emptyList()).distinct()
        val portion = p.optDouble("serving_quantity").takeIf { !it.isNaN() && it > 0 } ?: 100.0
        val brands = when (val b = p.opt("brands")) { is String -> b; is org.json.JSONArray -> b.optString(0); else -> "" }
        fun joined(k: String) = when (val b = p.opt(k)) { is String -> b; is org.json.JSONArray -> (0 until b.length()).joinToString(",") { b.optString(it) }; else -> "" }
        val stores = joined("stores")
        val shops = Shops.of(stores + "," + joined("stores_tags"), joined("brands"))
        return Product(code ?: p.optString("code"), name, brands.split(",").first().trim(), kcal, portion, fat, ing, tags,
            nv("carbohydrates_100g"), nv("sugars_100g"), nv("proteins_100g"),
            stores.split(",").first().trim().ifBlank { shops.firstOrNull()?.let(Shops::name) ?: "" }, alt, shops, nv("polyols_100g"))
    }

    suspend fun byBarcode(code: String): Product? = withContext(Dispatchers.IO) {
        val j = get("https://world.openfoodfacts.org/api/v2/product/${URLEncoder.encode(code, "UTF-8")}.json?fields=$FIELDS")
        if (j.optInt("status") != 1) null else j.optJSONObject("product")?.let { parse(it, code) }
    }

    /**
     * Sortiert mit der schlauen Suche: alle Suchwörter (im Namen, sonst in Zutaten oder Marke) zuerst,
     * Produkte aus bevorzugten Läden höher, widersprüchliche Einträge tiefer; Dubletten raus.
     */
    fun rank(q: String, l: List<Product>, shops: Set<String> = emptySet()): List<Product> =
        FoodSearch.rank(q, l.distinctBy { "${it.name.lowercase()}|${it.brand.lowercase()}|${it.kcal100.toInt()}" },
            name = { it.name }, extra = { "${it.brand} ${it.store} ${it.ingredients}" },
            bonus = { p -> (if (shops.isNotEmpty() && p.shops.any { it in shops }) 15 else 0) + (if (p.kcal100 > 0) 1 else 0) +
                (if (p.fat100 != null) 1 else 0) - (if (p.warning != null) 25 else 0) })

    /** Sucht online; mit bevorzugten Läden zusätzlich gezielt in deren Sortiment. */
    suspend fun search(q: String, shops: Set<String> = emptySet()): List<Product> = coroutineScope {
        val terms = FoodSearch.tokens(q).joinToString(" ").ifBlank { q }
        val all = async { runCatching { searchRaw(terms) } }
        val inShops = async {
            if (shops.isEmpty()) emptyList()
            else runCatching { searchRaw(terms + " AND (" + shops.joinToString(" OR ") { "stores_tags:\"$it\"" } + ")") }.getOrDefault(emptyList())
        }
        val base = all.await()
        val mine: List<Product> = inShops.await()
        if (base.isFailure && mine.isEmpty()) throw base.exceptionOrNull()!!
        rank(q, mine + base.getOrDefault(emptyList()), shops)
    }

    private suspend fun searchRaw(q: String): List<Product> = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(q, "UTF-8")
        // Die alte Suche (cgi/search.pl) verlangt inzwischen ein Konto; die neue Suche ist frei
        val j = get("https://search.openfoodfacts.org/search?q=$enc&langs=de&page_size=30&fields=$FIELDS")
        val hits = j.optJSONArray("hits") ?: return@withContext emptyList()
        (0 until hits.length()).mapNotNull { hits.optJSONObject(it)?.let { h -> parse(h) } }
    }
}
