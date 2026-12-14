package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class OutingTest {
    private fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun emptyAttemptsAreNotStools() {
        val d = LocalDate.now()
        val e = listOf(Stool(ts = at(d, 8), bristol = 4, urgency = 3, pain = 0, bloating = 0, flags = emptyList()),
            Stool(ts = at(d, 9), bristol = 7, urgency = 8, pain = 6, bloating = 0, flags = listOf("ohne")))
        val a = Analysis(e, emptyList(), Profile())
        assertEquals(1, a.stools.size); assertEquals(1, a.attempts.size)
        assertFalse(e[1] .let { (it as Stool).bad })
        assertEquals(0.0, a.badShare!!, 0.001)
    }

    @Test fun moreToiletVisitsWhenSomethingIsAhead() {
        val e = mutableListOf<Entry>()
        val start = LocalDate.now().minusDays(10)
        for (i in 0 until 10) {
            val d = start.plusDays(i.toLong()); val out = i % 2 == 0
            e += Mood(ts = at(d, 7), stress = 5, mood = 5, sleepQ = null, flags = if (out) listOf("termin") else emptyList(), anx = if (out) 8 else 1)
            e += Stool(ts = at(d, 8), bristol = 4, urgency = 3, pain = 0, bloating = 0, flags = emptyList())
            if (out) { e += Stool(ts = at(d, 9), bristol = 4, urgency = 7, pain = 0, bloating = 0, flags = listOf("ohne"))
                       e += Stool(ts = at(d, 9) + 1_800_000, bristol = 6, urgency = 8, pain = 2, bloating = 0, flags = emptyList()) }
        }
        val o = Analysis(e, emptyList(), Profile()).outing!!
        assertEquals(5, o.outDays); assertEquals(5, o.homeDays)
        assertEquals(3.0, o.visitsOut, 0.01); assertEquals(1.0, o.visitsHome, 0.01)
        assertEquals(1.0, o.emptyOut, 0.01)
        assertTrue(o.visits3hAnx!! > o.visits3hCalm!!)
    }

    @Test fun anxRoundTrip() {
        val m = Mood(ts = 1L, stress = 3, mood = 6, sleepQ = null, flags = listOf("arbeit"), anx = 7)
        val back = Codec.parse(Codec.toJson(m)) as Mood
        assertEquals(7, back.anx); assertEquals(listOf("arbeit"), back.flags)
    }
}

class IntakeTest {
    @Test fun sumsCaffeineAlcoholSweetener() {
        val meals = listOf(
            Meal(ts = 1, meal = "Frühstück", items = listOf(Item("Espresso", 2.0, 30.0, 0.2), Item("Brötchen", 270.0, 60.0, 2.0)), tags = emptyList()),
            Meal(ts = 2, meal = "Getränk", items = listOf(Item("Cola Zero", 0.0, 330.0, 0.0)), tags = listOf("suessstoff")),
            Meal(ts = 3, meal = "Abendessen", items = listOf(Item("Pils", 43.0, 500.0, 0.0), Item("Rotwein", 80.0, 200.0, 0.0), Item("Alkoholfreies Bier", 25.0, 330.0, 0.0)), tags = emptyList()),
        )
        val d = de.bauchgefuehl.app.logic.Intake.day(meals)
        assertEquals(63.0 + 33.0, d.caffeineMg, 0.5)            // Espresso 30 ml + Cola 330 ml
        assertEquals(500 * 0.05 * 0.789 + 200 * 0.115 * 0.789, d.alcoholG, 0.1)
        assertEquals(2, d.alcoholBy.size)
        assertEquals(listOf("Cola Zero"), d.sweetener)
        assertEquals(330.0, d.drinksMl, 0.01)
    }
}

