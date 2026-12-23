package de.bauchgefuehl.app.data

/**
 * Mehrere Zutaten auf einmal: „4 Kartoffeln, Butter, 250 g Quark“ wird in Teile zerlegt,
 * und zu jedem Teil wird das passendste Lebensmittel (eigene zuerst, dann Grundliste) gesucht.
 */
object Ingredients {
    data class Part(val text: String, val term: String, val count: Double?, val grams: Double?)
    data class Hit(val part: Part, val item: Item?, val tags: List<String>)

    private val SEP = Regex("\\s*(?:[,;+\\n]|\\bund\\b|&)\\s*", RegexOption.IGNORE_CASE)
    private val SEP_LIST = Regex("\\s*[,;+\\n]\\s*")
    private val MIT = Regex("\\bmit\\b", RegexOption.IGNORE_CASE)
    private val GRAMS = Regex("^(\\d+(?:[.,]\\d+)?)\\s*(?:g|gr|gramm)\\.?\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val COUNT = Regex("^(\\d+(?:[.,]\\d+)?|½|ein|eine|einen|zwei|drei|vier|fünf|sechs)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val WORDS = mapOf("½" to 0.5, "ein" to 1.0, "eine" to 1.0, "einen" to 1.0, "zwei" to 2.0, "drei" to 3.0, "vier" to 4.0, "fünf" to 5.0, "sechs" to 6.0)

    /** Nur wenn die Eingabe wirklich mehrere Zutaten enthält (mindestens zwei Teile). */
    fun split(q: String): List<Part> {
        // „Bratkartoffeln mit Speck und Zwiebel“ ist ein Gericht, keine Liste: dann nur an Kommas trennen
        val parts = q.split(if (MIT.containsMatchIn(q)) SEP_LIST else SEP).map { it.trim() }.filter { it.length >= 2 }
        if (parts.size < 2) return emptyList()
        return parts.map(::part)
    }

    fun part(s: String): Part {
        GRAMS.find(s)?.let { m -> return Part(s, m.groupValues[2].trim(), null, m.groupValues[1].replace(',', '.').toDouble()) }
        COUNT.find(s)?.let { m ->
            val n = WORDS[m.groupValues[1].lowercase()] ?: m.groupValues[1].replace(',', '.').toDoubleOrNull()
            if (n != null) return Part(s, m.groupValues[2].trim(), n, null)
        }
        return Part(s, s, null, null)
    }

    /** Je kleiner, desto besser: genau gleich, Anfang, Wortanfang, irgendwo enthalten. */
    private fun score(name: String, term: String): Int? {
        val n = name.lowercase(); val t = term.lowercase()
        return when {
            n == t -> 0
            n.startsWith(t) -> 1
            Regex("(^|[\\s(-])" + Regex.escape(t)).containsMatchIn(n) -> 2
            n.contains(t) -> 3
            else -> null
        }
    }

    private fun stems(t: String): List<String> {
        val l = t.lowercase().trim()
        return listOfNotNull(l, l.removeSuffix("n").takeIf { it != l && it.length >= 3 }, l.removeSuffix("en").takeIf { it != l && it.length >= 3 },
            l.removeSuffix("e").takeIf { it != l && it.length >= 3 }, l.removeSuffix("s").takeIf { it != l && it.length >= 3 }).distinct()
    }

    fun find(p: Part, dishes: List<Dish>): Hit {
        for (t in stems(p.term)) {
            val own = dishes.mapNotNull { d -> score(d.name, t)?.let { it to d } }.minWithOrNull(compareBy({ it.first }, { it.second.name.length }))
            val base = K.FOODS.mapNotNull { f -> score(f.name, t)?.let { it to f } }.minWithOrNull(compareBy({ it.first }, { it.second.name.length }))
            val pick: Pair<Item, List<String>>? = when {
                own != null && (base == null || own.first <= base.first) -> own.second.asItem() to own.second.tags
                base != null -> base.second.item() to base.second.tags
                else -> null
            }
            if (pick != null) return Hit(p, amount(pick.first, p), pick.second)
        }
        return Hit(p, null, emptyList())
    }

    /** Menge aus „4 Kartoffeln“ (übliche Portion) oder „250 g Quark“ übernehmen. */
    private fun amount(it: Item, p: Part): Item = when {
        p.grams != null -> it.copy(g = p.grams)
        p.count != null -> {
            val one = Portions.of(it.name).firstOrNull()?.g ?: Portions.of(p.term).firstOrNull()?.g
            it.copy(g = if (one != null) one * p.count else it.g * p.count)
        }
        else -> it
    }

    fun findAll(q: String, dishes: List<Dish>): List<Hit> = split(q).map { find(it, dishes) }

    /** Eigene Gerichte, die alle eingegebenen Zutaten enthalten (im Namen oder in den Zutaten). */
    fun dishesWith(q: String, dishes: List<Dish>): List<Dish> {
        val terms = split(q).map { it.term }.ifEmpty { return emptyList() }
        return dishes.filter { d -> terms.all { t -> stems(t).any { s -> d.name.contains(s, true) || d.items.any { i -> i.name.contains(s, true) } } } }
    }
}
