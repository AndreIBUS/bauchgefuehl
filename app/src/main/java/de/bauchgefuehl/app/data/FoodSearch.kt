package de.bauchgefuehl.app.data

/**
 * Schlaue Suche: Füllwörter („mit“, „und“ …) fallen weg, jedes übrige Wort muss vorkommen –
 * im Namen oder in den Zutaten. Kleine Tippfehler („Kartofeln“) werden erkannt und korrigiert.
 */
object FoodSearch {
    private val STOP = setOf("mit", "und", "oder", "dazu", "sowie", "in", "im", "an", "am", "auf", "aus", "vom", "von", "zum", "zur", "nach",
        "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer", "etwas", "bisschen", "paar", "bio", "frisch", "frische", "frischer", "frischen", "pur", "roh", "natur",
        "gramm", "g", "gr", "stück", "stk", "portion", "scheibe", "scheiben", "glas", "tasse", "becher", "el", "tl")

    /** Kleinbuchstaben, Umlaute vereinfacht – so passen „Kase“, „Käse“ und „Kaese“ zusammen. */
    fun fold(s: String) = s.lowercase().replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss")
        .replace("ae", "a").replace("oe", "o").replace("ue", "u")

    private fun words(s: String) = fold(s).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    /** Suchwörter ohne Füllwörter und Zahlen; „ohne Zucker“ wird nicht verlangt. */
    fun tokens(q: String): List<String> {
        val raw = q.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>(); var skip = false
        for (w in raw) {
            if (skip) { skip = false; continue }
            if (w == "ohne") { skip = true; continue }
            if (w in STOP || w.all { it.isDigit() } || w.length < 2) continue
            out += fold(w)
        }
        return out.distinct()
    }

