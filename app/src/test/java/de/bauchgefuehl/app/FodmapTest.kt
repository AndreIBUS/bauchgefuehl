package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.Fodmap
import de.bauchgefuehl.app.data.Fodmap.Group
import de.bauchgefuehl.app.data.Fodmap.Level
import de.bauchgefuehl.app.data.Item
import org.junit.Assert.*
import org.junit.Test

class FodmapTest {
    private fun i(n: String, g: Double, sweet: List<String> = emptyList()) = Item(n, 100.0, g, 1.0, sweet = sweet)
    private fun lv(n: String, g: Double) = Fodmap.levelOf(i(n, g))

    @Test fun amountsDecide() {
        assertEquals(Level.GREEN, lv("Toastbrot", 25.0))     // eine Scheibe
        assertEquals(Level.YELLOW, lv("Toastbrot", 40.0))
        assertEquals(Level.RED, lv("Weizenbrötchen", 60.0))
        assertEquals(Level.YELLOW, lv("Zwiebel", 5.0))        // schon wenig zählt
        assertEquals(Level.RED, lv("Knoblauch", 5.0))
        assertEquals(Level.GREEN, lv("Milch 3,5 %", 20.0))
        assertEquals(Level.RED, lv("Milch 3,5 %", 200.0))
        assertEquals(Level.GREEN, lv("Banane", 30.0))
    }

    @Test fun lowAndUnrelatedFoods() {
        assertNull(lv("Schweinefleisch", 150.0))               // „eis“ in Fleisch ist kein Eis
        assertNull(lv("Laktosefreie Milch", 250.0))
        assertNull(lv("Reis gekocht", 200.0))
        assertNull(lv("Gouda", 60.0))
        assertNull(lv("Hafermilch Barista", 200.0).takeIf { it == Level.RED })
        assertEquals("FODMAP-arm", Fodmap.hint("Kartoffeln gekocht"))
    }

    @Test fun sideIngredientsAreUnknownAmounts() {
        val p = Fodmap.of(i("Bratkartoffeln mit Zwiebeln", 250.0))
        assertEquals(listOf(Group.FRUKTAN), p.map { it.group })
        assertEquals(Level.UNKNOWN, p.first().level)
        assertEquals(Level.UNKNOWN, Fodmap.levelOf(i("Kaugummi", 3.0, sweet = listOf("Sorbit"))))
    }

    @Test fun smallAmountsStackInAMeal() {
        // jede für sich grün, zusammen über der Schwelle
        val meal = listOf(i("Toastbrot", 25.0), i("Banane", 35.0), i("Haferflocken", 50.0))
        val fr = Fodmap.meal(meal).first { it.group == Group.FRUKTAN }
        assertTrue(meal.all { Fodmap.levelOf(it) == Level.GREEN })
        assertEquals(Level.RED, fr.level)
        assertEquals(3, fr.sources.size)
        assertEquals(Level.GREEN, Fodmap.meal(listOf(i("Toastbrot", 25.0))).first().level)
    }

    @Test fun hints() {
        assertEquals("FODMAP: bis 25 g wenig · ab 50 g viel (Fruktane)", Fodmap.hint("Vollkornbrot"))
        assertEquals("FODMAP: schon wenig zählt, ab 10 g viel (Fruktane)", Fodmap.hint("Zwiebel"))
    }
}
