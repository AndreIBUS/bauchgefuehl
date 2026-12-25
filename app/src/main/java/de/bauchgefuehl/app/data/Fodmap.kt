package de.bauchgefuehl.app.data

/**
 * FODMAP-Ampel mit Mengen-Schwellen. Viele Lebensmittel sind nur ab einer bestimmten Menge problematisch
 * (eine Scheibe Weizenbrot geht oft, drei eher nicht). Die Schwellen sind eigene, gerundete Richtwerte,
 * angelehnt an veröffentlichte Messungen; sie schwanken je nach Sorte, Reife und Zubereitung.
 *
 * grün = bis [Rule.ok] g meist gut verträglich · gelb = mittlere Menge · rot = ab [Rule.high] g viel.
 * In einer Mahlzeit addieren sich kleine Mengen derselben Gruppe („Stapeln“).
 */
object Fodmap {
    enum class Group(val label: String, val tag: String) {
        FRUKTAN("Fruktane", "fruktan"), GOS("GOS", "gos"), LAKTOSE("Laktose", "laktose"),
        FRUKTOSE("Fruktose", "fruktose"), POLYOLE("Polyole", "polyole")
    }

    /** Reihenfolge = Schwere. UNKNOWN: enthält es, die Menge ist aber nicht bekannt (z. B. Zutat eines Gerichts). */
    enum class Level(val label: String) { GREEN("wenig"), UNKNOWN("enthält"), YELLOW("mittel"), RED("viel") }

    data class Rule(val re: Regex, val groups: List<Group>, val ok: Int, val high: Int, val not: Regex? = null)

    private val F = Group.FRUKTAN; private val G = Group.GOS; private val L = Group.LAKTOSE; private val Fr = Group.FRUKTOSE; private val P = Group.POLYOLE
    private fun r(p: String, ok: Int, high: Int, vararg g: Group, not: String? = null) =
        Rule(Regex(p, RegexOption.IGNORE_CASE), g.toList(), ok, high, not?.let { Regex(it, RegexOption.IGNORE_CASE) })

