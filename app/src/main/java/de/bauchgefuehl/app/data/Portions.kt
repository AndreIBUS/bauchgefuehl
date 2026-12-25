package de.bauchgefuehl.app.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Übliche Mengen je Lebensmittel („1 Scheibe“, „1 EL“, „1 Ei“) mit ungefährem Gewicht.
 * Erkannt am Namen, funktioniert also auch für Produkte aus der Online-Suche.
 */
object Portions {
    data class Portion(val one: String, val many: String, val g: Double) {
        /** „2 Scheiben“, „½ Scheibe“, „1½ Scheiben“ */
        fun label(n: Double): String = "${count(n)} ${if (n > 1.0) many else one}"
    }

    fun count(n: Double): String {
        val whole = n.toInt(); val half = abs(n - whole - 0.5) < 0.01
        return when {
            half && whole == 0 -> "½"
            half -> "$whole½"
            abs(n - n.roundToInt()) < 0.01 -> "${n.roundToInt()}"
            else -> "%.1f".format(Locale.GERMANY, n)
        }
    }

    private fun p(one: String, g: Int, many: String = one) = Portion(one, many, g.toDouble())
    private val SCHEIBE = "Scheibe" to "Scheiben"
    private fun scheibe(g: Int) = p(SCHEIBE.first, g, SCHEIBE.second)
    private fun stueck(g: Int) = p("Stück", g)
    private fun tl(g: Int) = p("TL", g)
    private fun el(g: Int) = p("EL", g)
    private fun glas(g: Int) = p("Glas", g, "Gläser")
    private fun tasse(g: Int) = p("Tasse", g, "Tassen")
    private fun handvoll(g: Int) = p("Handvoll", g)
    private fun portion(g: Int) = p("Portion", g, "Portionen")

