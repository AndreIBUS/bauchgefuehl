package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.FoodMap
import de.bauchgefuehl.app.data.K
import de.bauchgefuehl.app.data.Nutrition
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class FoodVisionTest {
    private val labels = File("src/main/assets/vision/food_labels.txt").readLines()

    @Test fun labelFileMatchesModelOutput() {
        assertEquals(2024, labels.size)
        assertEquals("__background__", labels[0])
    }

    @Test fun dishesAreConsistent() {
        val bad = FoodMap.DISHES.mapNotNull { f -> Nutrition.check(f.item())?.let { "${f.name}: ${it.text}" } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
        val names = (FoodMap.DISHES + K.FOODS).map { it.name }
        assertEquals("doppelte Namen", names.size, names.toSet().size)
        FoodMap.DISHES.flatMap { it.tags }.forEach { assertTrue(it, it in K.TAGS) }
    }

    @Test fun commonDishesMapToGerman() {
        val expect = mapOf<String, String?>(
            "Hot dog" to "Hotdog", "Lasagne" to "Lasagne", "Schnitzel" to "Schnitzel paniert", "Apple pie" to "Apfelkuchen",
            "Rice pudding" to "Milchreis", "Bread soup" to "Gemüsesuppe", "Spaghetti" to "Nudeln mit Tomatensoße",
            "Neapolitan pizza" to "Pizza Margherita", "Cheeseburger" to "Burger", "Veggie burger" to "Veggie-Burger",
            "Chicken curry" to "Curry mit Reis", "Fried rice" to "Gebratener Reis", "Crab cake" to "Fisch gebraten",
            "Spätzle" to "Käsespätzle", "Maultasche" to "Maultaschen", "Germknödel" to "Germknödel", "Knödel" to "Knödel",
            "Leberkäse" to "Leberkäse", "Bratwurst" to "Bratwurst", "Greek salad" to "Griechischer Salat", "Pancake" to "Pfannkuchen",
            "Cupcake" to "Muffin", "Sachertorte" to "Schokoladenkuchen", "Dal makhani" to "Linsensuppe", "Pizza bagel" to "Pizza Margherita",
            "Egg drop soup" to "Gemüsesuppe", "Chocolate chip cookie" to "Kekse", "Chocolate pudding" to "Pudding", "Pollock roe" to null, "Croquembouche" to null, "Chicken fried steak" to "Frittiertes Hähnchen", "Cheese fries" to "Pommes frites",
        )
        expect.forEach { (en, de) -> assertEquals(en, de, FoodMap.map(en)?.name) }
        expect.keys.forEach { assertTrue("$it fehlt im Modell", it in labels) }
    }

    @Test fun coverage() {
        val real = labels.drop(1)
        val mapped = real.count { FoodMap.map(it) != null }
        println("Offline-Erkennung: $mapped von ${real.size} Gerichten zugeordnet")
        File("build/unmapped.txt").writeText(real.filter { FoodMap.map(it) == null }.joinToString("\n"))
        assertTrue("nur $mapped zugeordnet", mapped > real.size / 4)
    }

    @Test fun suggestMergesAndKeepsUnknown() {
        val s = FoodMap.suggest(listOf("Hot dog" to 0.6f, "Corn dog" to 0.2f, "Kondowole" to 0.1f, "__background__" to 0.05f, "Sausage" to 0.05f))
        assertEquals("Hotdog", s[0].name)
        assertEquals(0.8f, s[0].conf, 0.001f)
        assertEquals(listOf("Hot dog", "Corn dog"), s[0].labels)
        assertEquals("Kondowole", s[1].name); assertNull(s[1].food)
        assertEquals("Bratwurst", s[2].name)
        assertTrue(FoodMap.suggest(emptyList()).isEmpty())
    }

    @Test fun plateCrops() {
        // Ausschnitte eines Tellers mit Brathering und Bratkartoffeln (Treffer des Modells auf einem echten Foto)
        val crops = listOf(
            listOf("Tafelspitz" to 0.23f, "Schnitzel" to 0.11f, "Escalope" to 0.1f),
            listOf("Potato salad" to 0.15f, "Ragout" to 0.05f), listOf("Ragout" to 0.2f, "Potato salad" to 0.08f),
            listOf("Schnitzel" to 0.13f, "Ragout" to 0.1f, "Mashed potato" to 0.07f), listOf("Potato wedges" to 0.18f, "Bratwurst" to 0.1f, "Home fries" to 0.09f),
            listOf("Tafelspitz" to 0.15f, "Schnitzel" to 0.09f), listOf("Cronut" to 0.19f), listOf("Fried fish" to 0.22f, "Churrasco" to 0.05f),
            listOf("Tafelspitz" to 0.05f, "Fried fish" to 0.05f), listOf("Raclette" to 0.08f, "Potato salad" to 0.07f, "Baked potato" to 0.07f),
            listOf("Raclette" to 0.08f), listOf("Veal" to 0.11f, "Churrasco" to 0.1f), listOf("Fried fish" to 0.48f, "Tafelspitz" to 0.13f))
        val s = FoodMap.suggestCrops(crops).map { it.name }
        assertTrue(s.toString(), s.take(2).toSet().containsAll(listOf("Fisch gebraten")))
        assertTrue(s.toString(), s.take(3).any { it.contains("kartoffel", true) })
        assertEquals(1, s.count { it.contains("kartoffel", true) })
    }
}