class IntakeFalsePositiveTest {
    @Test fun ignoresLookalikes() {
        val I = de.bauchgefuehl.app.logic.Intake
        for (n in listOf("Schweinebraten", "Vollkornbrötchen", "Tomate", "Käseplatte", "Weintrauben", "Weizenbrötchen", "Bockwurst", "Rumpsteak", "Spritzgebäck", "Ingwertee"))
            assertTrue(n, I.alcohol(Item(n, 100.0, 100.0))?.second?.let { it == 0.0 } ?: true)
        for (n in listOf("Tomate", "Käseplatte", "Pfefferminztee", "Kaffee entkoffeiniert"))
            assertEquals(n, 0.0, I.caffeine(Item(n, 0.0, 200.0)), 0.001)
        assertEquals(38.0 * 4 * 0.789 / 10, I.alcohol(Item("Weinbrand", 0.0, 4.0))!!.second * 10, 0.1)
    }
}

class PznTest {
    @Test fun checksumAndScans() {
        // Prüfziffer = Summe(Ziffer × Stelle 1..7) mod 11
        val sum = { s: String -> (0..6).sumOf { (s[it] - '0') * (it + 1) } % 11 }
        val base = "0487780"; val p = base + sum(base)
        assertTrue(de.bauchgefuehl.app.data.Pzn.valid(p))
        assertTrue(!de.bauchgefuehl.app.data.Pzn.valid(base + ((sum(base) + 1) % 10)))
        val pzn = de.bauchgefuehl.app.data.Pzn
        assertEquals(p, pzn.fromScan("-$p"))                              // Code 39
        assertEquals(p, pzn.fromScan("[)>\u001e06\u001d9N11${p}42\u001d1T12345\u001e\u0004")) // securPharm PPN
        assertEquals(p, pzn.fromScan("0104150${p}7\u001d17271231"))       // GS1 NTIN
        assertEquals(p, pzn.fromScan("4150${p}3"))                         // EAN-13
        assertEquals(p, pzn.normalize("PZN-$p"))
        assertEquals(null, pzn.fromScan("4006381333931"))                  // normales Lebensmittel
    }
}

