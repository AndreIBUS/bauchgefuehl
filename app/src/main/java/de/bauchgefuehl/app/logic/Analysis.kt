package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val H = 3_600_000L
private val zone get() = ZoneId.systemDefault()
fun Long.localDate(): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun Long.hm(): String = Instant.ofEpochMilli(this).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
fun Long.dmy(): String = Instant.ofEpochMilli(this).atZone(zone).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
fun LocalDate.startMs() = atStartOfDay(zone).toInstant().toEpochMilli()
fun pct(r: Double?) = r?.let { "${(it * 100).roundToInt()} %" } ?: "–"
fun Double.de(d: Int = 1) = "%.${d}f".format(this).replace('.', ',')

data class Rate(val n: Int, val k: Int) { val r: Double? get() = if (n > 0) k.toDouble() / n else null }
data class TriggerRow(val tag: String, val meals: Int, val with: Rate, val without: Rate) {
    val hot get() = with.r != null && without.r != null && with.r!! - without.r!! >= 0.15
}
data class LifeRow(val label: String, val n: Int, val unit: String, val rate: Rate)
/** Eigener Faktor: auffällige Stuhlgänge und mittlerer Bauchschmerz in 24 h nach dem Eintrag. */
data class FactorRow(val name: String, val n: Int, val rate: Rate, val pain: Double?)

class Analysis(val entries: List<Entry>, val days: List<HealthDay>, val profile: Profile) {
    val meals = entries.filterIsInstance<Meal>()
    /** Echte Stuhlgänge (ohne erfolglose Toilettengänge). */
    val stools = entries.filterIsInstance<Stool>().filter { !it.empty }
    /** Toilettengänge ohne Erfolg (nur Drang). */
    val attempts = entries.filterIsInstance<Stool>().filter { it.empty }
    val moods = entries.filterIsInstance<Mood>()
    val meds = entries.filterIsInstance<Med>()
    val practices = entries.filterIsInstance<Practice>()
    /** Mittlere Unruhe im Bauch vor und nach den Übungen (nur Einträge mit beiden Werten). */
    val practiceDelta: Pair<Double, Double>? by lazy {
        practices.filter { it.before != null && it.after != null }.takeIf { it.size >= 2 }?.let { l -> l.map { it.before!! }.average() to l.map { it.after!! }.average() }
    }

    private fun win(ts: Long, a: Long, b: Long) = stools.filter { it.ts in (ts + a)..(ts + b) }
    /** Wie [win], aber ohne Stuhlgänge an Infekt-/Fiebertagen. */
    private fun winHealthy(ts: Long, a: Long, b: Long) = win(ts, a, b).filter { it.ts.localDate() !in sickDays }

    /** Tage mit Infekt oder Fieber und der Tag danach: Durchfall dort kommt meist vom Infekt, nicht vom Essen. */
    val sickDays: Set<LocalDate> by lazy {
        (entries.filterIsInstance<Mood>().filter { it.sick }.map { it.ts.localDate() } + days.filter { (it.tempMax ?: 0.0) >= 38.0 }.map { LocalDate.parse(it.date) })
            .flatMap { listOf(it, it.plusDays(1)) }.toSet()
    }
    /** Mahlzeiten außerhalb von Infekt-Tagen; Grundlage der Auslöser- und Enzym-Auswertung. */
    private val healthyMeals by lazy { meals.filter { it.ts.localDate() !in sickDays } }
    val sickMealsSkipped get() = meals.size - healthyMeals.size

    /** Zyklus (Periode) und Beschwerden je Zyklusphase. */
    val cycle by lazy { Cycle(entries) }
    val cycleStats by lazy { cycle.stats(this) }
    private fun rate(ws: List<List<Stool>>) = Rate(ws.sumOf { it.size }, ws.sumOf { w -> w.count { it.bad } })

    val firstTs = entries.minOfOrNull { it.ts }
    val lastTs = entries.maxOfOrNull { it.ts }
    /** Wasserlassen (optional erfasst). */
    val urines by lazy { entries.filterIsInstance<Urine>() }
    val urineFindings by lazy { UrineCheck.findings(entries, profile) }
    data class UrineStats(val days: Int, val count: Int, val perDay: Double, val nightPerDay: Double, val darkShare: Double?, val burn: Int,
                          val urgentShare: Double?, val hardOnDark: Double?, val hardOther: Double?, val drinkDark: Double?, val drinkOther: Double?)
    val urineStats: UrineStats? by lazy {
        if (urines.isEmpty()) return@lazy null
        val byDay = urines.groupBy { it.ts.localDate() }
        val days = byDay.size
        val colored = urines.filter { it.color != null }
        val darkDays = byDay.filterValues { l -> l.any { it.dark } }.keys
        val otherDays = byDay.keys - darkDays
        val stoolsByDay = stools.groupBy { it.ts.localDate() }
        fun hard(ds: Set<LocalDate>) = ds.flatMap { d -> stoolsByDay[d].orEmpty() + stoolsByDay[d.plusDays(1)].orEmpty() }.takeIf { it.size >= 2 }?.let { l -> l.count { it.bristol <= 2 }.toDouble() / l.size }
        fun drink(ds: Set<LocalDate>) = ds.mapNotNull { d -> intakeDays[d]?.drinksMl }.takeIf { it.size >= 2 }?.average()
        UrineStats(days, urines.size, urines.size.toDouble() / days, urines.count { it.night }.toDouble() / days,
            colored.takeIf { it.size >= 3 }?.let { l -> l.count { it.dark }.toDouble() / l.size }, urines.count { it.burn },
            urines.filter { it.urgency != null }.takeIf { it.size >= 3 }?.let { l -> l.count { (it.urgency ?: 0) >= 7 }.toDouble() / l.size },
            if (darkDays.size >= 2 && otherDays.size >= 2) hard(darkDays) else null, if (darkDays.size >= 2 && otherDays.size >= 2) hard(otherDays) else null,
            if (darkDays.size >= 2) drink(darkDays) else null, if (otherDays.size >= 2) drink(otherDays) else null)
    }

    /** Koffein, Alkohol, Zuckeraustauschstoffe je Tag (ohne Infekttage). */
    val intakeDays: Map<java.time.LocalDate, Intake.Day> by lazy { healthyMeals.groupBy { it.ts.localDate() }.mapValues { Intake.day(it.value) } }

    /** „Alkohol an 3 Tagen, Koffein an 1 Tag“ – Tage über dem Richtwert. */
    fun intakeOver(): String {
        val d = intakeDays.values
        fun n(x: Int) = if (x == 1) "1 Tag" else "$x Tagen"
        return listOfNotNull(
            d.count { (Intake.alcoholLevel(it)?.level ?: 0) == 2 }.takeIf { it > 0 }?.let { "Alkohol (> 20 g) an ${n(it)}" },
            d.count { (Intake.caffeineLevel(it)?.level ?: 0) == 2 }.takeIf { it > 0 }?.let { "Koffein (> 400 mg bzw. > 200 mg auf einmal) an ${n(it)}" },
            d.count { (Intake.polyolLevel(it)?.level ?: 0) == 2 }.takeIf { it > 0 }?.let { "Zuckeraustauschstoffe an ${n(it)}" },
        ).joinToString(", ")
    }

    val dayCount = if (firstTs == null) 0 else Duration.between(firstTs.localDate().atStartOfDay(), lastTs!!.localDate().atStartOfDay()).toDays().toInt() + 1
    val badShare: Double? = if (stools.isEmpty()) null else stools.count { it.bad }.toDouble() / stools.size
    val avgBristol: Double? = if (stools.isEmpty()) null else stools.map { (it.bristol + (it.bristolEnd ?: it.bristol)) / 2.0 }.average()
    val dist = (1..7).map { b -> stools.count { it.bristol == b } }