    /** Erste passende Regel gilt – Spezielles vor Allgemeinem. Mengen in g bzw. ml. */
    val RULES = listOf(
        // FODMAP-arm, auch wenn ein Stichwort unten passt
        r("milchreis|grießbrei", 40, 125, Group.LAKTOSE),
        r("laktosefrei|lactosefrei|glutenfrei|low.?fodmap|fodmap.?arm|frühlingszwiebel.*grün|schnittlauch|knoblauchöl|sprossen|keimling|reis|(?<!süß)kartoffel|quinoa|hirse|polenta|mais(grieß|waffel)", 9999, 9999),
        // Zwiebelgewächse
        r("knoblauch", 0, 3, F),
        r("zwiebel|schalotte", 0, 10, F),
        r("lauch|porree", 15, 40, F),
        // Getreide (Fruktane)
        r("dinkel.*sauerteig|sauerteig.*dinkel", 100, 160, F),
        r("dinkel", 40, 80, F),
        r("couscous|bulgur|grieß", 40, 90, F),
        r("nudel|pasta|spaghetti|penne|lasagne|maultasche|spätzle", 75, 150, F),
        r("pizza|croissant|brezel|laugen|kuchen|keks|zwieback", 30, 60, F),
        r("brot|brötchen|toast|baguette|semmel|weizen|roggen|gerste|knäcke", 25, 50, F),
        r("haferflocken|hafer|müsli|porridge", 50, 100, F, G, not = "hafermilch|haferdrink"),
        // Hülsenfrüchte, Nüsse (GOS)
        r("linse", 45, 90, G),
        r("kichererbse|hummus", 40, 80, G),
        r("bohne", 20, 50, G, F, not = "kaffeebohne|grüne bohne|brechbohne|prinzessbohne|vanille"),
        r("erbse", 30, 60, G, F),
        r("cashew|pistazie", 0, 30, G, F),
        r("mandel", 12, 24, G, not = "mandelmilch|mandeldrink"),
        r("haselnuss", 15, 30, G),
        r("sojamilch|sojadrink", 60, 250, G),
        // Milchprodukte (Laktose); Hartkäse ist praktisch laktosefrei
        r("parmesan|gouda|emmentaler|cheddar|bergkäse|edamer|tilsiter|hartkäse|butter(?!milch)", 9999, 9999),
        r("mozzarella|feta|camembert|brie", 100, 250, L),
        r("milch|kakao|\\blatte|cappuccino|milchshake", 30, 125, L, not = "hafer|mandel|reis|soja|kokos"),
        r("joghurt|skyr|kefir|buttermilch|quark|pudding|\\beis\\b|speiseeis|eiscreme", 40, 125, L, not = "soja|kokos|hafer"),
        r("frischkäse|hüttenkäse|ricotta|sahne|schmand|crème|creme|mascarpone", 40, 100, L),
        // Obst
        r("apfelsaft|birnensaft|apfelschorle", 0, 50, Fr, P),
        r("apfel|äpfel", 15, 50, Fr, P, not = "apfelessig|granatapfel"),
        r("birne", 15, 40, Fr, P),
        r("mango", 40, 80, Fr),
        r("wassermelone", 15, 50, F, Fr, P),
        r("honig|agave", 7, 20, Fr, not = "melone"),
        r("kirsche", 20, 60, Fr, P),
        r("dattel|feige|rosine|trockenobst|trockenpflaume|backpflaume", 10, 30, F, P),
        r("pflaume|zwetschge|pfirsich|nektarine|aprikose", 20, 60, P),
        r("banane.*(grün|unreif)", 100, 200, F),
        r("banane", 35, 100, F),
        r("himbeer|brombeer", 60, 150, Fr, P),
        r("orangensaft", 100, 250, Fr),
        // Gemüse
        r("artischocke", 0, 20, F),
        r("spargel", 10, 40, F, Fr),
        r("blumenkohl", 15, 75, P),
        r("pilz|champignon", 15, 75, P, not = "austernpilz"),
        r("avocado", 30, 60, P),
        r("sellerie", 10, 40, P),
        r("süßkartoffel", 75, 150, P),
        r("rosenkohl|wirsing", 40, 80, F),
        r("rotkohl|weißkohl|sauerkraut", 75, 150, F, P),
        r("zucchini", 65, 150, F),
        r("brokkoli", 75, 150, Fr),
        r("mais", 40, 80, P),
        r("butternut", 45, 90, P),
        // Getränke
        r("rum\\b|portwein|likör", 0, 40, Fr),
        r("kamillentee|fencheltee.*stark", 0, 250, F),
    )

    private val SPLIT = Regex("\\s+(?:mit|und|an|auf|in)\\s+|,\\s*|\\s*&\\s*", RegexOption.IGNORE_CASE)

    fun rule(name: String): Rule? = RULES.firstOrNull { it.re.containsMatchIn(name) && it.not?.containsMatchIn(name) != true }

    /** Bewertung einer Gruppe in einem Lebensmittel: [load] = Anteil an der „viel“-Schwelle (für das Stapeln). */
    data class Part(val group: Group, val level: Level, val ok: Int?, val high: Int?, val load: Double)

    private fun level(g: Double, ok: Int, high: Int) = when { g <= ok -> Level.GREEN; g < high -> Level.YELLOW; else -> Level.RED }

