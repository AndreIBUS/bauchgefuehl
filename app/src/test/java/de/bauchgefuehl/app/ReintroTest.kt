package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.data.Reintro.Challenge
import de.bauchgefuehl.app.data.Reintro.Today
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class ReintroTest {
    private val d0 = LocalDate.of(2026, 12, 1)
    private fun day(i: Int) = d0.plusDays(i.toLong())
    private val c0 = Challenge(test = "laktose", start = d0.toEpochDay())

    @Test fun scheduleThreeDosesThenPause() {
        assertEquals(Today.Dose(0, "½ Glas Milch (60 ml)"), Reintro.today(c0, day(0)))
        assertEquals(Today.Dose(2, "1 großes Glas Milch (250 ml)"), Reintro.today(c0, day(2)))
        assertEquals(Today.Pause(1), Reintro.today(c0, day(3)))
        assertEquals(Today.Pause(3), Reintro.today(c0, day(5)))
        assertEquals(Today.Done, Reintro.today(c0, day(6)))
        assertNotNull(Reintro.running(listOf(c0), day(5))); assertNull(Reintro.running(listOf(c0), day(6)))
    }

    @Test fun strongSymptomsStopAndStartPause() {
        val c = Reintro.rate(Reintro.rate(c0, 0, Reintro.GOOD), 1, Reintro.STRONG)
        assertEquals(1, c.lastDose)
        assertEquals(Today.Pause(1), Reintro.today(c, day(2)))
        assertEquals(Today.Done, Reintro.today(c, day(5)))
        assertEquals("Verträglich bis ½ Glas Milch (60 ml); 1 Glas Milch (125 ml) war zu viel", Reintro.result(c))
        assertEquals(Fodmap.Level.YELLOW, Reintro.resultLevel(c))
    }

    @Test fun rateAfterTakingOrNextDay() {
        assertNull(Reintro.toRate(c0, day(0)))                        // noch nicht gegessen
        val t = Reintro.taken(c0, 0, "m1")
        assertEquals(0, Reintro.toRate(t, day(0)))
        assertEquals(0, Reintro.toRate(c0, day(1)))                    // gestern vergessen
        assertNull(Reintro.toRate(Reintro.rate(t, 0, Reintro.GOOD), day(0)))
    }

    @Test fun resultTexts() {
        fun r(vararg v: Int?) = Reintro.result(c0.copy(ratings = v.toList()))
        assertEquals("Gut verträglich, auch 1 großes Glas Milch (250 ml)", r(0, 0, 0))
        assertTrue(r(2, null, null).startsWith("Schon die kleine Menge"))
        assertEquals("Gut bis 1 Glas Milch (125 ml), leichte Beschwerden ab 1 großes Glas Milch (250 ml)", r(0, 0, 1))
        assertEquals("Gut verträglich bis 1 Glas Milch (125 ml) (größere Menge nicht getestet)", r(0, 0, null))
        assertEquals(Fodmap.Level.GREEN, Reintro.resultLevel(c0.copy(ratings = listOf(0, 0, 0))))
    }

    @Test fun testFoodsHaveItemsAndRoundTrip() {
        Reintro.TESTS.forEach { t -> val i = t.item(t.doses[1]); assertEquals(t.doses[1], i.g, 0.01); assertTrue(i.kcal100 > 0) }
        val c = Reintro.taken(Reintro.rate(c0, 0, Reintro.MILD), 0, "m1")
        val back = Codec.parseProfile(Codec.profileJson(Profile(reintro = listOf(c))))
        assertEquals(listOf(c), back.reintro)
    }

    @Test fun otherFodmapsAreConflicts() {
        val c = Reintro.taken(c0, 0, "test")
        val meals = listOf(Meal("test", 1L, "Snack", listOf(Item("Milch 1,5 %", 47.0, 60.0, 1.5)), listOf("laktose")),
            Meal("x", 2L, "Mittag", listOf(Item("Knoblauch", 150.0, 6.0, 0.5)), emptyList()))
        val cf = Reintro.conflicts(c, meals, day(0))
        assertEquals(1, cf.size); assertTrue(cf.first().startsWith("Fruktane"))
    }
}
