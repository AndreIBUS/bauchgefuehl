package de.bauchgefuehl.app

import de.bauchgefuehl.app.ai.OtherAi
import de.bauchgefuehl.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchNudgeTest {
    @Test fun tokensDropFillWords() {
        assertEquals(listOf("bratkartoffeln", "speck", "zwiebel"), FoodSearch.tokens("Bratkartoffeln mit Speck und Zwiebel"))
        assertEquals(listOf("joghurt"), FoodSearch.tokens("Joghurt ohne Zucker"))
        assertEquals(listOf("Bratkartoffeln", "Speck", "Zwiebel"), FoodSearch.contentWords("Bratkartoffeln mit Speck und Zwiebel"))
    }

    @Test fun typosAreTolerated() {
        assertTrue(FoodSearch.wordScore("kartofeln", "kartoffeln") > 0)
        assertTrue(FoodSearch.wordScore("kartoffel", "bratkartoffeln") >= 2)
        assertTrue(FoodSearch.wordScore("bratkartofeln", "bratkartoffeln") > 0)
        assertEquals(0, FoodSearch.wordScore("reis", "eis"))
        assertEquals(0, FoodSearch.wordScore("speck", "spinat"))
        assertEquals(1, FoodSearch.distance("zwiebl", "zwiebel"))
        assertEquals(1, FoodSearch.distance("mlich", "milch"))
    }

    @Test fun correctsAgainstVocabulary() {
        val v = FoodSearch.vocab(emptyList())
        assertEquals("Kartoffeln Speck", FoodSearch.correct("Kartofeln mit Speck", v))
        assertNull(FoodSearch.correct("Kartoffeln mit Speck", v))
        assertEquals("Zwiebel", FoodSearch.correct("Zwiebl", v))
        assertEquals("Käse", FoodSearch.correct("Kääse", v))
    }

    @Test fun multiWordSearchLooksIntoIngredients() {
        val dishes = listOf(
            Dish(name = "Omas Pfanne", items = listOf(Item("Bratkartoffeln", 150.0, 250.0, 7.0), Item("Speck gebraten", 500.0, 30.0, 42.0), Item("Zwiebel", 40.0, 30.0, 0.2)), tags = emptyList()),
            Dish(name = "Kartoffelsalat", items = listOf(Item("Kartoffeln gekocht", 75.0, 200.0, 0.1)), tags = emptyList()),
            Dish(name = "Müsli", items = listOf(Item("Haferflocken", 370.0, 50.0, 7.0)), tags = emptyList()))
        val r = FoodSearch.rank("Bratkartoffeln mit Speck und Zwiebel", dishes, { it.name }, { d -> d.items.joinToString(" ") { it.name } })
        assertEquals("Omas Pfanne", r.first().name)
        assertFalse(r.any { it.name == "Müsli" })
        // Grundliste: Bratkartoffeln trotz Tippfehler
        assertEquals("Bratkartoffeln", FoodSearch.rank("bratkartofeln", FoodSearch.LOCAL, { it.name }).first().name)
    }

    @Test fun dishWithMitIsNotSplit() {
        assertTrue(Ingredients.split("Bratkartoffeln mit Speck und Zwiebel").isEmpty())
        assertEquals(3, Ingredients.split("Kartoffeln und Quark, Butter").size)
        assertEquals(2, Ingredients.split("Bratkartoffeln mit Speck, Gurkensalat").size)
    }

    @Test fun shopsFromStoreOrOwnBrand() {
        assertEquals(setOf("lidl"), Shops.of("", "Milbona"))
        assertEquals(setOf("rewe"), Shops.of("REWE", ""))
        assertEquals(setOf("aldi"), Shops.of("Aldi Süd", "Milsani"))
        assertEquals(emptySet<String>(), Shops.of("", "Coca-Cola"))
    }

    @Test fun preferredShopsRankFirst() {
        fun p(n: String, b: String, shops: Set<String> = emptySet()) = OpenFoodFacts.Product("1", n, b, 60.0, 150.0, 3.5, "Milch", emptyList(), 4.7, 4.7, 3.4, shops = shops)
        val l = listOf(p("Joghurt mild", "Weihenstephan"), p("Joghurt mild", "Milbona", setOf("lidl")), p("Apfelsaft", "Granini"))
        val r = OpenFoodFacts.rank("joghurt", l, setOf("lidl"))
        assertEquals("Milbona", r.first().brand)
        assertEquals(2, r.size) // Apfelsaft passt nicht
        assertEquals("Weihenstephan", OpenFoodFacts.rank("joghurt", l).first().brand)
    }

    @Test fun otherAiRequestAndAnswer() {
        val b = org.json.JSONObject(OtherAi.body("gpt-x", "Hallo", byteArrayOf(1, 2, 3)))
        assertEquals("gpt-x", b.getString("model"))
        val content = b.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertTrue(content.getJSONObject(0).getJSONObject("image_url").getString("url").startsWith("data:image/jpeg;base64,"))
        assertEquals("Hallo", content.getJSONObject(1).getString("text"))
        assertEquals("{\"a\":1}", OtherAi.answer("""{"choices":[{"message":{"role":"assistant","content":"{\"a\":1}"}}]}"""))
        assertEquals("ab", OtherAi.answer("""{"choices":[{"message":{"content":[{"type":"text","text":"a"},{"type":"text","text":"b"}]}}]}"""))
        assertTrue(OtherAi.errorText(401, "{}", "Mistral").contains("ungültig"))
        assertTrue(OtherAi.errorText(404, """{"error":{"message":"model not found"}}""", "OpenAI").contains("model not found"))
    }

    @Test fun suggestsModelFromList() {
        val ids = OtherAi.modelIds("""{"data":[{"id":"gpt-4o-mini"},{"id":"gpt-5-mini"},{"id":"whisper-1"},{"id":"gpt-5"}]}""")
        assertEquals("gpt-5-mini", OtherAi.suggest(ids, "openai"))
        assertEquals("gemini-2.5-flash", OtherAi.suggest(OtherAi.modelIds("""{"data":[{"id":"models/gemini-2.0-flash"},{"id":"models/gemini-2.5-flash"},{"id":"models/text-embedding-004"}]}"""), "gemini"))
    }

    @Test fun nudgeTiming() {
        val h = 3_600_000L; val day = 0L
        fun due(now: Long, lastDrink: Long = 0, notified: Long = 0, lastMeal: Long = 0) =
            Nudges.due(now, (now / h).toInt(), day, 8, 21, true, 2, lastDrink, notified, true, 5, lastMeal, 0)
        assertEquals(Nudges.Due(false, false), due(7 * h))            // vor dem Zeitfenster
        assertEquals(Nudges.Due(false, false), due(9 * h))            // erst 1 h im Fenster
        assertTrue(due(10 * h).drink)                                  // 2 h nach Beginn
        assertFalse(due(10 * h, lastDrink = 9 * h).drink)             // gerade getrunken
        assertFalse(due(11 * h, notified = 10 * h).drink)             // eben erinnert
        assertTrue(due(13 * h).meal); assertFalse(due(13 * h, lastMeal = 12 * h).meal)
        assertEquals(Nudges.Due(false, false), due(22 * h))           // nachts still
    }
}
