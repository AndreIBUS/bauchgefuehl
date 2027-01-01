package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.HealthDay
import de.bauchgefuehl.app.data.Mood
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Gewicht aus „Befinden“ und Health Connect: Verlauf, BMI und ungewollter Gewichtsverlust. */
object Weight {
    data class Change(val from: Double, val fromDate: LocalDate, val to: Double, val toDate: LocalDate) {
        val pct get() = (to - from) / from
        val days get() = java.time.temporal.ChronoUnit.DAYS.between(fromDate, toDate)
    }

    fun series(moods: List<Mood>, days: List<HealthDay>): List<Pair<LocalDate, Double>> =
        (moods.mapNotNull { m -> m.weight?.let { Instant.ofEpochMilli(m.ts).atZone(ZoneId.systemDefault()).toLocalDate() to it } } +
            days.mapNotNull { d -> d.weight?.let { LocalDate.parse(d.date) to it } })
            .filter { it.second in 25.0..350.0 }.groupBy { it.first }.map { (d, l) -> d to l.map { it.second }.average() }.sortedBy { it.first }

    fun bmi(weight: Double?, heightCm: Int?): Double? =
        if (weight == null || heightCm == null || heightCm < 100) null else weight / ((heightCm / 100.0) * (heightCm / 100.0))

    /** Einordnung nach WHO (Erwachsene). */
    fun bmiClass(b: Double) = when {
        b < 18.5 -> "Untergewicht"; b < 25 -> "Normalgewicht"; b < 30 -> "Übergewicht"; b < 35 -> "Adipositas Grad I"; b < 40 -> "Adipositas Grad II"; else -> "Adipositas Grad III"
    }

    private fun List<Double>.median() = sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }

    /**
     * Veränderung über die letzten 3–6 Monate: Median der letzten 14 Tage gegen den Median der Werte vor 90–180 Tagen
     * (ersatzweise die frühesten Werte, wenn sie mindestens 60 Tage zurückliegen). Null, wenn der Verlauf zu kurz ist.
     */
    fun change(s: List<Pair<LocalDate, Double>>, today: LocalDate = LocalDate.now()): Change? {
        if (s.size < 2) return null
        val last = s.last().first
        val recent = s.filter { !it.first.isBefore(last.minusDays(13)) }
        val window = s.filter { !it.first.isBefore(today.minusDays(180)) }
        var ref = window.filter { it.first.isBefore(today.minusDays(89)) }
        if (ref.isEmpty()) ref = window.filter { it.first.isBefore(last.minusDays(59)) }.take(3)
        if (ref.isEmpty()) return null
        return Change(ref.map { it.second }.median(), ref.first().first, recent.map { it.second }.median(), last)
    }
}