    /** Regeln von speziell nach allgemein; die erste passende gilt. */
    private val RULES: List<Pair<Regex, List<Portion>>> = listOf(
        // Gerichte mit irreführenden Wortteilen zuerst
        "käsespätzle|käsenudeln|mac and cheese" to listOf(p("Beilage", 150, "Beilagen"), p("Hauptportion", 300, "Hauptportionen")),
        "käsekuchen|cheesecake" to listOf(stueck(120)),
        "käsetoast|croque" to listOf(stueck(150)),
        "butterkäse" to listOf(scheibe(20)),
        "kartoffelsalat|nudelsalat" to listOf(p("Beilage", 150, "Beilagen"), portion(250)),
        "^(kartoffel)?püree|^kartoffelbrei" to listOf(p("Beilage", 200, "Beilagen")),
        "eistee" to listOf(p("Dose", 330, "Dosen"), glas(250), p("Flasche", 500, "Flaschen")),
        "heiße schokolade|trinkschokolade" to listOf(tasse(200), p("Becher", 300, "Becher")),
        // Aufstriche, Fette, Süßes zum Löffeln
        "honig|marmelade|konfitüre|gelee|nutella|nuss-nougat|schokocreme|aufstrich|sirup|ahornsirup|agavendicksaft" to listOf(tl(7), el(20)),
        "erdnussbutter|mandelmus|nussmus|tahin" to listOf(tl(7), el(16)),
        "butter|margarine|ghee|schmalz" to listOf(p("dünn für 1 Scheibe", 7, "dünn für Scheiben"), tl(5), el(15)),
        "olivenöl|rapsöl|sonnenblumenöl|leinöl|\\böl\\b" to listOf(tl(5), el(10)),
        "zucker|kakaopulver" to listOf(tl(4), el(12)),
        "sahne|schmand|crème fraîche|creme fraiche|saure sahne" to listOf(p("Schuss", 10, "Schuss"), el(15), p("Becher", 200, "Becher")),
        "frischkäse|hüttenkäse|körniger frischkäse" to listOf(p("für 1 Scheibe", 20, "für Scheiben"), el(20), p("Becher", 200, "Becher")),
        "quark|skyr" to listOf(el(30), p("Becher", 250, "Becher"), portion(150)),
        "joghurt|kefir" to listOf(el(20), p("Becher", 150, "Becher"), portion(200)),
        "parmesan|reibekäse|geriebener" to listOf(el(5), handvoll(20)),
        "mozzarella|burrata" to listOf(p("Kugel", 125, "Kugeln"), scheibe(20)),
        "feta|hirtenkäse|schafskäse" to listOf(scheibe(30), p("Packung", 200, "Packungen")),
        "käse|gouda|emmentaler|edamer|tilsiter|cheddar|butterkäse|bergkäse|camembert|brie" to listOf(scheibe(20), stueck(30)),
        // Brot und Backwaren
        "knäckebrot|knäcke" to listOf(scheibe(10)),
        "zwieback" to listOf(stueck(10)),
        "reiswaffel|maiswaffel" to listOf(stueck(8)),
        "toast|sandwichbrot" to listOf(scheibe(25)),
        "laugen|brezel|breze" to listOf(stueck(80)),
        "croissant|franzbrötchen|plunder" to listOf(stueck(60)),
        "bagel" to listOf(stueck(90)),
        "brötchen|semmel|schrippe|weckle|weck|baguettebrötchen|ciabatta" to listOf(stueck(60), p("Hälfte", 30, "Hälften")),
        "baguette" to listOf(scheibe(15), p("Stück (10 cm)", 50, "Stück (10 cm)")),
        "brot|pumpernickel" to listOf(scheibe(50), p("dicke Scheibe", 70, "dicke Scheiben")),
        // Frühstück
        "haferflocken|müsli|granola|porridge|overnight oats" to listOf(el(10), portion(50), p("Schale", 60, "Schalen")),
        "cornflakes|cerealien|frühstücksflocken|crunchy|knusper" to listOf(el(8), p("Schale", 40, "Schalen")),
        "rührei" to listOf(p("aus 1 Ei", 60, "aus Eiern"), p("aus 2 Eiern", 120, "aus 2 Eiern")),
        "spiegelei|frühstücksei|(^|[\\s,(])eier?([\\s,)]|$)|gekochtes ei|^ei\\b" to listOf(p("Ei (M)", 55, "Eier (M)"), p("Ei (L)", 65, "Eier (L)")),
        "omelett" to listOf(p("aus 2 Eiern", 130, "aus 2 Eiern"), p("aus 3 Eiern", 190, "aus 3 Eiern")),
        "pfannkuchen|pancake|crêpe|crepe|eierkuchen" to listOf(stueck(70)),
        "waffel" to listOf(stueck(60)),
        // Wurst, Fleisch, Fisch
        "salami|chorizo|pfefferbeißer" to listOf(scheibe(5), p("Portion (Brotbelag)", 25, "Portionen")),
        "schinken|aufschnitt|mortadella|lyoner|fleischwurst|putenbrust|bierschinken|leberwurst|teewurst" to listOf(scheibe(15), p("Portion (Brotbelag)", 30, "Portionen")),
        "wiener|würstchen|frankfurter|bockwurst|hotdog|hot dog" to listOf(stueck(50)),
        "bratwurst|currywurst|rostbratwurst" to listOf(stueck(100), p("Rostbratwurst", 30, "Rostbratwürste")),
        "frikadelle|bulette|fleischpflanzerl|köfte" to listOf(stueck(80)),
        "fischstäbchen" to listOf(stueck(30)),
        "schnitzel" to listOf(stueck(180)),
        "hähnchenbrust|putenschnitzel|hähnchenschenkel" to listOf(stueck(150)),
        "lachs|fischfilet|forelle|kabeljau|seelachs" to listOf(p("Filet", 125, "Filets")),
        "steak" to listOf(stueck(200)),
        "speck|bacon" to listOf(scheibe(10)),
        "thunfisch" to listOf(p("Dose (abgetropft)", 140, "Dosen")),
        "hack" to listOf(portion(125), p("Packung", 500, "Packungen")),
        "tofu" to listOf(portion(100), p("Packung", 200, "Packungen")),
        "sushi|maki|nigiri" to listOf(stueck(30), p("Box (8 Stück)", 240, "Boxen")),
        "hummus" to listOf(el(20), portion(50)),
        "(kichererbsen|linsen|bohnen|erbsen)(?!suppe|eintopf)" to listOf(el(20), p("Beilage", 150, "Beilagen"), p("Dose (abgetropft)", 240, "Dosen")),
        // Obst
        "banane" to listOf(p("Banane", 120, "Bananen")),
        "apfel(?!saft|mus|kuchen|strudel|schorle)" to listOf(p("Apfel", 150, "Äpfel"), p("kleiner Apfel", 100, "kleine Äpfel")),
        "birne(?!n?saft)" to listOf(p("Birne", 160, "Birnen")),
        "orange(?!nsaft)|apfelsine" to listOf(p("Orange", 150, "Orangen")),
        "mandarine|clementine" to listOf(stueck(60)),
        "kiwi" to listOf(stueck(75)),
        "pfirsich|nektarine" to listOf(stueck(130)),
        "pflaume|zwetsch" to listOf(stueck(35)),
        "aprikose" to listOf(stueck(40)),
        "avocado" to listOf(p("halbe Avocado", 70, "halbe Avocados"), stueck(140)),
        "mango" to listOf(p("Mango (Fruchtfleisch)", 250, "Mangos"), p("Schale", 150, "Schalen")),
        "erdbeer|himbeer|heidelbeer|blaubeer|beeren|weintraube|trauben|kirsche" to listOf(handvoll(80), p("Schale", 150, "Schalen")),
        "trockenpflaume|dattel|feige|rosine|trockenobst" to listOf(stueck(8), handvoll(30)),
        "melone" to listOf(scheibe(200)),
        // Gemüse
        "kirschtomate|cherrytomate|cocktailtomate" to listOf(stueck(15), handvoll(100)),
        "tomate(?!nsuppe|nsoße|nsauce|nmark)" to listOf(stueck(80)),
        "gurke" to listOf(scheibe(10), p("halbe Gurke", 200, "halbe Gurken")),
        "karotte|möhre" to listOf(stueck(80)),
        "paprika(?!pulver)" to listOf(p("halbe Paprika", 75, "halbe Paprika"), stueck(150)),
        "zwiebel" to listOf(stueck(70), p("halbe Zwiebel", 35, "halbe Zwiebeln")),
        "knoblauch" to listOf(p("Zehe", 4, "Zehen")),
        "lauch|porree" to listOf(p("Stange", 150, "Stangen")),
        "brokkoli|blumenkohl|rosenkohl|spinat|zucchini|pilze|champignons|kohl|kraut" to listOf(p("Beilage", 150, "Beilagen"), handvoll(50)),
        "salat" to listOf(p("Schale", 150, "Schalen"), p("Beilagensalat", 80, "Beilagensalate")),
        // Beilagen
        "pommes" to listOf(p("kleine Portion", 100, "kleine Portionen"), p("mittlere Portion", 150, "mittlere Portionen")),
        "kartoffel|salzkartoffel|pellkartoffel" to listOf(p("Kartoffel (mittel)", 80, "Kartoffeln (mittel)"), p("Beilage", 200, "Beilagen")),
        "reis|nudeln|spaghetti|pasta|penne|quinoa|couscous|bulgur|spätzle|gnocchi" to listOf(p("Beilage", 150, "Beilagen"), p("Hauptportion", 250, "Hauptportionen")),
        // Gerichte
        "pizza" to listOf(p("Stück (⅛)", 45, "Stücke (⅛)"), p("ganze Pizza", 350, "ganze Pizzen")),
        "burger|döner|dürüm|wrap|burrito" to listOf(stueck(250)),
        "suppe|eintopf|chili|gulasch|curry" to listOf(p("Teller", 300, "Teller"), p("Schale", 250, "Schalen")),
        "lasagne|auflauf|moussaka" to listOf(portion(350)),
        // Süßes und Snacks
        "eis(?!tee|bergsalat)|gelato" to listOf(p("Kugel", 60, "Kugeln")),
        "kuchen|torte|strudel|käsekuchen" to listOf(stueck(100)),
        "muffin|cupcake" to listOf(stueck(90)),
        "donut|berliner|krapfen" to listOf(stueck(70)),
        "keks|cookie|plätzchen|butterkeks" to listOf(stueck(10)),
        "schokolade|schoko" to listOf(p("Rippe", 5, "Rippen"), p("Reihe", 20, "Reihen"), p("Tafel", 100, "Tafeln")),
        "gummibär|fruchtgummi|weingummi|lakritz" to listOf(handvoll(25), p("Tüte (klein)", 100, "Tüten")),
        "chips|flips|salzstangen|cracker" to listOf(handvoll(15), p("Schale", 50, "Schalen")),
        "nüsse|mandeln|cashew|walnüsse|haselnüsse|erdnüsse|pistazien|studentenfutter" to listOf(handvoll(25), el(10)),
        "kaugummi" to listOf(stueck(2)),
        // Getränke
        "espresso|ristretto" to listOf(tasse(30)),
        "kaffee|cappuccino|latte|milchkaffee|tee\\b|tee |kakao|heiße schokolade" to listOf(tasse(200), p("Becher", 300, "Becher")),
        "milch(?!kaffee|reis|schokolade)" to listOf(p("Schuss (Kaffee)", 10, "Schuss"), glas(200), p("Becher", 300, "Becher")),
        "bier|radler|weizen(?!brot|brötchen|mehl)" to listOf(p("Flasche", 500, "Flaschen"), p("kleine Flasche", 330, "kleine Flaschen")),
        "wein|sekt|prosecco" to listOf(glas(150), p("Glas (0,2 l)", 200, "Gläser (0,2 l)")),
        "cola|limo|fanta|sprite|energy|eistee|mate" to listOf(p("Dose", 330, "Dosen"), glas(250), p("Flasche", 500, "Flaschen")),
        "saft|schorle|smoothie" to listOf(glas(200), p("Flasche", 500, "Flaschen")),
        "wasser|sprudel" to listOf(glas(250), p("Flasche", 500, "Flaschen")),
    ).map { (r, l) -> Regex(r, RegexOption.IGNORE_CASE) to l }

    /** Übliche Mengen für ein Lebensmittel, leer wenn keine bekannt. */
    fun of(name: String): List<Portion> =
        if (Regex("\\smit\\s", RegexOption.IGNORE_CASE).containsMatchIn(name)) emptyList() // zusammengesetzte Gerichte: Gramm
        else Produce.pieces(name) ?: RULES.firstOrNull { it.first.containsMatchIn(name) }?.second.orEmpty()

    /** Welche Menge passt zur Grammzahl (ganz oder halb, ab ½)? Erst die genaueste. */
    fun match(name: String, g: Double): Pair<Portion, Double>? = of(name).asSequence().mapNotNull { p ->
        val n = g / p.g
        val r = (n * 2).roundToInt() / 2.0
        if (r >= 0.5 && r <= 20 && abs(n - r) * p.g < 1.0) p to r else null
    }.firstOrNull()

    /** Kurzer Text für die Anzeige, z. B. „2 Scheiben“. */
    fun describe(name: String, g: Double): String? = match(name, g)?.let { (p, n) -> p.label(n) }
}
