package de.bauchgefuehl.app.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Wasser-Tracker: pro Tag genau ein Eintrag „Getränk · Wasser“ (feste ID), der per Glas
 * erhöht oder verringert wird. Andere Getränke (Kaffee, Tee …) sind normale Getränk-Mahlzeiten.
 */
object Water {
    fun id(d: LocalDate) = "water-$d"

    /** Wasser aus dem Tracker in ml. */
    fun ml(entries: List<Entry>, d: LocalDate) = entries.filterIsInstance<Meal>().firstOrNull { it.id == id(d) }?.items?.sumOf { it.g } ?: 0.0

    /** Neuer Eintrag nach einer Änderung um [delta] ml, oder null, wenn er gelöscht werden soll. */
    fun changed(existing: Meal?, d: LocalDate, delta: Double, now: Long = System.currentTimeMillis()): Meal? {
        val ml = ((existing?.items?.sumOf { it.g } ?: 0.0) + delta).coerceAtLeast(0.0)
        if (ml < 1) return null
        val item = Item("Wasser", 0.0, ml, 0.0)
        return existing?.copy(items = listOf(item))
            ?: Meal(id(d), if (d == LocalDate.now()) now else d.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), "Getränk", listOf(item), emptyList())
    }

    suspend fun add(repo: Repo, entries: List<Entry>, d: LocalDate, delta: Double) {
        val ex = entries.filterIsInstance<Meal>().firstOrNull { it.id == id(d) }
        val m = changed(ex, d, delta)
        if (m != null) repo.save(m) else if (ex != null) repo.delete(ex.id)
    }
}
