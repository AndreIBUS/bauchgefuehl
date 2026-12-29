package de.bauchgefuehl.app.data

import kotlin.math.abs
import kotlin.math.roundToInt

/** Plausibilitätsprüfung von Nährwerten und Abgleich mit der eingebauten Lebensmittel-Tabelle. */
object Nutrition {
    private val STOP = setOf("mit", "und", "ohne", "vom", "von", "der", "die", "das", "dem", "den", "in", "im", "auf", "art", "nach", "aus", "frisch", "selbstgemacht", "hausgemacht")
    private val SYN = mapOf(
        "pasta" to "nudeln", "spaghetti" to "nudeln", "penne" to "nudeln", "tagliatelle" to "nudeln", "fusilli" to "nudeln", "makkaroni" to "nudeln", "nudel" to "nudeln",
        "bolognesesauce" to "bolognese", "bolognese-sauce" to "bolognese", "hackfleischsauce" to "bolognese",
        "kartoffel" to "kartoffeln", "brötchen" to "weizenbrötchen", "semmel" to "weizenbrötchen", "huhn" to "hähnchen", "hühnchen" to "hähnchen", "chicken" to "hähnchen",
        "tomaten" to "tomate", "cocktailtomaten" to "tomate", "kirschtomaten" to "tomate", "rispentomaten" to "tomate", "strauchtomaten" to "tomate", "datteltomaten" to "tomate",
    )

