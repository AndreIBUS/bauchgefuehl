package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class RoutineTest {
    private val plan = listOf(PlanMed("Candesartancilexetil", "8mg", "1/2-0-0-0"), PlanMed("Vitamgamma D3", "2000 I.E.", "1-0-0-0"),
        PlanMed("Gingobeta", "240mg"), PlanMed("Metformin", "500mg", "1-0-1-0"), PlanMed("Buscopan", "10mg", kind = "bei Bedarf"))
    private val p = Profile(plan = plan, meds = "Q10, Metformin")

    @Test fun slotsFromSchema() {
        val s = MedRoutine.defaults(p)
        assertEquals(setOf(0), s["Candesartancilexetil"]); assertEquals(setOf(0, 2), s["Metformin"]); assertEquals(setOf(0), s["Gingobeta"])
        assertEquals(emptySet<Int>(), s["Buscopan"]); assertEquals(setOf(0), s["Q10"]); assertEquals(6, s.size)
        val morning = MedRoutine.doses(p, emptyMap(), 0)
        assertEquals("½ Candesartancilexetil", morning.first().label); assertEquals("½ Stück · 8mg", morning.first().dose)
        assertEquals(listOf("Metformin"), MedRoutine.doses(p, emptyMap(), 2).map { it.name })
        // eigene Zuordnung geht vor
        assertEquals(listOf("Gingobeta", "Metformin"), MedRoutine.doses(p, mapOf("Gingobeta" to setOf(2)), 2).map { it.name })
        assertEquals(mapOf("Gingobeta" to setOf(2, 0)), MedRoutine.overridesFromJson(MedRoutine.overridesToJson(mapOf("Gingobeta" to setOf(2, 0)))))
    }

    @Test fun openUntilTaken() {
        val day = LocalDate.of(2026, 12, 23); val times = MedRoutine.DEFAULT_TIMES
        val w = MedRoutine.window(day, times, 0)
        val doses = MedRoutine.doses(p, emptyMap(), 0)
        val at9 = MedRoutine.startMs(day, 9 to 5)
        val taken = MedRoutine.toMeds(doses.take(2), at9, 0)
        assertEquals(doses.size - 2, MedRoutine.open(doses, taken, w).size)
        assertTrue(MedRoutine.open(doses, MedRoutine.toMeds(doses, at9, 0), w).isEmpty())
        // Einnahme am Abend zählt nicht für morgens
        assertEquals(doses.size, MedRoutine.open(doses, MedRoutine.toMeds(doses, MedRoutine.startMs(day, 18 to 0), 2), w).size)
    }

    @Test fun usualMeals() {
        val z = ZoneId.systemDefault(); val today = LocalDate.of(2026, 12, 24)
        fun at(d: LocalDate, h: Int) = d.atStartOfDay(z).toInstant().toEpochMilli() + h * 3_600_000L
        val bf = listOf(Item("Brötchen", 270.0, 60.0, 2.0), Item("Marmelade", 250.0, 20.0, 0.0))
        val meals = (1..5).map { Meal(ts = at(today.minusDays(it.toLong()), 8), meal = "Frühstück", items = bf, tags = emptyList()) } +
            Meal(ts = at(today.minusDays(7), 12), meal = "Mittagessen", items = listOf(Item("Hefeklöße mit Vanillesoße", 220.0, 350.0, 5.0)), tags = emptyList())
        val s = Usual.suggestions(meals, "Frühstück", today)
        assertEquals(1, s.size); assertTrue(s[0].label.startsWith("Wie üblich (5×")) // gestern ist dasselbe → nicht doppelt
        val l = Usual.suggestions(meals, "Mittagessen", today)
        assertEquals("Wie letzten Donnerstag", l.single().label)
        val c = Usual.copy(l[0].meal)
        assertNotEquals(l[0].meal.id, c.id); assertEquals(l[0].meal.items, c.items)
    }
}
