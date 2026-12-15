package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Portions
import org.junit.Assert.*
import org.junit.Test

class PortionsTest {
    private fun first(n: String) = Portions.of(n).firstOrNull()?.let { "${it.one} ${it.g.toInt()}" }

    @Test fun typicalFoods() {
        val expect = mapOf(
            "Vollkornbrot" to "Scheibe 50", "Toastbrot" to "Scheibe 25", "Weizenbrötchen" to "Stück 60", "Honig" to "TL 7",
            "Butter" to "dünn für 1 Scheibe 7", "Ei" to "Ei (M) 55", "Banane (reif)" to "Banane 120", "Apfel" to "Apfel 150",
            "Apfelsaft" to "Glas 200", "Eistee Pfirsich" to "Dose 330", "Eis" to "Kugel 60", "Reis gekocht" to "Beilage 150",
            "Kartoffelsalat" to "Beilage 150", "Butterkäse" to "Scheibe 20", "Käsespätzle" to "Beilage 150", "Gouda" to "Scheibe 20",
            "Weintrauben" to "Handvoll 80", "Milch 1,5 %" to "Schuss (Kaffee) 10", "Bier" to "Flasche 500", "Kaffee" to "Tasse 200",
            "Pfefferminztee" to "Tasse 200", "Pizza Margherita" to "Stück (⅛) 45", "Erdnussbutter" to "TL 7", "Zartbitterschokolade" to "Rippe 5",
            "Rührei" to "aus 1 Ei 60", "Weizenbrötchen" to "Stück 60",
        )
        expect.forEach { (n, e) -> assertEquals(n, e, first(n)) }
        assertTrue(Portions.of("Quinoa-Bowl XYZ").isNotEmpty())
        assertNull(first("Xylit"))
        assertNull(first("Fischstäbchen mit Kartoffelpüree"))
        assertEquals("Beilage 200", first("Kartoffelpüree"))
    }

    @Test fun labelsAndMatching() {
        assertEquals("2 Scheiben", Portions.describe("Vollkornbrot", 100.0))
        assertEquals("½ Scheibe", Portions.describe("Vollkornbrot", 25.0))
        assertEquals("1½ Scheiben", Portions.describe("Vollkornbrot", 75.0))
        assertEquals("1 TL", Portions.describe("Honig", 7.0))
        assertEquals("3 Eier (M)", Portions.describe("Ei", 165.0))
        assertNull(Portions.describe("Vollkornbrot", 73.0))
    }

    @Test fun coverageOfBuiltInFoods() {
        val missing = K.FOODS.filter { Portions.of(it.name).isEmpty() }.map { it.name }
        println("Ohne übliche Menge: $missing")
        assertTrue(missing.toString(), missing.size < K.FOODS.size / 4)
    }
}
