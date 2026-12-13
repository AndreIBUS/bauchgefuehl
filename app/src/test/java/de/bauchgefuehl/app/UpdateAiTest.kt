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
