package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.*
import java.time.*
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

private const val H = 3_600_000L

/**
 * Tiefere Auswertung von Befinden (Stimmung, Stress, Schlaf) und Toilettensorge:
 * Verlauf, Kopf → Bauch, Bauch → Kopf, Realitätscheck der Sorge, Anlässe, Tageszeit, Wochentag.
 * Alles beobachtete Zusammenhänge, keine Ursachen.
 */
class Mind(private val a: Analysis, private val today: LocalDate = LocalDate.now()) {
    private val moods = a.moods.sortedBy { it.ts }
    private val all = a.entries.filterIsInstance<Stool>().sortedBy { it.ts }

    val hasData get() = moods.size >= 3

    // ---------- Verlauf ----------
    data class Week(val start: LocalDate, val mood: Double?, val stress: Double?, val anx: Double?, val sleep: Double?, val bad: Double?, val n: Int)

    /** Wochenmittel der letzten 8 Wochen (Montag als Wochenbeginn); Wochen ohne Befinden fehlen. */
    val weeks: List<Week> by lazy {
        val first = today.minusWeeks(7).with(DayOfWeek.MONDAY)
        (0 until 8).map { first.plusWeeks(it.toLong()) }.mapNotNull { s ->
            val e = s.plusDays(7)
            val m = moods.filter { val d = it.ts.localDate(); !d.isBefore(s) && d.isBefore(e) }
            if (m.isEmpty()) return@mapNotNull null
            val st = a.stools.filter { val d = it.ts.localDate(); !d.isBefore(s) && d.isBefore(e) }
            Week(s, m.map { it.mood }.average(), m.map { it.stress }.average(), m.mapNotNull { it.anx }.avgOrNull(),
                m.mapNotNull { it.sleepQ }.avgOrNull(), if (st.isEmpty()) null else st.count { it.bad }.toDouble() / st.size, m.size)
        }
    }

    /** Vergleich letzte 14 Tage mit den 4 Wochen davor. higherIsBetter bestimmt die Bewertung. */
    data class Trend(val label: String, val before: Double, val now: Double, val higherIsBetter: Boolean) {
        val delta get() = now - before
        val verdict get() = when {
            abs(delta) < 0.5 -> "gleich geblieben"
            (delta > 0) == higherIsBetter -> "besser"
            else -> "schlechter"
        }
    }

    val trends: List<Trend> by lazy {
        val cut = today.minusDays(13); val from = cut.minusDays(28)
        val now = moods.filter { !it.ts.localDate().isBefore(cut) }
        val before = moods.filter { val d = it.ts.localDate(); !d.isBefore(from) && d.isBefore(cut) }
        fun t(label: String, better: Boolean, f: (Mood) -> Int?): Trend? {
            val x = before.mapNotNull(f); val y = now.mapNotNull(f)
            return if (x.size >= 3 && y.size >= 3) Trend(label, x.average(), y.average(), better) else null
        }
        listOfNotNull(t("Stimmung", true) { it.mood }, t("Stress", false) { it.stress },
            t("Sorge wegen Toilette", false) { it.anx }, t("Schlafqualität", true) { it.sleepQ })
    }

    // ---------- Kopf → Bauch ----------
    /** Beschwerden in den 12 h nach einem Befinden-Eintrag. */
    data class Gut(val n: Int, val pain: Double?, val bloat: Double?, val urgency: Double?, val visits: Double, val bad: Rate)
    data class Compare(val factor: String, val highLabel: String, val lowLabel: String, val high: Gut, val low: Gut) {
        /** Deutlich mehr Beschwerden in der belastenden Gruppe. */
        val notable get() = (high.pain ?: 0.0) - (low.pain ?: 0.0) >= 1.5 || (high.bad.r ?: 0.0) - (low.bad.r ?: 0.0) >= 0.15 ||
            high.visits - low.visits >= 0.7
    }

    private fun gutAfter(ms: List<Mood>, hours: Long = 12): Gut {
        val w = ms.map { m -> all.filter { it.ts in m.ts..(m.ts + hours * H) } }
        val s = w.flatten()
        val real = w.map { l -> l.filter { !it.empty } }
        return Gut(ms.size, s.map { it.pain }.avgOrNull(), s.map { it.bloating }.avgOrNull(), s.map { it.urgency }.avgOrNull(),
            w.map { it.size }.average(), Rate(real.sumOf { it.size }, real.sumOf { l -> l.count { it.bad } }))
    }

