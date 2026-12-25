package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.junit.Assert.*
import org.junit.Test

class BeliefTest {
    private val day = 86_400_000L
    private val t0 = java.time.LocalDate.now().minusDays(20).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun guessKinds() {
        assertEquals("sleep", Beliefs.guess("Zu wenig Schlaf bekommt mir nicht").kind)
        assertEquals("tag", Beliefs.guess("Nach 2 Schnaps wird der Darm nervös").kind)
        assertEquals("alkohol", Beliefs.guess("Nach 2 Schnaps wird der Darm nervös").key)
        val p = Beliefs.guess("Pflaumen machen ein mulmiges Gefühl")
        assertEquals("food", p.kind); assertEquals("Pflaumen", p.key)
    }

    @Test fun foodBeliefSupported() {
        val e = mutableListOf<Entry>()
        for (i in 0 until 10) {
            val ts = t0 + i * day; val plum = i % 2 == 0
            e += Meal(ts = ts, meal = "Mittagessen", items = listOf(Item(if (plum) "Pflaumen" else "Reis", 50.0, 150.0)), tags = emptyList())
            e += Stool(ts = ts + 5 * 3_600_000L, bristol = if (plum) 6 else 4, urgency = 3, pain = 0, bloating = 0, flags = emptyList())
        }
        val a = Analysis(e, emptyList(), Profile())
        val c = a.check(Belief("Pflaumen machen mir ein mulmiges Gefühl", "food", "Pflaumen"))!!
        assertEquals(5, c.events); assertEquals(2, c.level)
        assertNull(a.check(Belief("Morgen lange Fahrt, lieber keine Zwiebeln")))
    }

    @Test fun bodySymptomsAfterFood() {
        val e = mutableListOf<Entry>()
        for (i in 0 until 10) {
            val ts = t0 + i * day; val plum = i % 2 == 0
            e += Meal(ts = ts, meal = "Mittagessen", items = listOf(Item(if (plum) "Pflaumen" else "Reis", 50.0, 150.0)), tags = emptyList())
            e += Stool(ts = ts + 5 * 3_600_000L, bristol = 4, urgency = 3, pain = 0, bloating = 0, flags = emptyList())
            if (plum) e += Mood(ts = ts + 3_600_000L, stress = 3, mood = 5, sleepQ = null, flags = listOf("kreislauf"))
        }
        val a = Analysis(e, emptyList(), Profile())
        val c = a.check(Belief("Pflaumen machen mir ein mulmiges Gefühl", "food", "Pflaumen"))!!
        assertEquals(2, c.level); assertEquals(1.0, c.bodyWith!!.r!!, 0.0); assertEquals(0.0, c.bodyWithout!!.r!!, 0.0)
        assertTrue(c.verdict.contains("körperliche Beschwerden danach 100 %"))
        val b = a.mind.body.first { it.key == "kreislauf" }
        assertEquals(5, b.afterMeal)
    }
}