    /** Die Suchwörter in Originalschreibweise, z. B. für „Als einzelne Zutaten eintragen“. */
    fun contentWords(q: String): List<String> {
        val raw = q.split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }
        val out = mutableListOf<String>(); var skip = false
        for (w in raw) {
            if (skip) { skip = false; continue }
            if (w.lowercase() == "ohne") { skip = true; continue }
            if (w.lowercase() in STOP || w.all { it.isDigit() } || w.length < 2) continue
            out += w
        }
        return out.distinctBy { it.lowercase() }
    }

    /** Erlaubte Tippfehler je nach Wortlänge. */
    private fun allowed(len: Int) = when { len < 5 -> 0; len < 9 -> 1; else -> 2 }

    /** Damerau-Levenshtein (mit vertauschten Nachbarbuchstaben), bricht ab, sobald [max] überschritten ist. */
    fun distance(a: String, b: String, max: Int = 3): Int {
        if (kotlin.math.abs(a.length - b.length) > max) return max + 1
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, d[i - 2][j - 2] + 1)
                d[i][j] = v; if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
        }
        return d[a.length][b.length]
    }

    private fun stem(w: String) = when {
        w.length > 5 && w.endsWith("en") -> w.dropLast(2)
        w.length > 4 && (w.endsWith("n") || w.endsWith("e") || w.endsWith("s")) -> w.dropLast(1)
        else -> w
    }

    /** Wie gut passt ein Suchwort zu einem Wort: 3 gleich/Anfang, 2 enthalten (Bratkartoffeln ⊃ kartoffel), 1 mit Tippfehler, 0 gar nicht. */
    fun wordScore(t: String, w: String): Int {
        if (w == t || w.startsWith(t) || stem(w) == stem(t)) return 3
        val st = stem(t)
        if (st.length >= 4 && w.contains(st)) return 2
        val a = allowed(t.length)
        // Tippfehler fast nie im ersten Buchstaben – so bleiben „Reis“ und „Eis“ getrennt
        if (a > 0 && w.isNotEmpty() && w[0] == t[0]) {
            if (distance(t, w, a) <= a) return 1
            if (w.length > t.length && distance(t, w.take(t.length), a) <= a) return 1
            // Tippfehler im Wortteil eines zusammengesetzten Worts („Bratkartofeln“)
            if (w.length > t.length + 2) for (i in 1..w.length - t.length) if (distance(t, w.substring(i, i + t.length), a) <= a) return 1
        }
        return 0
    }

    /** Bestes Ergebnis eines Suchworts in einem Text. */
    fun inText(t: String, text: String): Int = words(text).maxOfOrNull { wordScore(t, it) } ?: 0

    data class Scored<T>(val value: T, val score: Int, val all: Boolean)

    /**
     * Bewertet Treffer: Namen zählen mehr als Zutaten. [all] = jedes Suchwort kommt vor.
     * [extra] liefert weitere Texte (Zutaten, Marke) mit geringerem Gewicht.
     */
    fun <T> score(tokens: List<String>, v: T, name: String, extra: String = ""): Scored<T> {
        if (tokens.isEmpty()) return Scored(v, 0, true)
        var s = 0; var hit = 0
        for (t in tokens) {
            val n = inText(t, name)
            val x = if (n == 0 && extra.isNotBlank()) inText(t, extra) else 0
            if (n > 0 || x > 0) hit++
            s += n * 10 + x * 4
        }
        // kurze, genaue Namen vor langen
        s -= (words(name).size - tokens.size).coerceAtLeast(0)
        return Scored(v, s, hit == tokens.size)
    }

    /**
     * Ordnet eine Liste: Treffer mit allen Suchwörtern zuerst, danach die mit einem Teil davon.
     * Was kein einziges Suchwort enthält, fällt weg.
     */
    fun <T> rank(q: String, list: List<T>, name: (T) -> String, extra: (T) -> String = { "" }, bonus: (T) -> Int = { 0 }): List<T> {
        val tk = tokens(q).ifEmpty { return list }
        val sc = list.map { score(tk, it, name(it), extra(it)) }.filter { it.score > 0 }
        return sc.sortedWith(compareByDescending<Scored<T>> { it.all }.thenByDescending { it.score + bonus(it.value) }).map { it.value }
    }

    /**
     * Korrigiert Tippfehler gegen den Wortschatz der App (Grundliste und eigene Gerichte).
     * Gibt die korrigierte Suche zurück, oder null, wenn nichts zu korrigieren war.
     */
    fun correct(q: String, vocab: Map<String, String>): String? {
        val orig = contentWords(q); if (orig.isEmpty()) return null
        var changed = false
        val out = orig.map { o ->
            val t = fold(o)
            if (t.length < 5 || vocab.keys.any { w -> wordScore(t, w) >= 2 }) o
            else {
                val a = allowed(t.length)
                vocab.keys.filter { it[0] == t[0] }.map { it to distance(t, it, a) }.filter { it.second <= a }.minWithOrNull(compareBy({ it.second }, { kotlin.math.abs(it.first.length - t.length) }))
                    ?.let { changed = true; vocab.getValue(it.first).replaceFirstChar { c -> c.uppercase() } } ?: o
            }
        }
        return if (changed) out.joinToString(" ") else null
    }

    /** Grundliste und bekannte Gerichte (aus der Fotoerkennung), für die Suche ohne Internet. */
    val LOCAL: List<K.Food> by lazy { (K.FOODS + FoodMap.DISHES).distinctBy { it.name.lowercase() } }

    /** Wortschatz aus Grundliste, eigenen Gerichten und deren Zutaten. */
    fun vocab(dishes: List<Dish>): Map<String, String> =
        (LOCAL.flatMap { plain(it.name) } + Produce.WORDS.flatMap { plain(it) } + dishes.flatMap { d -> plain(d.name) + d.items.flatMap { plain(it.name) } } + EXTRA)
            .filter { it.length >= 4 }.associateBy { fold(it) }

    /** Wörter in Kleinbuchstaben, Umlaute bleiben (für die Anzeige der Korrektur). */
    private fun plain(s: String) = s.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.isNotEmpty() }

    /** Häufige Wörter, die in der Grundliste nicht als eigenes Wort vorkommen. */
    private val EXTRA = listOf("bratkartoffeln", "kartoffeln", "speck", "zwiebel", "zwiebeln", "knoblauch", "schinken", "spiegelei", "rührei", "joghurt",
        "quark", "butter", "sahne", "nudeln", "spaghetti", "reis", "brötchen", "toast", "salat", "gurke", "tomaten", "paprika", "möhren", "karotten",
        "hähnchen", "putenbrust", "rindfleisch", "schweinefleisch", "lachs", "thunfisch", "banane", "apfel", "birne", "erdbeeren", "haferflocken",
        "müsli", "käse", "gouda", "mozzarella", "frischkäse", "schokolade", "kaffee", "milch", "hafermilch", "brokkoli", "zucchini", "pilze",
        "champignons", "spinat", "linsen", "bohnen", "kichererbsen", "suppe", "eintopf", "pizza", "lasagne", "gulasch", "schnitzel", "bratwurst",
        "würstchen", "leberkäse", "pommes", "kartoffelsalat", "kartoffelpüree", "rotkohl", "sauerkraut", "knödel", "spätzle", "maultaschen")
}
