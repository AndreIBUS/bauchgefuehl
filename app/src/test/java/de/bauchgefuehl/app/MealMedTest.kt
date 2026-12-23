package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MealMedTest {
    private val H = 3_600_000L
    private val pangrol = MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)
    private val lactase = MealMed("l", "Laktase", "laktose", gPerPiece = 12.0, form = "Tablette")

    @Test fun oldProfileIsMigrated() {
        val p = Codec.parseProfile(JSONObject("""{"enzName":"Pangrol 40000","enzUnits":40000,"enzPerG":2000}"""))
        assertEquals(listOf(pangrol), p.mealMeds)
        // neu gespeichert: Liste plus Enzym-Felder für ältere Versionen
        val j = Codec.profileJson(p)
        assertEquals("Pangrol 40000", j.getString("enzName")); assertEquals(2000, j.getInt("enzPerG"))
        assertEquals(p.mealMeds, Codec.parseProfile(j).mealMeds)
        // gelöscht bleibt gelöscht
        assertTrue(Codec.parseProfile(Codec.profileJson(p.copy(mealMeds = emptyList()))).mealMeds.isEmpty())
    }

    @Test fun lactoseFromDairyOnly() {
        val milk = Item("Milch 1,5 %", 47.0, 250.0, 1.5, 4.8, 4.8, 3.4)
        val bread = Item("Dinkelbrot", 240.0, 50.0, 1.5, 44.0, 3.0, 8.5)
        assertEquals(12.0, MealMeds.amount("laktose", listOf(milk, bread))!!, 0.01)
        assertEquals(1, lactase.piecesFor(12.0)); assertEquals(2, lactase.piecesFor(20.0)); assertEquals(0, lactase.piecesFor(0.5))
        assertEquals(0.0, MealMeds.amount("laktose", listOf(Item("Laktosefreie Milch", 47.0, 250.0, 1.5, 4.8, 4.8, 3.4)))!!, 0.01)
        assertEquals(100.0, MealMeds.amount("gos", listOf(Item("Kichererbsen", 120.0, 100.0, 2.0)))!!, 0.01)
    }

    @Test fun insulinAndPlainAreNotDosed() {
        val ins = MealMed(name = "Insulin", basis = "kh", gPerPiece = 10.0, form = "Einheit")
        assertFalse(ins.recommends); assertNull(ins.piecesFor(60.0))
        assertFalse(MealMed(name = "Simeticon", basis = "keine").recommends)
        assertFalse(Profile(mealMeds = listOf(ins)).dosedMeds.any())
    }

    @Test fun oldEntriesCountAndStatsPerMed() {
        val m1 = Meal(ts = 0, meal = "Frühstück", items = listOf(Item("Milch 1,5 %", 47.0, 250.0, 1.5, 4.8, 4.8, 3.4)), tags = emptyList())
        val m2 = Meal(ts = 30 * H, meal = "Frühstück", items = listOf(Item("Milch 1,5 %", 47.0, 250.0, 1.5, 4.8, 4.8, 3.4)), tags = emptyList())
        val old = Med(ts = 0, name = "Pangrol", dose = "", kind = "", mealId = m1.id, units = 80000, recUnits = 40000)
        assertTrue(pangrol.matches(old)); assertEquals(2, pangrol.taken(old)); assertFalse(lactase.matches(old))
        val e = listOf(m1, m2, old, Med(ts = 30 * H, name = "Laktase", dose = "", kind = "", mealId = m2.id, medId = "l", count = 1, recCount = 1))
        val a = Analysis(e, emptyList(), Profile(mealMeds = listOf(pangrol, lactase)))
        val l = a.mealMedStats.first { it.first.id == "l" }.second
        assertEquals(2, l.fatMeals); assertEquals(1, l.logged)
        assertTrue(a.report().contains("Laktase"))
    }
}
