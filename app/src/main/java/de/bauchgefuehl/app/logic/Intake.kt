package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.Item
import de.bauchgefuehl.app.data.Meal

/**
 * Schätzt Koffein, Alkohol und Süßstoff aus den Namen der Lebensmittel (Richtwerte pro 100 ml/g).
 * Getränke: 1 g ≈ 1 ml.
 */
object Intake {
    // Koffein in mg pro 100 ml (Richtwerte, z. B. EFSA/Verbraucherzentrale)
    private val CAFFEINE = listOf(
        Regex("(?i)espresso|ristretto") to 210.0, Regex("(?i)cold brew") to 60.0, Regex("(?i)energy|red ?bull|monster") to 32.0,
        Regex("(?i)cappuccino|flat white") to 45.0, Regex("(?i)\\blatte\\b|milchkaffee|café au lait") to 30.0,
        Regex("(?i)kaffee|americano|coffee") to 55.0, Regex("(?i)\\bmate\\b|club-?mate") to 20.0,
        Regex("(?i)cola|pepsi") to 10.0, Regex("(?i)grüntee|grüner tee|matcha") to 20.0, Regex("(?i)schwarztee|schwarzer tee|earl grey|\\bchai\\b") to 22.0,
        Regex("(?i)eistee") to 8.0, Regex("(?i)kakao|trinkschokolade") to 5.0,
    )
    private val NO_CAFFEINE = Regex("(?i)entkoffeiniert|koffeinfrei|decaf|kräutertee|pfefferminz|kamille|fencheltee|rooibos")

    enum class Drink(val label: String) { BEER("Bier"), WINE("Wein/Sekt"), SPIRIT("Spirituosen"), MIXED("Mixgetränke") }
    // Alkohol in Vol.-%
    private val ALCOHOL = listOf(
        Triple(Regex("(?i)alkoholfrei|\\b0[,.]0\\b"), 0.0, Drink.BEER),
        Triple(Regex("(?i)weinbrand|cognac|brandy"), 38.0, Drink.SPIRIT),
        Triple(Regex("(?i)weintraube|weinessig|sauerkraut|weinblätter"), 0.0, Drink.WINE),
        Triple(Regex("(?i)\\bradler\\b|\\balster\\b"), 2.5, Drink.BEER),
        Triple(Regex("(?i)\\bbier\\b|bier$|\\bpils|weizenbier|weißbier|hefeweizen|\\bhelles\\b|\\blager\\b|\\bale\\b|\\bstout\\b|bockbier|kölsch|altbier|export"), 5.0, Drink.BEER),
        Triple(Regex("(?i)sekt|prosecco|champagner|\\bcava\\b"), 11.0, Drink.WINE),
        Triple(Regex("(?i)(?<!sch)wein\\b|(?<!sch)wein$|^wein|riesling|\\brosé\\b|glühwein|weinschorle|\\bspritz\\b"), 11.5, Drink.WINE),
        Triple(Regex("(?i)likör|baileys|amaretto|aperol|campari"), 20.0, Drink.SPIRIT),
        Triple(Regex("(?i)wodka|vodka|whisk(e)?y|\\brum\\b|\\bgin\\b|\\bkorn\\b|schnaps|tequila|obstler|grappa|\\bouzo\\b|jägermeister"), 38.0, Drink.SPIRIT),
        Triple(Regex("(?i)cocktail(?!tomate|so[ßs]e|sauce|würst|garnel|shrimp|krabbe|kirsch|frucht|frücht|zwiebel|gurke)|longdrink|mojito|caipirinha|cuba libre|gin tonic|\\bhugo\\b"), 10.0, Drink.MIXED),
    )
    private val SWEETENER = Regex("(?i)zero|light|diät|diet|zuckerfrei|ohne zucker|süßstoff|sucralose|aspartam|stevia|erythrit|xylit|sorbit|maltit|acesulfam|cyclamat|saccharin")

    data class Day(val caffeineMg: Double, val alcoholG: Double, val alcoholBy: Map<Drink, Double>, val sweetener: List<String>, val drinksMl: Double)

    fun caffeine(i: Item): Double = if (NO_CAFFEINE.containsMatchIn(i.name)) 0.0 else CAFFEINE.firstOrNull { it.first.containsMatchIn(i.name) }?.second?.times(i.g / 100) ?: 0.0

    /** Gramm reiner Alkohol (ml × Vol.-% × 0,789). */
    fun alcohol(i: Item): Pair<Drink, Double>? {
        val (_, vol, kind) = ALCOHOL.firstOrNull { it.first.containsMatchIn(i.name) } ?: return null
        return kind to i.g * vol / 100 * 0.789
    }

    fun sweetened(i: Item) = i.sweet.isNotEmpty() || SWEETENER.containsMatchIn(i.name)

    /** „Cola Zero (Aspartam, Acesulfam K)“ – Arten laut Zutatenliste, sonst nur der Name. */
    fun sweetLabel(i: Item) = i.name + if (i.sweet.isNotEmpty()) " (${i.sweet.joinToString(", ")})" else ""

    fun day(meals: List<Meal>): Day {
        val items = meals.flatMap { m -> m.items.map { m to it } }
        val alc = items.mapNotNull { (_, i) -> alcohol(i) }.filter { it.second > 0 }
        val sweet = items.filter { (_, i) -> sweetened(i) }.map { sweetLabel(it.second) } +
            meals.filter { "suessstoff" in it.tags && it.items.none(::sweetened) }.map { it.items.firstOrNull()?.name ?: it.meal }
        return Day(items.sumOf { caffeine(it.second) }, alc.sumOf { it.second }, alc.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() },
            sweet.distinct(), meals.filter { it.meal == "Getränk" }.sumOf { m -> m.items.sumOf { it.g } })
    }
}