    /**
     * Bewertet ein Lebensmittel. Der Teil vor „mit/und“ ist die Hauptzutat und wird mit der ganzen Menge
     * bewertet; Zutaten danach („… mit Zwiebeln“) nur als „enthält“, weil ihre Menge unbekannt ist.
     * Süßungsmittel aus der Zutatenliste (Sorbit, Xylit …) zählen zu den Polyolen.
     */
    fun of(item: Item): List<Part> {
        val parts = item.name.split(SPLIT).filter { it.isNotBlank() }
        val head = parts.firstOrNull() ?: item.name
        val out = linkedMapOf<Group, Part>()
        val hr = rule(head)
        if (hr != null && hr.ok < 9999) for (g in hr.groups) out[g] = Part(g, level(item.g, hr.ok, hr.high), hr.ok, hr.high, item.g / hr.high.coerceAtLeast(1))
        // Weitere Zutaten im Namen und Stichwörter, wenn die Hauptzutat keine Regel hat
        val rest = parts.drop(1).flatMap { p -> rule(p)?.takeIf { it.ok < 9999 }?.groups ?: tagGroups(K.tagsFromText(p)) }
        // Stichwörter aus dem Namen als „enthält“ – außer bei ausdrücklich FODMAP-armen Lebensmitteln (z. B. laktosefrei)
        val listTags = K.FOODS.firstOrNull { it.name.equals(item.name, true) }?.tags.orEmpty()
        val fromTags = if (hr != null && hr.ok >= 9999) emptyList() else tagGroups((K.tagsFromText(item.name) + listTags).distinct())
        for (g in (rest + fromTags).distinct()) if (g !in out) out[g] = Part(g, Level.UNKNOWN, null, null, 0.0)
        if (item.sweet.any { POLYOL_SWEET.containsMatchIn(it) } && Group.POLYOLE !in out) out[Group.POLYOLE] = Part(Group.POLYOLE, Level.UNKNOWN, null, null, 0.0)
        return out.values.toList()
    }

    private val POLYOL_SWEET = Regex("sorbit|mannit|xylit|maltit|isomalt|lactit", RegexOption.IGNORE_CASE)

    private fun tagGroups(tags: List<String>) = tags.mapNotNull { t -> if (t == "weizen") Group.FRUKTAN else Group.entries.firstOrNull { it.tag == t } }.distinct()

    /** Gesamtstufe eines Lebensmittels; null = keine FODMAP-Gruppe bekannt. */
    fun levelOf(item: Item): Level? = of(item).maxOfOrNull { it.level }

    /** Grün, wenn bekannt FODMAP-arm (Regel ohne Gruppe oder Grundliste ohne FODMAP-Auslöser). */
    fun isLow(name: String): Boolean = rule(name)?.let { it.ok >= 9999 } ?: false

    /** Kurztext für die Suche, z. B. „FODMAP: bis 25 g wenig · ab 50 g viel (Fruktane)“. */
    fun hint(name: String, tags: List<String> = emptyList()): String? {
        val r = rule(name.split(SPLIT).first())
        if (r != null) {
            if (r.ok >= 9999) return "FODMAP-arm"
            val gr = r.groups.joinToString(", ") { it.label }
            return if (r.ok == 0) "FODMAP: schon wenig zählt, ab ${r.high} g viel ($gr)" else "FODMAP: bis ${r.ok} g wenig · ab ${r.high} g viel ($gr)"
        }
        val g = tagGroups(tags.ifEmpty { K.tagsFromText(name) })
        return if (g.isEmpty()) null else "FODMAP: enthält " + g.joinToString(", ") { it.label }
    }

    data class GroupResult(val group: Group, val level: Level, val load: Double, val sources: List<String>)

    /**
     * Ampel der ganzen Mahlzeit je Gruppe. Kleine Mengen addieren sich: Erreicht die Summe die „viel“-Schwelle,
     * ist die Gruppe rot, ab der Hälfte mindestens gelb – auch wenn jedes Lebensmittel für sich grün ist.
     */
    fun meal(items: List<Item>): List<GroupResult> {
        val all = items.flatMap { i -> of(i).map { i to it } }.groupBy { it.second.group }
        return all.map { (g, l) ->
            val load = l.sumOf { it.second.load }
            var lv = l.maxOf { it.second.level }
            if (load >= 1.0) lv = Level.RED else if (load >= 0.5 && l.count { it.second.load > 0 } > 1 && lv < Level.YELLOW) lv = Level.YELLOW
            GroupResult(g, lv, load, l.map { (i, p) -> if (p.level == Level.UNKNOWN) i.name else "${i.name} ${i.g.toInt()} g" })
        }.sortedByDescending { it.level }
    }

    /** Gesamtstufe der Mahlzeit; null = nichts FODMAP-Relevantes erkannt. */
    fun mealLevel(items: List<Item>): Level? = meal(items).maxOfOrNull { it.level }
}
