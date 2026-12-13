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
