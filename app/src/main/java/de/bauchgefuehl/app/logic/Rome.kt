package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.Stool
import java.time.Instant
import java.time.ZoneId

/**
 * Abgleich des Tagebuchs mit den Rom-IV-Kriterien (Reizdarm): wiederkehrender Bauchschmerz an mindestens
 * 1 Tag pro Woche, dazu mindestens zwei von drei: Bezug zum Stuhlgang, veränderte Häufigkeit, veränderte Form.
 * Ersetzt keine Diagnose; die Dauer (Beginn vor mindestens 6 Monaten) kommt aus dem Profil.
 */
object Rome {
    data class Line(val text: String, val ok: Boolean)
    data class Result(val lines: List<Line>, val fits: Boolean, val weeks: Int)

    fun of(stools: List<Stool>, since: Int? = null, nowYear: Int = java.time.LocalDate.now().year): Result? {
        val s = stools.sortedBy { it.ts }
        if (s.size < 10) return null
        val z = ZoneId.systemDefault()
        fun day(t: Long) = Instant.ofEpochMilli(t).atZone(z).toLocalDate()
        val first = day(s.first().ts); val last = day(s.last().ts)
        val spanDays = (last.toEpochDay() - first.toEpochDay() + 1).toInt()
        if (spanDays < 21) return null
        val weeks = spanDays / 7
        val painDays = s.filter { it.pain >= 2 || "krampf" in it.flags }.map { day(it.ts) }.toSet()
        val perWeek = painDays.size * 7.0 / spanDays
        val pain = Line("Bauchschmerz an Ø ${"%.1f".format(java.util.Locale.GERMANY, perWeek)} Tagen pro Woche (Kriterium: mind. 1)", perWeek >= 1.0)
        val withStool = s.count { it.pain >= 2 }
        val rel = Line("Schmerz zusammen mit dem Stuhlgang eingetragen: $withStool-mal", withStool >= 3)
        val perDay = s.filter { !it.empty }.groupBy { day(it.ts) }.mapValues { it.value.size }
        val many = perDay.count { it.value > 3 }
        val fewWeeks = (0 until weeks).count { w -> (0 until 7).sumOf { d -> perDay[first.plusDays(w * 7L + d)] ?: 0 } < 3 }
        val freq = Line("Veränderte Häufigkeit: $many Tage mit mehr als 3 Stuhlgängen, $fewWeeks Wochen mit weniger als 3", many >= 2 || fewWeeks >= 1)
        val sub = Subtype.of(s)
        val form = Line("Veränderte Form (Typ 1–2 oder 6–7): " + (sub?.let { "${it.hard + it.loose} %" } ?: "zu wenig Einträge"), sub != null && (sub.hard > 25 || sub.loose > 25))
        val dur = since?.let { Line("Beschwerden seit $it (Kriterium: Beginn vor mind. 6 Monaten)", nowYear - it >= 1) }
        val fits = pain.ok && listOf(rel, freq, form).count { it.ok } >= 2 && (dur?.ok ?: true)
        return Result(listOfNotNull(pain, rel, freq, form, dur), fits, weeks)
    }
}
