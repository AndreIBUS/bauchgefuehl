package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class QuestionsTest {
    @Test fun roundTrip() {
        val p = Profile(questions = listOf(DocQuestion("Zöliakie testen?"), DocQuestion("Alt", on = false)))
        val back = Codec.parseProfile(JSONObject(Codec.profileJson(p).toString()))
        assertEquals(p.questions, back.questions)
        assertTrue(Codec.parseProfile(JSONObject(Codec.profileJson(Profile()).toString())).questions.isEmpty())
    }

    @Test fun suggestionsFromProfile() {
        val s = Questions.suggestions(Analysis(emptyList(), emptyList(), Profile(sub = "D", born = 1960)))
        assertTrue(s.any { "Zöliakie" in it }); assertTrue(s.any { "Calprotectin" in it }); assertTrue(s.any { "Darmspiegelung" in it })
        assertTrue(Questions.suggestions(Analysis(emptyList(), emptyList(), Profile(sub = "C", done = listOf("zoel")))).none { "Zöliakie" in it || "Calprotectin" in it })
    }
}
