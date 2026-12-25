package de.bauchgefuehl.app

import de.bauchgefuehl.app.data.*
import de.bauchgefuehl.app.logic.Analysis
import org.junit.Assert.*
import org.junit.Test

class BodySymptomTest {
    private val day = 86_400_000L
    private val t0 = java.time.LocalDate.now().minusDays(10).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun countsAndSameDayStool() {
        val e = mutableListOf<Entry>()
        for (i in 0 until 6) {
            val ts = t0 + i * day
            val dizzy = i < 2
            e += Mood(ts = ts, stress = 5, mood = 5, sleepQ = null, flags = if (dizzy) listOf("schwindel", "kaltschweiss") else emptyList())
            e += Stool(ts = ts + 3_600_000, bristol = if (dizzy) 7 else 4, urgency = 3, pain = 0, bloating = 0, flags = emptyList())
        }
        val m = Analysis(e, emptyList(), Profile()).mind
        val s = m.body.first { it.key == "schwindel" }
        assertEquals(2, s.n); assertEquals(1.0, s.bad.r!!, 0.0); assertEquals(0.0, s.base.r!!, 0.0)
        assertTrue(m.report().contains("Schwindel 2-mal"))
        assertTrue(m.body.none { it.key == "herzrasen" })
    }

    @Test fun omenBeforeBadStool() {
        val e = mutableListOf<Entry>()
        for (i in 0 until 4) {
            val ts = t0 + i * day
            e += Mood(ts = ts, stress = 3, mood = 5, sleepQ = null, flags = listOf("schwitzen"))
            e += Stool(ts = ts + 30 * 60_000L, bristol = if (i < 3) 7 else 4, urgency = if (i < 3) 8 else 2, pain = if (i < 3) 5 else 0, bloating = 0, flags = emptyList())
        }
        val b = Analysis(e, emptyList(), Profile()).mind.body.first()
        assertEquals(3, b.beforeBad)
        assertTrue(b.context.contains("3× kurz vor auffälligem Stuhlgang"))
    }
}
