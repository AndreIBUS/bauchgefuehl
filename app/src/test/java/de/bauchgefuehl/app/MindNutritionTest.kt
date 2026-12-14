package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import de.bauchgefuehl.app.logic.Mind
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class NutritionTest {
    @Test fun pastaBologneseMatchesTable() {
        assertEquals("Spaghetti Bolognese", Nutrition.match("Pasta mit Bolognese")?.name)
        assertNull(Nutrition.match("Zebra-Steak"))
    }

    @Test fun oldItemWithoutMacrosIsFlaggedAndFixable() {
        val old = Item("Pasta mit Bolognese", 221.0, 100.0, 5.0)
        val iss = Nutrition.check(old)!!
        assertTrue(iss.text, iss.text.contains("Kohlenhydrate und Eiweiß fehlen"))
        assertTrue(iss.text, iss.text.contains("150 kcal"))
        val fixed = Nutrition.apply(old, iss.fix!!)
        assertEquals("Pasta mit Bolognese", fixed.name); assertEquals(100.0, fixed.g, 0.0)
        assertEquals(150.0, fixed.kcal100, 0.0); assertNotNull(fixed.carb100)
        assertNull(Nutrition.check(fixed))
    }

    @Test fun inconsistentAndImpossibleValues() {
        assertTrue(Nutrition.check(Item("X", 500.0, 100.0, 1.0, 10.0, 2.0, 5.0))!!.text.contains("passen nicht"))
        assertTrue(Nutrition.check(Item("X", 300.0, 100.0, 60.0, 60.0, 2.0, 5.0))!!.text.contains("nicht möglich"))
        assertNull(Nutrition.check(Item("Cola", 42.0, 330.0, 0.0, 10.6, 10.6, 0.0)))
    }

    @Test fun builtInFoodsAreConsistent() {
        val bad = K.FOODS.mapNotNull { f -> Nutrition.check(f.item())?.let { "${f.name}: ${it.text}" } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
class MindTest {
    private fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** 30 Tage: an jedem zweiten Tag Stress und Sorge hoch, danach mehr Schmerz und Toilettengänge. */
    private fun data(): List<Entry> {
        val e = mutableListOf<Entry>()
        val today = LocalDate.now()
        for (i in 0 until 30) {
            val d = today.minusDays(29L - i); val hi = i % 2 == 0
            e += Mood(ts = at(d, 7), stress = if (hi) 8 else 3, mood = if (hi) 4 else 8, sleepQ = 6, flags = if (hi) listOf("arbeit") else emptyList(), anx = if (hi) 7 else 1)
            e += Stool(ts = at(d, 8), bristol = if (hi) 6 else 4, urgency = if (hi && i % 4 == 0) 8 else 3, pain = if (hi) 6 else 1, bloating = 2, flags = emptyList())
            if (hi) e += Stool(ts = at(d, 9), bristol = 4, urgency = 6, pain = 3, bloating = 2, flags = listOf("ohne"))
        }
        return e
    }

    @Test fun headToGutAndCorrelation() {
        val m = Analysis(data(), emptyList(), Profile()).mind
        val stress = m.headToGut.first { it.factor == "Stress" }
        assertTrue(stress.high.pain!! > stress.low.pain!!); assertTrue(stress.notable)
        assertTrue(stress.high.visits > stress.low.visits)
        val c = m.correlations.first { it.label == "Stress und Bauchschmerz" }
        assertTrue(c.r > 0.6); assertEquals("deutlicher Zusammenhang", c.words)
    }

    @Test fun worryCheckAndOccasions() {
        val m = Analysis(data(), emptyList(), Profile()).mind
        val w = m.worryCheck!!
        assertEquals(15, w.n); assertEquals(w.n, w.urgent + w.normal + w.emptyOnly + w.nothing)
        assertEquals(8, w.urgent)
        val o = m.occasions.single(); assertEquals("Arbeit/Pendeln", o.label); assertEquals(7.0, o.anx!!, 0.01)
        assertEquals("Morgens (5–10)", m.busiestSlot!!.label)
        assertTrue(m.weeks.size >= 4)
        assertTrue(Analysis(data(), emptyList(), Profile()).report().contains("Befinden und Sorgen (vertieft)"))
    }

    @Test fun trendDetectsImprovement() {
        val e = mutableListOf<Entry>(); val today = LocalDate.now()
        for (i in 0 until 40) { val d = today.minusDays(39L - i); val recent = i >= 26
            e += Mood(ts = at(d, 7), stress = 5, mood = 5, sleepQ = null, anx = if (recent) 2 else 7) }
        val t = Mind(Analysis(e, emptyList(), Profile())).trends.single { it.label == "Sorge wegen Toilette" }
        assertEquals("besser", t.verdict); assertEquals(2.0, t.now, 0.01)
    }

    @Test fun pearson() {
        assertEquals(1.0, Mind.pearson(listOf(1.0 to 2.0, 2.0 to 4.0, 3.0 to 6.0))!!, 1e-9)
        assertNull(Mind.pearson(listOf(1.0 to 2.0, 1.0 to 3.0)))
    }
}
