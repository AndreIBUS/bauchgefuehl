package de.bauchgefuehl.app.logic

import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Stool

/**
 * Reizdarm-Typ aus dem Tagebuch nach der Rom-IV-Regel: Anteil harter (Bristol 1–2) und
 * weicher (6–7) Stuhlgänge. Über 25 % hart → RDS-O, über 25 % weich → RDS-D, beides → RDS-M, sonst RDS-U.
 * Ändert sich die Form während des Stuhlgangs, zählen Anfang und Ende.
 */
object Subtype {
    const val MIN = 14

    data class Result(val sub: String, val hard: Int, val loose: Int, val n: Int) {
        val label get() = K.SUBTYPES[sub] ?: sub
        val detail get() = "$loose % Typ 6–7, $hard % Typ 1–2 ($n Stuhlgänge)"
    }

    fun of(stools: List<Stool>, sinceMs: Long? = null): Result? {
        val s = stools.filter { !it.empty && (sinceMs == null || it.ts >= sinceMs) }
        if (s.size < MIN) return null
        val hard = s.count { st -> listOfNotNull(st.bristol, st.bristolEnd).any { it in 1..2 } } * 100 / s.size
        val loose = s.count { st -> listOfNotNull(st.bristol, st.bristolEnd).any { it in 6..7 } } * 100 / s.size
        val sub = when { hard > 25 && loose > 25 -> "M"; hard > 25 -> "C"; loose > 25 -> "D"; else -> "U" }
        return Result(sub, hard, loose, s.size)
    }

    /** Die letzten 90 Tage. */
    fun recent(stools: List<Stool>) = of(stools, System.currentTimeMillis() - 90L * 86_400_000L)
}
