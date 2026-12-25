package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import org.junit.Assert.*
import org.junit.Test

class ProduceTest {
    private fun first(q: String) = FoodSearch.rank(q, FoodSearch.LOCAL, { it.name }, { Produce.aliases(it.name) }).firstOrNull()?.name

    @Test fun findsByNameAndAlias() {
        assertEquals("Litschi", first("Litschi"))
        assertEquals("Litschi", first("Lychee"))
        assertEquals("Physalis", first("physalis pur"))
        assertEquals("Physalis", first("Kapstachelbeere"))
        assertEquals("Mandarine", first("Clementine"))
        assertEquals("Banane (grün/unreif)", first("grüne Banane"))
        assertEquals("Heidelbeeren", first("Blaubeeren"))
    }

    @Test fun piecesAndNutrition() {
        assertEquals("3 Litschis", Portions.describe("Litschi", 30.0))
        val f = K.FOODS.first { it.name == "Physalis" }
        assertEquals(53.0, f.kcal100, 0.1); assertNotNull(f.carb100)
        assertEquals(K.FOODS.size, K.FOODS.map { it.name.lowercase() }.distinct().size)
    }

    @Test fun fodmapNoFalseHits() {
        assertNull(Fodmap.levelOf(Item("Granatapfel", 74.0, 50.0)))
        assertEquals(Fodmap.Level.UNKNOWN, Fodmap.levelOf(Item("Litschi", 66.0, 100.0)))
        assertNull(Fodmap.levelOf(Item("Honigmelone", 54.0, 200.0)))
        assertTrue(Fodmap.of(Item("Süßkartoffel", 86.0, 200.0)).any { it.group == Fodmap.Group.POLYOLE })
        assertEquals("FODMAP-arm", Fodmap.hint("Sojasprossen"))
        assertEquals(Fodmap.Level.GREEN, Fodmap.levelOf(Item("Banane (grün/unreif)", 90.0, 100.0)))
        assertEquals(Fodmap.Level.RED, Fodmap.levelOf(Item("Banane (braun gepunktet)", 93.0, 120.0)))
        assertEquals("1 Banane", Portions.describe("Banane (braun gepunktet)", 120.0))
    }
}
