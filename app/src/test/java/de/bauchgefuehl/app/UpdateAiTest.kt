package de.bauchgefuehl.app

import de.bauchgefuehl.app.ai.ClaudeAi
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateAiTest {
    @Test fun versionCompare() {
        assertTrue(Updater.newer("0.3.0", "0.2.0"))
        assertTrue(Updater.newer("v1.0.0", "0.9.9"))
        assertTrue(Updater.newer("0.2.10", "0.2.9"))
        assertFalse(Updater.newer("0.2.0", "0.2.0"))
        assertFalse(Updater.newer("0.1.5", "0.2.0"))
    }

    @Test fun parsesClaudeMealAnswer() {
        val r = ClaudeAi.parseMeal("""Hier: {"komponenten":[{"name":"Spaghetti Carbonara","gramm":350,"kcal100":180,"fett100":9.5},{"name":"Parmesan","gramm":10,"kcal100":390}],
            "ausloeser":["weizen","fett","quatsch"],"vielleicht_versteckt":["fruktan","fett"],"hinweis":"Sahne möglich."}""")
        assertEquals(2, r.items.size)
        assertEquals(9.5, r.items[0].fat100!!, 0.01)
        assertNull(r.items[1].fat100)
        assertEquals(listOf("weizen", "fett"), r.tags)
        assertEquals(listOf("fruktan"), r.hidden)
        assertEquals("Sahne möglich.", r.hint)
    }

    @Test(expected = ClaudeAi.AiError::class) fun rejectsNonJson() { ClaudeAi.parseMeal("Ich kann das nicht erkennen.") }
}

@RunWith(RobolectricTestRunner::class)
class LabelReaderTest {
    @Test fun readsGermanLabel() {
        val l = de.bauchgefuehl.app.data.LabelReader.parse("""Tomatensoße
Zutaten: Tomaten (75%), Zwiebeln, Sahne, Weizenmehl, Knoblauch, Salz. Kann Spuren von Sellerie enthalten.
Nährwerte je 100 g
Energie 420 kJ / 101 kcal
Fett 5,4 g
davon gesättigte Fettsäuren 2,1 g""")
        assertEquals(101.0, l.kcal100!!, 0.01)
        assertEquals(5.4, l.fat100!!, 0.01)
        assertTrue("fruktan" in l.tags)
        assertTrue("weizen" in l.tags)
        assertTrue(l.ingredients!!.startsWith("Tomaten"))
    }
}

@RunWith(RobolectricTestRunner::class)
class ClaudeAppAnswerTest {
    @Test fun parsesCopiedCodeBlock() {
        val copied = "```json\n{\"komponenten\":[{\"name\":\"Linsensuppe\",\"gramm\":400,\"kcal100\":95,\"fett100\":3}],\"ausloeser\":[\"gos\",\"fruktan\"],\"vielleicht_versteckt\":[],\"hinweis\":\"Zwiebeln üblich.\"}\n```"
        val r = ClaudeAi.parseMeal(copied)
        assertEquals("Linsensuppe", r.items.single().name)
        assertEquals(listOf("gos", "fruktan"), r.tags)
    }

    @Test fun ownPromptIsNotAnAnswer() {
        val prompt = de.bauchgefuehl.app.ai.ClaudeAi.promptText("kesselgulasch Kartoffeln Rindfleisch")
        assertFalse(de.bauchgefuehl.app.ai.ClaudeShare.isAnswer(prompt))
        assertThrows(de.bauchgefuehl.app.ai.ClaudeAi.AiError::class.java) { de.bauchgefuehl.app.ai.ClaudeAi.parseMeal(prompt) }
        val answer = """{"komponenten":[{"name":"Rindfleisch (Gulasch, geschmort)","gramm":130,"kcal100":190,"fett100":9,"kh100":0,"zucker100":0,"eiweiss100":27},{"name":"Kartoffeln, gekocht","gramm":150,"kcal100":73,"fett100":0.1,"kh100":15.5,"zucker100":0.8,"eiweiss100":2},{"name":"Gulaschbrühe mit Paprika und Tomatenmark","gramm":150,"kcal100":40,"fett100":2.5,"kh100":3.5,"zucker100":2,"eiweiss100":1}],"ausloeser":[],"vielleicht_versteckt":["fruktan","scharf","weizen","alkohol"],"hinweis":"Kesselgulasch enthält meist viel Zwiebel."}"""
        assertTrue(de.bauchgefuehl.app.ai.ClaudeShare.isAnswer(answer))
        val m = de.bauchgefuehl.app.ai.ClaudeAi.parseMeal(answer)
        assertEquals(3, m.items.size); assertEquals(130.0, m.items[0].g, 0.0)
    }
}
