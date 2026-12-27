package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.HealthDay
import de.bauchgefuehl.app.data.Mood
import java.time.ZoneId
import java.time.LocalDate

/**
 * Körperliche Anspannung aus Werten der Uhr, ähnlich wie Uhren ihren „Stresswert“ schätzen:
 * HRV unter und Ruhepuls über dem eigenen Normalwert (Median der 30 Tage davor) sprechen für Anspannung.
 * Eine Schätzung, kein Messwert; misst auch Infekte, Alkohol oder schlechten Schlaf mit.
 */
object BodyStress {
    data class Day(val score: Int, val hrvDev: Double?, val hrDev: Double?) {
        val level get() = when { score >= 70 -> 2; score <= 35 -> 0; else -> 1 }
        val label get() = listOf("niedrig", "normal", "hoch")[level]
    }

    private fun median(l: List<Double>) = l.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }

    /** [moods]: von Hand eingetragener Ruhepuls füllt Tage, an denen Health Connect keinen liefert. */
    fun of(days: List<HealthDay>, moods: List<Mood> = emptyList()): Map<LocalDate, Day> {
        val zone = ZoneId.systemDefault()
        val manual = moods.filter { it.hr != null }.sortedBy { it.ts }
            .associate { java.time.Instant.ofEpochMilli(it.ts).atZone(zone).toLocalDate() to it.hr!! }
        val byDate = days.associateBy { LocalDate.parse(it.date) }.toMutableMap()
        for ((d, hr) in manual) {
            val h = byDate[d]
            if (h == null) byDate[d] = HealthDay(d.toString(), restHr = hr)
            else if (h.restHr == null) byDate[d] = h.copy(restHr = hr)
        }
        val out = mutableMapOf<LocalDate, Day>()
        for ((d, h) in byDate) {
            if (h.hrv == null && h.restHr == null) continue
            val prev = byDate.filterKeys { it.isBefore(d) && !it.isBefore(d.minusDays(30)) }.values
            val bh = prev.mapNotNull { it.hrv }.takeIf { it.size >= 7 }?.let(::median)
            val br = prev.mapNotNull { it.restHr?.toDouble() }.takeIf { it.size >= 7 }?.let(::median)
            val hv = if (h.hrv != null && bh != null && bh > 0) (bh - h.hrv) / bh else null
            val hr = if (h.restHr != null && br != null && br > 0) (h.restHr - br) / br else null
            if (hv == null && hr == null) continue
            val s = 50 + (hv?.let { it * 150 } ?: 0.0) + (hr?.let { it * 250 } ?: 0.0)
            out[d] = Day(s.coerceIn(0.0, 100.0).toInt(), hv, hr)
        }
        return out
    }
}
