package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.Item
import de.bauchgefuehl.app.data.Meal
import kotlin.math.roundToInt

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

    data class Day(val caffeineMg: Double, val alcoholG: Double, val alcoholBy: Map<Drink, Double>, val sweetener: List<String>, val drinksMl: Double,
                   /** Zuckeraustauschstoffe in g, soweit die Packung sie angibt. */
                   val polyolG: Double = 0.0,
                   /** Lebensmittel mit Zuckeraustauschstoffen ohne Mengenangabe. */
                   val polyolUnknown: List<String> = emptyList(),
                   /** Welche Zuckeraustauschstoffe vorkamen (für den Richtwert). */
                   val polyolKinds: Set<String> = emptySet(),
                   /** Größte Koffeinmenge in einer Mahlzeit/einem Getränk. */
                   val caffeineMaxMg: Double = 0.0)

    /** Einordnung gegen einen Richtwert: 0 = deutlich darunter, 1 = nahe dran, 2 = darüber. */
    data class Level(val level: Int, val value: Double, val limit: Double, val unit: String, val short: String, val why: String) {
        val pct get() = (value / limit * 100).roundToInt()
        val text get() = "${fmt(value)} $unit – " + when (level) {
            2 -> "über dem Richtwert von ${fmt(limit)} $unit"
            1 -> "nahe am Richtwert von ${fmt(limit)} $unit ($pct %)"
            else -> "deutlich unter dem Richtwert von ${fmt(limit)} $unit ($pct %)"
        }
    }
    private fun fmt(v: Double) = if (v >= 10) v.roundToInt().toString() else "%.1f".format(v).replace('.', ',').removeSuffix(",0")
    private fun lv(v: Double, lim: Double, unit: String, short: String, why: String) =
        Level(if (v > lim) 2 else if (v >= lim * 0.7) 1 else 0, v, lim, unit, short, why)

    /** Koffein: EFSA hält bis 400 mg am Tag und 200 mg auf einmal für unbedenklich (Erwachsene); mit Gewicht etwa 3 mg/kg auf einmal. */
    fun caffeineLevel(d: Day, weightKg: Double? = null): Level? {
        if (d.caffeineMg < 1) return null
        val single = weightKg?.let { (it * 3).coerceIn(120.0, 300.0) } ?: 200.0
        return if (d.caffeineMaxMg > single && d.caffeineMg <= 400) lv(d.caffeineMaxMg, single, "mg", "auf einmal",
            "Auf einmal gelten etwa ${fmt(single)} mg als unbedenklich" + (if (weightKg != null) " (3 mg je kg Körpergewicht)" else "") + ". Kaffee regt den Darm aber auch ohne Koffein an.")
        else lv(d.caffeineMg, 400.0, "mg", "am Tag", "Bis 400 mg am Tag gelten für Erwachsene als unbedenklich (EFSA). Kaffee regt den Darm aber auch entkoffeiniert an – dein eigener Vergleich sagt mehr.")
    }

    /** Alkohol: ab etwa 20 g am Tag werden Magen- und Darmbeschwerden (Durchfall, Reizung) häufiger. */
    fun alcoholLevel(d: Day): Level? = if (d.alcoholG <= 0) null else
        lv(d.alcoholG, 20.0, "g", "am Tag", "Ab etwa 20 g Alkohol am Tag (z. B. 0,5 l Bier oder 0,25 l Wein) werden Durchfall und Reizung von Magen und Darm häufiger.")

    /** Zuckeraustauschstoffe: Sorbit, Mannit, Maltit oft ab etwa 10 g, Xylit ab etwa 20 g, Erythrit meist erst ab etwa 35 g am Tag. */
    fun polyolLimit(kinds: Set<String>): Double = when {
        kinds.isEmpty() -> 10.0
        kinds.all { it == "Erythrit" } -> 35.0
        kinds.all { it == "Erythrit" || it == "Xylit" } -> 20.0
        else -> 10.0
    }
    fun polyolLevel(d: Day): Level? = if (d.polyolG <= 0) null else
        lv(d.polyolG, polyolLimit(d.polyolKinds), "g", "am Tag", "Zuckeraustauschstoffe wirken abführend: Sorbit, Mannit und Maltit oft ab etwa 10 g, Xylit ab etwa 20 g, Erythrit meist erst ab etwa 35 g am Tag. Bei Reizdarm oft schon weniger.")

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
            sweet.distinct(), meals.filter { it.meal == "Getränk" }.sumOf { m -> m.items.sumOf { it.g } },
            items.sumOf { it.second.polyol ?: 0.0 },
            items.filter { (_, i) -> i.polyol == null && i.sweet.any { it in de.bauchgefuehl.app.data.K.POLYOLS } }.map { it.second.name }.distinct(),
            items.flatMap { (_, i) -> i.sweet.filter { it in de.bauchgefuehl.app.data.K.POLYOLS } }.toSet(),
            meals.maxOfOrNull { m -> m.items.sumOf { caffeine(it) } } ?: 0.0)
    }
}