    fun words(s: String): Set<String> = s.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 3 && it !in STOP }.map { SYN[it] ?: it }.toSet()

    /** Passendes Lebensmittel aus der Tabelle, z. B. „Pasta mit Bolognese“ → „Spaghetti Bolognese“. */
    fun match(name: String): K.Food? {
        K.FOODS.firstOrNull { it.name.equals(name.trim(), true) }?.let { return it }
        val q = words(name).takeIf { it.isNotEmpty() } ?: return null
        return K.FOODS.map { f -> val w = words(f.name); f to (q.intersect(w).size to w.size) }
            .filter { (_, s) -> s.first >= 1 && s.first * 2 >= q.size && s.first * 2 >= s.second }
            .maxWithOrNull(compareBy({ it.second.first }, { -it.second.second }))?.first
    }

    data class Issue(val text: String, val fix: K.Food?)

    /** Hinweis, wenn Werte fehlen, unmöglich sind oder Kalorien und Nährwerte nicht zusammenpassen; sonst null. */
    fun check(i: Item): Issue? {
        val msgs = mutableListOf<String>()
        val c = i.carb100; val p = i.protein100; val f = i.fat100
        if ((c ?: 0.0) + (p ?: 0.0) + (f ?: 0.0) > 100.5 || i.kcal100 > 900 || (i.sugar100 ?: 0.0) > (c ?: 100.0) + 0.5)
            msgs += "Diese Werte sind so nicht möglich."
        val missing = listOfNotNull("Kohlenhydrate".takeIf { c == null }, "Eiweiß".takeIf { p == null }, "Fett".takeIf { f == null })
        if (missing.isNotEmpty()) msgs += "${missing.joinToString(" und ")} fehl${if (missing.size == 1) "t" else "en"}."
        else if (i.kcal100 >= 40 && "alkohol" !in K.tagsFromText(i.name)) {
            val est = 4 * c!! + 4 * p!! + 9 * f!!
            if (abs(est - i.kcal100) / i.kcal100 > 0.35 && abs(est - i.kcal100) > 30) msgs += "Die Kalorien passen nicht zu den Nährwerten (daraus ergeben sich etwa ${est.roundToInt()} kcal pro 100 g)."
        }
        val db = match(i.name)?.takeIf { it.carb100 != null }
        // Werte passen in sich, aber gar nicht zum Lebensmittel (z. B. Cocktailtomaten mit 131 kcal – falsches Produkt in der Datenbank)
        if (msgs.isEmpty() && db != null && words(i.name) == words(db.name) && db.kcal100 > 0 && i.kcal100 > 0 && abs(i.kcal100 - db.kcal100) > 60 &&
            (i.kcal100 / db.kcal100 > 2.5 || db.kcal100 / i.kcal100 > 2.5))
            return Issue("Ungewöhnlich für ${db.name}: hier ${i.kcal100.roundToInt()} kcal pro 100 g, üblich sind etwa ${db.kcal100.roundToInt()}. Bitte das Produkt prüfen.", db)
        if (msgs.isEmpty()) return null
        if (db != null && abs(i.kcal100 - db.kcal100) / db.kcal100 > 0.3)
            msgs += "Üblich für ${db.name} sind etwa ${db.kcal100.roundToInt()} kcal pro 100 g, hier ${i.kcal100.roundToInt()}."
        return Issue(msgs.joinToString(" "), db)
    }

    /** Eintrag aus der Zeit vor den Makros (vor Version 0.10): Kohlenhydrate oder Eiweiß fehlen. */
    fun incomplete(i: Item) = i.carb100 == null || i.protein100 == null
    fun incomplete(m: Meal) = !m.id.startsWith("water-") && m.items.any { incomplete(it) }

    /**
     * Ergänzt ein unvollständiges Lebensmittel: zuerst aus dem gescannten Produkt (gleiche EAN), sonst Richtwerte
     * aus der Tabelle. null, wenn nichts zu tun ist oder kein passender Wert bekannt ist.
     */
    fun repair(i: Item, product: Item? = null): Item? {
        if (!incomplete(i)) return null
        product?.takeIf { it.carb100 != null && it.protein100 != null }?.let { p ->
            return i.copy(kcal100 = p.kcal100, fat100 = p.fat100 ?: i.fat100, carb100 = p.carb100, sugar100 = p.sugar100, protein100 = p.protein100, sweet = (i.sweet + p.sweet).distinct(), polyol100 = p.polyol100 ?: i.polyol100)
        }
        return match(i.name)?.takeIf { it.carb100 != null }?.let { apply(i, it) }
    }

    data class RepairResult(val meals: List<Meal>, val dishes: List<Dish>, val fixed: Int, val open: List<String>)

    /** Alle Mahlzeiten und eigenen Gerichte durchgehen. [byEan] liefert das Produkt zu einer EAN (online, darf null liefern). */
    suspend fun repairAll(meals: List<Meal>, dishes: List<Dish>, byEan: suspend (String) -> Item?): RepairResult {
        var fixed = 0; val open = linkedSetOf<String>()
        val cache = mutableMapOf<String, Item?>()
        fun fix(items: List<Item>, product: Item?): List<Item>? {
            var changed = false
            val out = items.map { i ->
                val p = product?.takeIf { items.size == 1 || it.name.equals(i.name, true) }
                repair(i, p)?.also { changed = true; fixed++ } ?: i.also { if (incomplete(it)) open += it.name }
            }
            return if (changed) out else null
        }
        val m = meals.filter { incomplete(it) }.mapNotNull { m ->
            val product = m.ean.takeIf { it.isNotBlank() }?.let { e -> if (e in cache) cache[e] else runCatching { byEan(e) }.getOrNull().also { cache[e] = it } }
            fix(m.items, product)?.let { m.copy(items = it) }
        }
        val d = dishes.filter { it.items.any(::incomplete) }.mapNotNull { d -> fix(d.items, null)?.let { d.copy(items = it) } }
        return RepairResult(m, d, fixed, open.toList())
    }

    /** Richtwerte aus der Tabelle übernehmen; Name, Menge und Süßstoffe bleiben. */
    fun apply(i: Item, f: K.Food) = i.copy(kcal100 = f.kcal100, fat100 = f.fat100, carb100 = f.carb100, sugar100 = f.sugar100, protein100 = f.protein100)
}
