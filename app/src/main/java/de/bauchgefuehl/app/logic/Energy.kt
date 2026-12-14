package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.HealthDay
import de.bauchgefuehl.app.data.Profile
import kotlin.math.roundToInt

/** Kalorienziel wie bei Lifesum: Grundbedarf + gemessene Bewegung (aus Health Connect). */
object Energy {
    /** Grundumsatz nach Mifflin-St Jeor (kcal/Tag). */
    fun bmr(p: Profile, weightKg: Double?): Double? {
        val w = weightKg ?: return null; val h = p.height ?: return null; val a = p.age ?: return null
        val s = when (p.sex) { "m" -> 5.0; "w" -> -161.0; else -> -78.0 }
        return 10 * w + 6.25 * h - 5 * a + s
    }

    /** Tagesziel ohne Sport: Grundumsatz × 1,2 (Alltag, Verdauung). Bewegung kommt dazu. */
    fun baseGoal(p: Profile, weightKg: Double?, manual: Int): Int? =
        manual.takeIf { it > 0 } ?: bmr(p, weightKg)?.let { (it * 1.2 / 10).roundToInt() * 10 }

    fun latestWeight(days: List<HealthDay>): Double? = days.filter { it.weight != null }.maxByOrNull { it.date }?.weight

    /** Fettziel: 30 % der Energie. */
    fun fatGoal(kcal: Int) = (kcal * 0.30 / 9).roundToInt()
}