class WaterTest {
    @Test fun glassesAddAndRemove() {
        val d = java.time.LocalDate.of(2026, 12, 14)
        val a = de.bauchgefuehl.app.data.Water.changed(null, d, 250.0)!!
        assertEquals("water-2026-12-14", a.id); assertEquals("Getränk", a.meal); assertEquals(250.0, a.items.single().g, 0.01)
        val b = de.bauchgefuehl.app.data.Water.changed(a, d, 250.0)!!
        assertEquals(500.0, b.items.single().g, 0.01); assertEquals(a.ts, b.ts)
        assertEquals(null, de.bauchgefuehl.app.data.Water.changed(a, d, -250.0))
        assertEquals(0.0, b.kcal, 0.01); assertEquals(0.0, b.fat!!, 0.01)
        assertEquals(500.0, de.bauchgefuehl.app.logic.Intake.day(listOf(b)).drinksMl, 0.01)
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class DishMacroTest {
    @Test fun dishCombinesPer100() {
        val d = de.bauchgefuehl.app.data.Dish(name = "Fischstäbchen mit Püree", items = listOf(
            Item("Fischstäbchen", 200.0, 150.0, 10.0, 18.0, 1.0, 12.0),
            Item("Kartoffelpüree", 80.0, 250.0, 3.0, 12.0, 1.0, 2.0)))
        val it = d.asItem()
        assertEquals(400.0, it.g, 0.01)
        assertEquals(500.0, it.kcal, 0.01)                // 300 + 200
        assertEquals(22.5, it.fat!!, 0.01)               // 15 + 7.5
        assertEquals(57.0, it.carb!!, 0.01)              // 27 + 30
        assertEquals(23.0, it.protein!!, 0.01)           // 18 + 5
        val j = de.bauchgefuehl.app.data.Codec.dishJson(d)
        val back = de.bauchgefuehl.app.data.Codec.parseDish(org.json.JSONObject(j.toString()))!!
        assertEquals(d.items, back.items); assertEquals(d.name, back.name)
    }

    @Test fun mealJsonKeepsMacrosAndOldBackupsStillLoad() {
        val m = Meal(ts = 1L, meal = "Frühstück", items = listOf(Item("Toast", 265.0, 60.0, 4.0, 48.0, 5.0, 8.0)), tags = emptyList())
        val back = de.bauchgefuehl.app.data.Codec.parse(org.json.JSONObject(de.bauchgefuehl.app.data.Codec.toJson(m).toString())) as Meal
        assertEquals(m.items, back.items)
        assertEquals(28.8, back.macros.carb!!, 0.01)
        val old = de.bauchgefuehl.app.data.Codec.parse(org.json.JSONObject("""{"id":"a","type":"meal","ts":1,"meal":"Snack","items":[{"name":"Apfel","kcal100":52,"g":150,"fat100":null}],"tags":[]}""")) as Meal
        assertEquals(null, old.macros.carb); assertEquals(78.0, old.kcal, 0.01)
    }

    @Test fun searchRanksAllWordsFirst() {
        fun p(n: String, b: String, s: String = "") = de.bauchgefuehl.app.data.OpenFoodFacts.Product("1", n, b, 40.0, 330.0, 0.0, "", emptyList(), store = s)
        val r = de.bauchgefuehl.app.data.OpenFoodFacts.rank("cola lidl", listOf(p("Cola", "Coca-Cola"), p("Cola", "Freeway", "Lidl"), p("Cola", "Freeway", "Lidl")))
        assertEquals("Freeway", r.first().brand); assertEquals(2, r.size)
    }

    @Test fun labelReadsMacros() {
        val l = de.bauchgefuehl.app.data.LabelReader.parse("Nährwerte pro 100 g Energie 1550 kJ / 370 kcal Fett 7,0 g davon gesättigte Fettsäuren 1,3 g Kohlenhydrate 59 g davon Zucker 1,2 g Eiweiß 13,5 g Salz 0,01 g")
        assertEquals(370.0, l.kcal100!!, 0.01); assertEquals(7.0, l.fat100!!, 0.01)
        assertEquals(59.0, l.carb100!!, 0.01); assertEquals(1.2, l.sugar100!!, 0.01); assertEquals(13.5, l.protein100!!, 0.01)
    }

    @Test fun foodsHaveMacros() {
        assertTrue(de.bauchgefuehl.app.data.K.FOODS.all { it.carb100 != null && it.protein100 != null })
        assertTrue("kalt" in de.bauchgefuehl.app.data.K.TAGS && "eis" in de.bauchgefuehl.app.data.K.TAGS)
    }
}

class SweetenerTest {
    @Test fun findsTypesAndENumbers() {
        val k = de.bauchgefuehl.app.data.K
        val freeway = "Wasser, Kohlensäure, Farbstoff Zuckerkulör, Säuerungsmittel Phosphorsäure, Süßungsmittel (Natriumcyclamat, Acesulfam K, Aspartam), Aroma, Koffein"
        assertEquals(listOf("Acesulfam K", "Aspartam", "Cyclamat"), k.sweetenersIn(freeway).sorted())
        assertTrue("suessstoff" in k.tagsFromText(freeway))
        assertEquals(setOf("Saccharin", "Sucralose", "Sorbit"), k.sweetenersIn("Süßungsmittel: E 955, E954; Feuchthaltemittel E420").toSet())
        assertTrue(k.sweetenersIn("Energie 950 kJ, Fett 3 g").isEmpty())
        val i = Item("Cola Zero", 0.0, 330.0, 0.0, sweet = listOf("Aspartam", "Acesulfam K"))
        assertEquals(listOf("Cola Zero (Aspartam, Acesulfam K)"), de.bauchgefuehl.app.logic.Intake.day(listOf(Meal(ts = 1L, meal = "Getränk", items = listOf(i), tags = emptyList()))).sweetener)
    }
}