    /** Wechselnde Form während eines Stuhlgangs (Beginn → Ende). */
    data class MixedStats(val n: Int, val share: Double, val top: List<Pair<String, Int>>, val firmToLoose: Int, val hardToLiquid: Int, val looseToFirm: Int)
    val mixed: MixedStats? by lazy {
        val m = stools.filter { it.mixed }
        if (m.isEmpty()) null else MixedStats(m.size, m.size.toDouble() / stools.size,
            m.groupingBy { it.bLabel }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key to it.value },
            m.count { it.bristol <= 4 && it.bristolEnd!! >= 6 }, m.count { it.bristol <= 2 && it.bristolEnd!! >= 6 }, m.count { it.bristolEnd!! < it.bristol })
    }
    /** Getrunken pro Tag (ml), nur Tage mit Getränke-Einträgen. */
    val drinksByDay: Map<java.time.LocalDate, Double> = meals.filter { it.meal == "Getränk" }.groupBy { it.ts.localDate() }
        .mapValues { (_, ms) -> ms.sumOf { m -> m.items.sumOf { it.g } } }
    val avgDrinks: Double? = drinksByDay.values.takeIf { it.size >= 3 }?.average()
    /** Getrunken am Vortag von hartem Stuhl (Bristol 1–2) vs. sonst. */
    val drinksBeforeHard: Pair<Double, Double>? = run {
        if (drinksByDay.size < 5) return@run null
        val hardDays = stools.filter { it.bMin <= 2 }.map { it.ts.localDate() }.toSet()
        val (a, b) = drinksByDay.entries.partition { (d, _) -> d.plusDays(1) in hardDays || d in hardDays }
        if (a.size < 2 || b.size < 2) null else a.map { it.value }.average() to b.map { it.value }.average()
    }
    /** Zeit bis wieder Ruhe im Bauch (Min.): im Schnitt sowie nach dringendem vs. normalem Drang. */
    val avgDuration: Double? = entries.filterIsInstance<Stool>().mapNotNull { it.duration }.takeIf { it.size >= 2 }?.average()
    val calmUrgent: Double? = entries.filterIsInstance<Stool>().filter { it.urgency >= 7 }.mapNotNull { it.duration }.takeIf { it.size >= 2 }?.average()
    val calmNormal: Double? = entries.filterIsInstance<Stool>().filter { it.urgency < 7 }.mapNotNull { it.duration }.takeIf { it.size >= 2 }?.average()

    val triggers: List<TriggerRow> by lazy { K.TAGS.keys.map { t ->
        val w = healthyMeals.filter { t in it.tags }; val wo = healthyMeals.filter { t !in it.tags }
        TriggerRow(t, w.size, rate(w.map { winHealthy(it.ts, 6 * H, 48 * H) }), rate(wo.map { winHealthy(it.ts, 6 * H, 48 * H) }))
    }.filter { it.meals >= 3 && it.with.n > 0 }.sortedByDescending { (it.with.r ?: 0.0) - (it.without.r ?: 0.0) } }

    val topTrigger by lazy { triggers.firstOrNull { it.hot } }

    /** Eine Mahlzeit mit einem Auslöser: was ihn ausgelöst hat und wie der Stuhlgang 6–48 Std. danach war. */
    data class TriggerMeal(val meal: Meal, val bad: Int, val total: Int, val fat: Double?, val cause: List<String>)

    /** Bis zu [max] Mahlzeiten mit dem Auslöser: bei „Sehr fettig“ die fettreichsten, sonst die letzten. */
    fun triggerMeals(tag: String, max: Int = 5, byBad: Boolean = false): List<TriggerMeal> {
        val l = healthyMeals.filter { tag in it.tags }.map { m ->
            val w = winHealthy(m.ts, 6 * H, 48 * H)
            val cause = m.items.filter { tag in it.tags || tag in K.tagsFromText(it.name) || (tag == "fett" && (it.fat100 ?: 0.0) >= 15) || (tag == "suessstoff" && it.sweet.isNotEmpty()) }.map { it.name }
            TriggerMeal(m, w.count { it.bad }, w.size, m.fat, cause)
        }
        // Danach auffällig: Anteil auffälliger Stuhlgänge, dann Anzahl, dann Fett
        if (byBad) return l.sortedWith(compareByDescending<TriggerMeal> { if (it.total > 0) it.bad.toDouble() / it.total else -1.0 }
            .thenByDescending { it.bad }.thenByDescending { it.fat ?: -1.0 }.thenByDescending { it.meal.ts }).take(max)
        return (if (tag == "fett") l.sortedWith(compareByDescending<TriggerMeal> { it.fat ?: -1.0 }.thenByDescending { it.meal.ts }) else l.sortedByDescending { it.meal.ts }).take(max)
    }

    /**
     * FODMAP nach Menge: Mahlzeiten mit „mittel“ oder „viel“ einer Gruppe (laut Ampel) gegen solche mit „wenig“ oder ohne.
     * So zeigt sich, ob erst größere Mengen Beschwerden machen.
     */
    data class FodmapRow(val group: de.bauchgefuehl.app.data.Fodmap.Group, val meals: Int, val high: Rate, val low: Rate, val redMeals: Int) {
        val hot get() = high.r != null && low.r != null && high.r!! - low.r!! >= 0.15
    }
    val fodmapRows: List<FodmapRow> by lazy {
        val lv = healthyMeals.associateWith { m -> de.bauchgefuehl.app.data.Fodmap.meal(m.items).associate { it.group to it.level } }
        de.bauchgefuehl.app.data.Fodmap.Group.entries.map { g ->
            val hi = healthyMeals.filter { (lv[it]?.get(g) ?: de.bauchgefuehl.app.data.Fodmap.Level.GREEN) >= de.bauchgefuehl.app.data.Fodmap.Level.YELLOW }
            val lo = healthyMeals.filter { (lv[it]?.get(g) ?: de.bauchgefuehl.app.data.Fodmap.Level.GREEN) == de.bauchgefuehl.app.data.Fodmap.Level.GREEN }
            FodmapRow(g, hi.size, rate(hi.map { winHealthy(it.ts, 6 * H, 48 * H) }), rate(lo.map { winHealthy(it.ts, 6 * H, 48 * H) }),
                hi.count { lv[it]?.get(g) == de.bauchgefuehl.app.data.Fodmap.Level.RED })
        }.filter { it.meals >= 3 && it.high.n > 0 && it.low.n > 0 }.sortedByDescending { (it.high.r ?: 0.0) - (it.low.r ?: 0.0) }
    }

    /**
     * Abgleich einer eigenen Erfahrung mit den Einträgen: auffällige Stuhlgänge danach, mit gegenüber ohne.
     * [events] = Anzahl Mahlzeiten bzw. Tage mit dem Merkmal; [verdict] fasst in einem Satz zusammen.
     */
    data class BeliefCheck(val events: Int, val unit: String, val with: Rate, val without: Rate, val verdict: String, val level: Int,
                           val bodyWith: Rate? = null, val bodyWithout: Rate? = null)

    /** Befinden-Einträge mit körperlichen Beschwerden (Kreislauf, kalter Schweiß …). */
    private val bodyMoods by lazy { moods.filter { m -> m.flags.any { it in K.BODY } }.map { it.ts } }
    /** Anteil der Ereignisse, nach denen im Fenster körperliche Beschwerden eingetragen wurden. */
    private fun bodyRate(ts: List<Long>, a: Long, b: Long) = Rate(ts.size, ts.count { t -> bodyMoods.any { it in (t + a)..(t + b) } })

    fun check(b: Belief): BeliefCheck? {
        fun result(n: Int, unit: String, w: Rate, wo: Rate, bw: Rate, bwo: Rate): BeliefCheck {
            val d = (w.r ?: 0.0) - (wo.r ?: 0.0)
            val hasBody = bodyMoods.isNotEmpty() && bw.n > 0
            val db = if (hasBody) (bw.r ?: 0.0) - (bwo.r ?: 0.0) else 0.0
            val detail = "Auffällige Stuhlgänge danach ${pct(w.r)}, sonst ${pct(wo.r)}" +
                (if (hasBody) "; körperliche Beschwerden danach ${pct(bw.r)}, sonst ${pct(bwo.r)}" else "") + " ($n $unit)."
            val (txt, lvl) = when {
                n < 3 || (w.n < 2 && !hasBody) -> "Noch zu wenig Einträge ($n $unit) – weiter beobachten." to 0
                d >= 0.15 || db >= 0.15 -> "Die Einträge stützen das" + when { d >= 0.15 && db >= 0.15 -> ""; d >= 0.15 -> " beim Stuhlgang"; else -> " bei den körperlichen Beschwerden" } + ". $detail" to 2
                d <= -0.05 && db <= 0.0 -> "Die Einträge zeigen eher das Gegenteil. $detail" to -1
                else -> "Bisher kein deutlicher Unterschied. $detail" to 1
            }
            return BeliefCheck(n, unit, w, wo, txt, lvl, bw.takeIf { hasBody }, bwo.takeIf { hasBody })
        }
        fun mealCheck(f: (Meal) -> Boolean): BeliefCheck {
            val w = healthyMeals.filter(f); val wo = healthyMeals.filterNot(f)
            return result(w.size, "Mahlzeiten", rate(w.map { winHealthy(it.ts, 2 * H, 24 * H) }), rate(wo.map { winHealthy(it.ts, 2 * H, 24 * H) }),
                bodyRate(w.map { it.ts }, 0, 6 * H), bodyRate(wo.map { it.ts }, 0, 6 * H))
        }
        return when (b.kind) {
            "food" -> {
                val tk = FoodSearch.tokens(b.key).ifEmpty { return null }
                mealCheck { m -> m.items.any { i -> tk.all { t -> FoodSearch.inText(t, i.name) >= 2 } } }
            }
            "tag" -> mealCheck { b.key in it.tags || (b.key == "alkohol" && de.bauchgefuehl.app.logic.Intake.day(listOf(it)).alcoholG > 0) }
            "sleep" -> {
                val badSleep = (dayValues.filter { (it.value.first ?: 99.0) < 6 }.keys + moods.filter { (it.sleepQ ?: 10) <= 4 || (it.wakes ?: 0) >= 3 || (it.sleepScore ?: 100) < 60 }.map { it.ts.localDate() }).toSet() - sickDays
                val known = (dayValues.filter { it.value.first != null }.keys + moods.filter { it.sleepQ != null }.map { it.ts.localDate() }).toSet() - sickDays
                val good = known - badSleep
                result(badSleep.size, "Tage", rate(badSleep.map { win(it.startMs(), 0, 24 * H) }), rate(good.map { win(it.startMs(), 0, 24 * H) }),
                    bodyRate(badSleep.map { it.startMs() }, 0, 24 * H - 1), bodyRate(good.map { it.startMs() }, 0, 24 * H - 1))
            }
            "stress" -> {
                val hi = moods.filter { it.stress >= 7 && it.ts.localDate() !in sickDays }; val lo = moods.filter { it.stress < 7 && it.ts.localDate() !in sickDays }
                result(hi.size, "Einträge", rate(hi.map { win(it.ts, 0, 24 * H) }), rate(lo.map { win(it.ts, 0, 24 * H) }),
                    bodyRate(hi.map { it.ts }, 0, 24 * H), bodyRate(lo.map { it.ts }, 0, 24 * H))
            }
            else -> null
        }
    }

    /** Stuhlgänge mit mindestens zwei Zeichen schlechter Fettverdauung (fettig, Geruch sehr stark, viel, gelblich, Unverdautes); null, wenn keiner. */
    val enzymeSigns: Int? by lazy {
        stools.count { s -> listOf("fettig" in s.flags, s.odor == 3, s.amount == 3, s.color == "gelb", "unverdaut" in s.flags).count { it } >= 2 }.takeIf { it > 0 }
    }
    /** Optionale Angaben als Satz fürs Arztgespräch, null wenn nichts angegeben. */
    fun moreText(): String? {
        val parts = mutableListOf<String>()
        stools.mapNotNull { it.color }.takeIf { it.isNotEmpty() }?.let { l -> parts += "Farbe: " + l.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.joinToString(", ") { "${K.COLOR[it.key]} ${it.value}×" } }
        stools.mapNotNull { it.amount }.takeIf { it.isNotEmpty() }?.let { l -> parts += "Menge: " + K.AMOUNT.entries.joinToString(", ") { (k, v) -> "$v ${l.count { it == k }}×" } }
        stools.count { "pressen" in it.flags }.takeIf { it > 0 }?.let { parts += "starkes Pressen ${it}×" }
        stools.count { "unverdaut" in it.flags }.takeIf { it > 0 }?.let { parts += "Unverdautes sichtbar ${it}×" }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    /** Geruch der Stuhlgänge: Anzahl je Stufe (1–3), davon fettig bei Stufe 3. Null, wenn nie angegeben. */
    data class Odor(val counts: Map<Int, Int>, val strongFatty: Int, val strongBad: Int) {
        val n get() = counts.values.sum()
        val strong get() = (counts[2] ?: 0) + (counts[3] ?: 0)
        fun text() = "Geruch angegeben bei $n Stuhlgängen: " + K.ODOR.entries.joinToString(", ") { (k, v) -> "$v ${counts[k] ?: 0}×" } +
            (if (strongFatty > 0) "; sehr stark und fettig: $strongFatty×" else "") + "."
    }
    val odor: Odor? by lazy {
        val l = stools.filter { it.odor != null }.ifEmpty { return@lazy null }
        val s3 = l.filter { it.odor == 3 }
        Odor(l.groupingBy { it.odor!! }.eachCount(), s3.count { "fettig" in it.flags }, s3.count { it.bad })
    }

    /** Vorher vermehrt Winde (Stuhlgang-Merkmal): Anteil bei auffälligen gegenüber übrigen Stuhlgängen. */
    val windBefore: Pair<Rate, Rate>? by lazy {
        if (stools.none { "winde" in it.flags }) return@lazy null
        val (b, o) = stools.partition { it.bad }
        Rate(b.size, b.count { "winde" in it.flags }) to Rate(o.size, o.count { "winde" in it.flags })
    }
    /** Winde als Vorbote: mindestens 2 auffällige Stuhlgänge mit „vorher Winde“ und deutlich häufiger als bei den übrigen. */
    val windOmen: String? get() = windBefore?.takeIf { (b, o) -> b.k >= 2 && (b.r ?: 0.0) - (o.r ?: 0.0) >= 0.1 }
        ?.let { (b, o) -> "vorher vermehrt Winde bei ${b.k} von ${b.n} auffälligen Stuhlgängen (${pct(b.r)}, sonst ${pct(o.r)})" }

    /** Vertiefte Auswertung von Befinden und Sorgen. */
    val mind by lazy { Mind(this) }

    /** Tageswerte: Health Connect hat Vorrang, sonst manuelle Angaben. */
    private val dayValues: Map<LocalDate, Triple<Double?, Long?, Double?>> by lazy {
        val m = mutableMapOf<LocalDate, Triple<Double?, Long?, Double?>>()
        for (mo in moods) {
            val d = mo.ts.localDate(); val o = m[d]
            m[d] = Triple(o?.first ?: mo.sleepH, o?.second ?: mo.steps, o?.third)
        }
        for (h in days) {
            val d = LocalDate.parse(h.date); val o = m[d]
            m[d] = Triple(h.sleepMin?.div(60.0) ?: o?.first, h.steps ?: o?.second, h.hrv)
        }
        m
    }

    /** Mittlerer Bauchschmerz aller Stuhlgänge (Vergleichswert für eigene Faktoren). */
    val painAvg: Double? = stools.takeIf { it.isNotEmpty() }?.map { it.pain }?.average()

    /** Eigene Faktoren aus dem Befinden (Flag "x:Name"), ab 3 Einträgen. */
    val factorRows: List<FactorRow> by lazy {
        moods.flatMap { m -> m.flags.filter { it.startsWith("x:") }.map { it.removePrefix("x:") to m } }.groupBy({ it.first }, { it.second })
            .mapNotNull { (n, ms) ->
                val g = ms.filter { !it.sick }; if (g.size < 3) return@mapNotNull null
                val ws = g.map { winHealthy(it.ts, 0, 24 * H) }
                FactorRow(n, g.size, rate(ws), ws.flatten().takeIf { it.isNotEmpty() }?.map { it.pain }?.average())
            }.sortedByDescending { (it.rate.r ?: 0.0) }
    }
    /** Auffällig: deutlich mehr auffällige Stuhlgänge oder mehr Schmerz als sonst. */
    fun factorHot(f: FactorRow) = f.rate.n >= 3 && ((badShare != null && (f.rate.r ?: 0.0) - badShare >= 0.15) || (painAvg != null && (f.pain ?: 0.0) - painAvg >= 1.5))

    /** Vergleich nach Tagesart (Arbeit, frei, Urlaub). */
    data class DayKindRow(val kind: String, val days: Int, val perDay: Double, val rate: Rate, val pain: Double?, val stress: Double?)
    val dayKinds: List<DayKindRow> by lazy {
        val flags = moods.groupBy { it.ts.localDate() }.mapValues { (_, l) -> l.flatMap { it.flags }.toSet() }
        val byDay = entries.filterIsInstance<Stool>().groupBy { it.ts.localDate() }
        val logged = entries.filter { it is Stool || it is Meal || it is Mood }.map { it.ts.localDate() }.toSet().filter { it !in sickDays }
        logged.groupBy { DayKind.of(it, profile, flags[it].orEmpty()) }.mapNotNull { (k, ds) ->
            if (ds.size < 2) return@mapNotNull null
            val st = ds.flatMap { d -> byDay[d].orEmpty().filter { !it.empty } }
            DayKindRow(k, ds.size, st.size.toDouble() / ds.size, Rate(st.size, st.count { it.bad }), st.takeIf { it.isNotEmpty() }?.map { it.pain }?.average(),
                moods.filter { it.ts.localDate() in ds }.takeIf { it.isNotEmpty() }?.map { it.stress.toDouble() }?.average())
        }.sortedBy { DayKind.LABEL.keys.indexOf(it.kind) }
    }

    /** Wie oft welcher Schmerzort angegeben wurde, häufigster zuerst. */
    val spotCounts: List<Pair<String, Int>> by lazy {
        entries.filterIsInstance<Stool>().flatMap { it.spots }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }
    }

    /** Anspannung laut Uhr (aus HRV und Ruhepuls) je Tag. */
    val bodyStress by lazy { BodyStress.of(days, moods) }
    /** Nahrungsergänzungsmittel: Tage mit/ohne, vorher/nachher, Test-Pause, Mengen und bekannte Wirkung. */
    val supps: List<Supplements.Result> by lazy {
        val logged = (stools.map { it.ts.localDate() } + meals.map { it.ts.localDate() } + moods.map { it.ts.localDate() }).toSet() - sickDays
        val healthy = stools.filter { it.ts.localDate() !in sickDays }
        profile.supps.map { Supplements.analyze(it, meds, healthy, logged) }
    }
    /** Anlass der Mahlzeiten (Anteile) und Zahl hastiger Mahlzeiten; null bei unter 5 Angaben. */
    val eating: Pair<Map<String, Double>, Int>? by lazy {
        val w = meals.filter { it.why != null && it.meal != "Getränk" }
        if (w.size < 5) null else w.groupingBy { it.why!! }.eachCount().mapValues { it.value.toDouble() / w.size } to meals.count { it.hasty }
    }
    /** Alle Blutzuckerwerte (mg/dl): Tageshöchstwerte aus Health Connect und Messungen von Hand. */
    val glucoseValues: List<Double> by lazy { days.mapNotNull { it.glucoseMax } + moods.mapNotNull { it.glucose?.toDouble() } }
    /** Blutdruck: (systolisch, diastolisch) aus Health Connect und von Hand. */
    val bpValues: List<Pair<Int, Int>> by lazy { days.mapNotNull { d -> d.bpSys?.let { it to (d.bpDia ?: 0) } } + moods.mapNotNull { m -> m.bpSys?.let { it to (m.bpDia ?: 0) } } }

    val life: List<LifeRow> by lazy {
        val out = mutableListOf<LifeRow>()
        fun moodGroup(label: String, f: (Mood) -> Boolean) {
            val g = moods.filter(f); if (g.size >= 2) out += LifeRow(label, g.size, "Einträge", rate(g.map { win(it.ts, 0, 24 * H) }))
        }
        fun dayGroup(label: String, f: (Triple<Double?, Long?, Double?>) -> Boolean) {
            val g = dayValues.filter { f(it.value) }.keys
            if (g.size >= 2) out += LifeRow(label, g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 24 * H) }))
        }
        // Wasserlassen: Tage mit dunklem Urin bzw. starkem Harndrang (24 Std. ab Tagesbeginn)
        urines.groupBy { it.ts.localDate() }.let { ud ->
            ud.filterValues { l -> l.any { it.dark } }.keys.let { g -> if (g.size >= 2) out += LifeRow("Dunkler Urin", g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 36 * H) })) }
            ud.filterValues { l -> l.any { (it.urgency ?: 0) >= 7 } }.keys.let { g -> if (g.size >= 2) out += LifeRow("Starker Harndrang", g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 24 * H) })) }
        }
        // Tage über dem Richtwert für Alkohol, Koffein, Zuckeraustauschstoffe (bis 36 Std. danach)
        intakeDays.let { days ->
            listOf<Pair<String, (Intake.Day) -> Boolean>>(
                "Alkohol über 20 g am Tag" to { d -> (Intake.alcoholLevel(d)?.level ?: 0) == 2 },
                "Koffein über dem Richtwert" to { d -> (Intake.caffeineLevel(d)?.level ?: 0) == 2 },
                "Zuckeraustauschstoffe nahe/über dem Richtwert" to { d -> (Intake.polyolLevel(d)?.level ?: 0) >= 1 },
            ).forEach { (label, f) -> val g = days.filter { f(it.value) }.keys
                if (g.size >= 2) out += LifeRow(label, g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 36 * H) })) }
        }
        // Essverhalten: Anlass der Mahlzeit und hastiges Essen (24 Std. danach)
        K.WHY.forEach { (k, _) -> val g = healthyMeals.filter { it.why == k }
            if (g.size >= 3) out += LifeRow(K.WHY_ROW.getValue(k), g.size, "Mahlzeiten", rate(g.map { win(it.ts, 0, 24 * H) })) }
        healthyMeals.filter { it.hasty }.let { g -> if (g.size >= 3) out += LifeRow("Hastig gegessen", g.size, "Mahlzeiten", rate(g.map { win(it.ts, 0, 24 * H) })) }
        if (practices.size >= 2) out += LifeRow("Nach einer Übung", practices.size, "Übungen", rate(practices.map { win(it.ts, 0, 24 * H) }))
        moodGroup("Stress hoch (7–10)") { it.stress >= 7 }
        moodGroup("Stress niedrig (1–4)") { it.stress <= 4 }
        dayGroup("Schlaf unter 6 Std.") { (it.first ?: 99.0) < 6 }
        run {
            val g = (days.filter { (it.wakes ?: 0) >= 3 }.map { LocalDate.parse(it.date) } + moods.filter { (it.wakes ?: 0) >= 3 }.map { it.ts.localDate() }).toSet() - sickDays
            if (g.size >= 2) out += LifeRow("Nachts 3× oder öfter wach", g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 24 * H) }))
        }
        dayGroup("Schlaf ab 7 Std.") { (it.first ?: 0.0) >= 7 }
        dayGroup("Ab 8.000 Schritte") { (it.second ?: 0) >= 8000 }
        dayGroup("Unter 4.000 Schritte") { (it.second ?: Long.MAX_VALUE) < 4000 }
        val hrvs = dayValues.values.mapNotNull { it.third }.sorted()
        if (hrvs.size >= 7) {
            val med = hrvs[hrvs.size / 2]
            dayGroup("Niedrige HRV") { (it.third ?: Double.MAX_VALUE) < med * 0.85 }
        }
        // Werte der Uhr aus Health Connect
        fun hcGroup(label: String, f: (HealthDay) -> Boolean) {
            val g = days.filter(f).map { LocalDate.parse(it.date) }.filter { it !in sickDays }
            if (g.size >= 2) out += LifeRow(label, g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 24 * H) }))
        }
        if (days.any { (it.exerciseMin ?: 0) > 0 }) {
            hcGroup("Training ab 30 Min.") { (it.exerciseMin ?: 0) >= 30 }
            hcGroup("Ohne Training") { (it.exerciseMin ?: 0) == 0 && (it.steps != null || it.hrAvg != null) }
        }
        val hrs = days.mapNotNull { it.hrAvg }.sorted()
        if (hrs.size >= 7) { val med = hrs[hrs.size / 2]; hcGroup("Puls erhöht (ab ${med + 8})") { (it.hrAvg ?: 0) >= med + 8 } }
        hcGroup("Sauerstoff unter 92 %") { (it.spo2Min ?: 100.0) < 92.0 }
        bodyStress.filterValues { it.level == 2 }.keys.filter { it !in sickDays }.let { g ->
            if (g.size >= 2) out += LifeRow("Anspannung laut Uhr hoch", g.size, "Tage", rate(g.map { d -> win(d.startMs(), 0, 24 * H) }))
        }
        if (days.any { (it.mindMin ?: 0) > 0 }) hcGroup("Mit Achtsamkeit (andere App)") { (it.mindMin ?: 0) >= 5 }
        moodGroup("Während der Periode") { "periode" in it.flags }
        moodGroup("Wenn etwas ansteht") { m -> m.flags.any { it in K.OUTINGS } }
        moodGroup("Große Toilettensorge") { (it.anx ?: -1) >= 5 }
        // Ergänzungen haben ihre eigene Auswertung (Tage mit/ohne, vorher/nachher), nicht 2–48 Std. nach jeder Einnahme
        for ((_, g) in meds.filter { !Supplements.isSupp(profile, it.name) }.groupBy { it.name.trim().lowercase() }) if (g.size >= 2)
            out += LifeRow("Nach ${g.first().name}", g.size, "Einnahmen", rate(g.map { win(it.ts, 2 * H, 48 * H) }))
        out
    }

    /** Erwartungsangst: Toilettengänge an Tagen, an denen etwas ansteht, und nach Einträgen mit Sorge. */
    data class OutingStats(val outDays: Int, val homeDays: Int, val visitsOut: Double, val visitsHome: Double,
                           val emptyOut: Double, val emptyHome: Double, val anxEntries: Int, val visits3hAnx: Double?, val visits3hCalm: Double?,
                           val avgAnx: Double?, val emptyTotal: Int)

    val outing: OutingStats? by lazy {
        val all = entries.filterIsInstance<Stool>()
        if (firstTs == null) return@lazy null
        val outD = moods.filter { m -> m.flags.any { it in K.OUTINGS } }.map { it.ts.localDate() }.toSet()
        val logged = (all.map { it.ts.localDate() } + moods.map { it.ts.localDate() }).toSet()
        val homeD = logged - outD
        if (outD.isEmpty() && moods.none { it.anx != null } && attempts.isEmpty()) return@lazy null
        fun perDay(ds: Set<LocalDate>, f: (Stool) -> Boolean) = if (ds.isEmpty()) 0.0 else all.count { it.ts.localDate() in ds && f(it) }.toDouble() / ds.size
        val anxM = moods.filter { (it.anx ?: -1) >= 5 }; val calmM = moods.filter { it.anx != null && it.anx <= 2 }
        fun after3h(l: List<Mood>) = if (l.isEmpty()) null else l.map { m -> all.count { it.ts in m.ts..(m.ts + 3 * H) } }.average()
        OutingStats(outD.size, homeD.size, perDay(outD) { true }, perDay(homeD) { true }, perDay(outD) { it.empty }, perDay(homeD) { it.empty },
            anxM.size, after3h(anxM), after3h(calmM), moods.mapNotNull { it.anx }.takeIf { it.isNotEmpty() }?.average(), attempts.size)
    }

    data class EnzymeStats(val fatMeals: Int, val logged: Int, val under: Int, val over: Int, val coverage: Double?,
                           val badUnder: Rate, val badOk: Rate, val fattyUnder: Int, val fattyOk: Int)

    /** Medikamente zur Mahlzeit mit Empfehlung: Abgleich empfohlene vs. eingenommene Menge und Beschwerden 2–24 h danach. */
    val mealMedStats: List<Pair<MealMed, EnzymeStats>> by lazy {
        profile.dosedMeds.mapNotNull { mm ->
            val taken = meds.filter { mm.matches(it) }.associateBy { it.mealId }
            val rel = healthyMeals.mapNotNull { m -> mm.piecesFor(MealMeds.amount(mm.basis, m))?.takeIf { it > 0 }?.let { m to it } }
            if (rel.isEmpty() && taken.isEmpty()) return@mapNotNull null
            // Empfehlung zum Zeitpunkt der Einnahme (gespeichert), sonst mit heutigen Angaben gerechnet
            val pairs = rel.mapNotNull { (m, r) -> taken[m.id]?.let { md -> Triple(m, mm.taken(md) ?: 0, md.recCount ?: md.recUnits?.let { u -> mm.unitsPiece?.let { (u / it).toInt() } } ?: r) } }
            val withRec = pairs.filter { it.third > 0 }
            val under = withRec.filter { it.second < it.third * 0.9 }
            val over = withRec.filter { it.second > it.third * 1.1 }
            val ok = withRec - under.toSet()
            val missed = rel.map { it.first }.filter { m -> pairs.none { it.first.id == m.id && it.second > 0 } }
            val underAll = (under.map { it.first } + missed).distinctBy { it.id }
            fun w(m: Meal) = winHealthy(m.ts, 2 * H, 24 * H)
            mm to EnzymeStats(rel.size, pairs.size, under.size, over.size,
                withRec.takeIf { it.isNotEmpty() }?.map { it.second.toDouble() / it.third }?.average(),
                rate(underAll.map(::w)), rate(ok.map { w(it.first) }),
                underAll.sumOf { m -> w(m).count { "fettig" in it.flags } }, ok.sumOf { p -> w(p.first).count { "fettig" in it.flags } })
        }
    }
    /** Erstes Medikament nach Fett (Enzymersatz), für ältere Stellen. */
    val enzyme: EnzymeStats? get() = mealMedStats.firstOrNull { it.first.basis == "fett" }?.second

    fun medNames(): List<String> = (profile.meds.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() } +
        meds.sortedByDescending { it.ts }.map { it.name }).distinctBy { it.lowercase() }

    fun medEffects() = medNames().mapNotNull { n -> K.medEffect(n)?.let { n to it } }

    /** Gewicht: Verlauf, letzter Wert, BMI, Veränderung über 3–6 Monate. */
    val weights by lazy { Weight.series(moods, days) }
    val lastWeight: Double? get() = weights.lastOrNull()?.second
    val bmi: Double? get() = Weight.bmi(lastWeight, profile.height)
    val weightChange by lazy { Weight.change(weights) }

    /** Warnzeichen nach S3-Leitlinie Reizdarmsyndrom (vereinfacht). level: 2 = abklären, 1 = Hinweis, 0 = Info */
    fun redFlags(): List<Pair<Int, String>> {
        val p = profile; val a = p.age; val out = mutableListOf<Pair<Int, String>>()
        val blood = stools.count { "blut" in it.flags }
        if (blood > 0) out += 2 to "Blut im Stuhl ($blood-mal notiert). Das ist ein Warnzeichen und gehört ärztlich abgeklärt, auch wenn es oft harmlose Ursachen wie Hämorrhoiden hat."
        val epi = "epi" in p.dx || "pankreatitis" in p.dx || p.mealMeds.any { it.basis == "fett" }
        weightChange?.takeIf { it.pct <= -0.05 }?.let { c ->
            val t = "Gewicht in ${c.days / 30} Monaten um ${(-c.pct * 100).roundToInt()} % gesunken (${c.from.de(1)} → ${c.to.de(1)} kg)."
            if (p.dieting) out += 0 to "$t Du nimmst laut Profil bewusst ab – dann ist das gewollt."
            else out += 2 to "$t Ungewollter Gewichtsverlust ist ein Warnzeichen und sollte ärztlich abgeklärt werden." +
                (if (epi) " Bei Pankreasinsuffizienz kann auch die Enzymdosis zu niedrig sein, sodass Fett und Nährstoffe nicht richtig aufgenommen werden." else "")
        }
        bmi?.takeIf { it < 18.5 }?.let { out += (if (p.dieting) 1 else 2) to "BMI ${it.de(1)} (Untergewicht)." + (if (epi) " Bei Pankreasinsuffizienz ein Hinweis auf zu geringe Nährstoffaufnahme – ärztlich ansprechen." else " Bitte ärztlich ansprechen, vor allem wenn du nicht bewusst abgenommen hast.") }
        if ("gewicht" in p.sym && weightChange == null) out += 2 to "Ungewollter Gewichtsverlust ist ein Warnzeichen und sollte abgeklärt werden."
        if ("fieber" in p.sym || moods.any { "fieber" in it.flags }) out += 2 to "Fieber zusammen mit Darmbeschwerden passt nicht zum Reizdarm und sollte abgeklärt werden."
        if ("anaemie" in p.sym) out += 2 to "Blutarmut kann auf eine Blutung oder Aufnahmestörung im Darm hinweisen."
        for (k in listOf("schlucken", "erbrechen")) if (k in p.sym) out += 2 to "${K.SYM[k]} sollte ärztlich abgeklärt werden."
        glucoseValues.let { g ->
            val high = g.count { it >= 200 }
            if (high >= 2 || (g.size >= 5 && g.average() >= 140)) out += 1 to "Blutzucker öfter erhöht (${high}× ab 200 mg/dl" + (if (g.size >= 5) ", Ø ${g.average().roundToInt()}" else "") + ")." +
                (if ("epi" in p.dx || "pankreatitis" in p.dx) " Bei Bauchspeicheldrüsen-Problemen kann auch die Insulinbildung nachlassen (Diabetes Typ 3c)." else "") + " Bitte ärztlich ansprechen."
        }
        val night = stools.count { Instant.ofEpochMilli(it.ts).atZone(zone).hour < 5 && it.bMax >= 6 }
        if (night >= 2 || "nacht" in p.sym) out += 2 to "Durchfall, der nachts weckt, ist für Reizdarm untypisch und sollte abgeklärt werden."
        if (a != null && p.since != null && p.born != null && p.since - p.born >= 50) out += 2 to "Die Beschwerden haben nach dem 50. Lebensjahr begonnen. Dann empfiehlt die Leitlinie eine Darmspiegelung."
        else if (a != null && a >= 50 && "spiegel" !in p.done) out += 1 to "Ab 50 wird die Darmkrebs-Vorsorge (Darmspiegelung) empfohlen, unabhängig vom Reizdarm."
        if ("krebs" in p.fam) out += 1 to "Darmkrebs in der Familie: Vorsorge oft früher als üblich. Bitte ärztlich besprechen."
        if ("pankreaskrebs" in p.fam) out += 1 to "Bauchspeicheldrüsenkrebs in der Familie: Ärztlich besprechen, ob eine Vorsorge sinnvoll ist – vor allem, wenn mehrere nahe Verwandte betroffen sind."
        if ("magenkrebs" in p.fam && "spiegel" !in p.done) out += 1 to "Magenkrebs in der Familie: Bei Oberbauchbeschwerden eine Magenspiegelung und einen Test auf Helicobacter ärztlich ansprechen."
        if ("dm1" in p.fam && "zoel" !in p.done && "zoeliakie" !in p.dx) out += 1 to "Typ-1-Diabetes in der Familie: Zöliakie kommt dann häufiger vor. Ein Zöliakie-Bluttest ist sinnvoll."
        if ("ced" in p.fam || "zoel" in p.fam) out += 1 to "Chronisch-entzündliche Darmerkrankung oder Zöliakie in der Familie erhöht das eigene Risiko. Gezielt testen lassen."
        if ("zoel" !in p.done && "zoeliakie" !in p.dx) out += 1 to "Die Leitlinie empfiehlt, eine Zöliakie per Bluttest auszuschließen (vor einer glutenfreien Ernährung)."
        if (p.sub in listOf("D", "M") && "calpro" !in p.done) out += 1 to "Bei Durchfall-betontem Reizdarm wird Calprotectin im Stuhl empfohlen, um eine Darmentzündung auszuschließen."
        cycle.avgCramps?.takeIf { it >= 7 && "endo" !in p.dx }?.let { out += 1 to "Starke Regelschmerzen (im Schnitt ${it.de()}/10). Zusammen mit Darmbeschwerden rund um die Periode kann eine Endometriose dahinterstecken. Gynäkologisch abklären lassen." }
        val spotN = spotCounts.sumOf { it.second }
        val orN = spotCounts.firstOrNull { it.first == "or" }?.second ?: 0
        if (orN >= 3 && orN * 3 >= spotN && "ultra" !in p.done) out += 1 to "Schmerzen oft im rechten Oberbauch ($orN-mal): Dort liegen Gallenblase und Leber. Ärztlich ansprechen, ob ein Ultraschall sinnvoll ist – vor allem bei Schmerzen nach fettem Essen."
        val ur = stools.filter { "ur" in it.spots && it.pain >= 7 && it.ts > System.currentTimeMillis() - 2 * 24 * H }
        if (ur.isNotEmpty()) out += 2 to "Starker Schmerz im rechten Unterbauch in den letzten zwei Tagen: Wird er stärker, kommt Fieber oder Übelkeit dazu, sofort ärztlich abklären lassen (Blinddarm)."
        val skin = moods.count { "haut" in it.flags }
        if (skin >= 3 && "zoel" !in p.done && "zoeliakie" !in p.dx) out += 1 to "Hautausschlag oder Juckreiz $skin-mal notiert: Zusammen mit Darmbeschwerden kann das zu Zöliakie (juckende Bläschen) oder einer Histaminunverträglichkeit passen. Zöliakie-Test ärztlich ansprechen."
        else if (skin >= 3) out += 0 to "Hautausschlag oder Juckreiz $skin-mal notiert: In der Hautarzt- oder Hausarztpraxis erwähnen, auch eine Histaminunverträglichkeit kann Haut und Darm betreffen."
        if (p.sex == "w" && p.cycleOn && "endo" !in p.dx && (cycle.hasData) && cycle.worseAround(cycleStats)) out += 1 to "Deine Darmbeschwerden sind rund um die Periode deutlich stärker. Das ist bei Reizdarm häufig, kann aber auch auf eine Endometriose hinweisen. Gynäkologisch ansprechen."
        else if (p.sex == "w" && p.cycleOn && "endo" !in p.dx && (cycle.hasData || moods.any { "periode" in it.flags })) out += 0 to "Hängen die Beschwerden mit dem Zyklus zusammen, kann eine gynäkologische Abklärung (z. B. Endometriose) sinnvoll sein."
        if (("reise" in p.start || "infekt" in p.start) && "erreger" !in p.done) out += 1 to "Die Beschwerden begannen nach einer Reise oder einem Infekt. Dann sollte der Stuhl auf Erreger und Parasiten (z. B. Lamblien) untersucht werden, falls noch nicht geschehen – etwa beim Hausarzt oder in einem Tropeninstitut."
        val year = LocalDate.now().year
        if (p.smoke == "frueher" && p.smokeTo != null && year - p.smokeTo <= 5) out += 0 to "Rauchstopp vor ${year - p.smokeTo} ${if (year - p.smokeTo == 1) "Jahr" else "Jahren"}: In den ersten Jahren nach dem Aufhören tritt eine Colitis ulcerosa etwas häufiger auf. Bei Blut oder Schleim im Stuhl oder anhaltendem Durchfall ärztlich abklären lassen. Weiter rauchfrei zu bleiben ist trotzdem richtig."
        if (p.smoke == "aktuell" || p.vape == "aktuell") out += 0 to "Rauchen und Nikotin beeinflussen die Darmbewegung, und Rauchen erhöht das Risiko für Morbus Crohn. Im Arztgespräch erwähnen."
        if ("galle" in p.dx) out += 0 to "Nach Gallenblasen-Entfernung kann Durchfall durch Gallensäuren entstehen. Das ist gut behandelbar."
        if ("schilddruese" in p.dx) out += 0 to "Schilddrüsenwerte regelmäßig prüfen, sie beeinflussen die Verdauung."
        if ("diabetes" in p.dx) out += 0 to "Diabetes kann die Darmnerven und die Verdauung beeinflussen."
        days.count { (it.spo2Min ?: 100.0) < 90.0 }.takeIf { it >= 3 }?.let { n -> out += 1 to "Die Uhr hat an $n Tagen eine Sauerstoffsättigung unter 90 % gemessen. Uhren messen oft ungenau – bei Schnarchen, Atemaussetzern oder Tagesmüdigkeit trotzdem ärztlich ansprechen (Schlafapnoe)." }
        mixed?.takeIf { it.hardToLiquid >= 3 }?.let { m -> out += 1 to "${m.hardToLiquid}-mal erst harter (Bristol 1–2), dann flüssiger Stuhl. Das kann bei Verstopfung vorkommen, wenn sich hinter festem Stuhl flüssiger staut (Überlaufstuhl). Ärztlich ansprechen, bevor du Mittel gegen Durchfall nimmst." }
        if (stools.any { "fettig" in it.flags }) out += 1 to "Fettiger, schwimmender Stuhl kann auf eine Verdauungsschwäche der Bauchspeicheldrüse hinweisen."
        for (c in listOf("schwarz", "rot", "hell")) stools.count { it.color == c }.takeIf { it > 0 }?.let { n -> out += (if (c == "hell") 1 else 2) to "${K.COLOR[c]!!.replaceFirstChar { it.uppercase() }} ($n-mal notiert): ${K.colorWarning(c)}" }
        enzymeSigns?.takeIf { it >= 2 }?.let { n -> out += 1 to "$n Stuhlgänge mit mehreren Zeichen einer schlechten Fettverdauung (fettig, sehr stark riechend, viel, gelblich oder Unverdautes). Enzym-Dosis bzw. Bauchspeicheldrüse ärztlich besprechen." }
        if (out.isEmpty()) out += 0 to "Keine Warnzeichen erkannt. Ergänze dein Profil, damit die Prüfung vollständig ist."
        return out.sortedByDescending { it.first }
    }

    /** Zusammenfassung der Uhr-Werte aus Health Connect (letzte 30 Tage mit Daten). */
    fun watchSummary(): String? {
        val d = days.sortedBy { it.date }.takeLast(30)
        fun avg(f: (HealthDay) -> Double?) = d.mapNotNull(f).takeIf { it.size >= 3 }?.average()
        val parts = listOfNotNull(
            avg { it.hrAvg?.toDouble() }?.let { "Puls im Schnitt ${it.roundToInt()}/Min." },
            avg { it.restHr?.toDouble() }?.let { "Ruhepuls ${it.roundToInt()}" },
            avg { it.hrv }?.let { "HRV ${it.roundToInt()} ms" },
            avg { it.spo2 }?.let { "SpO₂ ${it.de()} %" + (d.mapNotNull { x -> x.spo2Min }.minOrNull()?.let { m -> " (tiefster Wert ${m.de()} %)" } ?: "") },
            avg { it.respRate }?.let { "Atemfrequenz ${it.de()}/Min." },
            d.mapNotNull { it.exerciseMin }.takeIf { it.isNotEmpty() }?.let { "Training ${(it.sum() * 7.0 / d.size).roundToInt()} Min. pro Woche" },
            d.mapNotNull { it.tempMax }.maxOrNull()?.let { "höchste Temperatur ${it.de()} °C" },
        )
        return if (parts.isEmpty()) null else "Uhr/Health Connect: " + parts.joinToString(", ")
    }

    fun profileText(): String {
        val p = profile
        val sx = mapOf("w" to "weiblich", "m" to "männlich", "d" to "divers")[p.sex]
        return listOfNotNull(
            "Profil: " + (listOfNotNull(sx, p.age?.let { "$it Jahre" }, p.height?.let { "$it cm" }).joinToString(", ").ifEmpty { "keine Angaben" }),
            de.bauchgefuehl.app.report.subtypeText(p.sub, Subtype.of(stools))?.let { "Reizdarm-Typ: $it" },
            de.bauchgefuehl.app.data.History.startText(p)?.let { "Beschwerden seit $it" },
            de.bauchgefuehl.app.data.History.treatText(p.tried)?.let { "Bisherige Behandlungen: $it" },
            Rome.of(stools, p.since)?.let { r -> "Rom-IV-Abgleich: " + (if (r.fits) "passt" else "passt nicht vollständig") + " (" + r.lines.joinToString("; ") { (if (it.ok) "✓ " else "– ") + it.text } + ")" },
            p.checks.sortedBy { it.ts }.takeLast(4).takeIf { it.isNotEmpty() }?.let { l -> "Fragebögen: " + l.joinToString("; ") { Checks.text(it) } },
            (p.dx.map { K.DX[it] ?: it } + listOf(p.dxo).filter { it.isNotBlank() }).takeIf { it.isNotEmpty() }?.let { "Vorerkrankungen: ${it.joinToString(", ")}" },
            p.done.takeIf { it.isNotEmpty() }?.let { l -> "Abgeklärt: ${l.joinToString(", ") { K.DONE[it] ?: it }}" },
            p.fam.takeIf { it.isNotEmpty() }?.let { l -> "Familie: ${l.joinToString(", ") { K.FAM[it] ?: it }}" },
            History.smokeText(p)?.let { "Lebensstil: $it" },
            mapOf("wechsel" to "Zyklus: Wechseljahre, keine Periode mehr", "aus" to "Zyklus: keine Periode")[p.cycle]?.takeIf { p.sex != "m" },
            p.sym.takeIf { it.isNotEmpty() }?.let { l -> "Aktuell bemerkt: ${l.joinToString(", ") { K.SYM[it] ?: it }}" },
            p.intol.takeIf { it.isNotBlank() }?.let { "Unverträglichkeiten: $it" },
            "Regelmäßige Medikamente: ${p.meds.ifBlank { "keine angegeben" }}",
        ).joinToString("\n")
    }

    fun report(): String {
        if (firstTs == null) return profileText() + "\n\nNoch keine Einträge."
        val sb = StringBuilder()
        sb.appendLine("Verdauungstagebuch (Bauchgefühl), ${firstTs.dmy()} bis ${lastTs!!.dmy()} ($dayCount Tage)")
        sb.appendLine(profileText()).appendLine()
        sb.appendLine("Stuhlgänge: ${stools.size} (${(stools.size.toDouble() / dayCount).de()} pro Tag), Bristol im Schnitt ${avgBristol?.de() ?: "–"}")
        sb.appendLine("Bristol-Verteilung: " + dist.mapIndexed { i, n -> "Typ ${i + 1}: $n" }.joinToString(", "))
        sb.appendLine("Auffällig (Bristol 1–2/6–7 oder Schmerz ≥5): ${pct(badShare)}")
        mixed?.let { m -> sb.appendLine("Wechselnde Form während des Stuhlgangs: ${m.n}-mal (${pct(m.share)}), meist ${m.top.joinToString(", ") { "${it.first} (${it.second}x)" }}; erst fest, dann weich/flüssig: ${m.firmToLoose}-mal" + (if (m.hardToLiquid > 0) ", davon erst hart: ${m.hardToLiquid}" else "")) }
        stools.count { "blut" in it.flags }.takeIf { it > 0 }?.let { sb.appendLine("Blut im Stuhl notiert: $it-mal") }
        run {
            val mDays = meals.filter { !it.id.startsWith("water-") && it.items.isNotEmpty() }.groupBy { it.ts.localDate() }
            if (mDays.size >= 3) {
                val ms = mDays.values.map { Macros.of(it.flatMap { m -> m.items }) }
                fun avg(f: (Macros) -> Double?) = ms.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                sb.appendLine("Im Schnitt pro Tag gegessen: ${avg { it.kcal }} kcal, Kohlenhydrate ${avg { it.carb } ?: "–"} g (Zucker ${avg { it.sugar } ?: "–"} g), Eiweiß ${avg { it.protein } ?: "–"} g, Fett ${avg { it.fat } ?: "–"} g")
            }
        }
        avgDrinks?.let { sb.appendLine("Getrunken im Schnitt: ${(it / 1000).de()} l pro Tag (${drinksByDay.size} Tage erfasst)") }
        drinksBeforeHard?.let { (h, o) -> sb.appendLine("Vor/an Tagen mit hartem Stuhl (Typ 1–2): ${(h / 1000).de()} l, sonst ${(o / 1000).de()} l") }
        avgDuration?.let { sb.appendLine("Bis wieder Ruhe im Bauch: im Schnitt ${it.roundToInt()} Min.") }
        if (calmUrgent != null || calmNormal != null) sb.appendLine("Bis wieder Ruhe im Bauch: nach starkem Drang ${calmUrgent?.let { "${it.roundToInt()} Min." } ?: "–"}, sonst ${calmNormal?.let { "${it.roundToInt()} Min." } ?: "–"}")
        intakeOver().takeIf { it.isNotBlank() }?.let { sb.appendLine("Über dem Richtwert: $it") }
        urineStats?.let { u -> sb.appendLine("Wasserlassen: ${"%.1f".format(u.perDay)}-mal pro Tag, ${"%.1f".format(u.nightPerDay)}-mal nachts" +
            (u.darkShare?.let { ", dunkler Urin ${Math.round(it * 100)} %" } ?: "") + (if (u.burn > 0) ", ${u.burn}-mal Brennen" else "") + " (${u.days} Tage)") }
        Intake.day(meals).let { d -> if (dayCount > 0 && (d.caffeineMg > 0 || d.alcoholG > 0)) sb.appendLine("Im Schnitt pro Tag: Koffein ${(d.caffeineMg / dayCount).roundToInt()} mg, Alkohol ${(d.alcoholG / dayCount).de()} g" + if (d.sweetener.isNotEmpty()) ", Süßstoff ${d.sweetener.size}-mal insgesamt" else "") }
        if (meds.isNotEmpty()) sb.appendLine("Eingetragene Einnahmen: " + meds.groupBy { it.name.lowercase() }.values.joinToString(", ") { "${it.first().name} (${it.size}x)" })
        watchSummary()?.let { sb.appendLine(it) }
        if (sickDays.isNotEmpty()) sb.appendLine("Infekt/Fieber an ${moods.filter { it.sick }.map { it.ts.localDate() }.distinct().size} Tagen notiert" + moods.mapNotNull { it.temp }.maxOrNull()?.let { ", höchste Temperatur ${it.de()} °C" }.orEmpty() + "; diese Tage (und jeweils der Folgetag) zählen nicht zur Auslöser-Suche.")
        sb.appendLine("Mögliche Auslöser (auffällige Stuhlgänge 6–48 h danach, mit vs. ohne):")
        if (triggers.isEmpty()) sb.appendLine("  zu wenige Daten")
        triggers.take(6).forEach { sb.appendLine("  ${K.TAGS[it.tag]}: ${pct(it.with.r)} vs. ${pct(it.without.r)} (${it.meals} Mahlzeiten)") }
        de.bauchgefuehl.app.data.Reintro.latest(profile.reintro).takeIf { it.isNotEmpty() }?.let { l ->
            sb.appendLine("FODMAP-Wiedereinführung (geführter Test, eigene Bewertung):")
            de.bauchgefuehl.app.data.Reintro.TESTS.forEach { t -> l[t.key]?.let { c -> sb.appendLine("  ${t.title} (${t.food}): ${de.bauchgefuehl.app.data.Reintro.result(c)}") } }
        }
        if (fodmapRows.isNotEmpty()) {
            sb.appendLine("FODMAP nach Menge (auffällige Stuhlgänge nach Mahlzeiten mit mittlerer/großer vs. kleiner/keiner Menge):")
            fodmapRows.forEach { sb.appendLine("  ${it.group.label}: ${pct(it.high.r)} vs. ${pct(it.low.r)} (${it.meals} Mahlzeiten, davon ${it.redMeals} mit viel)") }
        }
        mealMedStats.forEach { (mm, e) ->
            val how = if (mm.unitsPerG != null) "${mm.unitsPerG.toInt()} Einheiten/${mm.b.noun}" else "1 ${mm.form} je ${mm.perPiece?.de()} ${mm.b.noun}"
            sb.appendLine("Zur Mahlzeit: ${mm.name} ($how): ${e.logged} von ${e.fatMeals} Mahlzeiten mit ${mm.b.label} mit Einnahme, ${e.under} unter Empfehlung, Abdeckung im Schnitt ${pct(e.coverage)}")
            sb.appendLine("  Auffällige Stuhlgänge 2–24 h danach: unterdosiert/vergessen ${pct(e.badUnder.r)}, passend ${pct(e.badOk.r)}")
        }
        profile.mealMeds.filter { !it.recommends }.forEach { mm ->
            val n = meds.count { mm.matches(it) }
            if (n > 0) sb.appendLine("Zur Mahlzeit: ${mm.name} – ${n}-mal eingetragen")
        }
        outing?.let { o ->
            sb.appendLine("Toilettengänge ohne Erfolg: ${o.emptyTotal}")
            if (o.outDays > 0) sb.appendLine("Erwartungsangst: An ${o.outDays} Tagen mit anstehenden Terminen/Unterwegs ${o.visitsOut.de()} Toilettengänge pro Tag (davon ${o.emptyOut.de()} ohne Erfolg), an anderen Tagen ${o.visitsHome.de()} (${o.emptyHome.de()})")
            o.avgAnx?.let { sb.appendLine("Sorge, ob/wo eine Toilette erreichbar ist: im Schnitt ${it.de()}/10" + (o.visits3hAnx?.let { v -> ", in 3 h nach großer Sorge ${v.de()} Toilettengänge" } ?: "") + (o.visits3hCalm?.let { v -> " vs. ${v.de()} bei wenig Sorge" } ?: "")) }
        }
        mind.report().takeIf { it.isNotEmpty() }?.let { sb.appendLine(it) }
        cycle.report(this).takeIf { it.isNotEmpty() }?.let { sb.appendLine(it) }
        if (life.isNotEmpty()) { sb.appendLine("Lebensstil und Medikamente:"); life.forEach { sb.appendLine("  ${it.label}: ${pct(it.rate.r)} (${it.n} ${it.unit})") } }
        sb.appendLine("Warnzeichen-Prüfung:"); redFlags().forEach { sb.appendLine("  - ${it.second}") }
        sb.append("Hinweis: Beobachtete Zusammenhänge, keine Diagnose.")
        return sb.toString()
    }

    fun csv(): String {
        val head = listOf("datum", "uhrzeit", "typ", "mahlzeit", "lebensmittel", "kcal", "ausloeser", "bristol", "dringlichkeit", "schmerz", "blaehungen",
            "stress", "stimmung", "schlafqualitaet", "schlaf_std", "schritte", "ruhepuls", "gewicht", "markierungen", "medikament", "dosis", "ean", "notiz")
        fun q(v: Any?): String { val s = v?.toString() ?: ""; return if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s }
        val rows = entries.sortedBy { it.ts }.map { e ->
            val c = MutableList<Any?>(head.size) { null }
            c[0] = e.ts.dmy(); c[1] = e.ts.hm()
            when (e) {
                is Meal -> { c[2] = "Mahlzeit"; c[3] = e.meal; c[4] = e.items.joinToString(", ") { "${it.name} ${it.g.roundToInt()}g" }; c[5] = e.kcal.roundToInt(); c[6] = e.tags.joinToString(", ") { K.TAGS[it] ?: it }; c[21] = e.ean; c[22] = e.note }
                is Stool -> { c[2] = if (e.empty) "Toilettengang ohne Erfolg" else "Stuhlgang"; c[7] = e.bLabel; c[8] = e.urgency; c[9] = e.pain; c[10] = e.bloating
                    c[18] = (e.flags + listOfNotNull(e.duration?.let { "ruhe nach ${it} min" })).joinToString(", "); c[22] = e.note }
                is Mood -> { c[2] = "Befinden"; c[11] = e.stress; c[12] = e.mood; c[13] = e.sleepQ; c[14] = e.sleepH?.de(2); c[15] = e.steps; c[16] = e.hr; c[17] = e.weight?.de(1); c[18] = (e.flags + listOfNotNull(e.anx?.let { "sorge_toilette $it/10" }, e.temp?.let { "temperatur ${it.de()} °C" })).joinToString(", "); c[22] = e.note }
                is Menses -> { c[2] = "Periode"; c[18] = listOfNotNull("bis ${e.end?.dmy() ?: "läuft"}", e.flow?.let { "stärke $it/3" }, e.cramps?.let { "regelschmerz $it/10" }, "health connect".takeIf { e.src == "hc" }).joinToString(", "); c[22] = e.note }
                is Practice -> { c[2] = "Übung"; c[18] = listOfNotNull(de.bauchgefuehl.app.ui.Practices.title(e.kind), "${e.minutes} min", e.before?.let { b -> e.after?.let { a -> "bauch $b → $a" } }).joinToString(", "); c[22] = e.note }
                is Urine -> { c[2] = "Wasserlassen"; c[8] = e.urgency; c[18] = listOfNotNull(e.color?.let { "farbe $it/8" }, "nachts".takeIf { e.night }, e.amount, "brennen".takeIf { e.burn }).joinToString(", "); c[22] = e.note }
                is Med -> { c[2] = "Medikament"; c[19] = e.name + if (e.pzn.isNotBlank()) " (PZN ${e.pzn})" else ""; c[20] = listOf(e.dose, e.kind).filter { it.isNotBlank() }.joinToString(", "); c[22] = e.note }
            }
            c
        }
        val hc = days.map { d -> MutableList<Any?>(head.size) { null }.also {
            it[0] = LocalDate.parse(d.date).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")); it[2] = "Health Connect"
            it[14] = d.sleepMin?.let { m -> (m / 60.0).de(2) }; it[15] = d.steps; it[16] = d.restHr; it[17] = d.weight?.de(1); it[22] = listOfNotNull(d.hrv?.let { h -> "HRV ${h.roundToInt()} ms" }, d.hrAvg?.let { h -> "Puls Ø $h" }, d.spo2?.let { o -> "SpO2 ${o.de()} %" },
                d.exerciseMin?.takeIf { m -> m > 0 }?.let { m -> "Training $m min" }, d.tempMax?.let { t -> "Temp ${t.de()} °C" }).joinToString(", ").ifEmpty { null }
        } }
        return "﻿" + (listOf(head) + rows + hc).joinToString("\n") { r -> r.joinToString(";") { q(it) } }
    }
}