    val headToGut: List<Compare> by lazy {
        fun c(f: String, hl: String, ll: String, hi: (Mood) -> Boolean, lo: (Mood) -> Boolean): Compare? {
            val h = moods.filter(hi); val l = moods.filter(lo)
            return if (h.size >= 2 && l.size >= 2) Compare(f, hl, ll, gutAfter(h), gutAfter(l)) else null
        }
        listOfNotNull(
            c("Stress", "hoch (7–10)", "niedrig (1–4)", { it.stress >= 7 }, { it.stress <= 4 }),
            c("Stimmung", "gedrückt (1–4)", "gut (7–10)", { it.mood <= 4 }, { it.mood >= 7 }),
            c("Sorge wegen Toilette", "groß (5–10)", "klein (0–2)", { (it.anx ?: -1) >= 5 }, { it.anx != null && it.anx <= 2 }),
            c("Schlaf", "schlecht (1–4)", "gut (7–10)", { (it.sleepQ ?: 99) <= 4 }, { (it.sleepQ ?: -1) >= 7 }),
        )
    }

    /** Zusammenhang auf Tagesebene (Pearson r) mit Einordnung in Worten; ab 7 Tagen. */
    data class Corr(val label: String, val r: Double, val days: Int) {
        val words get() = when (abs(r)) {
            in 0.0..0.2 -> "kaum ein Zusammenhang"
            in 0.2..0.4 -> "schwacher Zusammenhang"
            in 0.4..0.6 -> "mittlerer Zusammenhang"
            else -> "deutlicher Zusammenhang"
        }
    }

    val correlations: List<Corr> by lazy {
        val byDay = moods.groupBy { it.ts.localDate() }
        val stoolDays = all.groupBy { it.ts.localDate() }
        fun corr(label: String, x: (List<Mood>) -> Double?, y: (List<Stool>) -> Double): Corr? {
            val pts = byDay.mapNotNull { (d, ms) -> x(ms)?.let { it to y(stoolDays[d].orEmpty()) } }
            if (pts.size < 7) return null
            return pearson(pts)?.let { Corr(label, it, pts.size) }
        }
        listOfNotNull(
            corr("Stress und Bauchschmerz", { m -> m.map { it.stress }.average() }) { s -> (s.maxOfOrNull { it.pain } ?: 0).toDouble() },
            corr("Stimmung und Bauchschmerz", { m -> m.map { it.mood }.average() }) { s -> (s.maxOfOrNull { it.pain } ?: 0).toDouble() },
            corr("Sorge und Toilettengänge", { m -> m.mapNotNull { it.anx }.avgOrNull() }) { s -> s.size.toDouble() },
            corr("Stress und Toilettengänge", { m -> m.map { it.stress }.average() }) { s -> s.size.toDouble() },
        )
    }

    // ---------- Bauch → Kopf ----------
    data class Next(val days: Int, val mood: Double?, val stress: Double?, val anx: Double?)
    /** Befinden am Tag nach einem schlechten Bauch-Tag vs. nach einem guten. */
    val gutToHead: Pair<Next, Next>? by lazy {
        val stoolDays = all.groupBy { it.ts.localDate() }
        val byDay = moods.groupBy { it.ts.localDate() }
        val bad = mutableListOf<Mood>(); val good = mutableListOf<Mood>(); var nb = 0; var ng = 0
        for ((d, ss) in stoolDays) {
            val next = byDay[d.plusDays(1)] ?: continue
            val isBad = ss.any { it.bad } || ss.any { it.pain >= 5 } || ss.count { it.empty } >= 2
            if (isBad) { bad += next; nb++ } else { good += next; ng++ }
        }
        fun n(l: List<Mood>, c: Int) = Next(c, l.map { it.mood }.avgOrNull(), l.map { it.stress }.avgOrNull(), l.mapNotNull { it.anx }.avgOrNull())
        if (nb >= 2 && ng >= 2) n(bad, nb) to n(good, ng) else null
    }

    // ---------- Sorge im Realitätscheck ----------
    /** Nach großer Sorge (5–10): was ist in den 4 Stunden danach passiert? */
    data class Check(val n: Int, val urgent: Int, val normal: Int, val emptyOnly: Int, val nothing: Int, val urgentCalm: Double?) {
        val notUrgent get() = n - urgent
    }

    val worryCheck: Check? by lazy {
        val big = moods.filter { (it.anx ?: -1) >= 5 }
        if (big.size < 2) return@lazy null
        var u = 0; var nm = 0; var e = 0; var no = 0
        for (m in big) {
            val w = all.filter { it.ts in m.ts..(m.ts + 4 * H) }
            when {
                w.any { !it.empty && it.urgency >= 7 } -> u++
                w.any { !it.empty } -> nm++
                w.isNotEmpty() -> e++
                else -> no++
            }
        }
        val calm = moods.filter { it.anx != null && it.anx <= 2 }
        val uc = if (calm.size >= 2) calm.count { m -> all.any { it.ts in m.ts..(m.ts + 4 * H) && !it.empty && it.urgency >= 7 } }.toDouble() / calm.size else null
        Check(big.size, u, nm, e, no, uc)
    }

