package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Zyklus aus eingetragenen Perioden (und dem Haken „Periode“ im Befinden, falls keine Periode eingetragen ist):
 * Zykluslänge, aktueller Zyklustag, voraussichtlich nächste Periode und die Phase eines Tages.
 */
class Cycle(entries: List<Entry>, private val today: LocalDate = LocalDate.now()) {
    data class Span(val start: LocalDate, val last: LocalDate?, val cramps: Int?, val flow: Int?)

    enum class Phase(val label: String) { PERIOD("Während der Periode"), BEFORE("3 Tage davor"), OTHER("Übrige Tage") }

    val spans: List<Span>
    init {
        val ms = entries.filterIsInstance<Menses>().map { Span(it.start, it.last, it.cramps, it.flow) }
        // Befinden mit „Periode“ ohne eingetragene Periode: zusammenhängende Tage (Lücke ≤ 1 Tag) als Periode werten.
        val covered = { d: LocalDate -> ms.any { s -> !d.isBefore(s.start) && !d.isAfter(s.last ?: s.start.plusDays(6)) } }
        val flagDays = entries.filterIsInstance<Mood>().filter { "periode" in it.flags }.map { it.ts.localDate() }.filterNot(covered).distinct().sorted()
        val fromFlags = mutableListOf<Span>()
        for (d in flagDays) {
            val l = fromFlags.lastOrNull()
            if (l != null && ChronoUnit.DAYS.between(l.last, d) <= 2) fromFlags[fromFlags.lastIndex] = l.copy(last = d) else fromFlags += Span(d, d, null, null)
        }
        spans = (ms + fromFlags).sortedBy { it.start }
    }

    val hasData get() = spans.isNotEmpty()

    /** Abstände zwischen Periodenbeginnen, nur plausible Zyklen (18–45 Tage). */
    val lengths: List<Int> = spans.zipWithNext { a, b -> ChronoUnit.DAYS.between(a.start, b.start).toInt() }.filter { it in 18..45 }
    /** Zykluslänge: Median der bekannten Zyklen, sonst 28 Tage. */
    val length: Int = lengths.sorted().let { if (it.isEmpty()) 28 else it[it.size / 2] }
    val lengthKnown get() = lengths.isNotEmpty()

    private fun daysOf(s: Span): Int = s.last?.let { ChronoUnit.DAYS.between(s.start, it).toInt() + 1 }
        ?: if (s == spans.lastOrNull()) (ChronoUnit.DAYS.between(s.start, today).toInt() + 1).coerceIn(1, 10) else 5
    /** Dauer der Periode in Tagen (Median, sonst 5). */
    val periodDays: Int = spans.filter { it.last != null }.map(::daysOf).sorted().let { if (it.isEmpty()) 5 else it[it.size / 2] }

    val current: Span? get() = spans.lastOrNull()?.takeIf { !it.start.isAfter(today) }
    /** Läuft gerade eine Periode? (ohne Ende eingetragen und höchstens 10 Tage alt) */
    val ongoing: Boolean get() = current?.let { it.last == null && ChronoUnit.DAYS.between(it.start, today) < 10 } ?: false
    val cycleDay: Int? get() = current?.let { ChronoUnit.DAYS.between(it.start, today).toInt() + 1 }?.takeIf { it <= 60 }
    val nextStart: LocalDate? get() = current?.start?.plusDays(length.toLong())?.let { n -> var x = n; while (x.isBefore(today)) x = x.plusDays(length.toLong()); x }
        ?.takeIf { cycleDay != null }
    val daysToNext: Int? get() = nextStart?.let { ChronoUnit.DAYS.between(today, it).toInt() }

    /** Phase eines Tages; null, wenn der Tag zu keinem bekannten Zyklus gehört. */
    fun phase(d: LocalDate): Phase? {
        val i = spans.indexOfLast { !it.start.isAfter(d) }
        if (i < 0) return null
        val s = spans[i]
        val last = s.last ?: s.start.plusDays(daysOf(s) - 1L)
        if (!d.isAfter(last)) return Phase.PERIOD
        val next = spans.getOrNull(i + 1)?.start ?: s.start.plusDays(length.toLong())
        val gap = ChronoUnit.DAYS.between(d, next)
        if (spans.getOrNull(i + 1) == null && ChronoUnit.DAYS.between(s.start, d) > 45) return null
        return if (gap in 1..3) Phase.BEFORE else Phase.OTHER
    }

    val avgCramps: Double? = spans.mapNotNull { it.cramps }.takeIf { it.isNotEmpty() }?.average()

    // ---------- Beschwerden je Phase ----------
    data class PhaseStats(val phase: Phase, val days: Int, val stoolsPerDay: Double, val bad: Rate, val diarrhea: Rate, val pain: Double?, val bloat: Double?)

    /** Nur Tage, an denen etwas eingetragen ist; ab 3 Periodentagen und 5 übrigen Tagen. */
    fun stats(a: Analysis): List<PhaseStats>? {
        if (!hasData) return null
        val logged = a.entries.map { it.ts.localDate() }.toSet() - a.sickDays
        val byPhase = logged.groupBy { phase(it) }.filterKeys { it != null }
        val per = Phase.entries.mapNotNull { ph ->
            val ds = byPhase[ph]?.toSet() ?: return@mapNotNull null
            val st = a.stools.filter { it.ts.localDate() in ds }
            val all = a.entries.filterIsInstance<Stool>().filter { it.ts.localDate() in ds }
            PhaseStats(ph, ds.size, all.size.toDouble() / ds.size, Rate(st.size, st.count { it.bad }), Rate(st.size, st.count { it.bristol >= 6 }),
                all.map { it.pain }.takeIf { it.isNotEmpty() }?.average(), all.map { it.bloating }.takeIf { it.isNotEmpty() }?.average())
        }
        val p = per.firstOrNull { it.phase == Phase.PERIOD }; val o = per.firstOrNull { it.phase == Phase.OTHER }
        return if (p != null && p.days >= 3 && o != null && o.days >= 5) per else null
    }

    /** Sind Periode oder die Tage davor für den Bauch deutlich unruhiger? */
    fun worseAround(st: List<PhaseStats>?): Boolean {
        val o = st?.firstOrNull { it.phase == Phase.OTHER } ?: return false
        return st.filter { it.phase != Phase.OTHER && it.days >= 2 }.any { x ->
            (x.bad.r ?: 0.0) - (o.bad.r ?: 0.0) >= 0.15 || (x.pain ?: 0.0) - (o.pain ?: 0.0) >= 1.5 || x.stoolsPerDay - o.stoolsPerDay >= 0.7
        }
    }

    fun report(a: Analysis): String {
        if (!hasData) return ""
        val sb = StringBuilder("Zyklus: ${spans.size} Perioden erfasst" + (if (lengthKnown) ", Zykluslänge etwa $length Tage" else "") + ", Periode etwa $periodDays Tage")
        avgCramps?.let { sb.append(", Regelschmerz im Schnitt ${it.de()}/10") }
        stats(a)?.forEach { s -> sb.append("\n  ${s.phase.label} (${s.days} Tage): ${s.stoolsPerDay.de()} Toilettengänge/Tag, auffälliger Stuhl ${pct(s.bad.r)}, Durchfall ${pct(s.diarrhea.r)}, Bauchschmerz ${s.pain?.de() ?: "–"}") }
        return sb.toString()
    }

    companion object {
        fun fmt(d: LocalDate) = "${d.dayOfMonth}.${d.monthValue}."
        fun inDays(n: Int) = when (n) { 0 -> "heute"; 1 -> "morgen"; else -> "in $n Tagen" }
    }
}
