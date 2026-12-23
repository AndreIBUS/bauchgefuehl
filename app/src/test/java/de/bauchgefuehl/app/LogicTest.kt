package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicTest {
    private val H = 3_600_000L

    @Test fun codecRoundTrip() {
        val m = Meal(ts = 1000, meal = "Mittagessen", items = listOf(Item("Pizza", 250.0, 300.0, 10.0)), tags = listOf("weizen"), fatManual = null)
        val back = Codec.parse(Codec.toJson(m)) as Meal
        assertEquals(m, back)
        assertEquals(30.0, back.fat!!, 0.01)
        val med = Med(ts = 5, name = "Pangrol 40000", dose = "2 × 40.000", kind = "zur Mahlzeit", mealId = "x", units = 80000, recUnits = 120000)
        assertEquals(med, Codec.parse(Codec.toJson(med)))
        val p = Profile(sex = "w", born = 1980, mealMeds = listOf(MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)), dx = listOf("rds"))
        assertEquals(p, Codec.parseProfile(Codec.profileJson(p)))
    }

    @Test fun importsWebPrototypeFormat() {
        // Format des Web-Prototyps: Mahlzeiten ohne Fettangaben, Befinden mit sleepQ
        val web = JSONObject("""{"id":"a1","type":"meal","ts":1700000000000,"meal":"Frühstück","items":[{"name":"Haferflocken","kcal100":370,"g":50}],"kcal":185,"tags":["kaffee"],"ean":"","note":""}""")
        val m = Codec.parse(web) as Meal
        assertEquals("Haferflocken", m.items[0].name); assertNull(m.fat)
        val mood = Codec.parse(JSONObject("""{"id":"b","type":"mood","ts":1,"stress":7,"mood":4,"sleepQ":5,"sleepH":null,"steps":null,"hr":null,"weight":null,"flags":["periode"],"note":""}""")) as Mood
        assertEquals(7, mood.stress); assertEquals(5, mood.sleepQ); assertEquals(listOf("periode"), mood.flags)
        val prof = Codec.parseProfile(JSONObject("""{"id":"profile","type":"profile","sex":"m","born":1975,"height":null,"sub":"D","since":2019,"dx":["rds"],"dxo":"","done":[],"fam":[],"sym":[],"meds":"Pantoprazol","intol":""}"""))
        assertEquals(1975, prof.born); assertTrue(prof.mealMeds.isEmpty())
    }

    @Test fun enzymeDose() {
        val p = MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)
        assertEquals(0, p.piecesFor(0.5))
        assertEquals(1, p.piecesFor(5.0))    // 10.000 E -> mind. 1
        assertEquals(1, p.piecesFor(20.0))   // 40.000 E = 1
        assertEquals(1, p.piecesFor(24.0))   // 1,2 Kapseln -> 1
        assertEquals(2, p.piecesFor(30.0))   // 1,5 -> 2
        assertEquals(3, p.piecesFor(55.0))   // 2,75 -> 3
    }

    @Test fun findsOnionTriggerAndFlags() {
        val e = mutableListOf<Entry>()
        val day0 = 1_700_000_000_000L
        for (d in 0 until 20) {
            val base = day0 + d * 72 * H
            val onion = d % 2 == 0
            e += Meal(ts = base + 12 * H, meal = "Mittagessen", items = listOf(Item("x", 100.0, 300.0, 5.0)), tags = if (onion) listOf("fruktan") else emptyList())
            e += Stool(ts = base + 30 * H, bristol = if (onion) 6 else 4, urgency = 3, pain = 1, bloating = 2, flags = if (d == 3) listOf("blut") else emptyList())
        }
        val a = Analysis(e, emptyList(), Profile(born = 1960, sex = "w"))
        assertEquals("fruktan", a.topTrigger?.tag)
        val flags = a.redFlags()
        assertTrue(flags.first().second.startsWith("Blut im Stuhl"))
        assertTrue(flags.any { it.second.contains("Darmkrebs-Vorsorge") })
        assertTrue(a.csv().lines().size > 40)
        assertTrue(a.report().contains("Zwiebel/Knoblauch"))
    }

    @Test fun enzymeStats() {
        val p = Profile(mealMeds = listOf(MealMed("enzym", "Pangrol 40000", "fett", 40000, 2000.0)))
        val m1 = Meal(ts = 0, meal = "Mittag", items = listOf(Item("Pizza", 250.0, 400.0, 10.0)), tags = emptyList())
        val m2 = Meal(ts = 30 * H, meal = "Mittag", items = listOf(Item("Pizza", 250.0, 400.0, 10.0)), tags = emptyList())
        val e = listOf(m1, m2,
            Med(ts = 0, name = "Pangrol", dose = "", kind = "", mealId = m1.id, units = 40000, recUnits = 80000),
            Med(ts = 30 * H, name = "Pangrol", dose = "", kind = "", mealId = m2.id, units = 80000, recUnits = 80000),
            Stool(ts = 4 * H, bristol = 6, urgency = 5, pain = 3, bloating = 4, flags = listOf("fettig")),
            Stool(ts = 34 * H, bristol = 4, urgency = 2, pain = 0, bloating = 1, flags = emptyList()))
        val s = Analysis(e, emptyList(), p).enzyme!!
        assertEquals(2, s.fatMeals); assertEquals(1, s.under); assertEquals(1.0, s.badUnder.r!!, 0.0); assertEquals(0.0, s.badOk.r!!, 0.0)
        assertEquals(1, s.fattyUnder)
    }

    @Test fun ingredientTags() {
        assertTrue("fruktan" in K.tagsFromText("Tomaten, Zwiebeln, Knoblauchpulver"))
        assertTrue("laktose" in K.tagsFromText("Magermilchpulver, Zucker"))
        assertFalse("gos" in K.tagsFromText("Emulgator: Sojalecithin"))
        assertEquals(105, K.FOODS.size); assertTrue(K.FOODS.first { it.name == "Butter" }.fat100 > 80)
    }
}