    // ---------- Anlässe ----------
    data class Occasion(val label: String, val n: Int, val anx: Double?, val visits: Double, val urgent: Double)
    val occasions: List<Occasion> by lazy {
        K.OUTINGS.mapNotNull { (k, label) ->
            val ms = moods.filter { k in it.flags }
            if (ms.size < 2) return@mapNotNull null
            val w = ms.map { m -> all.filter { it.ts in m.ts..(m.ts + 4 * H) } }
            Occasion(label, ms.size, ms.mapNotNull { it.anx }.avgOrNull(), w.map { it.size }.average(),
                w.count { l -> l.any { !it.empty && it.urgency >= 7 } }.toDouble() / ms.size)
        }.sortedByDescending { it.anx ?: 0.0 }
    }

    // ---------- Tageszeit ----------
    data class Slot(val label: String, val visits: Int, val urgent: Int, val empty: Int, val anx: Double?)
    val dayTime: List<Slot> by lazy {
        val slots = listOf("Nachts (0–5)" to 0..4, "Morgens (5–10)" to 5..9, "Mittags (10–14)" to 10..13, "Nachmittags (14–18)" to 14..17, "Abends (18–24)" to 18..23)
        fun hour(ts: Long) = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).hour
        if (all.size < 5) return@lazy emptyList()
        slots.map { (l, r) ->
            val s = all.filter { hour(it.ts) in r }
            Slot(l, s.size, s.count { !it.empty && it.urgency >= 7 }, s.count { it.empty }, moods.filter { hour(it.ts) in r }.mapNotNull { it.anx }.avgOrNull())
        }
    }
    val busiestSlot get() = dayTime.filter { it.visits > 0 }.maxByOrNull { it.visits }

    // ---------- Wochentag ----------
    data class WeekDay(val day: DayOfWeek, val stress: Double?, val bad: Double?, val n: Int) {
        val name: String get() = day.getDisplayName(TextStyle.FULL, Locale.GERMAN)
    }
    val weekDays: List<WeekDay> by lazy {
        DayOfWeek.entries.map { d ->
            val m = moods.filter { it.ts.localDate().dayOfWeek == d }
            val s = a.stools.filter { it.ts.localDate().dayOfWeek == d }
            WeekDay(d, m.map { it.stress }.avgOrNull(), if (s.size >= 2) s.count { it.bad }.toDouble() / s.size else null, m.size)
        }
    }
    /** Wochentag mit dem höchsten Stress (mind. 2 Einträge und 2 Wochentage zum Vergleich). */
    val stressDay: WeekDay? get() = weekDays.filter { it.n >= 2 && it.stress != null }.takeIf { it.size >= 2 }?.maxByOrNull { it.stress!! }
        ?.takeIf { top -> top.stress!! - weekDays.filter { it.n >= 2 }.mapNotNull { it.stress }.average() >= 0.8 }

    // ---------- Text für Bericht/KI ----------
    // ---------- Körperliche Beschwerden ----------
    /** [bad] = auffällige Stuhlgänge am selben Tag; [base] = an Tagen mit Befinden ohne diese Beschwerde. */
    data class Body(val key: String, val label: String, val n: Int, val bad: Rate, val base: Rate, val withBadStool: Int,
                    /** davon bis 3 Std. nach dem Essen bzw. bis 1 Std. nach einem Stuhlgang; [stress] mit Stress ab 7 */
                    val afterMeal: Int = 0, val afterStool: Int = 0, val stress: Int = 0,
                    /** bis 1 Std. vor einem auffälligen Stuhlgang (Vorbote) */
                    val beforeBad: Int = 0) {
        val context: String get() = listOfNotNull("${beforeBad}× kurz vor auffälligem Stuhlgang".takeIf { beforeBad > 0 }, "${afterMeal}× nach dem Essen".takeIf { afterMeal > 0 }, "${afterStool}× nach Stuhlgang".takeIf { afterStool > 0 },
            "${stress}× bei viel Stress".takeIf { stress > 0 }).joinToString(", ")
    }
    val body: List<Body> by lazy {
        val stoolsByDay = all.filter { !it.empty }.groupBy { it.ts.localDate() }
        K.BODY.mapNotNull { (k, label) ->
            val with = moods.filter { k in it.flags }
            if (with.isEmpty()) return@mapNotNull null
            val days = with.map { it.ts.localDate() }.toSet()
            val other = moods.map { it.ts.localDate() }.toSet() - days
            fun rate(ds: Set<LocalDate>) = ds.flatMap { stoolsByDay[it].orEmpty() }.let { Rate(it.size, it.count { s -> s.bad }) }
            val mealTs = a.meals.map { it.ts }; val stoolTs = all.map { it.ts }
            Body(k, label, with.size, rate(days), rate(other), days.count { d -> stoolsByDay[d].orEmpty().any { it.bad } },
                with.count { m -> mealTs.any { m.ts - it in 0..3 * H } }, with.count { m -> stoolTs.any { m.ts - it in 0..H } }, with.count { it.stress >= 7 },
                with.count { m -> all.any { st -> st.bad && st.ts - m.ts in 1..H } })
        }.sortedByDescending { it.n }
    }

    /** Beschwerden, die mindestens 2-mal kurz vor einem auffälligen Stuhlgang eingetragen wurden, als Satz – oder null. */
    val omens: String? get() = listOfNotNull(
        body.filter { it.beforeBad >= 2 }.takeIf { it.isNotEmpty() }?.joinToString(", ") { "${it.label} ${it.beforeBad}×" }?.let { "$it kurz (bis 1 Std.) vor einem auffälligen Stuhlgang eingetragen" },
        a.windOmen?.replaceFirstChar { it.uppercase() }).joinToString("; ").ifEmpty { null }

    fun report(): String {
        if (!hasData && body.isEmpty()) return ""
        val sb = StringBuilder("Befinden und Sorgen (vertieft):\n")
        if (body.isNotEmpty()) sb.appendLine("  Körperliche Beschwerden: " + body.joinToString("; ") { b -> "${b.label} ${b.n}-mal" + (b.context.takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: "") +
            (b.bad.r?.let { r -> ", am selben Tag auffälliger Stuhl ${pct(r)}" + (b.base.r?.let { o -> " (sonst ${pct(o)})" } ?: "") } ?: "") })
        if (!hasData) return sb.toString()
        moods.map { it.mood }.average().let { m -> sb.appendLine("  Stimmung im Schnitt ${m.de()}/10, Stress ${moods.map { it.stress }.average().de()}/10" +
            (moods.mapNotNull { it.sleepQ }.avgOrNull()?.let { ", Schlafqualität ${it.de()}/10" } ?: "")) }
        trends.forEach { sb.appendLine("  ${it.label}: letzte 2 Wochen ${it.now.de()} vs. davor ${it.before.de()} (${it.verdict})") }
        headToGut.forEach { c -> sb.appendLine("  ${c.factor} ${c.highLabel} vs. ${c.lowLabel}, 12 h danach: Schmerz ${c.high.pain?.de() ?: "–"} vs. ${c.low.pain?.de() ?: "–"}, " +
            "Blähungen ${c.high.bloat?.de() ?: "–"} vs. ${c.low.bloat?.de() ?: "–"}, Toilettengänge ${c.high.visits.de()} vs. ${c.low.visits.de()}, auffällig ${pct(c.high.bad.r)} vs. ${pct(c.low.bad.r)}") }
        correlations.forEach { sb.appendLine("  ${it.label} (Tageswerte, ${it.days} Tage): r = ${it.r.de(2)}, ${it.words}") }
        gutToHead?.let { (b, g) -> sb.appendLine("  Am Tag nach schlechtem Bauch-Tag: Stimmung ${b.mood?.de() ?: "–"}, Stress ${b.stress?.de() ?: "–"}, Sorge ${b.anx?.de() ?: "–"}; nach gutem: ${g.mood?.de() ?: "–"}, ${g.stress?.de() ?: "–"}, ${g.anx?.de() ?: "–"}") }
        worryCheck?.let { c -> sb.appendLine("  Nach großer Sorge (${c.n}-mal): in 4 h ${c.urgent}-mal dringender Stuhlgang, ${c.normal}-mal normaler, ${c.emptyOnly}-mal nur Drang ohne Erfolg, ${c.nothing}-mal nichts") }
        occasions.forEach { o -> sb.appendLine("  Anlass ${o.label} (${o.n}x): Sorge ${o.anx?.de() ?: "–"}, ${o.visits.de()} Toilettengänge in 4 h, dringend ${pct(o.urgent)}") }
        busiestSlot?.let { sb.appendLine("  Die meisten Toilettengänge: ${it.label} (${it.visits}, davon ${it.urgent} dringend)") }
        stressDay?.let { sb.appendLine("  Stressigster Wochentag: ${it.name} (${it.stress!!.de()})") }
        return sb.toString().trimEnd()
    }

    companion object {
        fun pearson(p: List<Pair<Double, Double>>): Double? {
            val mx = p.map { it.first }.average(); val my = p.map { it.second }.average()
            val sxy = p.sumOf { (x, y) -> (x - mx) * (y - my) }
            val sx = sqrt(p.sumOf { (x, _) -> (x - mx) * (x - mx) }); val sy = sqrt(p.sumOf { (_, y) -> (y - my) * (y - my) })
            return if (sx == 0.0 || sy == 0.0) null else sxy / (sx * sy)
        }
    }
}

private fun List<Int>.avgOrNull() = if (isEmpty()) null else average()
